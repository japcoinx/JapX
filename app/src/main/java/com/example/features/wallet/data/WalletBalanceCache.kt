package com.example.features.wallet.data

import android.content.Context
import android.content.SharedPreferences
import com.squareup.moshi.JsonAdapter
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import java.math.BigInteger

enum class AssetSyncStatus {
    LOADING,
    LOADED,
    ERROR,
    DISABLED
}

data class AssetBalanceState(
    val assetId: String,
    val rawBalance: BigInteger = BigInteger.ZERO,
    val formattedBalance: String = "0.00",
    val numericBalance: Double = 0.0,
    val decimals: Int? = null,
    val usdPrice: Double? = null,
    val usdValue: Double? = null,
    val status: AssetSyncStatus = AssetSyncStatus.LOADING,
    val errorMessage: String? = null,
    val lastUpdatedEpochMs: Long? = null,
    val isCachedFallback: Boolean = false,
    val tokenProgramId: String? = null,
    val isMintVerified: Boolean = false,
    val mintVerificationNote: String? = null
)

/**
 * Persists the last verified live balance snapshot per wallet address & asset ID
 * so users see cached values with last-updated timestamps while refreshing or offline.
 */
object WalletBalanceCache {

    private const val PREFS_NAME = "japx_wallet_balance_cache"
    private var prefs: SharedPreferences? = null

    private val moshi = Moshi.Builder().build()
    private val cacheAdapter: JsonAdapter<Map<String, Any?>> = moshi.adapter(
        Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
    )

    fun init(context: Context) {
        if (prefs == null) {
            prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        }
    }

    fun saveAssetSnapshot(walletAddress: String, state: AssetBalanceState) {
        if (state.status != AssetSyncStatus.LOADED) return
        val p = prefs ?: return
        val key = cacheKey(walletAddress, state.assetId)
        val payload = mapOf(
            "rawBalance" to state.rawBalance.toString(),
            "formattedBalance" to state.formattedBalance,
            "numericBalance" to state.numericBalance,
            "decimals" to state.decimals,
            "usdPrice" to state.usdPrice,
            "usdValue" to state.usdValue,
            "lastUpdatedEpochMs" to state.lastUpdatedEpochMs,
            "tokenProgramId" to state.tokenProgramId,
            "isMintVerified" to state.isMintVerified,
            "mintVerificationNote" to state.mintVerificationNote
        )
        p.edit().putString(key, cacheAdapter.toJson(payload)).apply()
    }

    fun loadAssetSnapshot(walletAddress: String, assetId: String): AssetBalanceState? {
        val p = prefs ?: return null
        val raw = p.getString(cacheKey(walletAddress, assetId), null) ?: return null
        return runCatching {
            val map = cacheAdapter.fromJson(raw) ?: return null
            val rawBal = map["rawBalance"]?.toString()?.toBigIntegerOrNull() ?: BigInteger.ZERO
            val formatted = map["formattedBalance"]?.toString().orEmpty().ifBlank { "0.00" }
            val numeric = (map["numericBalance"] as? Number)?.toDouble() ?: 0.0
            val decimals = (map["decimals"] as? Number)?.toInt()
            val usdPrice = (map["usdPrice"] as? Number)?.toDouble()
            val usdValue = (map["usdValue"] as? Number)?.toDouble()
            val ts = (map["lastUpdatedEpochMs"] as? Number)?.toLong()
            val tokenProgramId = map["tokenProgramId"]?.toString()?.takeIf { it.isNotBlank() }
            val isMintVerified = (map["isMintVerified"] as? Boolean) ?: false
            val mintVerificationNote = map["mintVerificationNote"]?.toString()?.takeIf { it.isNotBlank() }
            AssetBalanceState(
                assetId = assetId,
                rawBalance = rawBal,
                formattedBalance = formatted,
                numericBalance = numeric,
                decimals = decimals,
                usdPrice = usdPrice,
                usdValue = usdValue,
                status = AssetSyncStatus.LOADED,
                errorMessage = null,
                lastUpdatedEpochMs = ts,
                isCachedFallback = true,
                tokenProgramId = tokenProgramId,
                isMintVerified = isMintVerified,
                mintVerificationNote = mintVerificationNote
            )
        }.getOrNull()
    }

    fun clearAll() {
        prefs?.edit()?.clear()?.apply()
    }

    private fun cacheKey(address: String, assetId: String): String =
        "${address.trim().lowercase()}_$assetId"
}
