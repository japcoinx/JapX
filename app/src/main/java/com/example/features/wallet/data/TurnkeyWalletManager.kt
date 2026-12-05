package com.example.features.wallet.data

import android.app.Activity
import android.util.Log
import com.example.BuildConfig
import com.example.core.network.BlockchainNetwork
import com.example.core.network.BlockchainRpcClient
import com.example.core.network.NetworkPortfolioSnapshot
import com.example.core.network.OnChainTransactionItem
import com.example.core.network.RawTransactionBuilder
import com.turnkey.core.TurnkeyContext
import com.turnkey.core.models.OtpType
import com.turnkey.types.TCreateWalletAccountsBody
import com.turnkey.types.TSignTransactionBody
import com.turnkey.types.V1AddressFormat
import com.turnkey.types.V1Curve
import com.turnkey.types.V1PathFormat
import com.turnkey.types.V1TransactionType
import com.turnkey.types.V1WalletAccountParams
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.math.BigInteger

data class WalletUiState(
    val isAuthenticated: Boolean = false,
    val isBusy: Boolean = false,
    val isRefreshingBalances: Boolean = false,
    val userEmail: String? = null,
    val walletName: String? = null,
    val pendingOtpId: String? = null,
    val pendingOtpBundle: String? = null,
    val pendingOtpEmail: String? = null,
    val solanaAddress: String? = null,
    val ethereumAddress: String? = null,
    val polygonAddress: String? = null,
    val solBalance: Double = 0.0,
    val ethBalance: Double = 0.0,
    val polBalance: Double = 0.0,
    val japBalance: Double = 0.0,
    val usdtBalance: Double = 0.0,
    val usdcBalance: Double = 0.0,
    val networkSnapshots: Map<BlockchainNetwork, NetworkPortfolioSnapshot> = emptyMap(),
    val transactions: List<OnChainTransactionItem> = emptyList(),
    val lastSignatureProof: String? = null,
    val statusMessage: String? = null,
    val errorMessage: String? = null
) {
    val totalUsdBalance: Double
        get() = usdtBalance + usdcBalance + japBalance

    fun addressFor(network: BlockchainNetwork): String? = when (network) {
        BlockchainNetwork.SOLANA -> solanaAddress
        BlockchainNetwork.POLYGON -> polygonAddress
        BlockchainNetwork.ETHEREUM -> ethereumAddress
    }
}

/**
 * Central non-custodial Turnkey SDK coordinator for JapX.
 * Observes TurnkeyContext.session/user/wallets, queries live mainnet JSON-RPC balances,
 * and delegates transaction & message signing to Turnkey hardware enclaves.
 */
object TurnkeyWalletManager {

    private const val TAG = "TurnkeyWalletManager"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _uiState = MutableStateFlow(WalletUiState())
    val uiState: StateFlow<WalletUiState> = _uiState.asStateFlow()

    init {
        observeTurnkeyContext()
    }

