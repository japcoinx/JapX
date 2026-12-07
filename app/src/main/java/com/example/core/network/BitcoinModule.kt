package com.example.core.network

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
import java.util.concurrent.TimeUnit

data class BitcoinPortfolioSnapshot(
    val address: String,
    val confirmedSats: Long,
    val unconfirmedSats: Long,
    val totalSats: Long,
    val btcBalance: Double,
    val formattedBalance: String,
    val error: String? = null
)

fun interface HttpPostTextTransport {
    fun postText(url: String, plainTextBody: String): String
}

/**
 * Native Bitcoin Mainnet module backed by Esplora/Mempool REST APIs (Blockstream + Mempool.space).
 * Fetches real address UTXO balances, transaction history, fee estimates, and broadcasts Turnkey-signed BTC transactions.
 */
object BitcoinModule {

    private val apiBases = listOf(
        "https://blockstream.info/api",
        "https://mempool.space/api"
    )

    private val textMediaType = "text/plain; charset=utf-8".toMediaType()
    private val moshi = Moshi.Builder().build()
    private val mapAdapter: JsonAdapter<Map<String, Any?>> = moshi.adapter(
        Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
    )
    private val listAdapter: JsonAdapter<List<Map<String, Any?>>> = moshi.adapter(
        Types.newParameterizedType(
            List::class.java,
            Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
        )
    )

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    val defaultHttpGet: HttpGetTransport = BlockchainRpcClient.defaultHttpGetTransport

