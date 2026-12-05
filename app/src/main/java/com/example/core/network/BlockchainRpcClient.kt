package com.example.core.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.math.BigDecimal
import java.math.BigInteger
import java.math.RoundingMode
import java.util.concurrent.TimeUnit

data class OnChainTransactionItem(
    val signatureOrHash: String,
    val network: BlockchainNetwork,
    val assetSymbol: String,
    val summary: String,
    val status: String,
    val timestampSeconds: Long?,
    val explorerUrl: String
)

data class NetworkPortfolioSnapshot(
    val network: BlockchainNetwork,
    val address: String,
    val nativeSymbol: String,
    val nativeBalance: Double,
    val usdtBalance: Double,
    val usdcBalance: Double,
    val japBalance: Double,
    val error: String? = null
)

/**
 * Live JSON-RPC 2.0 client for Solana Mainnet, Polygon PoS Mainnet, and Ethereum Mainnet.
 * Queries live native + SPL/ERC-20 token balances, recent Solana signatures, fee params,
 * and broadcasts Turnkey-signed raw transactions directly to public RPC nodes.
 */
object BlockchainRpcClient {

    const val SOLANA_JAP_MINT = "DRioahjnWPTukdnxzrEqSZGSSrAgi3Vgr7C1rc4TSjTz"
    const val SOLANA_USDC_MINT = "EPjFWdd5AufqSSqeM2qN1xzybapC8G4wEGGkZwyTDt1v"
    const val SOLANA_USDT_MINT = "Es9vMFrzaCERmJfrF4H2FYD4KCoNkY11McCe8BenwNYB"

    const val ETH_USDC_CONTRACT = "0xA0b86991c6218b36c1d19D4a2e9Eb0cE3606eB48"
    const val ETH_USDT_CONTRACT = "0xdAC17F958D2ee523a2206206994597C13D831ec7"