    private fun observeTurnkeyContext() {
        scope.launch {
            runCatching {
                TurnkeyContext.session.collectLatest { activeSession ->
                    val authenticated = activeSession != null
                    _uiState.update {
                        it.copy(isAuthenticated = authenticated)
                    }
                    if (authenticated) {
                        runCatching { TurnkeyContext.refreshWallets() }
                    } else {
                        _uiState.update {
                            it.copy(
                                userEmail = null,
                                walletName = null,
                                solanaAddress = null,
                                ethereumAddress = null,
                                polygonAddress = null,
                                solBalance = 0.0,
                                ethBalance = 0.0,
                                polBalance = 0.0,
                                japBalance = 0.0,
                                usdtBalance = 0.0,
                                usdcBalance = 0.0,
                                networkSnapshots = emptyMap(),
                                transactions = emptyList(),
                                lastSignatureProof = null
                            )
                        }
                    }
                }
            }.onFailure { err ->
                Log.w(TAG, "Unable to observe Turnkey session: ${err.message}")
            }
        }

        scope.launch {
            runCatching {
                TurnkeyContext.user.collectLatest { user ->
                    val email = user?.userEmail
                    if (!email.isNullOrBlank()) {
                        _uiState.update { it.copy(userEmail = email) }
                    }
                }
            }.onFailure { err ->
                Log.w(TAG, "Unable to observe Turnkey user: ${err.message}")
            }
        }

        scope.launch {
            runCatching {
                TurnkeyContext.wallets.collectLatest { walletList ->
                    val safeWallets = walletList.orEmpty()
                    val primary = safeWallets.firstOrNull()
                    val accounts = safeWallets.flatMap { it.accounts }
                    val solAddr = accounts.firstOrNull {
                        it.addressFormat == V1AddressFormat.ADDRESS_FORMAT_SOLANA
                    }?.address
                    val evmAddr = accounts.firstOrNull {
                        it.addressFormat == V1AddressFormat.ADDRESS_FORMAT_ETHEREUM
                    }?.address

                    _uiState.update {
                        it.copy(
                            walletName = primary?.name,
                            solanaAddress = solAddr,
                            ethereumAddress = evmAddr,
                            polygonAddress = evmAddr
                        )
                    }

                    if (!solAddr.isNullOrBlank() || !evmAddr.isNullOrBlank()) {
                        refreshBalancesAndHistory()
                    }
                }
            }.onFailure { err ->
                Log.w(TAG, "Unable to observe Turnkey wallets: ${err.message}")
            }
        }
    }

    private fun isWalletBackendReady(): Boolean {
        val id = BuildConfig.TURNKEY_AUTH_PROXY_CONFIG_ID.trim()
        return id.isNotEmpty() && !id.startsWith("REPLACE_WITH_")
    }

    suspend fun sendEmailOtp(email: String): Result<String> {
        val cleaned = email.trim()
        if (!cleaned.contains("@") || !cleaned.contains(".")) {
            val err = IllegalArgumentException("Enter a valid email address.")
            _uiState.update { it.copy(errorMessage = err.message) }
            return Result.failure(err)
        }
        if (!isWalletBackendReady()) {
            val err = IllegalStateException(
                "Email verification is temporarily unavailable. Please try again shortly."
            )
            _uiState.update { it.copy(errorMessage = err.message) }
            return Result.failure(err)
        }
        _uiState.update { it.copy(isBusy = true, errorMessage = null, statusMessage = null) }
        return runCatching {
            val res = withContext(Dispatchers.IO) {
                TurnkeyContext.initOtp(
                    otpType = OtpType.OTP_TYPE_EMAIL,
                    contact = cleaned
                )
            }
            _uiState.update {
                it.copy(
                    isBusy = false,
                    pendingOtpId = res.otpId,
                    pendingOtpBundle = res.otpEncryptionTargetBundle,
                    pendingOtpEmail = cleaned,
                    statusMessage = "Verification code sent to $cleaned."
                )
            }
            res.otpId
        }.onFailure { err ->
            _uiState.update {
                it.copy(
                    isBusy = false,
                    errorMessage = err.localizedMessage ?: "Failed to send verification code."
                )
            }
        }
    }

    suspend fun verifyEmailOtp(otpCode: String): Result<Unit> {
        val state = _uiState.value
        val otpId = state.pendingOtpId
        val otpBundle = state.pendingOtpBundle
        val email = state.pendingOtpEmail
        if (otpId.isNullOrBlank() || otpBundle.isNullOrBlank() || email.isNullOrBlank()) {
            val err = IllegalStateException("Request an OTP code first.")
            _uiState.update { it.copy(errorMessage = err.message) }
            return Result.failure(err)
        }
        val cleanCode = otpCode.trim()
        if (cleanCode.isEmpty()) {
            val err = IllegalArgumentException("Enter the OTP code from your email.")
            _uiState.update { it.copy(errorMessage = err.message) }
            return Result.failure(err)
        }

        _uiState.update { it.copy(isBusy = true, errorMessage = null, statusMessage = null) }
        return runCatching {
            withContext(Dispatchers.IO) {
                TurnkeyContext.loginOrSignUpWithOtp(
                    otpId = otpId,
                    otpCode = cleanCode,
                    otpEncryptionTargetBundle = otpBundle,
                    contact = email,
                    otpType = OtpType.OTP_TYPE_EMAIL
                )
                ensureMultiChainAccountsExist()
                TurnkeyContext.refreshWallets()
            }
            _uiState.update {
                it.copy(
                    isBusy = false,
                    pendingOtpId = null,
                    pendingOtpBundle = null,
                    pendingOtpEmail = null,
                    userEmail = email,
                    statusMessage = "JapX Wallet unlocked."
                )
            }
            refreshBalancesAndHistory()
        }.onFailure { err ->
            _uiState.update {
                it.copy(
                    isBusy = false,
                    errorMessage = err.localizedMessage ?: "Verification code check failed."
                )
            }
        }
    }

