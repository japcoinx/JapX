package com.example.features.wallet.data

import android.app.Activity
import android.content.Context
import android.util.Log
import com.example.core.network.BitcoinModule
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
import com.example.core.network.SolanaTransferPlan
import java.math.BigDecimal
import java.math.BigInteger

data class ConfirmedTransferResult(
    val signatureOrHash: String,
    val network: BlockchainNetwork,
    val assetId: String,
    val symbol: String,
    val rawAmount: BigInteger,
    val decimals: Int,
    val mintOrContractAddress: String?,
    val confirmationStatus: String
)

data class WalletUiState(
    val isAuthenticated: Boolean = false,
    val isBusy: Boolean = false,
    val isRefreshingBalances: Boolean = false,
    val userEmail: String? = null,
    val walletName: String? = null,
    val pendingOtpId: String? = null,
    val pendingOtpBundle: String? = null,
    val pendingOtpEmail: String? = null,
    val bitcoinAddress: String? = null,
    val solanaAddress: String? = null,
    val ethereumAddress: String? = null,
    val polygonAddress: String? = null,
    val btcBalance: Double = 0.0,
    val btcFormattedBalance: String = "0.00",
    val solBalance: Double = 0.0,
    val ethBalance: Double = 0.0,
    val polBalance: Double = 0.0,
    val japBalance: Double = 0.0,
    val ethJapBalance: Double = 0.0,
    val ethJapRawBalance: BigInteger = BigInteger.ZERO,
    val ethJapDecimals: Int? = null,
    val ethJapFormattedBalance: String = "0.00",
    val ethJapUsdPrice: Double? = null,
    val solJapBalance: Double = 0.0,
    val solJapRawBalance: BigInteger = BigInteger.ZERO,
    val solJapDecimals: Int? = null,
    val solJapFormattedBalance: String = "0.00",
    val solJapTokenProgramId: String? = null,
    val solJapMintVerified: Boolean = false,
    val solJapUsdPrice: Double? = null,
    val usdtBalance: Double = 0.0,
    val usdcBalance: Double = 0.0,
    val assetStates: Map<String, AssetBalanceState> = emptyMap(),
    val livePricesUsd: Map<String, Double> = emptyMap(),
    val lastUpdatedEpochMs: Long? = null,
    val networkSnapshots: Map<BlockchainNetwork, NetworkPortfolioSnapshot> = emptyMap(),
    val transactions: List<OnChainTransactionItem> = emptyList(),
    val lastSignatureProof: String? = null,
    val statusMessage: String? = null,
    val errorMessage: String? = null
) {
    val ethJapUsdValue: Double?
        get() = ethJapUsdPrice?.let { ethJapBalance * it }

    val solJapUsdValue: Double?
        get() = solJapUsdPrice?.let { solJapBalance * it }

    val totalUsdBalance: Double
        get() = if (assetStates.isNotEmpty()) {
            assetStates.values.mapNotNull { it.usdValue }.sum()
        } else {
            usdtBalance + usdcBalance + (ethJapUsdValue ?: 0.0) + (solJapUsdValue ?: 0.0)
        }

    fun addressFor(network: BlockchainNetwork): String? = when (network) {
        BlockchainNetwork.BITCOIN -> bitcoinAddress
        BlockchainNetwork.SOLANA -> solanaAddress
        BlockchainNetwork.POLYGON -> polygonAddress
        BlockchainNetwork.ETHEREUM -> ethereumAddress
    }

    fun assetState(assetId: String): AssetBalanceState? = assetStates[assetId]
}

/**
 * Central non-custodial Turnkey SDK coordinator for JapX.
 * Observes TurnkeyContext.session/user/wallets, queries live mainnet balances per deployment
 * (Bitcoin Mainnet, Solana Mainnet, Ethereum Mainnet, Polygon Mainnet), caches last valid snapshots,
 * and delegates transaction & message signing to Turnkey hardware enclaves.
 */
object TurnkeyWalletManager {

    private const val TAG = "TurnkeyWalletManager"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _uiState = MutableStateFlow(WalletUiState())
    val uiState: StateFlow<WalletUiState> = _uiState.asStateFlow()

    private val backfilledWalletIds = mutableSetOf<String>()

    init {
        observeTurnkeyContext()
    }