    val defaultHttpPostText: HttpPostTextTransport = HttpPostTextTransport { url, body ->
        val req = Request.Builder()
            .url(url)
            .post(body.toRequestBody(textMediaType))
            .header("Content-Type", "text/plain")
            .build()
        client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            check(resp.isSuccessful) { "Bitcoin broadcast HTTP ${resp.code}: ${raw.take(200)}" }
            raw.trim()
        }
    }

    suspend fun fetchBitcoinPortfolio(
        address: String,
        httpGet: HttpGetTransport = defaultHttpGet
    ): BitcoinPortfolioSnapshot = withContext(Dispatchers.IO) {
        val cleanAddress = address.trim()
        if (!RawTransactionBuilder.isValidBitcoinAddress(cleanAddress)) {
            return@withContext BitcoinPortfolioSnapshot(
                address = cleanAddress,
                confirmedSats = 0L,
                unconfirmedSats = 0L,
                totalSats = 0L,
                btcBalance = 0.0,
                formattedBalance = "0.00",
                error = "Invalid Bitcoin Mainnet address"
            )
        }

        var lastError: Throwable? = null
        for (base in apiBases) {
            val attempt = runCatching {
                val raw = httpGet.get("$base/address/$cleanAddress")
                parseAddressSummary(cleanAddress, raw)
            }
            if (attempt.isSuccess) return@withContext attempt.getOrThrow()
            lastError = attempt.exceptionOrNull()
        }

        BitcoinPortfolioSnapshot(
            address = cleanAddress,
            confirmedSats = 0L,
            unconfirmedSats = 0L,
            totalSats = 0L,
            btcBalance = 0.0,
            formattedBalance = "0.00",
            error = lastError?.localizedMessage ?: "Bitcoin Mainnet node unreachable"
        )
    }

    internal fun parseAddressSummary(address: String, rawJson: String): BitcoinPortfolioSnapshot {
        val json = mapAdapter.fromJson(rawJson) ?: error("Invalid Bitcoin address JSON response")
        val chainStats = json["chain_stats"] as? Map<*, *> ?: emptyMap<String, Any?>()
        val mempoolStats = json["mempool_stats"] as? Map<*, *> ?: emptyMap<String, Any?>()

        val confirmedFunded = (chainStats["funded_txo_sum"] as? Number)?.toLong() ?: 0L
        val confirmedSpent = (chainStats["spent_txo_sum"] as? Number)?.toLong() ?: 0L
        val mempoolFunded = (mempoolStats["funded_txo_sum"] as? Number)?.toLong() ?: 0L
        val mempoolSpent = (mempoolStats["spent_txo_sum"] as? Number)?.toLong() ?: 0L

        val confirmedSats = (confirmedFunded - confirmedSpent).coerceAtLeast(0L)
        val unconfirmedSats = mempoolFunded - mempoolSpent
        val totalSats = (confirmedSats + unconfirmedSats).coerceAtLeast(0L)
        val btcBalance = BigDecimal.valueOf(totalSats)
            .divide(BigDecimal.valueOf(100_000_000L), 8, RoundingMode.DOWN)
            .toDouble()
        val formatted = formatBtcBalance(BigInteger.valueOf(totalSats))

        return BitcoinPortfolioSnapshot(
            address = address,
            confirmedSats = confirmedSats,
            unconfirmedSats = unconfirmedSats,
            totalSats = totalSats,
            btcBalance = btcBalance,
            formattedBalance = formatted
        )
    }

    suspend fun fetchUtxos(
        address: String,
        httpGet: HttpGetTransport = defaultHttpGet
    ): List<BitcoinUtxo> = withContext(Dispatchers.IO) {
        val cleanAddress = address.trim()
        require(RawTransactionBuilder.isValidBitcoinAddress(cleanAddress)) {
            "Invalid Bitcoin Mainnet address."
        }
        var lastErr: Throwable? = null
        for (base in apiBases) {
            val attempt = runCatching {
                val raw = httpGet.get("$base/address/$cleanAddress/utxo")
                parseUtxos(raw)
            }
            if (attempt.isSuccess) return@withContext attempt.getOrThrow()
            lastErr = attempt.exceptionOrNull()
        }
        throw IllegalStateException(lastErr?.localizedMessage ?: "Unable to fetch Bitcoin UTXOs.")
    }

    internal fun parseUtxos(rawJson: String): List<BitcoinUtxo> {
        val items = listAdapter.fromJson(rawJson).orEmpty()
        return items.mapNotNull { item ->
            val txid = item["txid"]?.toString()?.takeIf { it.length == 64 } ?: return@mapNotNull null
            val vout = (item["vout"] as? Number)?.toInt() ?: return@mapNotNull null
            val value = (item["value"] as? Number)?.toLong() ?: return@mapNotNull null
            val confirmed = ((item["status"] as? Map<*, *>)?.get("confirmed") as? Boolean) ?: false
            BitcoinUtxo(txid = txid, vout = vout, valueSats = value, confirmed = confirmed)
        }
    }

    suspend fun fetchRecommendedFeeRateSatPerVb(
        httpGet: HttpGetTransport = defaultHttpGet
    ): Long = withContext(Dispatchers.IO) {
        for (base in apiBases) {
            val rate = runCatching {
                val raw = httpGet.get("$base/fee-estimates")
                val map = mapAdapter.fromJson(raw).orEmpty()
                ((map["6"] ?: map["3"] ?: map["1"]) as? Number)?.toLong()?.coerceIn(2L, 250L)
            }.getOrNull()
            if (rate != null) return@withContext rate
        }
        8L
    }

    suspend fun fetchRecentTransactions(
        address: String,
        httpGet: HttpGetTransport = defaultHttpGet
    ): List<OnChainTransactionItem> = withContext(Dispatchers.IO) {
        val cleanAddress = address.trim()
        if (!RawTransactionBuilder.isValidBitcoinAddress(cleanAddress)) return@withContext emptyList()
        for (base in apiBases) {
            val attempt = runCatching {
                val raw = httpGet.get("$base/address/$cleanAddress/txs")
                parseTransactions(cleanAddress, raw)
            }
            if (attempt.isSuccess) return@withContext attempt.getOrThrow()
        }
        emptyList()
    }

    internal fun parseTransactions(ownerAddress: String, rawJson: String): List<OnChainTransactionItem> {
        val txs = listAdapter.fromJson(rawJson).orEmpty()
        val out = ArrayList<OnChainTransactionItem>(txs.size)
        for (tx in txs) {
            val txid = tx["txid"]?.toString()?.takeIf { it.isNotBlank() } ?: continue
            val statusObj = tx["status"] as? Map<*, *>
            val confirmed = (statusObj?.get("confirmed") as? Boolean) ?: false
            val blockTime = (statusObj?.get("block_time") as? Number)?.toLong()

            var inputToOwner = 0L
            val vins = tx["vin"] as? List<*> ?: emptyList<Any?>()
            for (vinRaw in vins) {
                val prevout = (vinRaw as? Map<*, *>)?.get("prevout") as? Map<*, *> ?: continue
                val addr = prevout["scriptpubkey_address"]?.toString()
                if (addr.equals(ownerAddress, ignoreCase = true)) {
                    inputToOwner += (prevout["value"] as? Number)?.toLong() ?: 0L
                }
            }

            var outputToOwner = 0L
            val vouts = tx["vout"] as? List<*> ?: emptyList<Any?>()
            for (voutRaw in vouts) {
                val vout = voutRaw as? Map<*, *> ?: continue
                val addr = vout["scriptpubkey_address"]?.toString()
                if (addr.equals(ownerAddress, ignoreCase = true)) {
                    outputToOwner += (vout["value"] as? Number)?.toLong() ?: 0L
                }
            }

            val netSats = outputToOwner - inputToOwner
            val direction = if (netSats >= 0L) "IN" else "OUT"
            val absSats = kotlin.math.abs(netSats)
            val btcStr = formatBtcBalance(BigInteger.valueOf(absSats))
            val summary = if (direction == "IN") {
                "Received $btcStr BTC"
            } else {
                "Sent $btcStr BTC"
            }

            out.add(
                OnChainTransactionItem(
                    signatureOrHash = txid,
                    network = BlockchainNetwork.BITCOIN,
                    assetSymbol = "BTC",
                    summary = summary,
                    status = if (confirmed) "Confirmed" else "Pending",
                    timestampSeconds = blockTime,
                    explorerUrl = BlockchainNetwork.BITCOIN.explorerUrl(txid),
                    direction = direction
                )
            )
        }
        return out
    }

    suspend fun broadcastSignedTransaction(
        signedRawHex: String,
        httpPost: HttpPostTextTransport = defaultHttpPostText
    ): String = withContext(Dispatchers.IO) {
        val cleanHex = signedRawHex.trim().removePrefix("0x")
        var lastErr: Throwable? = null
        for (base in apiBases) {
            val attempt = runCatching {
                httpPost.postText("$base/tx", cleanHex)
            }
            if (attempt.isSuccess) return@withContext attempt.getOrThrow()
            lastErr = attempt.exceptionOrNull()
        }
        throw IllegalStateException(lastErr?.localizedMessage ?: "Bitcoin transaction broadcast failed.")
    }

    fun formatBtcBalance(sats: BigInteger): String {
        if (sats <= BigInteger.ZERO) return "0.00"
        val decimal = BigDecimal(sats).movePointLeft(8)
        val trimmed = decimal.stripTrailingZeros()
        val scale = maxOf(2, minOf(8, trimmed.scale().coerceAtLeast(0)))
        return decimal.setScale(scale, RoundingMode.DOWN).toPlainString()
    }
}