    suspend fun signInWithPasskey(activity: Activity): Result<Unit> {
        if (!isWalletBackendReady()) {
            val err = IllegalStateException("Passkey sign-in is temporarily unavailable. Please try again shortly.")
            _uiState.update { it.copy(errorMessage = err.message) }
            return Result.failure(err)
        }
        _uiState.update { it.copy(isBusy = true, errorMessage = null, statusMessage = null) }
        return runCatching {
            withContext(Dispatchers.IO) {
                TurnkeyContext.loginWithPasskey(activity = activity)
                ensureMultiChainAccountsExist()
                TurnkeyContext.refreshWallets()
            }
            _uiState.update {
                it.copy(
                    isBusy = false,
                    statusMessage = "Signed in with Passkey."
                )
            }
            refreshBalancesAndHistory()
        }.onFailure { err ->
            _uiState.update {
                it.copy(
                    isBusy = false,
                    errorMessage = err.localizedMessage ?: "Passkey sign-in failed."
                )
            }
        }
    }

    suspend fun signUpWithPasskey(activity: Activity, passkeyName: String = "JapX Wallet Passkey"): Result<Unit> {
        if (!isWalletBackendReady()) {
            val err = IllegalStateException("Passkey creation is temporarily unavailable. Please try again shortly.")
            _uiState.update { it.copy(errorMessage = err.message) }
            return Result.failure(err)
        }
        _uiState.update { it.copy(isBusy = true, errorMessage = null, statusMessage = null) }
        return runCatching {
            withContext(Dispatchers.IO) {
                TurnkeyContext.signUpWithPasskey(
                    activity = activity,
                    passkeyDisplayName = passkeyName
                )
                ensureMultiChainAccountsExist()
                TurnkeyContext.refreshWallets()
            }
            _uiState.update {
                it.copy(
                    isBusy = false,
                    statusMessage = "JapX Wallet created."
                )
            }
            refreshBalancesAndHistory()
        }.onFailure { err ->
            _uiState.update {
                it.copy(
                    isBusy = false,
                    errorMessage = err.localizedMessage ?: "Wallet creation failed."
                )
            }
        }
    }

