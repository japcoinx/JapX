package com.example.core.network

import com.example.features.wallet.data.WalletAssetRegistry
import com.example.features.wallet.data.WalletTokenConfig
import com.squareup.moshi.JsonAdapter
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.math.BigDecimal
import java.math.BigInteger
import java.math.RoundingMode
import java.time.Instant
import java.util.concurrent.TimeUnit

data class OnChainTransactionItem(
    val signatureOrHash: String,
    val network: BlockchainNetwork,
    val assetSymbol: String,
    val summary: String,
    val status: String,
    val timestampSeconds: Long?,
    val explorerUrl: String,
    val direction: String = ""
)

data class Erc20TokenBalanceResult(
    val contractAddress: String,
    val chainId: Int,
    val decimals: Int,
    val rawBalance: BigInteger,
    val formattedBalance: String,
    val balanceDouble: Double
)

data class NetworkPortfolioSnapshot(
    val network: BlockchainNetwork,
    val address: String,
    val nativeSymbol: String,
    val nativeBalance: Double,
    val usdtBalance: Double,
    val usdcBalance: Double,
    val japBalance: Double,
    val error: String? = null,
    val japDecimals: Int? = null,
    val japRawBalance: BigInteger = BigInteger.ZERO,
    val japFormattedBalance: String? = null,
    val japMintVerified: Boolean = false,
    val japTokenProgramId: String? = null,
    val japMintError: String? = null
)

data class SolanaMintInfo(
    val mintAddress: String,
    val tokenProgramId: String,
    val isToken2022: Boolean,
    val decimals: Int,
    val supplyRaw: BigInteger,
    val isInitialized: Boolean,
    val mintAuthority: String? = null,
    val freezeAuthority: String? = null,
    val extensions: List<String> = emptyList(),
    val unsupportedExtensions: List<String> = emptyList(),
    val isVerified: Boolean = false,
    val verificationError: String? = null
)

data class SolanaTokenAccountEntry(
    val pubkey: String,
    val mint: String,
    val programId: String,
    val rawAmount: BigInteger,
    val decimals: Int
)

data class SolanaTransferPlan(
    val mintInfo: SolanaMintInfo,
    val senderOwner: String,
    val sourceTokenAccount: String,
    val senderTokenRawBalance: BigInteger,
    val senderSolLamports: Long,
    val recipientOwner: String,
    val recipientAta: String,
    val needsAtaCreation: Boolean,
    val estimatedNetworkFeeLamports: Long,
    val ataCreationRentLamports: Long
) {
    val totalSolLamportsRequired: Long
        get() = estimatedNetworkFeeLamports + ataCreationRentLamports
}

fun interface JsonRpcTransport {
    fun postJson(rpcUrl: String, requestBodyJson: String): String
}

fun interface HttpGetTransport {
    fun get(url: String): String
}

/**
 * Live JSON-RPC 2.0 client for Solana Mainnet, Polygon PoS Mainnet, and Ethereum Mainnet.
 * Queries live native + SPL/ERC-20 token balances (including Ethereum JAP with dynamic decimals),
 * recent Solana & Ethereum JAP transactions, fee params, and broadcasts Turnkey-signed raw transactions.
 */
object BlockchainRpcClient {

    const val SOLANA_JAP_MINT = WalletAssetRegistry.SOLANA_JAP_MINT
    const val SOLANA_USDC_MINT = WalletAssetRegistry.SOLANA_USDC_MINT
    const val SOLANA_USDT_MINT = WalletAssetRegistry.SOLANA_USDT_MINT

    const val ETH_JAP_CONTRACT = WalletAssetRegistry.ETH_JAP_CONTRACT
    const val ETH_USDC_CONTRACT = WalletAssetRegistry.ETH_USDC_CONTRACT
    const val ETH_USDT_CONTRACT = WalletAssetRegistry.ETH_USDT_CONTRACT

    const val POLYGON_USDC_CONTRACT = WalletAssetRegistry.POLYGON_USDC_CONTRACT
    const val POLYGON_USDT_CONTRACT = WalletAssetRegistry.POLYGON_USDT_CONTRACT