    fun init(context: Context) {
        WalletBalanceCache.init(context)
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
                        backfilledWalletIds.clear()
                        _uiState.update {
                            it.copy(
                                userEmail = null,
                                walletName = null,
                                bitcoinAddress = null,
                                solanaAddress = null,
                                ethereumAddress = null,
                                polygonAddress = null,
                                btcBalance = 0.0,
                                btcFormattedBalance = "0.00",
                                solBalance = 0.0,
                                ethBalance = 0.0,
                                polBalance = 0.0,
                                japBalance = 0.0,
                                ethJapBalance = 0.0,
                                ethJapRawBalance = BigInteger.ZERO,
                                ethJapDecimals = null,
                                ethJapFormattedBalance = "0.00",
                                ethJapUsdPrice = null,
                                solJapBalance = 0.0,
                                solJapRawBalance = BigInteger.ZERO,
                                solJapDecimals = null,
                                solJapFormattedBalance = "0.00",
                                solJapTokenProgramId = null,
                                solJapMintVerified = false,
                                solJapUsdPrice = null,
                                usdtBalance = 0.0,
                                usdcBalance = 0.0,
                                assetStates = emptyMap(),
                                livePricesUsd = emptyMap(),
                                lastUpdatedEpochMs = null,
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
                    val btcAddr = accounts.firstOrNull {
                        it.addressFormat == V1AddressFormat.ADDRESS_FORMAT_BITCOIN_MAINNET_P2WPKH
                    }?.address ?: accounts.firstOrNull {
                        it.addressFormat == V1AddressFormat.ADDRESS_FORMAT_BITCOIN_MAINNET_P2TR ||
                            it.addressFormat == V1AddressFormat.ADDRESS_FORMAT_BITCOIN_MAINNET_P2SH ||
                            it.addressFormat == V1AddressFormat.ADDRESS_FORMAT_BITCOIN_MAINNET_P2PKH
                    }?.address
                    val solAddr = accounts.firstOrNull {
                        it.addressFormat == V1AddressFormat.ADDRESS_FORMAT_SOLANA
                    }?.address
                    val evmAddr = accounts.firstOrNull {
                        it.addressFormat == V1AddressFormat.ADDRESS_FORMAT_ETHEREUM
                    }?.address

                    // Provision Bitcoin Mainnet account on existing wallets if missing (additive, preserves existing addresses)
                    if (primary != null && btcAddr == null && backfilledWalletIds.add(primary.id)) {
                        scope.launch {
                            ensureMultiChainAccountsExist()
                            runCatching { TurnkeyContext.refreshWallets() }
                        }
                    }

                    val cachedAssets = buildInitialAssetStates(
                        btcAddr = btcAddr,
                        solAddr = solAddr,
                        evmAddr = evmAddr
                    )

                    _uiState.update { current ->
                        current.copy(
                            walletName = primary?.name,
                            bitcoinAddress = btcAddr,
                            solanaAddress = solAddr,
                            ethereumAddress = evmAddr,
                            polygonAddress = evmAddr,
                            assetStates = if (current.assetStates.isEmpty()) cachedAssets else current.assetStates
                        )
                    }

                    if (!btcAddr.isNullOrBlank() || !solAddr.isNullOrBlank() || !evmAddr.isNullOrBlank()) {
                        refreshBalancesAndHistory()
                    }
                }
            }.onFailure { err ->
                Log.w(TAG, "Unable to observe Turnkey wallets: ${err.message}")
            }
        }
    }

    private fun buildInitialAssetStates(
        btcAddr: String?,
        solAddr: String?,
        evmAddr: String?
    ): Map<String, AssetBalanceState> = buildMap {
        for (asset in WalletAssetRegistry.allAssets) {
            if (!asset.isEnabled) {
                put(
                    asset.id,
                    AssetBalanceState(
                        assetId = asset.id,
                        status = AssetSyncStatus.DISABLED,
                        errorMessage = asset.statusNote
                    )
                )
                continue
            }
            val addr = when (asset.network) {
                BlockchainNetwork.BITCOIN -> btcAddr
                BlockchainNetwork.SOLANA -> solAddr
                BlockchainNetwork.ETHEREUM,
                BlockchainNetwork.POLYGON -> evmAddr
            }
            val cached = addr?.let { WalletBalanceCache.loadAssetSnapshot(it, asset.id) }
            put(
                asset.id,
                cached ?: AssetBalanceState(
                    assetId = asset.id,
                    status = AssetSyncStatus.LOADING
                )
            )
        }
    }

    private fun isWalletBackendReady(): Boolean =
        TurnkeyAuthConfigResolver.resolve().isReady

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
                            addressFormat = V1AddressFormat.ADDRESS_FORMAT_BITCOIN_MAINNET_P2WPKH,
                            curve = V1Curve.CURVE_SECP256K1,
                            path = "m/84'/0'/0'/0/0",
                            pathFormat = V1PathFormat.PATH_FORMAT_BIP32
                        ),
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
            val hasBitcoin = primary.accounts.any {
                it.addressFormat == V1AddressFormat.ADDRESS_FORMAT_BITCOIN_MAINNET_P2WPKH ||
                    it.addressFormat == V1AddressFormat.ADDRESS_FORMAT_BITCOIN_MAINNET_P2TR ||
                    it.addressFormat == V1AddressFormat.ADDRESS_FORMAT_BITCOIN_MAINNET_P2SH ||
                    it.addressFormat == V1AddressFormat.ADDRESS_FORMAT_BITCOIN_MAINNET_P2PKH
            }
            if (!hasBitcoin) {
                missingAccounts.add(
                    V1WalletAccountParams(
                        addressFormat = V1AddressFormat.ADDRESS_FORMAT_BITCOIN_MAINNET_P2WPKH,
                        curve = V1Curve.CURVE_SECP256K1,
                        path = "m/84'/0'/0'/0/0",
                        pathFormat = V1PathFormat.PATH_FORMAT_BIP32
                    )
                )
            }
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
            if (missingAccounts.isNotEmpty() && !subOrgId.isNullOrBlank()) {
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
        val btcAddr = state.bitcoinAddress
        val solAddr = state.solanaAddress
        val evmAddr = state.ethereumAddress
        if (btcAddr.isNullOrBlank() && solAddr.isNullOrBlank() && evmAddr.isNullOrBlank()) {
            return@coroutineScope
        }

        _uiState.update { it.copy(isRefreshingBalances = true) }

        val btcJob = async {
            btcAddr?.let { BitcoinModule.fetchBitcoinPortfolio(it) }
        }
        val btcTxJob = async {
            btcAddr?.let { BitcoinModule.fetchRecentTransactions(it) }.orEmpty()
        }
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
        val pricesJob = async {
            BlockchainRpcClient.fetchLiveAssetUsdPrices()
        }

        val btcSnap = btcJob.await()
        val solSnap = solJob.await()
        val polySnap = polyJob.await()
        val ethSnap = ethJob.await()
        val livePrices = pricesJob.await()

        val ethJapTxs = evmAddr?.let {
            BlockchainRpcClient.fetchEthereumJapTransactions(
                ownerAddress = it,
                decimalsOverride = ethSnap?.japDecimals
            )
        }.orEmpty()
        val solJapTxs = if (
            !solAddr.isNullOrBlank() &&
            solSnap?.japMintVerified == true &&
            !solSnap.japTokenProgramId.isNullOrBlank()
        ) {
            BlockchainRpcClient.fetchSolanaJapTransactions(
                ownerAddress = solAddr,
                tokenProgramId = solSnap.japTokenProgramId,
                decimals = solSnap.japDecimals ?: 9,
                limit = 12
            )
        } else {
            emptyList()
        }
        val onChainTxs = (ethJapTxs + solJapTxs + btcTxJob.await() + solTxJob.await())
        val ethJapUsdPrice = livePrices["ETH_JAP"] ?: livePrices["JAP"]
        val solJapUsdPrice = livePrices["SOL_JAP"]

        val map = buildMap {
            solSnap?.let { put(BlockchainNetwork.SOLANA, it) }
            polySnap?.let { put(BlockchainNetwork.POLYGON, it) }
            ethSnap?.let { put(BlockchainNetwork.ETHEREUM, it) }
        }

        val now = System.currentTimeMillis()
        val currentAssetStates = _uiState.value.assetStates
        val nextAssetStates = LinkedHashMap<String, AssetBalanceState>()

        fun buildAssetState(
            asset: WalletTokenConfig,
            ownerAddr: String?,
            networkError: String?,
            balance: Double,
            formatted: String,
            rawUnits: BigInteger = BigInteger.ZERO,
            decimals: Int? = asset.fixedDecimals,
            tokenProgramId: String? = null,
            isMintVerified: Boolean = asset.network != BlockchainNetwork.SOLANA || asset.standard == TokenStandard.NATIVE,
            mintVerificationNote: String? = null
        ): AssetBalanceState {
            if (!asset.isEnabled) {
                return AssetBalanceState(
                    assetId = asset.id,
                    status = AssetSyncStatus.DISABLED,
                    errorMessage = asset.statusNote
                )
            }
            if (ownerAddr.isNullOrBlank()) {
                return AssetBalanceState(
                    assetId = asset.id,
                    status = AssetSyncStatus.LOADING,
                    errorMessage = "Address provisioning…"
                )
            }
            val unitPrice = when (asset.id) {
                WalletAssetRegistry.SOLANA_JAP.id -> livePrices["SOL_JAP"]
                WalletAssetRegistry.ETHEREUM_JAP.id -> livePrices["ETH_JAP"] ?: livePrices["JAP"]
                else -> livePrices[asset.symbol.uppercase()]
            }
            if (networkError == null) {
                val usdVal = unitPrice?.let { balance * it }
                val fresh = AssetBalanceState(
                    assetId = asset.id,
                    rawBalance = rawUnits,
                    formattedBalance = formatted,
                    numericBalance = balance,
                    decimals = decimals,
                    usdPrice = unitPrice,
                    usdValue = usdVal,
                    status = if (asset.id == WalletAssetRegistry.SOLANA_JAP.id && !isMintVerified) {
                        AssetSyncStatus.DISABLED
                    } else {
                        AssetSyncStatus.LOADED
                    },
                    errorMessage = if (asset.id == WalletAssetRegistry.SOLANA_JAP.id && !isMintVerified) {
                        mintVerificationNote ?: "Solana JAP mint unverified"
                    } else {
                        null
                    },
                    lastUpdatedEpochMs = now,
                    isCachedFallback = false,
                    tokenProgramId = tokenProgramId,
                    isMintVerified = isMintVerified,
                    mintVerificationNote = mintVerificationNote
                )
                WalletBalanceCache.saveAssetSnapshot(ownerAddr, fresh)
                return fresh
            }
            val fallback = currentAssetStates[asset.id]?.takeIf { it.lastUpdatedEpochMs != null }
                ?: WalletBalanceCache.loadAssetSnapshot(ownerAddr, asset.id)
            return if (fallback != null) {
                val refreshedUsd = (unitPrice ?: fallback.usdPrice)?.let { fallback.numericBalance * it }
                fallback.copy(
                    usdPrice = unitPrice ?: fallback.usdPrice,
                    usdValue = refreshedUsd ?: fallback.usdValue,
                    status = AssetSyncStatus.ERROR,
                    errorMessage = networkError,
                    isCachedFallback = true
                )
            } else {
                AssetBalanceState(
                    assetId = asset.id,
                    status = AssetSyncStatus.ERROR,
                    errorMessage = networkError
                )
            }
        }

        // Bitcoin Mainnet (BTC)
        nextAssetStates[WalletAssetRegistry.BITCOIN_NATIVE.id] = buildAssetState(
            asset = WalletAssetRegistry.BITCOIN_NATIVE,
            ownerAddr = btcAddr,
            networkError = btcSnap?.error ?: if (btcAddr != null && btcSnap == null) "Bitcoin sync unavailable" else null,
            balance = btcSnap?.btcBalance ?: 0.0,
            formatted = btcSnap?.formattedBalance ?: "0.00",
            rawUnits = BigInteger.valueOf(btcSnap?.totalSats ?: 0L),
            decimals = 8
        )

        // Ethereum Mainnet (ETH, JAP, USDT, USDC)
        nextAssetStates[WalletAssetRegistry.ETHEREUM_NATIVE.id] = buildAssetState(
            asset = WalletAssetRegistry.ETHEREUM_NATIVE,
            ownerAddr = evmAddr,
            networkError = ethSnap?.error,
            balance = ethSnap?.nativeBalance ?: 0.0,
            formatted = WalletAssetRegistry.formatNativeAmount(ethSnap?.nativeBalance ?: 0.0, 6),
            decimals = 18
        )
        nextAssetStates[WalletAssetRegistry.ETHEREUM_JAP.id] = buildAssetState(
            asset = WalletAssetRegistry.ETHEREUM_JAP,
            ownerAddr = evmAddr,
            networkError = ethSnap?.error,
            balance = ethSnap?.japBalance ?: 0.0,
            formatted = ethSnap?.japFormattedBalance ?: WalletAssetRegistry.formatTokenBalance(
                ethSnap?.japRawBalance ?: BigInteger.ZERO,
                ethSnap?.japDecimals ?: 18
            ),
            rawUnits = ethSnap?.japRawBalance ?: BigInteger.ZERO,
            decimals = ethSnap?.japDecimals
        )
        nextAssetStates[WalletAssetRegistry.ETHEREUM_USDT.id] = buildAssetState(
            asset = WalletAssetRegistry.ETHEREUM_USDT,
            ownerAddr = evmAddr,
            networkError = ethSnap?.error,
            balance = ethSnap?.usdtBalance ?: 0.0,
            formatted = WalletAssetRegistry.formatNativeAmount(ethSnap?.usdtBalance ?: 0.0, 6),
            decimals = 6
        )
        nextAssetStates[WalletAssetRegistry.ETHEREUM_USDC.id] = buildAssetState(
            asset = WalletAssetRegistry.ETHEREUM_USDC,
            ownerAddr = evmAddr,
            networkError = ethSnap?.error,
            balance = ethSnap?.usdcBalance ?: 0.0,
            formatted = WalletAssetRegistry.formatNativeAmount(ethSnap?.usdcBalance ?: 0.0, 6),
            decimals = 6
        )

        // Solana Mainnet (SOL, JAP, USDT, USDC)
        nextAssetStates[WalletAssetRegistry.SOLANA_NATIVE.id] = buildAssetState(
            asset = WalletAssetRegistry.SOLANA_NATIVE,
            ownerAddr = solAddr,
            networkError = solSnap?.error,
            balance = solSnap?.nativeBalance ?: 0.0,
            formatted = WalletAssetRegistry.formatNativeAmount(solSnap?.nativeBalance ?: 0.0, 6),
            rawUnits = solSnap?.let {
                RawTransactionBuilder.decimalToRawUnits(BigDecimal.valueOf(it.nativeBalance), 9)
            } ?: BigInteger.ZERO,
            decimals = 9
        )
        nextAssetStates[WalletAssetRegistry.SOLANA_JAP.id] = buildAssetState(
            asset = WalletAssetRegistry.SOLANA_JAP,
            ownerAddr = solAddr,
            networkError = solSnap?.error,
            balance = solSnap?.japBalance ?: 0.0,
            formatted = solSnap?.japFormattedBalance ?: WalletAssetRegistry.formatTokenBalance(
                solSnap?.japRawBalance ?: BigInteger.ZERO,
                solSnap?.japDecimals ?: 9
            ),
            rawUnits = solSnap?.japRawBalance ?: BigInteger.ZERO,
            decimals = solSnap?.japDecimals,
            tokenProgramId = solSnap?.japTokenProgramId,
            isMintVerified = solSnap?.japMintVerified == true,
            mintVerificationNote = solSnap?.japMintError
        )
        nextAssetStates[WalletAssetRegistry.SOLANA_USDT.id] = buildAssetState(
            asset = WalletAssetRegistry.SOLANA_USDT,
            ownerAddr = solAddr,
            networkError = solSnap?.error,
            balance = solSnap?.usdtBalance ?: 0.0,
            formatted = WalletAssetRegistry.formatNativeAmount(solSnap?.usdtBalance ?: 0.0, 6),
            rawUnits = solSnap?.let {
                RawTransactionBuilder.decimalToRawUnits(BigDecimal.valueOf(it.usdtBalance), 6)
            } ?: BigInteger.ZERO,
            decimals = 6,
            tokenProgramId = WalletAssetRegistry.SOLANA_TOKEN_PROGRAM_ID,
            isMintVerified = true
        )
        nextAssetStates[WalletAssetRegistry.SOLANA_USDC.id] = buildAssetState(
            asset = WalletAssetRegistry.SOLANA_USDC,
            ownerAddr = solAddr,
            networkError = solSnap?.error,
            balance = solSnap?.usdcBalance ?: 0.0,
            formatted = WalletAssetRegistry.formatNativeAmount(solSnap?.usdcBalance ?: 0.0, 6),
            rawUnits = solSnap?.let {
                RawTransactionBuilder.decimalToRawUnits(BigDecimal.valueOf(it.usdcBalance), 6)
            } ?: BigInteger.ZERO,
            decimals = 6,
            tokenProgramId = WalletAssetRegistry.SOLANA_TOKEN_PROGRAM_ID,
            isMintVerified = true
        )

        // Polygon Mainnet (POL, JAP [disabled unless verified contract exists], USDT, USDC)
        nextAssetStates[WalletAssetRegistry.POLYGON_NATIVE.id] = buildAssetState(
            asset = WalletAssetRegistry.POLYGON_NATIVE,
            ownerAddr = evmAddr,
            networkError = polySnap?.error,
            balance = polySnap?.nativeBalance ?: 0.0,
            formatted = WalletAssetRegistry.formatNativeAmount(polySnap?.nativeBalance ?: 0.0, 6),
            decimals = 18
        )
        nextAssetStates[WalletAssetRegistry.POLYGON_JAP.id] = AssetBalanceState(
            assetId = WalletAssetRegistry.POLYGON_JAP.id,
            status = AssetSyncStatus.DISABLED,
            errorMessage = WalletAssetRegistry.POLYGON_JAP.statusNote
        )
        nextAssetStates[WalletAssetRegistry.POLYGON_USDT.id] = buildAssetState(
            asset = WalletAssetRegistry.POLYGON_USDT,
            ownerAddr = evmAddr,
            networkError = polySnap?.error,
            balance = polySnap?.usdtBalance ?: 0.0,
            formatted = WalletAssetRegistry.formatNativeAmount(polySnap?.usdtBalance ?: 0.0, 6),
            decimals = 6
        )
        nextAssetStates[WalletAssetRegistry.POLYGON_USDC.id] = buildAssetState(
            asset = WalletAssetRegistry.POLYGON_USDC,
            ownerAddr = evmAddr,
            networkError = polySnap?.error,
            balance = polySnap?.usdcBalance ?: 0.0,
            formatted = WalletAssetRegistry.formatNativeAmount(polySnap?.usdcBalance ?: 0.0, 6),
            decimals = 6
        )

        val totalUsdt = (solSnap?.usdtBalance ?: 0.0) + (polySnap?.usdtBalance ?: 0.0) + (ethSnap?.usdtBalance ?: 0.0)
        val totalUsdc = (solSnap?.usdcBalance ?: 0.0) + (polySnap?.usdcBalance ?: 0.0) + (ethSnap?.usdcBalance ?: 0.0)
        val solJap = solSnap?.japBalance ?: 0.0
        val ethJap = ethSnap?.japBalance ?: 0.0
        val totalJap = ethJap + solJap
        val ethJapFormatted = ethSnap?.japFormattedBalance ?: WalletAssetRegistry.formatTokenBalance(
            ethSnap?.japRawBalance ?: BigInteger.ZERO,
            ethSnap?.japDecimals ?: 18
        )
        val solJapFormatted = solSnap?.japFormattedBalance ?: WalletAssetRegistry.formatTokenBalance(
            solSnap?.japRawBalance ?: BigInteger.ZERO,
            solSnap?.japDecimals ?: 9
        )

        val anySuccess = nextAssetStates.values.any { it.status == AssetSyncStatus.LOADED && !it.isCachedFallback }

        _uiState.update { current ->
            val mergedTxs = (current.transactions.filterNot { tx ->
                onChainTxs.any { it.signatureOrHash.equals(tx.signatureOrHash, ignoreCase = true) }
            } + onChainTxs).sortedByDescending { it.timestampSeconds ?: Long.MAX_VALUE }

            current.copy(
                isRefreshingBalances = false,
                btcBalance = btcSnap?.btcBalance ?: current.btcBalance,
                btcFormattedBalance = btcSnap?.formattedBalance ?: current.btcFormattedBalance,
                solBalance = solSnap?.nativeBalance ?: current.solBalance,
                ethBalance = ethSnap?.nativeBalance ?: current.ethBalance,
                polBalance = polySnap?.nativeBalance ?: current.polBalance,
                japBalance = totalJap,
                ethJapBalance = ethJap,
                ethJapRawBalance = ethSnap?.japRawBalance ?: BigInteger.ZERO,
                ethJapDecimals = ethSnap?.japDecimals,
                ethJapFormattedBalance = ethJapFormatted,
                ethJapUsdPrice = ethJapUsdPrice,
                solJapBalance = solJap,
                solJapRawBalance = solSnap?.japRawBalance ?: BigInteger.ZERO,
                solJapDecimals = solSnap?.japDecimals ?: current.solJapDecimals,
                solJapFormattedBalance = solJapFormatted,
                solJapTokenProgramId = solSnap?.japTokenProgramId ?: current.solJapTokenProgramId,
                solJapMintVerified = solSnap?.japMintVerified ?: current.solJapMintVerified,
                solJapUsdPrice = solJapUsdPrice,
                usdtBalance = totalUsdt,
                usdcBalance = totalUsdc,
                assetStates = nextAssetStates,
                livePricesUsd = livePrices,
                lastUpdatedEpochMs = if (anySuccess) now else current.lastUpdatedEpochMs,
                networkSnapshots = map,
                transactions = mergedTxs
            )
        }
    }

    suspend fun signProofMessage(message: String, network: BlockchainNetwork): Result<String> {
        val state = _uiState.value
        val address = state.addressFor(network)
            ?: return Result.failure(IllegalStateException("No ${network.displayName} address in your JapX Wallet."))
        val format = when (network) {
            BlockchainNetwork.BITCOIN -> V1AddressFormat.ADDRESS_FORMAT_BITCOIN_MAINNET_P2WPKH
            BlockchainNetwork.SOLANA -> V1AddressFormat.ADDRESS_FORMAT_SOLANA
            BlockchainNetwork.POLYGON,
            BlockchainNetwork.ETHEREUM -> V1AddressFormat.ADDRESS_FORMAT_ETHEREUM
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
                    BlockchainNetwork.BITCOIN -> sendBitcoinTransfer(fromAddress, toAddress, asset, amount)
                    BlockchainNetwork.SOLANA -> sendSolanaTransfer(fromAddress, toAddress, asset, amount)
                    BlockchainNetwork.POLYGON,
                    BlockchainNetwork.ETHEREUM -> sendEvmTransfer(network, fromAddress, toAddress, asset, amount)
                }
            }

            val txRecord = OnChainTransactionItem(
                signatureOrHash = txHash,
                network = network,
                assetSymbol = asset.uppercase(),
                summary = "Sent $amount ${asset.uppercase()} to ${toAddress.take(8)}…",
                status = "Broadcast",
                timestampSeconds = System.currentTimeMillis() / 1000L,
                explorerUrl = network.explorerUrl(txHash),
                direction = "OUT"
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

    private suspend fun sendBitcoinTransfer(
        fromAddress: String,
        toAddress: String,
        asset: String,
        amount: Double
    ): String {
        if (!asset.equals("BTC", ignoreCase = true)) {
            error("Only native BTC is supported on Bitcoin Mainnet.")
        }
        require(RawTransactionBuilder.isValidBitcoinAddress(toAddress)) {
            "Enter a valid Bitcoin Mainnet recipient address (bc1…, 1…, or 3…)."
        }
        val subOrgId = TurnkeyContext.session.value?.organizationId
            ?: error("Wallet session expired. Please sign in again.")
        val client = TurnkeyContext.client

        val amountSats = RawTransactionBuilder.decimalToRawUnits(amount, 8).toLong()
        val utxos = BitcoinModule.fetchUtxos(fromAddress)
        val feeRate = BitcoinModule.fetchRecommendedFeeRateSatPerVb()
        val unsignedHex = RawTransactionBuilder.buildBitcoinUnsignedTxHex(
            fromAddress = fromAddress,
            toAddress = toAddress,
            amountSats = amountSats,
            utxos = utxos,
            feeRateSatPerVb = feeRate
        )
        val signedRes = client.signTransaction(
            TSignTransactionBody(
                organizationId = subOrgId,
                signWith = fromAddress,
                unsignedTransaction = unsignedHex,
                type = V1TransactionType.TRANSACTION_TYPE_BITCOIN
            )
        )
        val signedTx = signedRes.activity.result.signTransactionResult?.signedTransaction
            ?: error("Bitcoin transaction signing did not complete. Please try again.")
        return BitcoinModule.broadcastSignedTransaction(signedTx)
    }

    suspend fun fetchFreshSpendableBalance(asset: WalletTokenConfig): Result<AssetBalanceState> =
        withContext(Dispatchers.IO) {
            val state = _uiState.value
            if (!state.isAuthenticated) {
                return@withContext Result.failure(IllegalStateException("Sign in to your JapX Wallet first."))
            }
            if (!asset.isEnabled) {
                return@withContext Result.failure(
                    IllegalStateException(asset.statusNote ?: "${asset.symbol} is disabled on ${asset.networkLabel}.")
                )
            }
            val ownerAddress = state.addressFor(asset.network)
                ?: return@withContext Result.failure(IllegalStateException("Missing ${asset.network.displayName} wallet address."))

            runCatching {
                refreshBalancesAndHistory()
                val liveState = _uiState.value.assetState(asset.id)
                    ?: error("Unable to load live on-chain balance for ${asset.displayNetworkTitle}.")
                if (liveState.isCachedFallback || liveState.status != AssetSyncStatus.LOADED) {
                    error(liveState.errorMessage ?: "Live on-chain balance verification required before sending.")
                }
                if (asset.id == WalletAssetRegistry.SOLANA_JAP.id && !liveState.isMintVerified) {
                    error(liveState.mintVerificationNote ?: "Solana JAP mint could not be verified on-chain.")
                }
                liveState
            }
        }

    suspend fun previewSolanaTokenTransfer(
        toAddress: String,
        mintAddress: String,
        rawAmount: BigInteger? = null
    ): Result<SolanaTransferPlan> = runCatching {
        val state = _uiState.value
        val senderAddress = state.solanaAddress
            ?: error("Missing Solana wallet account.")
        BlockchainRpcClient.prepareSolanaTokenTransferPlan(
            senderOwner = senderAddress,
            recipientOwner = toAddress,
            mintAddress = mintAddress,
            rawAmount = rawAmount
        )
    }

    suspend fun sendSolanaTokenTransferExact(
        toAddress: String,
        mintAddress: String,
        rawAmount: BigInteger,
        waitForConfirmation: Boolean = true
    ): Result<ConfirmedTransferResult> {
        val state = _uiState.value
        if (!state.isAuthenticated) {
            return Result.failure(IllegalStateException("Sign in to your JapX Wallet first."))
        }
        val fromAddress = state.solanaAddress
            ?: return Result.failure(IllegalStateException("Missing Solana wallet account."))
        if (rawAmount <= BigInteger.ZERO) {
            return Result.failure(IllegalArgumentException("Transfer amount must be greater than zero."))
        }

        _uiState.update { it.copy(isBusy = true, errorMessage = null, statusMessage = null) }
        return runCatching {
            val result = withContext(Dispatchers.IO) {
                val txHash = executeSolanaSplTransferByMint(
                    fromAddress = fromAddress,
                    toAddress = toAddress,
                    mintAddress = mintAddress,
                    rawAmount = rawAmount
                )
                val confirmation = if (waitForConfirmation) {
                    BlockchainRpcClient.awaitSolanaTransactionConfirmation(txHash).getOrThrow()
                } else {
                    "Broadcast"
                }
                val mintInfo = BlockchainRpcClient.verifySolanaMint(mintAddress)
                val registryAsset = WalletAssetRegistry.findSolanaSplTokenByMint(mintAddress)
                ConfirmedTransferResult(
                    signatureOrHash = txHash,
                    network = BlockchainNetwork.SOLANA,
                    assetId = registryAsset?.id ?: "sol_spl",
                    symbol = registryAsset?.symbol ?: "SPL",
                    rawAmount = rawAmount,
                    decimals = mintInfo.decimals,
                    mintOrContractAddress = mintAddress,
                    confirmationStatus = confirmation
                )
            }
            val formatted = WalletAssetRegistry.formatTokenBalance(result.rawAmount, result.decimals)
            val txRecord = OnChainTransactionItem(
                signatureOrHash = result.signatureOrHash,
                network = BlockchainNetwork.SOLANA,
                assetSymbol = result.symbol,
                summary = "Sent $formatted ${result.symbol} (Solana) to ${toAddress.take(8)}…",
                status = if (waitForConfirmation) "Confirmed" else "Broadcast",
                timestampSeconds = System.currentTimeMillis() / 1000L,
                explorerUrl = BlockchainNetwork.SOLANA.explorerUrl(result.signatureOrHash),
                direction = "OUT"
            )
            _uiState.update {
                it.copy(
                    isBusy = false,
                    transactions = listOf(txRecord) + it.transactions,
                    statusMessage = "Confirmed ${result.symbol} transfer on Solana: ${result.signatureOrHash.take(14)}…"
                )
            }
            refreshBalancesAndHistory()
            result
        }.onFailure { err ->
            _uiState.update {
                it.copy(
                    isBusy = false,
                    errorMessage = err.localizedMessage ?: "Solana token transfer failed."
                )
            }
        }
    }

    suspend fun sendAssetTransferExact(
        asset: WalletTokenConfig,
        toAddress: String,
        rawAmount: BigInteger,
        waitForConfirmation: Boolean = true
    ): Result<ConfirmedTransferResult> {
        val state = _uiState.value
        if (!state.isAuthenticated) {
            return Result.failure(IllegalStateException("Sign in to your JapX Wallet first."))
        }
        if (!asset.isEnabled) {
            return Result.failure(
                IllegalStateException(asset.statusNote ?: "${asset.symbol} is disabled on ${asset.networkLabel}.")
            )
        }
        val fromAddress = state.addressFor(asset.network)
            ?: return Result.failure(IllegalStateException("Missing ${asset.network.displayName} wallet account."))
        if (rawAmount <= BigInteger.ZERO) {
            return Result.failure(IllegalArgumentException("Amount must be greater than zero."))
        }

        _uiState.update { it.copy(isBusy = true, errorMessage = null, statusMessage = null) }
        return runCatching {
            val result = withContext(Dispatchers.IO) {
                when (asset.network) {
                    BlockchainNetwork.SOLANA -> {
                        if (asset.standard == TokenStandard.NATIVE) {
                            val lamports = rawAmount.toLong()
                            val solLamports = BlockchainRpcClient.getSolanaBalanceLamports(fromAddress)
                            check(solLamports >= lamports + 5_000L) {
                                "Insufficient SOL balance for amount + network fee."
                            }
                            val blockhash = BlockchainRpcClient.getSolanaLatestBlockhash()
                            val unsignedHex = RawTransactionBuilder.buildSolanaNativeTransferUnsignedHex(
                                fromAddress = fromAddress,
                                toAddress = toAddress,
                                lamports = lamports,
                                recentBlockhashBase58 = blockhash
                            )
                            val signedRes = TurnkeyContext.client.signTransaction(
                                TSignTransactionBody(
                                    organizationId = TurnkeyContext.session.value?.organizationId
                                        ?: error("Wallet session expired. Please sign in again."),
                                    signWith = fromAddress,
                                    unsignedTransaction = unsignedHex,
                                    type = V1TransactionType.TRANSACTION_TYPE_SOLANA
                                )
                            )
                            val signedTx = signedRes.activity.result.signTransactionResult?.signedTransaction
                                ?: error("Transaction signing did not complete.")
                            val txHash = BlockchainRpcClient.broadcastSolanaSignedTransaction(signedTx)
                            val conf = if (waitForConfirmation) {
                                BlockchainRpcClient.awaitSolanaTransactionConfirmation(txHash).getOrThrow()
                            } else {
                                "Broadcast"
                            }
                            ConfirmedTransferResult(
                                signatureOrHash = txHash,
                                network = BlockchainNetwork.SOLANA,
                                assetId = asset.id,
                                symbol = asset.symbol,
                                rawAmount = rawAmount,
                                decimals = 9,
                                mintOrContractAddress = null,
                                confirmationStatus = conf
                            )
                        } else {
                            val mint = asset.contractAddress
                                ?: error("Missing SPL mint for ${asset.displayNetworkTitle}.")
                            val txHash = executeSolanaSplTransferByMint(
                                fromAddress = fromAddress,
                                toAddress = toAddress,
                                mintAddress = mint,
                                rawAmount = rawAmount
                            )
                            val conf = if (waitForConfirmation) {
                                BlockchainRpcClient.awaitSolanaTransactionConfirmation(txHash).getOrThrow()
                            } else {
                                "Broadcast"
                            }
                            val mintInfo = BlockchainRpcClient.verifySolanaMint(mint)
                            ConfirmedTransferResult(
                                signatureOrHash = txHash,
                                network = BlockchainNetwork.SOLANA,
                                assetId = asset.id,
                                symbol = asset.symbol,
                                rawAmount = rawAmount,
                                decimals = mintInfo.decimals,
                                mintOrContractAddress = mint,
                                confirmationStatus = conf
                            )
                        }
                    }

                    BlockchainNetwork.BITCOIN -> {
                        val sats = rawAmount.toLong()
                        val amountBtc = WalletAssetRegistry.rawUnitsToDouble(rawAmount, 8)
                        val txHash = sendBitcoinTransfer(fromAddress, toAddress, "BTC", amountBtc)
                        ConfirmedTransferResult(
                            signatureOrHash = txHash,
                            network = BlockchainNetwork.BITCOIN,
                            assetId = asset.id,
                            symbol = "BTC",
                            rawAmount = BigInteger.valueOf(sats),
                            decimals = 8,
                            mintOrContractAddress = null,
                            confirmationStatus = "broadcast"
                        )
                    }

                    BlockchainNetwork.ETHEREUM,
                    BlockchainNetwork.POLYGON -> {
                        val (txHash, resolvedDecimals) = executeEvmTransferExact(
                            network = asset.network,
                            fromAddress = fromAddress,
                            toAddress = toAddress,
                            asset = asset,
                            rawUnits = rawAmount
                        )
                        val conf = if (waitForConfirmation) {
                            BlockchainRpcClient.awaitEvmTransactionConfirmation(asset.network, txHash).getOrThrow()
                        } else {
                            "Broadcast"
                        }
                        ConfirmedTransferResult(
                            signatureOrHash = txHash,
                            network = asset.network,
                            assetId = asset.id,
                            symbol = asset.symbol,
                            rawAmount = rawAmount,
                            decimals = resolvedDecimals,
                            mintOrContractAddress = asset.contractAddress,
                            confirmationStatus = conf
                        )
                    }
                }
            }
            val formatted = WalletAssetRegistry.formatTokenBalance(result.rawAmount, result.decimals)
            val txRecord = OnChainTransactionItem(
                signatureOrHash = result.signatureOrHash,
                network = result.network,
                assetSymbol = result.symbol,
                summary = "Sent $formatted ${result.symbol} (${result.network.displayName}) to ${toAddress.take(8)}…",
                status = if (waitForConfirmation) "Confirmed" else "Broadcast",
                timestampSeconds = System.currentTimeMillis() / 1000L,
                explorerUrl = result.network.explorerUrl(result.signatureOrHash),
                direction = "OUT"
            )
            _uiState.update {
                it.copy(
                    isBusy = false,
                    transactions = listOf(txRecord) + it.transactions,
                    statusMessage = "Transaction confirmed on ${result.network.displayName}: ${result.signatureOrHash.take(14)}…"
                )
            }
            refreshBalancesAndHistory()
            result
        }.onFailure { err ->
            _uiState.update {
                it.copy(
                    isBusy = false,
                    errorMessage = err.localizedMessage ?: "Transfer failed on ${asset.network.displayName}."
                )
            }
        }
    }

    private suspend fun executeSolanaSplTransferByMint(
        fromAddress: String,
        toAddress: String,
        mintAddress: String,
        rawAmount: BigInteger
    ): String {
        val plan = BlockchainRpcClient.prepareSolanaTokenTransferPlan(
            senderOwner = fromAddress,
            recipientOwner = toAddress,
            mintAddress = mintAddress,
            rawAmount = rawAmount
        )
        check(plan.senderSolLamports >= plan.totalSolLamportsRequired) {
            val neededSol = WalletAssetRegistry.rawUnitsToDecimal(
                BigInteger.valueOf(plan.totalSolLamportsRequired),
                9
            ).stripTrailingZeros().toPlainString()
            "Insufficient SOL to pay Solana transaction fees${if (plan.needsAtaCreation) " and recipient ATA rent ($neededSol SOL required)." else "."}"
        }
        val subOrgId = TurnkeyContext.session.value?.organizationId
            ?: error("Wallet session expired. Please sign in again.")
        val blockhash = BlockchainRpcClient.getSolanaLatestBlockhash()
        val unsignedHex = RawTransactionBuilder.buildSolanaSplTransferCheckedUnsignedHex(
            fromOwnerBase58 = fromAddress,
            sourceTokenAccountBase58 = plan.sourceTokenAccount,
            toOwnerBase58 = plan.recipientOwner,
            destTokenAccountBase58 = plan.recipientAta,
            mintAddressBase58 = plan.mintInfo.mintAddress,
            tokenProgramIdBase58 = plan.mintInfo.tokenProgramId,
            rawAmount = rawAmount,
            decimals = plan.mintInfo.decimals,
            recentBlockhashBase58 = blockhash,
            createRecipientAtaIfMissing = plan.needsAtaCreation
        )
        val signedRes = TurnkeyContext.client.signTransaction(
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

    private suspend fun sendSolanaTransfer(
        fromAddress: String,
        toAddress: String,
        asset: String,
        amount: Double
    ): String {
        require(RawTransactionBuilder.isValidSolanaAddress(toAddress)) {
            "Enter a valid Base58 Solana recipient address."
        }
        val subOrgId = TurnkeyContext.session.value?.organizationId
            ?: error("Wallet session expired. Please sign in again.")
        val client = TurnkeyContext.client

        if (asset.equals("SOL", ignoreCase = true)) {
            val lamports = RawTransactionBuilder.decimalToRawUnits(BigDecimal.valueOf(amount), 9).toLong()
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

        val splToken = WalletAssetRegistry.findSolanaSplToken(asset)
            ?: error("$asset is not a registered Solana SPL token.")
        val mint = splToken.contractAddress
            ?: error("Missing Solana mint address for ${splToken.symbol}.")
        val mintInfo = BlockchainRpcClient.verifySolanaMint(mint)
        check(mintInfo.isVerified) {
            mintInfo.verificationError ?: "Solana ${splToken.symbol} mint failed verification."
        }
        val rawUnits = RawTransactionBuilder.decimalToRawUnits(BigDecimal.valueOf(amount), mintInfo.decimals)
        return executeSolanaSplTransferByMint(
            fromAddress = fromAddress,
            toAddress = toAddress,
            mintAddress = mint,
            rawAmount = rawUnits
        )
    }

    private suspend fun executeEvmTransferExact(
        network: BlockchainNetwork,
        fromAddress: String,
        toAddress: String,
        asset: WalletTokenConfig,
        rawUnits: BigInteger
    ): Pair<String, Int> {
        require(RawTransactionBuilder.isValidEvmAddress(toAddress)) {
            "Enter a valid 0x EVM recipient address."
        }
        val subOrgId = TurnkeyContext.session.value?.organizationId
            ?: error("Wallet session expired. Please sign in again.")
        val (nonce, priorityFee, maxFee) = BlockchainRpcClient.getEvmTxParams(network, fromAddress)
        val isNative = asset.standard == TokenStandard.NATIVE
        val resolvedDecimals: Int
        val unsignedHex = if (isNative) {
            resolvedDecimals = 18
            RawTransactionBuilder.buildEvmEip1559TransferUnsignedHex(
                chainId = network.chainId.toLong(),
                nonce = nonce,
                maxPriorityFeePerGas = priorityFee,
                maxFeePerGas = maxFee,
                gasLimit = BigInteger.valueOf(21_000L),
                toAddress = toAddress,
                valueWei = rawUnits
            )
        } else {
            val validatedToken = WalletAssetRegistry.validateErc20Deployment(asset, network).getOrThrow()
            val contract = validatedToken.contractAddress
                ?: error("Missing ERC-20 contract address for ${validatedToken.symbol}.")
            resolvedDecimals = if (validatedToken.decimalsDynamic || validatedToken.fixedDecimals == null) {
                BlockchainRpcClient.fetchErc20Decimals(
                    network = network,
                    contractAddress = contract,
                    expectedChainId = validatedToken.chainId
                )
            } else {
                validatedToken.fixedDecimals
            }
            val liveBalance = BlockchainRpcClient.fetchErc20BalanceRaw(
                network = network,
                ownerAddress = fromAddress,
                contractAddress = contract,
                expectedChainId = validatedToken.chainId
            )
            check(liveBalance >= rawUnits) {
                "Insufficient ${validatedToken.symbol} balance on ${network.displayName}."
            }
            val calldata = RawTransactionBuilder.buildErc20TransferCalldata(toAddress, rawUnits)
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
        val signedRes = TurnkeyContext.client.signTransaction(
            TSignTransactionBody(
                organizationId = subOrgId,
                signWith = fromAddress,
                unsignedTransaction = unsignedHex,
                type = V1TransactionType.TRANSACTION_TYPE_ETHEREUM
            )
        )
        val signedTx = signedRes.activity.result.signTransactionResult?.signedTransaction
            ?: error("Transaction signing did not complete.")
        val hash = BlockchainRpcClient.broadcastEvmSignedTransaction(network, signedTx)
        return hash to resolvedDecimals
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
            val tokenConfig = WalletAssetRegistry.findErc20Token(network, asset)
                ?: error("$asset is not deployed as an ERC-20 on ${network.displayName}.")
            val validatedToken = WalletAssetRegistry.validateErc20Deployment(tokenConfig, network)
                .getOrThrow()
            val contract = validatedToken.contractAddress
                ?: error("Missing ERC-20 contract address for ${validatedToken.symbol}.")
            val decimals = if (validatedToken.decimalsDynamic || validatedToken.fixedDecimals == null) {
                BlockchainRpcClient.fetchErc20Decimals(
                    network = network,
                    contractAddress = contract,
                    expectedChainId = validatedToken.chainId
                )
            } else {
                validatedToken.fixedDecimals
            }
            val tokenUnits = RawTransactionBuilder.decimalToRawUnits(amount, decimals)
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

    /**
     * Signs and broadcasts an arbitrary EVM smart-contract call (e.g., verified ERC-721 / ERC-1155 NFT mint)
     * through Turnkey's hardware enclave without fabricating contract addresses.
     */
    suspend fun executeEvmContractCall(
        network: BlockchainNetwork,
        contractAddress: String,
        calldataHex: String,
        valueWei: BigInteger = BigInteger.ZERO,
        gasLimit: BigInteger = BigInteger.valueOf(220_000L),
        waitForConfirmation: Boolean = true
    ): Result<String> {
        val state = _uiState.value
        if (!state.isAuthenticated) {
            return Result.failure(IllegalStateException("Sign in to your JapX Wallet first."))
        }
        val fromAddress = state.addressFor(network)
            ?: return Result.failure(IllegalStateException("Missing ${network.displayName} wallet account."))
        if (!RawTransactionBuilder.isValidEvmAddress(contractAddress)) {
            return Result.failure(IllegalArgumentException("Invalid EVM contract address."))
        }
        val calldataBytes = runCatching { RawTransactionBuilder.hexToBytes(calldataHex) }
            .getOrElse { return Result.failure(IllegalArgumentException("Invalid contract calldata hex.")) }
        val subOrgId = TurnkeyContext.session.value?.organizationId
            ?: return Result.failure(IllegalStateException("Wallet session expired. Please sign in again."))

        _uiState.update { it.copy(isBusy = true, errorMessage = null, statusMessage = null) }
        return runCatching {
            val txHash = withContext(Dispatchers.IO) {
                val (nonce, priorityFee, maxFee) = BlockchainRpcClient.getEvmTxParams(network, fromAddress)
                val unsignedHex = RawTransactionBuilder.buildEvmEip1559TransferUnsignedHex(
                    chainId = network.chainId.toLong(),
                    nonce = nonce,
                    maxPriorityFeePerGas = priorityFee,
                    maxFeePerGas = maxFee,
                    gasLimit = gasLimit,
                    toAddress = contractAddress,
                    valueWei = valueWei,
                    data = calldataBytes
                )
                val signedRes = TurnkeyContext.client.signTransaction(
                    TSignTransactionBody(
                        organizationId = subOrgId,
                        signWith = fromAddress,
                        unsignedTransaction = unsignedHex,
                        type = V1TransactionType.TRANSACTION_TYPE_ETHEREUM
                    )
                )
                val signedTx = signedRes.activity.result.signTransactionResult?.signedTransaction
                    ?: error("Contract transaction signing did not complete.")
                val broadcastHash = BlockchainRpcClient.broadcastEvmSignedTransaction(network, signedTx)
                if (waitForConfirmation) {
                    BlockchainRpcClient.awaitEvmTransactionConfirmation(network, broadcastHash).getOrThrow()
                }
                broadcastHash
            }
            _uiState.update {
                it.copy(
                    isBusy = false,
                    statusMessage = "Contract call confirmed on ${network.displayName}: ${txHash.take(14)}…"
                )
            }
            refreshBalancesAndHistory()
            txHash
        }.onFailure { err ->
            _uiState.update {
                it.copy(
                    isBusy = false,
                    errorMessage = err.localizedMessage ?: "Contract transaction failed on ${network.displayName}."
                )
            }
        }
    }

    suspend fun logout() {
        runCatching { TurnkeyContext.clearSession() }
        backfilledWalletIds.clear()
        _uiState.update {
            WalletUiState(statusMessage = "Signed out of JapX Wallet.")
        }
    }
}