    private suspend fun ensureMultiChainAccountsExist() {
        runCatching {
            TurnkeyContext.refreshWallets()
            val safeWallets = TurnkeyContext.wallets.value.orEmpty()
            val primary = safeWallets.firstOrNull()
            if (primary == null) {
                TurnkeyContext.createWallet(
                    walletName = "JapX Wallet",
                    accounts = listOf(
                        V1WalletAccountParams(
                            addressFormat = V1AddressFormat.ADDRESS_FORMAT_SOLANA,
                            curve = V1Curve.CURVE_ED25519,
                            path = "m/44'/501'/0'/0'",
                            pathFormat = V1PathFormat.PATH_FORMAT_BIP32
                        ),
                        V1WalletAccountParams(
                            addressFormat = V1AddressFormat.ADDRESS_FORMAT_ETHEREUM,
                            curve = V1Curve.CURVE_SECP256K1,
                            path = "m/44'/60'/0'/0/0",
                            pathFormat = V1PathFormat.PATH_FORMAT_BIP32
                        )
                    ),
                    mnemonicLength = 12
                )
                return@runCatching
            }
            val missingAccounts = mutableListOf<V1WalletAccountParams>()
            if (primary.accounts.none { it.addressFormat == V1AddressFormat.ADDRESS_FORMAT_SOLANA }) {
                missingAccounts.add(
                    V1WalletAccountParams(
                        addressFormat = V1AddressFormat.ADDRESS_FORMAT_SOLANA,
                        curve = V1Curve.CURVE_ED25519,
                        path = "m/44'/501'/0'/0'",
                        pathFormat = V1PathFormat.PATH_FORMAT_BIP32
                    )
                )
            }
            if (primary.accounts.none { it.addressFormat == V1AddressFormat.ADDRESS_FORMAT_ETHEREUM }) {
                missingAccounts.add(
                    V1WalletAccountParams(
                        addressFormat = V1AddressFormat.ADDRESS_FORMAT_ETHEREUM,
                        curve = V1Curve.CURVE_SECP256K1,
                        path = "m/44'/60'/0'/0/0",
                        pathFormat = V1PathFormat.PATH_FORMAT_BIP32
                    )
                )
            }
            val subOrgId = TurnkeyContext.session.value?.organizationId
            val client = TurnkeyContext.client
            if (missingAccounts.isNotEmpty() && !subOrgId.isNullOrBlank() && client != null) {
                client.createWalletAccounts(
                    TCreateWalletAccountsBody(
                        organizationId = subOrgId,
                        walletId = primary.id,
                        accounts = missingAccounts
                    )
                )
            }
        }.onFailure { err ->
            Log.w(TAG, "ensureMultiChainAccountsExist: ${err.message}")
        }
    }

    suspend fun refreshBalancesAndHistory() = coroutineScope {
        val state = _uiState.value
        val solAddr = state.solanaAddress
        val evmAddr = state.ethereumAddress
        if (solAddr.isNullOrBlank() && evmAddr.isNullOrBlank()) return@coroutineScope

        _uiState.update { it.copy(isRefreshingBalances = true) }

        val solJob = async {
            solAddr?.let { BlockchainRpcClient.fetchSolanaPortfolio(it) }
        }
        val polyJob = async {
            evmAddr?.let { BlockchainRpcClient.fetchEvmPortfolio(BlockchainNetwork.POLYGON, it) }
        }
        val ethJob = async {
            evmAddr?.let { BlockchainRpcClient.fetchEvmPortfolio(BlockchainNetwork.ETHEREUM, it) }
        }
        val solTxJob = async {
            solAddr?.let { BlockchainRpcClient.fetchSolanaRecentTransactions(it, limit = 12) }.orEmpty()
        }

        val solSnap = solJob.await()
        val polySnap = polyJob.await()
        val ethSnap = ethJob.await()
        val onChainTxs = solTxJob.await()

        val map = buildMap {
            solSnap?.let { put(BlockchainNetwork.SOLANA, it) }
            polySnap?.let { put(BlockchainNetwork.POLYGON, it) }
            ethSnap?.let { put(BlockchainNetwork.ETHEREUM, it) }
        }

        val totalUsdt = (solSnap?.usdtBalance ?: 0.0) + (polySnap?.usdtBalance ?: 0.0) + (ethSnap?.usdtBalance ?: 0.0)
        val totalUsdc = (solSnap?.usdcBalance ?: 0.0) + (polySnap?.usdcBalance ?: 0.0) + (ethSnap?.usdcBalance ?: 0.0)
        val totalJap = solSnap?.japBalance ?: 0.0

        _uiState.update { current ->
            val mergedTxs = (current.transactions.filterNot { tx ->
                onChainTxs.any { it.signatureOrHash == tx.signatureOrHash }
            } + onChainTxs).sortedByDescending { it.timestampSeconds ?: Long.MAX_VALUE }

            current.copy(
                isRefreshingBalances = false,
                solBalance = solSnap?.nativeBalance ?: 0.0,
                ethBalance = ethSnap?.nativeBalance ?: 0.0,
                polBalance = polySnap?.nativeBalance ?: 0.0,
                japBalance = totalJap,
                usdtBalance = totalUsdt,
                usdcBalance = totalUsdc,
                networkSnapshots = map,
                transactions = mergedTxs
            )
        }
    }