    const val POLYGON_USDC_CONTRACT = "0x3c499c542cEF5E3811e1192ce70d8cC03d5c3359"
    const val POLYGON_USDT_CONTRACT = "0xc2132D05D31c914a87C6611C10748AEb04B58e8F"

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    suspend fun fetchSolanaPortfolio(address: String): NetworkPortfolioSnapshot = withContext(Dispatchers.IO) {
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
            val solLamports = rpcCall(
                BlockchainNetwork.SOLANA.rpcUrl,
                "getBalance",
                JSONArray().put(address)
            ).getJSONObject("value").getLong("value")
            val solBalance = solLamports / 1_000_000_000.0

            val japBalance = fetchSolanaSplBalance(address, SOLANA_JAP_MINT)
            val usdcBalance = fetchSolanaSplBalance(address, SOLANA_USDC_MINT)
            val usdtBalance = fetchSolanaSplBalance(address, SOLANA_USDT_MINT)

            NetworkPortfolioSnapshot(
                network = BlockchainNetwork.SOLANA,
                address = address,
                nativeSymbol = "SOL",
                nativeBalance = solBalance,
                usdtBalance = usdtBalance,
                usdcBalance = usdcBalance,
                japBalance = japBalance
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

    private fun fetchSolanaSplBalance(ownerAddress: String, mintAddress: String): Double {
        return runCatching {
            val params = JSONArray()
                .put(ownerAddress)
                .put(JSONObject().put("mint", mintAddress))
                .put(JSONObject().put("encoding", "jsonParsed"))
            val result = rpcCall(BlockchainNetwork.SOLANA.rpcUrl, "getTokenAccountsByOwner", params)
            val accounts = result.optJSONArray("value") ?: return 0.0
            var total = 0.0
            for (i in 0 until accounts.length()) {
                val uiAmount = accounts.getJSONObject(i)
                    .optJSONObject("account")
                    ?.optJSONObject("data")
                    ?.optJSONObject("parsed")
                    ?.optJSONObject("info")
                    ?.optJSONObject("tokenAmount")
                    ?.optDouble("uiAmount", 0.0) ?: 0.0
                total += uiAmount
            }
            total
        }.getOrDefault(0.0)
    }

    suspend fun fetchEvmPortfolio(
        network: BlockchainNetwork,
        address: String
    ): NetworkPortfolioSnapshot = withContext(Dispatchers.IO) {
        val nativeSym = if (network == BlockchainNetwork.POLYGON) "POL" else "ETH"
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
                JSONArray().put(address).put("latest")
            )
            val nativeWei = parseHexBigInt(nativeHex)
            val nativeBalance = BigDecimal(nativeWei)
                .divide(BigDecimal.TEN.pow(18), 6, RoundingMode.DOWN)
                .toDouble()

            val usdcContract = if (network == BlockchainNetwork.POLYGON) POLYGON_USDC_CONTRACT else ETH_USDC_CONTRACT
            val usdtContract = if (network == BlockchainNetwork.POLYGON) POLYGON_USDT_CONTRACT else ETH_USDT_CONTRACT

            val usdcBalance = fetchErc20Balance(network.rpcUrl, address, usdcContract, decimals = 6)
            val usdtBalance = fetchErc20Balance(network.rpcUrl, address, usdtContract, decimals = 6)

            NetworkPortfolioSnapshot(
                network = network,
                address = address,
                nativeSymbol = nativeSym,
                nativeBalance = nativeBalance,
                usdtBalance = usdtBalance,
                usdcBalance = usdcBalance,
                japBalance = 0.0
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

    private fun fetchErc20Balance(
        rpcUrl: String,
        ownerAddress: String,
        contractAddress: String,
        decimals: Int
    ): Double {
        return runCatching {
            val cleanOwner = ownerAddress.removePrefix("0x").lowercase().padStart(64, '0')
            val callData = "0x70a08231$cleanOwner"
            val callObj = JSONObject()
                .put("to", contractAddress)
                .put("data", callData)
            val hexResult = rpcCallRawString(
                rpcUrl,
                "eth_call",
                JSONArray().put(callObj).put("latest")
            )
            val rawBalance = parseHexBigInt(hexResult)
            BigDecimal(rawBalance)
                .divide(BigDecimal.TEN.pow(decimals), 4, RoundingMode.DOWN)
                .toDouble()
        }.getOrDefault(0.0)
    }

    suspend fun fetchSolanaRecentTransactions(address: String, limit: Int = 10): List<OnChainTransactionItem> =
        withContext(Dispatchers.IO) {
            if (!RawTransactionBuilder.isValidSolanaAddress(address)) return@withContext emptyList()
            runCatching {
                val params = JSONArray()
                    .put(address)
                    .put(JSONObject().put("limit", limit))
                val rawResponse = postJsonRpc(
                    BlockchainNetwork.SOLANA.rpcUrl,
                    "getSignaturesForAddress",
                    params
                )
                val items = rawResponse.optJSONArray("result") ?: return@runCatching emptyList()
                val out = ArrayList<OnChainTransactionItem>(items.length())
                for (i in 0 until items.length()) {
                    val item = items.getJSONObject(i)
                    val sig = item.getString("signature")
                    val hasErr = !item.isNull("err")
                    val blockTime = if (item.isNull("blockTime")) null else item.optLong("blockTime")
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
            JSONArray().put(JSONObject().put("commitment", "finalized"))
        )
        result.getJSONObject("value").getString("blockhash")
    }

    suspend fun broadcastSolanaSignedTransaction(signedTxHexOrBase64: String): String =
        withContext(Dispatchers.IO) {
            val base64Tx = if (signedTxHexOrBase64.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) {
                val bytes = RawTransactionBuilder.hexToBytes(signedTxHexOrBase64)
                android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
            } else {
                signedTxHexOrBase64
            }
            val params = JSONArray()
                .put(base64Tx)
                .put(JSONObject().put("encoding", "base64").put("skipPreflight", false))
            rpcCallRawString(BlockchainNetwork.SOLANA.rpcUrl, "sendTransaction", params)
        }

    suspend fun getEvmTxParams(network: BlockchainNetwork, fromAddress: String): Triple<BigInteger, BigInteger, BigInteger> =
        withContext(Dispatchers.IO) {
            val nonceHex = rpcCallRawString(
                network.rpcUrl,
                "eth_getTransactionCount",
                JSONArray().put(fromAddress).put("pending")
            )
            val gasPriceHex = rpcCallRawString(network.rpcUrl, "eth_gasPrice", JSONArray())
            val nonce = parseHexBigInt(nonceHex)
            val gasPrice = parseHexBigInt(gasPriceHex).max(BigInteger.valueOf(1_000_000_000L))
            val priorityFee = minOf(gasPrice, BigInteger.valueOf(2_000_000_000L))
            val maxFee = gasPrice.multiply(BigInteger.valueOf(2)) + priorityFee
            Triple(nonce, priorityFee, maxFee)
        }

    suspend fun broadcastEvmSignedTransaction(network: BlockchainNetwork, signedHex: String): String =
        withContext(Dispatchers.IO) {
            val prefixed = if (signedHex.startsWith("0x")) signedHex else "0x$signedHex"
            rpcCallRawString(network.rpcUrl, "eth_sendRawTransaction", JSONArray().put(prefixed))
        }

    private fun rpcCall(rpcUrl: String, method: String, params: JSONArray): JSONObject {
        val root = postJsonRpc(rpcUrl, method, params)
        val resultObj = root.optJSONObject("result")
        if (resultObj != null) return resultObj
        // Wrap scalar result cleanly when getBalance returns { value } inside result
        return JSONObject().put("value", root.opt("result"))
    }

    private fun rpcCallRawString(rpcUrl: String, method: String, params: JSONArray): String {
        val root = postJsonRpc(rpcUrl, method, params)
        return root.getString("result")
    }

    private fun postJsonRpc(rpcUrl: String, method: String, params: JSONArray): JSONObject {
        val body = JSONObject()
            .put("jsonrpc", "2.0")
            .put("id", 1)
            .put("method", method)
            .put("params", params)
            .toString()
        val request = Request.Builder()
            .url(rpcUrl)
            .post(body.toRequestBody(jsonMediaType))
            .header("Content-Type", "application/json")
            .build()
        client.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            check(response.isSuccessful) { "RPC HTTP ${response.code}: ${raw.take(180)}" }
            val json = JSONObject(raw)
            if (json.has("error") && !json.isNull("error")) {
                val errObj = json.optJSONObject("error")
                val errMsg = errObj?.optString("message") ?: json.optString("error")
                error("RPC error ($method): $errMsg")
            }
            return json
        }
    }

    private fun parseHexBigInt(hex: String): BigInteger {
        val clean = hex.removePrefix("0x").removePrefix("0X").ifBlank { "0" }
        return BigInteger(clean, 16)
    }
}