    private const val ERC20_BALANCE_OF_SELECTOR = "0x70a08231"
    private const val ERC20_DECIMALS_SELECTOR = "0x313ce567"
    private const val ERC20_TRANSFER_EVENT_TOPIC =
        "0xddf252ad1be2c89b69c2b068fc378daa952ba7f163c4a11628f55a4df523b3ef"

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val moshi: Moshi = Moshi.Builder().build()
    private val mapAdapter: JsonAdapter<Map<String, Any?>> = moshi.adapter(
        Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
    )

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    val defaultJsonRpcTransport: JsonRpcTransport = JsonRpcTransport { rpcUrl, requestBodyJson ->
        val request = Request.Builder()
            .url(rpcUrl)
            .post(requestBodyJson.toRequestBody(jsonMediaType))
            .header("Content-Type", "application/json")
            .build()
        client.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            check(response.isSuccessful) { "RPC HTTP ${response.code}: ${raw.take(180)}" }
            raw
        }
    }

    val defaultHttpGetTransport: HttpGetTransport = HttpGetTransport { url ->
        val request = Request.Builder()
            .url(url)
            .get()
            .header("Accept", "application/json")
            .build()
        client.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            check(response.isSuccessful) { "HTTP ${response.code}: ${raw.take(180)}" }
            raw
        }
    }

    fun verifySolanaMint(
        mintAddress: String,
        transport: JsonRpcTransport = defaultJsonRpcTransport
    ): SolanaMintInfo {
        val cleanMint = mintAddress.trim()
        require(RawTransactionBuilder.isValidSolanaAddress(cleanMint)) {
            "Invalid Solana mint address: $mintAddress"
        }
        val result = rpcCall(
            BlockchainNetwork.SOLANA.rpcUrl,
            "getAccountInfo",
            listOf(cleanMint, mapOf("encoding" to "jsonParsed")),
            transport
        )
        val account = result.obj("value")
            ?: return SolanaMintInfo(
                mintAddress = cleanMint,
                tokenProgramId = "",
                isToken2022 = false,
                decimals = 0,
                supplyRaw = BigInteger.ZERO,
                isInitialized = false,
                isVerified = false,
                verificationError = "Solana mint account not found on-chain: $cleanMint"
            )
        val ownerProgram = account.str("owner").trim()
        if (!WalletAssetRegistry.isSupportedSolanaTokenProgram(ownerProgram)) {
            return SolanaMintInfo(
                mintAddress = cleanMint,
                tokenProgramId = ownerProgram,
                isToken2022 = false,
                decimals = 0,
                supplyRaw = BigInteger.ZERO,
                isInitialized = false,
                isVerified = false,
                verificationError = "Account owner ($ownerProgram) is not SPL Token or Token-2022."
            )
        }
        val isToken2022 = ownerProgram == WalletAssetRegistry.SOLANA_TOKEN_2022_PROGRAM_ID
        val parsed = account.obj("data")?.obj("parsed")
        val parsedType = parsed?.str("type").orEmpty()
        val info = parsed?.obj("info")
        if (!parsedType.equals("mint", ignoreCase = true) || info == null) {
            return SolanaMintInfo(
                mintAddress = cleanMint,
                tokenProgramId = ownerProgram,
                isToken2022 = isToken2022,
                decimals = 0,
                supplyRaw = BigInteger.ZERO,
                isInitialized = false,
                isVerified = false,
                verificationError = "On-chain account is not a valid initialized SPL mint."
            )
        }
        val decimals = info.num("decimals")?.toInt()
        if (decimals == null || decimals !in 0..18) {
            return SolanaMintInfo(
                mintAddress = cleanMint,
                tokenProgramId = ownerProgram,
                isToken2022 = isToken2022,
                decimals = 0,
                supplyRaw = BigInteger.ZERO,
                isInitialized = false,
                isVerified = false,
                verificationError = "Mint decimals missing or out of range."
            )
        }
        val isInitialized = (info["isInitialized"] as? Boolean) ?: true
        val supplyRaw = info.str("supply").toBigIntegerOrNull() ?: BigInteger.ZERO
        val mintAuthority = info["mintAuthority"]?.toString()?.takeIf { it.isNotBlank() && it != "null" }
        val freezeAuthority = info["freezeAuthority"]?.toString()?.takeIf { it.isNotBlank() && it != "null" }

        val extensionNames = mutableListOf<String>()
        val unsupported = mutableListOf<String>()
        val extArr = info.arr("extensions").orEmpty()
        for (extRaw in extArr) {
            val extMap = extRaw as? Map<*, *> ?: continue
            val extName = extMap.str("extension").trim()
            if (extName.isNotEmpty()) extensionNames.add(extName)
            when (extName) {
                "nonTransferable" -> unsupported.add("nonTransferable")
                "confidentialTransferMint" -> unsupported.add("confidentialTransferMint")
                "transferHook" -> {
                    val state = extMap.obj("state")
                    val hookProg = state?.get("programId")?.toString()?.trim().orEmpty()
                    if (hookProg.isNotEmpty() && hookProg != WalletAssetRegistry.SOLANA_SYSTEM_PROGRAM_ID) {
                        unsupported.add("transferHook($hookProg)")
                    }
                }
            }
        }

        val errMsg = when {
            !isInitialized -> "Solana mint is not initialized."
            unsupported.isNotEmpty() -> "Unsupported Token-2022 extensions: ${unsupported.joinToString(", ")}"
            else -> null
        }

        return SolanaMintInfo(
            mintAddress = cleanMint,
            tokenProgramId = ownerProgram,
            isToken2022 = isToken2022,
            decimals = decimals,
            supplyRaw = supplyRaw,
            isInitialized = isInitialized,
            mintAuthority = mintAuthority,
            freezeAuthority = freezeAuthority,
            extensions = extensionNames,
            unsupportedExtensions = unsupported,
            isVerified = errMsg == null,
            verificationError = errMsg
        )
    }

    suspend fun fetchSolanaPortfolio(
        address: String,
        transport: JsonRpcTransport = defaultJsonRpcTransport
    ): NetworkPortfolioSnapshot = withContext(Dispatchers.IO) {
        if (!RawTransactionBuilder.isValidSolanaAddress(address)) {
            return@withContext NetworkPortfolioSnapshot(
                network = BlockchainNetwork.SOLANA,
                address = address,
                nativeSymbol = "SOL",
                nativeBalance = 0.0,
                usdtBalance = 0.0,
                usdcBalance = 0.0,
                japBalance = 0.0,
                error = "Invalid Solana address"
            )
        }
        runCatching {
            val resMap = rpcCall(
                BlockchainNetwork.SOLANA.rpcUrl,
                "getBalance",
                listOf(address),
                transport
            )
            val solLamports = resMap.obj("value")?.num("value")?.toLong()
                ?: resMap.num("value")?.toLong()
                ?: 0L
            val solBalance = WalletAssetRegistry.rawUnitsToDouble(BigInteger.valueOf(solLamports), 9)

            val japMintInfo = runCatching { verifySolanaMint(SOLANA_JAP_MINT, transport) }.getOrNull()
            val japSpl = if (japMintInfo != null && japMintInfo.isVerified) {
                fetchSolanaSplTokenBalance(
                    ownerAddress = address,
                    mintAddress = SOLANA_JAP_MINT,
                    decimalsOverride = japMintInfo.decimals,
                    transport = transport
                )
            } else {
                SplBalanceResult(BigInteger.ZERO, japMintInfo?.decimals, 0.0, "0.00")
            }
            val usdcSpl = fetchSolanaSplTokenBalance(address, SOLANA_USDC_MINT, decimalsOverride = 6, transport = transport)
            val usdtSpl = fetchSolanaSplTokenBalance(address, SOLANA_USDT_MINT, decimalsOverride = 6, transport = transport)

            NetworkPortfolioSnapshot(
                network = BlockchainNetwork.SOLANA,
                address = address,
                nativeSymbol = "SOL",
                nativeBalance = solBalance,
                usdtBalance = usdtSpl.balanceDouble,
                usdcBalance = usdcSpl.balanceDouble,
                japBalance = japSpl.balanceDouble,
                japDecimals = japMintInfo?.decimals ?: japSpl.decimals,
                japRawBalance = japSpl.rawBalance,
                japFormattedBalance = japSpl.formattedBalance,
                japMintVerified = japMintInfo?.isVerified == true,
                japTokenProgramId = japMintInfo?.tokenProgramId?.takeIf { it.isNotBlank() },
                japMintError = japMintInfo?.verificationError
                    ?: if (japMintInfo == null) "Unable to verify Solana JAP mint on-chain" else null
            )
        }.getOrElse { err ->
            NetworkPortfolioSnapshot(
                network = BlockchainNetwork.SOLANA,
                address = address,
                nativeSymbol = "SOL",
                nativeBalance = 0.0,
                usdtBalance = 0.0,
                usdcBalance = 0.0,
                japBalance = 0.0,
                error = err.localizedMessage ?: "Solana RPC unreachable"
            )
        }
    }

    internal data class SplBalanceResult(
        val rawBalance: BigInteger,
        val decimals: Int?,
        val balanceDouble: Double,
        val formattedBalance: String,
        val accounts: List<SolanaTokenAccountEntry> = emptyList()
    )

    internal fun fetchSolanaTokenAccountsForMint(
        ownerAddress: String,
        mintAddress: String,
        decimalsOverride: Int? = null,
        transport: JsonRpcTransport = defaultJsonRpcTransport
    ): List<SolanaTokenAccountEntry> {
        val params = listOf(
            ownerAddress.trim(),
            mapOf("mint" to mintAddress.trim()),
            mapOf("encoding" to "jsonParsed")
        )
        val result = rpcCall(BlockchainNetwork.SOLANA.rpcUrl, "getTokenAccountsByOwner", params, transport)
        val accounts = result.arr("value") ?: return emptyList()
        val out = ArrayList<SolanaTokenAccountEntry>(accounts.size)
        for (acc in accounts) {
            val accObj = acc as? Map<*, *> ?: continue
            val pubkey = accObj.str("pubkey").trim()
            val accountWrapper = accObj.obj("account") ?: continue
            val programId = accountWrapper.str("owner").trim()
                .ifBlank { WalletAssetRegistry.SOLANA_TOKEN_PROGRAM_ID }
            val info = accountWrapper.obj("data")?.obj("parsed")?.obj("info") ?: continue
            val tokenMint = info.str("mint").trim()
            if (tokenMint.isNotEmpty() && tokenMint != mintAddress.trim()) continue
            val tokenAmount = info.obj("tokenAmount") ?: continue
            val dec = decimalsOverride ?: tokenAmount.num("decimals")?.toInt()?.takeIf { it in 0..18 } ?: continue
            val rawVal = tokenAmount.str("amount").trim().toBigIntegerOrNull() ?: BigInteger.ZERO
            out.add(
                SolanaTokenAccountEntry(
                    pubkey = pubkey,
                    mint = mintAddress.trim(),
                    programId = programId,
                    rawAmount = rawVal,
                    decimals = dec
                )
            )
        }
        return out
    }

    internal fun fetchSolanaSplTokenBalance(
        ownerAddress: String,
        mintAddress: String,
        decimalsOverride: Int? = null,
        transport: JsonRpcTransport = defaultJsonRpcTransport
    ): SplBalanceResult {
        return runCatching {
            val entries = fetchSolanaTokenAccountsForMint(
                ownerAddress = ownerAddress,
                mintAddress = mintAddress,
                decimalsOverride = decimalsOverride,
                transport = transport
            )
            var totalRaw = BigInteger.ZERO
            var resolvedDecimals = decimalsOverride
            for (entry in entries) {
                totalRaw = totalRaw.add(entry.rawAmount)
                if (resolvedDecimals == null) {
                    resolvedDecimals = entry.decimals
                }
            }
            val dec = resolvedDecimals
            if (dec != null) {
                val dbl = WalletAssetRegistry.rawUnitsToDouble(totalRaw, dec)
                val formatted = WalletAssetRegistry.formatTokenBalance(totalRaw, dec)
                SplBalanceResult(totalRaw, dec, dbl, formatted, entries)
            } else {
                SplBalanceResult(totalRaw, null, 0.0, "0.00", entries)
            }
        }.getOrElse {
            SplBalanceResult(BigInteger.ZERO, decimalsOverride, 0.0, "0.00")
        }
    }

    fun getSolanaBalanceLamports(
        address: String,
        transport: JsonRpcTransport = defaultJsonRpcTransport
    ): Long {
        require(RawTransactionBuilder.isValidSolanaAddress(address)) {
            "Invalid Solana address: $address"
        }
        val resMap = rpcCall(
            BlockchainNetwork.SOLANA.rpcUrl,
            "getBalance",
            listOf(address.trim()),
            transport
        )
        return resMap.obj("value")?.num("value")?.toLong()
            ?: resMap.num("value")?.toLong()
            ?: 0L
    }

    suspend fun prepareSolanaTokenTransferPlan(
        senderOwner: String,
        recipientOwner: String,
        mintAddress: String,
        rawAmount: BigInteger? = null,
        transport: JsonRpcTransport = defaultJsonRpcTransport
    ): SolanaTransferPlan = withContext(Dispatchers.IO) {
        val cleanSender = senderOwner.trim()
        val cleanRecipient = recipientOwner.trim()
        val cleanMint = mintAddress.trim()
        require(RawTransactionBuilder.isValidSolanaAddress(cleanSender)) {
            "Invalid sender Solana wallet address."
        }
        require(RawTransactionBuilder.isValidSolanaAddress(cleanRecipient)) {
            "Invalid recipient Solana wallet address."
        }
        require(RawTransactionBuilder.isValidSolanaAddress(cleanMint)) {
            "Invalid Solana token mint address."
        }

        val mintInfo = verifySolanaMint(cleanMint, transport)
        check(mintInfo.isVerified) {
            mintInfo.verificationError ?: "Solana mint $cleanMint failed on-chain verification."
        }

        val tokenAccounts = fetchSolanaTokenAccountsForMint(
            ownerAddress = cleanSender,
            mintAddress = cleanMint,
            decimalsOverride = mintInfo.decimals,
            transport = transport
        )
        val totalRawBalance = tokenAccounts.fold(BigInteger.ZERO) { acc, item -> acc.add(item.rawAmount) }
        val expectedSenderAta = RawTransactionBuilder.deriveAssociatedTokenAddress(
            ownerAddress = cleanSender,
            mintAddress = cleanMint,
            tokenProgramId = mintInfo.tokenProgramId
        )
        val chosenSource = tokenAccounts
            .filter { it.pubkey.isNotBlank() }
            .sortedByDescending { if (it.pubkey == expectedSenderAta) BigInteger.ONE else BigInteger.ZERO }
            .firstOrNull { rawAmount == null || it.rawAmount >= rawAmount }
            ?: tokenAccounts.filter { it.pubkey.isNotBlank() }.maxByOrNull { it.rawAmount }

        if (rawAmount != null) {
            check(totalRawBalance >= rawAmount) {
                "Insufficient live on-chain balance for this Solana token."
            }
            check(chosenSource != null && chosenSource.rawAmount >= rawAmount) {
                "No single Solana token account holds the full requested amount."
            }
        }

        val sourcePubkey = chosenSource?.pubkey ?: expectedSenderAta
        val recipientAta = RawTransactionBuilder.deriveAssociatedTokenAddress(
            ownerAddress = cleanRecipient,
            mintAddress = cleanMint,
            tokenProgramId = mintInfo.tokenProgramId
        )

        val ataInfoResult = rpcCall(
            BlockchainNetwork.SOLANA.rpcUrl,
            "getAccountInfo",
            listOf(recipientAta, mapOf("encoding" to "base64")),
            transport
        )
        val recipientAtaExists = ataInfoResult.obj("value") != null
        val ataRentLamports = if (recipientAtaExists) {
            0L
        } else {
            runCatching {
                val rentRes = rpcCallRawString(
                    BlockchainNetwork.SOLANA.rpcUrl,
                    "getMinimumBalanceForRentExemption",
                    listOf(165),
                    transport
                )
                rentRes.toLongOrNull()?.takeIf { it > 0L } ?: 2_039_280L
            }.getOrDefault(2_039_280L)
        }

        val senderSolLamports = getSolanaBalanceLamports(cleanSender, transport)
        val estimatedNetworkFeeLamports = 5_000L

        SolanaTransferPlan(
            mintInfo = mintInfo,
            senderOwner = cleanSender,
            sourceTokenAccount = sourcePubkey,
            senderTokenRawBalance = chosenSource?.rawAmount ?: totalRawBalance,
            senderSolLamports = senderSolLamports,
            recipientOwner = cleanRecipient,
            recipientAta = recipientAta,
            needsAtaCreation = !recipientAtaExists,
            estimatedNetworkFeeLamports = estimatedNetworkFeeLamports,
            ataCreationRentLamports = ataRentLamports
        )
    }

    suspend fun fetchEvmPortfolio(
        network: BlockchainNetwork,
        address: String,
        transport: JsonRpcTransport = defaultJsonRpcTransport
    ): NetworkPortfolioSnapshot = withContext(Dispatchers.IO) {
        val nativeSym = if (network == BlockchainNetwork.POLYGON) "POL" else "ETH"
        if (network != BlockchainNetwork.ETHEREUM && network != BlockchainNetwork.POLYGON) {
            return@withContext NetworkPortfolioSnapshot(
                network = network,
                address = address,
                nativeSymbol = nativeSym,
                nativeBalance = 0.0,
                usdtBalance = 0.0,
                usdcBalance = 0.0,
                japBalance = 0.0,
                error = "Expected an EVM network"
            )
        }
        if (!RawTransactionBuilder.isValidEvmAddress(address)) {
            return@withContext NetworkPortfolioSnapshot(
                network = network,
                address = address,
                nativeSymbol = nativeSym,
                nativeBalance = 0.0,
                usdtBalance = 0.0,
                usdcBalance = 0.0,
                japBalance = 0.0,
                error = "Invalid EVM address"
            )
        }
        runCatching {
            val nativeHex = rpcCallRawString(
                network.rpcUrl,
                "eth_getBalance",
                listOf(address, "latest"),
                transport
            )
            val nativeWei = parseHexBigInt(nativeHex)
            val nativeBalance = BigDecimal(nativeWei)
                .divide(BigDecimal.TEN.pow(18), 6, RoundingMode.DOWN)
                .toDouble()

            val usdcContract = if (network == BlockchainNetwork.POLYGON) POLYGON_USDC_CONTRACT else ETH_USDC_CONTRACT
            val usdtContract = if (network == BlockchainNetwork.POLYGON) POLYGON_USDT_CONTRACT else ETH_USDT_CONTRACT

            val usdcBalance = fetchErc20Balance(network.rpcUrl, address, usdcContract, decimals = 6, transport = transport)
            val usdtBalance = fetchErc20Balance(network.rpcUrl, address, usdtContract, decimals = 6, transport = transport)

            // Ethereum Mainnet (chainId = 1) Japcoin ERC-20 deployment is strictly scoped to Ethereum.
            val ethJapResult = if (network == BlockchainNetwork.ETHEREUM) {
                fetchValidatedErc20TokenBalance(
                    tokenConfig = WalletAssetRegistry.ETHEREUM_JAP,
                    ownerAddress = address,
                    transport = transport
                ).getOrNull()
            } else {
                null
            }

            NetworkPortfolioSnapshot(
                network = network,
                address = address,
                nativeSymbol = nativeSym,
                nativeBalance = nativeBalance,
                usdtBalance = usdtBalance,
                usdcBalance = usdcBalance,
                japBalance = ethJapResult?.balanceDouble ?: 0.0,
                japDecimals = ethJapResult?.decimals,
                japRawBalance = ethJapResult?.rawBalance ?: BigInteger.ZERO,
                japFormattedBalance = ethJapResult?.formattedBalance
            )
        }.getOrElse { err ->
            NetworkPortfolioSnapshot(
                network = network,
                address = address,
                nativeSymbol = nativeSym,
                nativeBalance = 0.0,
                usdtBalance = 0.0,
                usdcBalance = 0.0,
                japBalance = 0.0,
                error = err.localizedMessage ?: "${network.displayName} RPC unreachable"
            )
        }
    }

    /**
     * Validates the token deployment and chain ID, dynamically queries `decimals()` when configured,
     * reads `balanceOf(ownerAddress)`, and formats the resulting token amount accurately.
     */
    fun fetchValidatedErc20TokenBalance(
        tokenConfig: WalletTokenConfig,
        ownerAddress: String,
        transport: JsonRpcTransport = defaultJsonRpcTransport
    ): Result<Erc20TokenBalanceResult> = runCatching {
        val validatedToken = WalletAssetRegistry.validateErc20Deployment(tokenConfig, tokenConfig.network)
            .getOrThrow()
        val contractAddress = validatedToken.contractAddress
            ?: error("Missing ERC-20 contract address for ${validatedToken.symbol}")
        require(RawTransactionBuilder.isValidEvmAddress(ownerAddress)) {
            "Invalid EVM wallet address: $ownerAddress"
        }

        val decimals = if (validatedToken.decimalsDynamic || validatedToken.fixedDecimals == null) {
            fetchErc20Decimals(
                network = validatedToken.network,
                contractAddress = contractAddress,
                expectedChainId = validatedToken.chainId,
                transport = transport
            )
        } else {
            validatedToken.fixedDecimals
        }

        val rawBalance = fetchErc20BalanceRaw(
            network = validatedToken.network,
            ownerAddress = ownerAddress,
            contractAddress = contractAddress,
            expectedChainId = validatedToken.chainId,
            transport = transport
        )

        val formatted = WalletAssetRegistry.formatTokenBalance(rawBalance, decimals)
        val doubleValue = WalletAssetRegistry.rawUnitsToDouble(rawBalance, decimals)

        Erc20TokenBalanceResult(
            contractAddress = contractAddress,
            chainId = validatedToken.chainId,
            decimals = decimals,
            rawBalance = rawBalance,
            formattedBalance = formatted,
            balanceDouble = doubleValue
        )
    }

    fun fetchErc20Decimals(
        network: BlockchainNetwork,
        contractAddress: String,
        expectedChainId: Int,
        transport: JsonRpcTransport = defaultJsonRpcTransport
    ): Int {
        val validatedContract = WalletAssetRegistry.validateErc20ContractAndChain(
            contractAddress = contractAddress,
            network = network,
            expectedChainId = expectedChainId
        ).getOrThrow()

        val callObj = mapOf(
            "to" to validatedContract,
            "data" to ERC20_DECIMALS_SELECTOR
        )
        val hexResult = rpcCallRawString(
            network.rpcUrl,
            "eth_call",
            listOf(callObj, "latest"),
            transport
        )
        val parsed = parseHexBigInt(hexResult)
        require(parsed >= BigInteger.ZERO && parsed <= BigInteger.valueOf(36L)) {
            "Invalid ERC-20 decimals returned by $validatedContract: $parsed"
        }
        return parsed.toInt()
    }

    fun fetchErc20BalanceRaw(
        network: BlockchainNetwork,
        ownerAddress: String,
        contractAddress: String,
        expectedChainId: Int,
        transport: JsonRpcTransport = defaultJsonRpcTransport
    ): BigInteger {
        val validatedContract = WalletAssetRegistry.validateErc20ContractAndChain(
            contractAddress = contractAddress,
            network = network,
            expectedChainId = expectedChainId
        ).getOrThrow()
        require(RawTransactionBuilder.isValidEvmAddress(ownerAddress)) {
            "Invalid EVM owner address: $ownerAddress"
        }
        val cleanOwner = ownerAddress.trim().removePrefix("0x").removePrefix("0X").lowercase().padStart(64, '0')
        val callData = "$ERC20_BALANCE_OF_SELECTOR$cleanOwner"
        val callObj = mapOf(
            "to" to validatedContract,
            "data" to callData
        )
        val hexResult = rpcCallRawString(
            network.rpcUrl,
            "eth_call",
            listOf(callObj, "latest"),
            transport
        )
        return parseHexBigInt(hexResult)
    }

    private fun fetchErc20Balance(
        rpcUrl: String,
        ownerAddress: String,
        contractAddress: String,
        decimals: Int,
        transport: JsonRpcTransport = defaultJsonRpcTransport
    ): Double {
        return runCatching {
            val cleanOwner = ownerAddress.trim().removePrefix("0x").removePrefix("0X").lowercase().padStart(64, '0')
            val callData = "$ERC20_BALANCE_OF_SELECTOR$cleanOwner"
            val callObj = mapOf(
                "to" to contractAddress,
                "data" to callData
            )
            val hexResult = rpcCallRawString(
                rpcUrl,
                "eth_call",
                listOf(callObj, "latest"),
                transport
            )
            val rawBalance = parseHexBigInt(hexResult)
            BigDecimal(rawBalance)
                .divide(BigDecimal.TEN.pow(decimals), 4, RoundingMode.DOWN)
                .toDouble()
        }.getOrDefault(0.0)
    }

    /**
     * Queries public token-pricing APIs for Ethereum Mainnet JAP (`0x372cefcddf87ddb5e1d5de8399a47afda2d8e189`).
     * Returns null when no active market USD quote is available instead of fabricating a valuation.
     */
    suspend fun fetchEthereumJapUsdPrice(
        httpGet: HttpGetTransport = defaultHttpGetTransport
    ): Double? = withContext(Dispatchers.IO) {
        val contract = WalletAssetRegistry.ETH_JAP_CONTRACT.lowercase()
        val dexPrice = runCatching {
            val raw = httpGet.get("https://api.dexscreener.com/latest/dex/tokens/$contract")
            val json = parseJsonObject(raw) ?: return@runCatching null
            val pairs = json.arr("pairs") ?: return@runCatching null
            var bestLiquidity = -1.0
            var bestPrice: Double? = null
            for (pairRaw in pairs) {
                val pair = pairRaw as? Map<*, *> ?: continue
                if (!pair.str("chainId").equals("ethereum", ignoreCase = true)) continue
                val price = pair.str("priceUsd").toDoubleOrNull() ?: continue
                if (price <= 0.0) continue
                val liq = pair.obj("liquidity")?.num("usd")?.toDouble() ?: 0.0
                if (liq >= bestLiquidity) {
                    bestLiquidity = liq
                    bestPrice = price
                }
            }
            bestPrice
        }.getOrNull()

        if (dexPrice != null && dexPrice > 0.0) return@withContext dexPrice

        runCatching {
            val raw = httpGet.get(
                "https://api.coingecko.com/api/v3/simple/token_price/ethereum?contract_addresses=$contract&vs_currencies=usd"
            )
            val json = parseJsonObject(raw) ?: return@runCatching null
            val tokenObj = json.obj(contract) ?: return@runCatching null
            val usd = tokenObj.num("usd")?.toDouble() ?: 0.0
            usd.takeIf { it > 0.0 && !it.isNaN() }
        }.getOrNull()
    }

    suspend fun fetchSolanaJapUsdPrice(
        httpGet: HttpGetTransport = defaultHttpGetTransport
    ): Double? = withContext(Dispatchers.IO) {
        val mint = WalletAssetRegistry.SOLANA_JAP_MINT
        runCatching {
            val raw = httpGet.get("https://api.dexscreener.com/latest/dex/tokens/$mint")
            val json = parseJsonObject(raw) ?: return@runCatching null
            val pairs = json.arr("pairs") ?: return@runCatching null
            var bestLiquidity = -1.0
            var bestPrice: Double? = null
            for (pairRaw in pairs) {
                val pair = pairRaw as? Map<*, *> ?: continue
                if (!pair.str("chainId").equals("solana", ignoreCase = true)) continue
                val price = pair.str("priceUsd").toDoubleOrNull() ?: continue
                if (price <= 0.0) continue
                val liq = pair.obj("liquidity")?.num("usd")?.toDouble() ?: 0.0
                if (liq >= bestLiquidity) {
                    bestLiquidity = liq
                    bestPrice = price
                }
            }
            bestPrice
        }.getOrNull()
    }

    /**
     * Fetches live USD market prices for BTC, ETH, SOL, POL, USDT, USDC, Ethereum JAP, and Solana JAP.
     * Omits any asset whose live market price is unavailable rather than fabricating quotes.
     */
    suspend fun fetchLiveAssetUsdPrices(
        httpGet: HttpGetTransport = defaultHttpGetTransport
    ): Map<String, Double> = withContext(Dispatchers.IO) {
        val prices = LinkedHashMap<String, Double>()
        runCatching {
            val raw = httpGet.get(
                "https://api.coingecko.com/api/v3/simple/price?ids=bitcoin,ethereum,solana,polygon-ecosystem-token,matic-network,tether,usd-coin&vs_currencies=usd"
            )
            val json = parseJsonObject(raw) ?: return@runCatching
            json.obj("bitcoin")?.num("usd")?.toDouble()?.takeIf { it > 0.0 }?.let { prices["BTC"] = it }
            json.obj("ethereum")?.num("usd")?.toDouble()?.takeIf { it > 0.0 }?.let { prices["ETH"] = it }
            json.obj("solana")?.num("usd")?.toDouble()?.takeIf { it > 0.0 }?.let { prices["SOL"] = it }
            val polPrice = json.obj("polygon-ecosystem-token")?.num("usd")?.toDouble()?.takeIf { it > 0.0 }
                ?: json.obj("matic-network")?.num("usd")?.toDouble()?.takeIf { it > 0.0 }
            polPrice?.let { prices["POL"] = it }
            json.obj("tether")?.num("usd")?.toDouble()?.takeIf { it > 0.0 }?.let { prices["USDT"] = it }
            json.obj("usd-coin")?.num("usd")?.toDouble()?.takeIf { it > 0.0 }?.let { prices["USDC"] = it }
        }
        fetchEthereumJapUsdPrice(httpGet)?.takeIf { it > 0.0 }?.let {
            prices["JAP"] = it
            prices["ETH_JAP"] = it
        }
        fetchSolanaJapUsdPrice(httpGet)?.takeIf { it > 0.0 }?.let {
            prices["SOL_JAP"] = it
        }
        prices
    }

    /**
     * Fetches incoming & outgoing JAP ERC-20 Transfer events on Ethereum Mainnet (chainId = 1)
     * via JSON-RPC `eth_getLogs` and optionally enriches older transfers from Blockscout v2.
     */
    suspend fun fetchEthereumJapTransactions(
        ownerAddress: String,
        decimalsOverride: Int? = null,
        rpcTransport: JsonRpcTransport = defaultJsonRpcTransport,
        httpGet: HttpGetTransport = defaultHttpGetTransport
    ): List<OnChainTransactionItem> = withContext(Dispatchers.IO) {
        val validated = WalletAssetRegistry.validateErc20Deployment(
            WalletAssetRegistry.ETHEREUM_JAP,
            BlockchainNetwork.ETHEREUM
        ).getOrNull() ?: return@withContext emptyList()
        if (!RawTransactionBuilder.isValidEvmAddress(ownerAddress)) return@withContext emptyList()

        val contractAddress = validated.contractAddress ?: return@withContext emptyList()
        val decimals = decimalsOverride ?: runCatching {
            fetchErc20Decimals(
                network = BlockchainNetwork.ETHEREUM,
                contractAddress = contractAddress,
                expectedChainId = WalletAssetRegistry.ETHEREUM_CHAIN_ID,
                transport = rpcTransport
            )
        }.getOrElse { return@withContext emptyList() }

        val rpcLogs = runCatching {
            fetchEthereumErc20TransferLogs(
                ownerAddress = ownerAddress,
                contractAddress = contractAddress,
                symbol = validated.symbol,
                decimals = decimals,
                transport = rpcTransport
            )
        }.getOrDefault(emptyList())

        val explorerTransfers = runCatching {
            fetchBlockscoutEthereumTokenTransfers(
                ownerAddress = ownerAddress,
                contractAddress = contractAddress,
                symbol = validated.symbol,
                fallbackDecimals = decimals,
                httpGet = httpGet
            )
        }.getOrDefault(emptyList())

        val seenHashes = LinkedHashMap<String, OnChainTransactionItem>()
        for (item in rpcLogs + explorerTransfers) {
            val key = item.signatureOrHash.lowercase()
            if (!seenHashes.containsKey(key)) {
                seenHashes[key] = item
            } else {
                val existing = seenHashes.getValue(key)
                if (existing.timestampSeconds == null && item.timestampSeconds != null) {
                    seenHashes[key] = item
                }
            }
        }
        seenHashes.values.sortedByDescending { it.timestampSeconds ?: Long.MAX_VALUE }
    }

    internal fun fetchEthereumErc20TransferLogs(
        ownerAddress: String,
        contractAddress: String,
        symbol: String,
        decimals: Int,
        transport: JsonRpcTransport = defaultJsonRpcTransport
    ): List<OnChainTransactionItem> {
        val paddedOwner = "0x" + ownerAddress.trim().removePrefix("0x").removePrefix("0X").lowercase().padStart(64, '0')
        val latestBlockHex = rpcCallRawString(
            BlockchainNetwork.ETHEREUM.rpcUrl,
            "eth_blockNumber",
            emptyList(),
            transport
        )
        val latestBlock = parseHexBigInt(latestBlockHex).toLong().coerceAtLeast(0L)

        val windows = listOf(40_000L, 9_500L)
        var incomingLogs: List<Any?> = emptyList()
        var outgoingLogs: List<Any?> = emptyList()
        for (lookback in windows) {
            val fromBlock = (latestBlock - lookback).coerceAtLeast(0L)
            val fromHex = "0x" + fromBlock.toString(16)
            val toHex = "0x" + latestBlock.toString(16)
            val inAttempt = runCatching {
                val filter = mapOf(
                    "address" to contractAddress,
                    "fromBlock" to fromHex,
                    "toBlock" to toHex,
                    "topics" to listOf(ERC20_TRANSFER_EVENT_TOPIC, null, paddedOwner)
                )
                postJsonRpc(BlockchainNetwork.ETHEREUM.rpcUrl, "eth_getLogs", listOf(filter), transport)
                    .arr("result").orEmpty()
            }
            val outAttempt = runCatching {
                val filter = mapOf(
                    "address" to contractAddress,
                    "fromBlock" to fromHex,
                    "toBlock" to toHex,
                    "topics" to listOf(ERC20_TRANSFER_EVENT_TOPIC, paddedOwner, null)
                )
                postJsonRpc(BlockchainNetwork.ETHEREUM.rpcUrl, "eth_getLogs", listOf(filter), transport)
                    .arr("result").orEmpty()
            }
            if (inAttempt.isSuccess && outAttempt.isSuccess) {
                incomingLogs = inAttempt.getOrThrow()
                outgoingLogs = outAttempt.getOrThrow()
                break
            }
        }

        val combined = ArrayList<Map<*, *>>(incomingLogs.size + outgoingLogs.size)
        incomingLogs.mapNotNullTo(combined) { it as? Map<*, *> }
        outgoingLogs.mapNotNullTo(combined) { it as? Map<*, *> }
        if (combined.isEmpty()) return emptyList()

        val blockTimestamps = HashMap<String, Long?>()
        val deduped = LinkedHashMap<String, OnChainTransactionItem>()
        for (log in combined) {
            if (log.bool("removed")) continue
            val txHash = log.str("transactionHash").takeIf { it.isNotBlank() } ?: continue
            val topics = log.arr("topics") ?: continue
            if (topics.size < 3) continue
            val fromAddr = topicToEvmAddress(topics[1]?.toString().orEmpty())
            val toAddr = topicToEvmAddress(topics[2]?.toString().orEmpty())
            val rawValue = parseHexBigInt(log.str("data").ifBlank { "0x0" })
            val formattedQty = WalletAssetRegistry.formatTokenBalance(rawValue, decimals)
            val blockHex = log.str("blockNumber")
            val timestamp = if (blockHex.isNotBlank()) {
                blockTimestamps.getOrPut(blockHex) {
                    runCatching {
                        val blockObj = postJsonRpc(
                            BlockchainNetwork.ETHEREUM.rpcUrl,
                            "eth_getBlockByNumber",
                            listOf(blockHex, false),
                            transport
                        ).obj("result")
                        blockObj?.str("timestamp")?.takeIf { it.isNotBlank() }?.let {
                            parseHexBigInt(it).toLong()
                        }
                    }.getOrNull()
                }
            } else {
                null
            }

            val isIncoming = toAddr.equals(ownerAddress.trim(), ignoreCase = true)
            val isOutgoing = fromAddr.equals(ownerAddress.trim(), ignoreCase = true)
            val direction = when {
                isIncoming && !isOutgoing -> "IN"
                isOutgoing && !isIncoming -> "OUT"
                else -> "OUT"
            }
            val summary = if (direction == "IN") {
                "Received $formattedQty $symbol from ${shortAddress(fromAddr)}"
            } else {
                "Sent $formattedQty $symbol to ${shortAddress(toAddr)}"
            }
            val key = "${txHash.lowercase()}_${log.str("logIndex")}"
            deduped[key] = OnChainTransactionItem(
                signatureOrHash = txHash,
                network = BlockchainNetwork.ETHEREUM,
                assetSymbol = symbol,
                summary = summary,
                status = "Confirmed",
                timestampSeconds = timestamp,
                explorerUrl = BlockchainNetwork.ETHEREUM.explorerUrl(txHash),
                direction = direction
            )
        }
        return deduped.values.toList()
    }

    internal fun fetchBlockscoutEthereumTokenTransfers(
        ownerAddress: String,
        contractAddress: String,
        symbol: String,
        fallbackDecimals: Int,
        httpGet: HttpGetTransport
    ): List<OnChainTransactionItem> {
        val url = "https://eth.blockscout.com/api/v2/addresses/${ownerAddress.trim()}/token-transfers?token=${contractAddress.trim()}"
        val raw = httpGet.get(url)
        val items = parseJsonObject(raw)?.arr("items") ?: return emptyList()
        val out = ArrayList<OnChainTransactionItem>(items.size)
        for (itemRaw in items) {
            val item = itemRaw as? Map<*, *> ?: continue
            val txHash = item.str("tx_hash").ifBlank { item.str("transaction_hash") }
            if (txHash.isBlank()) continue
            val fromHash = item.obj("from")?.str("hash").orEmpty()
            val toHash = item.obj("to")?.str("hash").orEmpty()
            val totalObj = item.obj("total")
            val rawValStr = totalObj?.str("value").orEmpty().ifBlank { "0" }
            val itemDecimals = totalObj?.str("decimals")?.toIntOrNull()?.takeIf { it in 0..36 } ?: fallbackDecimals
            val rawVal = rawValStr.toBigIntegerOrNull() ?: BigInteger.ZERO
            val formattedQty = WalletAssetRegistry.formatTokenBalance(rawVal, itemDecimals)
            val timestamp = item.str("timestamp").takeIf { it.isNotBlank() }?.let { ts ->
                runCatching { Instant.parse(ts).epochSecond }.getOrNull()
            }

            val isIncoming = toHash.equals(ownerAddress.trim(), ignoreCase = true)
            val isOutgoing = fromHash.equals(ownerAddress.trim(), ignoreCase = true)
            val direction = if (isIncoming && !isOutgoing) "IN" else "OUT"
            val summary = if (direction == "IN") {
                "Received $formattedQty $symbol from ${shortAddress(fromHash)}"
            } else {
                "Sent $formattedQty $symbol to ${shortAddress(toHash)}"
            }
            out.add(
                OnChainTransactionItem(
                    signatureOrHash = txHash,
                    network = BlockchainNetwork.ETHEREUM,
                    assetSymbol = symbol,
                    summary = summary,
                    status = "Confirmed",
                    timestampSeconds = timestamp,
                    explorerUrl = BlockchainNetwork.ETHEREUM.explorerUrl(txHash),
                    direction = direction
                )
            )
        }
        return out
    }

    suspend fun fetchSolanaJapTransactions(
        ownerAddress: String,
        tokenProgramId: String,
        decimals: Int,
        limit: Int = 10,
        transport: JsonRpcTransport = defaultJsonRpcTransport
    ): List<OnChainTransactionItem> = withContext(Dispatchers.IO) {
        if (!RawTransactionBuilder.isValidSolanaAddress(ownerAddress)) return@withContext emptyList()
        if (!WalletAssetRegistry.isSupportedSolanaTokenProgram(tokenProgramId)) return@withContext emptyList()
        runCatching {
            val ata = RawTransactionBuilder.deriveAssociatedTokenAddress(
                ownerAddress = ownerAddress.trim(),
                mintAddress = SOLANA_JAP_MINT,
                tokenProgramId = tokenProgramId
            )
            val params = listOf(ata, mapOf("limit" to limit))
            val rawResponse = postJsonRpc(
                BlockchainNetwork.SOLANA.rpcUrl,
                "getSignaturesForAddress",
                params,
                transport
            )
            val items = rawResponse.arr("result") ?: return@runCatching emptyList()
            val out = ArrayList<OnChainTransactionItem>(items.size)
            for (itemRaw in items) {
                val item = itemRaw as? Map<*, *> ?: continue
                val sig = item.str("signature").takeIf { it.isNotBlank() } ?: continue
                val hasErr = item["err"] != null
                val blockTime = item.num("blockTime")?.toLong()
                val memo = item["memo"]?.toString()?.takeIf { it.isNotBlank() && it != "null" }
                out.add(
                    OnChainTransactionItem(
                        signatureOrHash = sig,
                        network = BlockchainNetwork.SOLANA,
                        assetSymbol = "JAP",
                        summary = if (hasErr) {
                            "Failed JAP (Solana) transfer"
                        } else if (memo != null) {
                            "Solana JAP ($decimals d): ${memo.take(28)}"
                        } else {
                            "Confirmed JAP (Solana) transfer"
                        },
                        status = if (hasErr) "Failed" else "Confirmed",
                        timestampSeconds = blockTime,
                        explorerUrl = BlockchainNetwork.SOLANA.explorerUrl(sig),
                        direction = "IN/OUT"
                    )
                )
            }
            out
        }.getOrDefault(emptyList())
    }

    suspend fun fetchSolanaRecentTransactions(address: String, limit: Int = 10): List<OnChainTransactionItem> =
        withContext(Dispatchers.IO) {
            if (!RawTransactionBuilder.isValidSolanaAddress(address)) return@withContext emptyList()
            runCatching {
                val params = listOf(address, mapOf("limit" to limit))
                val rawResponse = postJsonRpc(
                    BlockchainNetwork.SOLANA.rpcUrl,
                    "getSignaturesForAddress",
                    params
                )
                val items = rawResponse.arr("result") ?: return@runCatching emptyList()
                val out = ArrayList<OnChainTransactionItem>(items.size)
                for (itemRaw in items) {
                    val item = itemRaw as? Map<*, *> ?: continue
                    val sig = item.str("signature").takeIf { it.isNotBlank() } ?: continue
                    val hasErr = item["err"] != null
                    val blockTime = item.num("blockTime")?.toLong()
                    out.add(
                        OnChainTransactionItem(
                            signatureOrHash = sig,
                            network = BlockchainNetwork.SOLANA,
                            assetSymbol = "SOL/SPL",
                            summary = if (hasErr) "Failed on-chain tx" else "Confirmed Solana tx",
                            status = if (hasErr) "Failed" else "Confirmed",
                            timestampSeconds = blockTime,
                            explorerUrl = BlockchainNetwork.SOLANA.explorerUrl(sig)
                        )
                    )
                }
                out
            }.getOrDefault(emptyList())
        }

    suspend fun getSolanaLatestBlockhash(): String = withContext(Dispatchers.IO) {
        val result = rpcCall(
            BlockchainNetwork.SOLANA.rpcUrl,
            "getLatestBlockhash",
            listOf(mapOf("commitment" to "finalized"))
        )
        result.obj("value")?.str("blockhash").orEmpty()
    }

    suspend fun broadcastSolanaSignedTransaction(signedTxHexOrBase64: String): String =
        withContext(Dispatchers.IO) {
            val base64Tx = if (signedTxHexOrBase64.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) {
                val bytes = RawTransactionBuilder.hexToBytes(signedTxHexOrBase64)
                android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
            } else {
                signedTxHexOrBase64
            }
            val params = listOf(
                base64Tx,
                mapOf("encoding" to "base64", "skipPreflight" to false)
            )
            rpcCallRawString(BlockchainNetwork.SOLANA.rpcUrl, "sendTransaction", params)
        }

    suspend fun awaitSolanaTransactionConfirmation(
        signature: String,
        maxAttempts: Int = 24,
        pollIntervalMs: Long = 1_500L,
        transport: JsonRpcTransport = defaultJsonRpcTransport
    ): Result<String> = withContext(Dispatchers.IO) {
        val cleanSig = signature.trim()
        if (cleanSig.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Blank Solana signature."))
        }
        repeat(maxAttempts) { attempt ->
            val check = runCatching {
                val res = rpcCall(
                    BlockchainNetwork.SOLANA.rpcUrl,
                    "getSignatureStatuses",
                    listOf(listOf(cleanSig), mapOf("searchTransactionHistory" to true)),
                    transport
                )
                val statusList = res.arr("value")
                statusList?.firstOrNull() as? Map<*, *>
            }.getOrNull()

            if (check != null) {
                val errVal = check["err"]
                if (errVal != null) {
                    return@withContext Result.failure(
                        IllegalStateException("Solana transaction failed on-chain: $errVal")
                    )
                }
                val confStatus = check.str("confirmationStatus").lowercase()
                if (confStatus == "confirmed" || confStatus == "finalized") {
                    return@withContext Result.success(confStatus)
                }
            }
            if (attempt < maxAttempts - 1) {
                kotlinx.coroutines.delay(pollIntervalMs)
            }
        }
        Result.failure(
            IllegalStateException("Timed out waiting for Solana confirmation for tx ${cleanSig.take(14)}…")
        )
    }

    suspend fun awaitEvmTransactionConfirmation(
        network: BlockchainNetwork,
        txHash: String,
        maxAttempts: Int = 24,
        pollIntervalMs: Long = 2_000L,
        transport: JsonRpcTransport = defaultJsonRpcTransport
    ): Result<String> = withContext(Dispatchers.IO) {
        val cleanHash = txHash.trim()
        if (cleanHash.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Blank EVM transaction hash."))
        }
        repeat(maxAttempts) { attempt ->
            val receipt = runCatching {
                postJsonRpc(
                    network.rpcUrl,
                    "eth_getTransactionReceipt",
                    listOf(cleanHash),
                    transport
                ).obj("result")
            }.getOrNull()

            if (receipt != null) {
                val statusHex = receipt.str("status").trim().lowercase()
                return@withContext if (statusHex == "0x1" || statusHex == "1") {
                    Result.success("confirmed")
                } else {
                    Result.failure(
                        IllegalStateException("${network.displayName} transaction reverted on-chain.")
                    )
                }
            }
            if (attempt < maxAttempts - 1) {
                kotlinx.coroutines.delay(pollIntervalMs)
            }
        }
        Result.failure(
            IllegalStateException("Timed out waiting for ${network.displayName} confirmation.")
        )
    }

    suspend fun getEvmTxParams(network: BlockchainNetwork, fromAddress: String): Triple<BigInteger, BigInteger, BigInteger> =
        withContext(Dispatchers.IO) {
            val nonceHex = rpcCallRawString(
                network.rpcUrl,
                "eth_getTransactionCount",
                listOf(fromAddress, "pending")
            )
            val gasPriceHex = rpcCallRawString(network.rpcUrl, "eth_gasPrice", emptyList())
            val nonce = parseHexBigInt(nonceHex)
            val gasPrice = parseHexBigInt(gasPriceHex).max(BigInteger.valueOf(1_000_000_000L))
            val priorityFee = minOf(gasPrice, BigInteger.valueOf(2_000_000_000L))
            val maxFee = gasPrice.multiply(BigInteger.valueOf(2)) + priorityFee
            Triple(nonce, priorityFee, maxFee)
        }

    suspend fun broadcastEvmSignedTransaction(network: BlockchainNetwork, signedHex: String): String =
        withContext(Dispatchers.IO) {
            val prefixed = if (signedHex.startsWith("0x")) signedHex else "0x$signedHex"
            rpcCallRawString(network.rpcUrl, "eth_sendRawTransaction", listOf(prefixed))
        }

    private fun rpcCall(
        rpcUrl: String,
        method: String,
        params: List<Any?>,
        transport: JsonRpcTransport = defaultJsonRpcTransport
    ): Map<*, *> {
        val root = postJsonRpc(rpcUrl, method, params, transport)
        val resultObj = root.obj("result")
        if (resultObj != null) return resultObj
        return mapOf("value" to root["result"])
    }

    private fun rpcCallRawString(
        rpcUrl: String,
        method: String,
        params: List<Any?>,
        transport: JsonRpcTransport = defaultJsonRpcTransport
    ): String {
        val root = postJsonRpc(rpcUrl, method, params, transport)
        return root.str("result").ifBlank { "0x0" }
    }

    private fun postJsonRpc(
        rpcUrl: String,
        method: String,
        params: List<Any?>,
        transport: JsonRpcTransport = defaultJsonRpcTransport
    ): Map<*, *> {
        val payload = mapOf(
            "jsonrpc" to "2.0",
            "id" to 1,
            "method" to method,
            "params" to params
        )
        val body = mapAdapter.toJson(payload)
        val raw = transport.postJson(rpcUrl, body)
        val json = parseJsonObject(raw) ?: error("Invalid JSON-RPC response for $method")
        val errorVal = json["error"]
        if (errorVal != null) {
            val errMsg = (errorVal as? Map<*, *>)?.str("message")?.ifBlank { errorVal.toString() }
                ?: errorVal.toString()
            error("RPC error ($method): $errMsg")
        }
        return json
    }

    private fun parseJsonObject(raw: String): Map<*, *>? =
        runCatching { mapAdapter.fromJson(raw) }.getOrNull()

    private fun Map<*, *>.obj(key: String): Map<*, *>? = this[key] as? Map<*, *>

    private fun Map<*, *>.arr(key: String): List<*>? = this[key] as? List<*>

    private fun Map<*, *>.str(key: String): String = this[key]?.toString().orEmpty()

    private fun Map<*, *>.num(key: String): Number? = this[key] as? Number

    private fun Map<*, *>.bool(key: String): Boolean = (this[key] as? Boolean) ?: false

    private fun topicToEvmAddress(topic: String): String {
        val clean = topic.removePrefix("0x").removePrefix("0X")
        return if (clean.length >= 40) "0x${clean.takeLast(40)}" else "0x$clean"
    }

    private fun shortAddress(addr: String): String =
        if (addr.length > 10) "${addr.take(6)}…${addr.takeLast(4)}" else addr

    internal fun parseHexBigInt(hex: String): BigInteger {
        val clean = hex.removePrefix("0x").removePrefix("0X").trim().ifBlank { "0" }
        return BigInteger(clean, 16)
    }
}