    suspend fun signProofMessage(message: String, network: BlockchainNetwork): Result<String> {
        val state = _uiState.value
        val address = state.addressFor(network)
            ?: return Result.failure(IllegalStateException("No ${network.displayName} address in your JapX Wallet."))
        val format = if (network == BlockchainNetwork.SOLANA) {
            V1AddressFormat.ADDRESS_FORMAT_SOLANA
        } else {
            V1AddressFormat.ADDRESS_FORMAT_ETHEREUM
        }

        _uiState.update { it.copy(isBusy = true, errorMessage = null, statusMessage = null) }
        return runCatching {
            val signed = withContext(Dispatchers.IO) {
                TurnkeyContext.signMessage(
                    signWith = address,
                    addressFormat = format,
                    message = message
                )
            }
            val compactProof = "${signed.r}${signed.s}${signed.v.orEmpty()}"
            _uiState.update {
                it.copy(
                    isBusy = false,
                    lastSignatureProof = compactProof,
                    statusMessage = "Message signed securely."
                )
            }
            compactProof
        }.onFailure { err ->
            _uiState.update {
                it.copy(
                    isBusy = false,
                    errorMessage = err.localizedMessage ?: "Message signing failed."
                )
            }
        }
    }

    suspend fun sendTransfer(
        network: BlockchainNetwork,
        asset: String,
        toAddress: String,
        amount: Double
    ): Result<String> {
        val state = _uiState.value
        if (!state.isAuthenticated) {
            return Result.failure(IllegalStateException("Sign in to your JapX Wallet first."))
        }
        val fromAddress = state.addressFor(network)
            ?: return Result.failure(IllegalStateException("Missing ${network.displayName} wallet account."))
        if (amount <= 0.0) {
            return Result.failure(IllegalArgumentException("Amount must be greater than zero."))
        }

        _uiState.update { it.copy(isBusy = true, errorMessage = null, statusMessage = null) }

        return runCatching {
            val txHash = withContext(Dispatchers.IO) {
                when (network) {
                    BlockchainNetwork.SOLANA -> sendSolanaTransfer(fromAddress, toAddress, asset, amount)
                    BlockchainNetwork.POLYGON,
                    BlockchainNetwork.ETHEREUM -> sendEvmTransfer(network, fromAddress, toAddress, asset, amount)
                }
            }

            val txRecord = OnChainTransactionItem(
                signatureOrHash = txHash,
                network = network,
                assetSymbol = asset,
                summary = "Sent $amount $asset to ${toAddress.take(8)}…",
                status = "Broadcast",
                timestampSeconds = System.currentTimeMillis() / 1000L,
                explorerUrl = network.explorerUrl(txHash)
            )
            _uiState.update {
                it.copy(
                    isBusy = false,
                    transactions = listOf(txRecord) + it.transactions,
                    statusMessage = "Transaction broadcast on ${network.displayName}: ${txHash.take(14)}…"
                )
            }
            refreshBalancesAndHistory()
            txHash
        }.onFailure { err ->
            _uiState.update {
                it.copy(
                    isBusy = false,
                    errorMessage = err.localizedMessage ?: "Transfer failed on ${network.displayName}."
                )
            }
        }
    }

    private suspend fun sendSolanaTransfer(
        fromAddress: String,
        toAddress: String,
        asset: String,
        amount: Double
    ): String {
        require(RawTransactionBuilder.isValidSolanaAddress(toAddress)) {
            "Enter a valid Base58 Solana recipient address."
        }
        if (!asset.equals("SOL", ignoreCase = true)) {
            error(
                "SPL token transfer ($asset) requires Associated Token Account derivation. Send native SOL directly."
            )
        }
        val subOrgId = TurnkeyContext.session.value?.organizationId
            ?: error("Wallet session expired. Please sign in again.")
        val client = TurnkeyContext.client
            ?: error("Signing service temporarily unavailable.")

        val lamports = RawTransactionBuilder.decimalToRawUnits(amount, 9).toLong()
        val blockhash = BlockchainRpcClient.getSolanaLatestBlockhash()
        val unsignedHex = RawTransactionBuilder.buildSolanaNativeTransferUnsignedHex(
            fromAddress = fromAddress,
            toAddress = toAddress,
            lamports = lamports,
            recentBlockhashBase58 = blockhash
        )
        val signedRes = client.signTransaction(
            TSignTransactionBody(
                organizationId = subOrgId,
                signWith = fromAddress,
                unsignedTransaction = unsignedHex,
                type = V1TransactionType.TRANSACTION_TYPE_SOLANA
            )
        )
        val signedTx = signedRes.activity.result.signTransactionResult?.signedTransaction
            ?: error("Transaction signing did not complete. Please try again.")
        return BlockchainRpcClient.broadcastSolanaSignedTransaction(signedTx)
    }

    private suspend fun sendEvmTransfer(
        network: BlockchainNetwork,
        fromAddress: String,
        toAddress: String,
        asset: String,
        amount: Double
    ): String {
        require(RawTransactionBuilder.isValidEvmAddress(toAddress)) {
            "Enter a valid 0x EVM recipient address."
        }
        val subOrgId = TurnkeyContext.session.value?.organizationId
            ?: error("Wallet session expired. Please sign in again.")
        val client = TurnkeyContext.client
            ?: error("Signing service temporarily unavailable.")

        val (nonce, priorityFee, maxFee) = BlockchainRpcClient.getEvmTxParams(network, fromAddress)
        val isNative = asset.equals(network.nativeSymbol, ignoreCase = true) ||
            (network == BlockchainNetwork.ETHEREUM && asset.equals("ETH", ignoreCase = true)) ||
            (network == BlockchainNetwork.POLYGON && (asset.equals("POL", ignoreCase = true) || asset.equals("MATIC", ignoreCase = true)))

        val unsignedHex = if (isNative) {
            val wei = RawTransactionBuilder.decimalToRawUnits(amount, 18)
            RawTransactionBuilder.buildEvmEip1559TransferUnsignedHex(
                chainId = network.chainId.toLong(),
                nonce = nonce,
                maxPriorityFeePerGas = priorityFee,
                maxFeePerGas = maxFee,
                gasLimit = BigInteger.valueOf(21_000L),
                toAddress = toAddress,
                valueWei = wei
            )
        } else {
            val contract = when {
                network == BlockchainNetwork.POLYGON && asset.equals("USDC", true) ->
                    BlockchainRpcClient.POLYGON_USDC_CONTRACT
                network == BlockchainNetwork.POLYGON && asset.equals("USDT", true) ->
                    BlockchainRpcClient.POLYGON_USDT_CONTRACT
                network == BlockchainNetwork.ETHEREUM && asset.equals("USDC", true) ->
                    BlockchainRpcClient.ETH_USDC_CONTRACT
                network == BlockchainNetwork.ETHEREUM && asset.equals("USDT", true) ->
                    BlockchainRpcClient.ETH_USDT_CONTRACT
                else -> error("$asset is not deployed as an ERC-20 on ${network.displayName}.")
            }
            val tokenUnits = RawTransactionBuilder.decimalToRawUnits(amount, 6)
            val calldata = RawTransactionBuilder.buildErc20TransferCalldata(toAddress, tokenUnits)
            RawTransactionBuilder.buildEvmEip1559TransferUnsignedHex(
                chainId = network.chainId.toLong(),
                nonce = nonce,
                maxPriorityFeePerGas = priorityFee,
                maxFeePerGas = maxFee,
                gasLimit = BigInteger.valueOf(65_000L),
                toAddress = contract,
                valueWei = BigInteger.ZERO,
                data = calldata
            )
        }

        val signedRes = client.signTransaction(
            TSignTransactionBody(
                organizationId = subOrgId,
                signWith = fromAddress,
                unsignedTransaction = unsignedHex,
                type = V1TransactionType.TRANSACTION_TYPE_ETHEREUM
            )
        )
        val signedTx = signedRes.activity.result.signTransactionResult?.signedTransaction
            ?: error("Transaction signing did not complete. Please try again.")
        return BlockchainRpcClient.broadcastEvmSignedTransaction(network, signedTx)
    }

    suspend fun logout() {
        runCatching { TurnkeyContext.clearSession() }
        _uiState.update {
            WalletUiState(statusMessage = "Signed out of JapX Wallet.")
        }
    }
}
