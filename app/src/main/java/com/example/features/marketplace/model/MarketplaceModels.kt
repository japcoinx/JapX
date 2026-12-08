package com.example.features.marketplace.model

import com.example.core.network.LicenceCertificateDto
import com.example.core.network.MarketplaceCollectionDto
import com.example.core.network.MarketplaceCreatorDashboardDto
import com.example.core.network.MarketplaceListingDto
import com.example.core.network.MarketplaceTrendingCreatorDto
import com.example.core.network.MarketplaceVerifiedSellerDto
import com.example.core.network.NftContractConfigDto
import java.math.BigInteger

enum class MarketplaceTopTab(val label: String, val assetTypeFilter: String?) {
    DISCOVER("Discover", null),
    NFT_ART("NFTs & Art", "NFT_ART"),
    MUSIC("Music Rights", "MUSIC"),
    MODELS("Models & Photos", "MODEL_PHOTO"),
    VIDEOS("Videos", "VIDEO"),
    MY_MARKETPLACE("My Marketplace", null)
}

enum class MarketplaceSortOption(val apiValue: String, val label: String) {
    NEWEST("newest", "Newest"),
    PRICE_LOW("price_asc", "Price: Low -> High"),
    PRICE_HIGH("price_desc", "Price: High -> Low"),
    POPULAR("popular", "Popular")
}

enum class DashboardSubTab(val label: String) {
    MY_LISTINGS("MY LISTINGS"),
    MY_SALES("MY SALES"),
    MY_COLLECTION("MY COLLECTION"),
    ANALYTICS("ANALYTICS")
}

data class CheckoutFeeBreakdown(
    val priceJapRaw: BigInteger,
    val platformFeeRaw: BigInteger,
    val royaltyAmountRaw: BigInteger,
    val sellerPayoutRaw: BigInteger,
    val decimals: Int
) {
    fun formatUnits(raw: BigInteger): String {
        val divisor = BigInteger.TEN.pow(decimals)
        val whole = raw.divide(divisor)
        val frac = raw.remainder(divisor).toString().padStart(decimals, '0').trimEnd('0')
        return if (frac.isNotEmpty()) "$whole.$frac" else whole.toString()
    }
}

data class MarketplaceUiState(
    val isLoading: Boolean = false,
    val isSubmitting: Boolean = false,
    val activeTab: MarketplaceTopTab = MarketplaceTopTab.DISCOVER,
    val searchQuery: String = "",
    val selectedLicenceFilter: String = "ALL",
    val maxPriceJap: Float = 10_000f,
    val verifiedOnly: Boolean = false,
    val sortOption: MarketplaceSortOption = MarketplaceSortOption.NEWEST,
    val listings: List<MarketplaceListingDto> = emptyList(),
    val trendingCreators: List<MarketplaceTrendingCreatorDto> = emptyList(),
    val featuredCollections: List<MarketplaceCollectionDto> = emptyList(),
    val featuredVerifiedSellers: List<MarketplaceVerifiedSellerDto> = emptyList(),
    val configuredNftContracts: List<NftContractConfigDto> = emptyList(),
    val dashboard: MarketplaceCreatorDashboardDto? = null,
    val activeDashboardTab: DashboardSubTab = DashboardSubTab.MY_LISTINGS,
    val spendableSolJap: Double = 0.0,
    val spendableEthJap: Double = 0.0,
    val spendableTotalJap: Double = 0.0,
    val isWalletAuthenticated: Boolean = false,
    val selectedListingForDetail: MarketplaceListingDto? = null,
    val selectedListingForCheckout: MarketplaceListingDto? = null,
    val latestCertificate: LicenceCertificateDto? = null,
    val isUploadSheetOpen: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

object MarketplaceFormatting {
    private val readableMap = mapOf(
        "DIGITAL_COLLECTIBLE" to "Digital Collectible",
        "PERSONAL_USE" to "Personal Use",
        "COMMERCIAL_LICENCE" to "Commercial Licence",
        "EXCLUSIVE_LICENCE" to "Exclusive Licence",
        "MAGAZINE_COVER_LICENCE" to "Magazine Cover Licence",
        "EDITORIAL_FEATURE_LICENCE" to "Editorial Feature Licence",
        "FASHION_CAMPAIGN_LICENCE" to "Fashion Campaign Licence",
        "BRAND_AMBASSADOR_LICENCE" to "Brand Ambassador Licence",
        "COMMERCIAL_ADVERTISING_LICENCE" to "Commercial Advertising Licence",
        "EXCLUSIVE_IMAGE_RIGHTS" to "Exclusive Image Rights",
        "STOCK_MEDIA_LICENCE" to "Stock Media Licence",
        "MASTER_RIGHTS" to "Master Recording Rights",
        "PUBLISHING_RIGHTS" to "Publishing Rights",
        "SYNC_LICENCE" to "Sync Licence",
        "BEAT_INSTRUMENTAL_LICENCE" to "Beat / Instrumental Licence",
        "DISTRIBUTION_RIGHTS" to "Distribution Rights",
        "COPYRIGHT_ASSIGNMENT" to "Copyright Assignment",
        "EDITORIAL_LICENCE" to "Editorial Licence",
        "STOCK_FOOTAGE_LICENCE" to "Stock Footage Licence"
    )

    fun readableLicence(raw: String): String {
        val key = raw.trim().uppercase()
        return readableMap[key] ?: key.split("_")
            .filter { it.isNotBlank() }
            .joinToString(" ") { part ->
                part.lowercase().replaceFirstChar { it.uppercase() }
            }
    }

    fun readableAssetType(assetType: String): String = when (assetType.uppercase()) {
        "NFT_ART" -> "NFT & Art"
        "MUSIC" -> "Music Rights"
        "MODEL_PHOTO" -> "Model & Cover"
        "VIDEO" -> "Video Rights"
        else -> "Digital Asset"
    }

    fun calculateBreakdown(priceRaw: String, royaltyBps: Int, decimals: Int = 6): CheckoutFeeBreakdown {
        val total = priceRaw.toBigIntegerOrNull() ?: BigInteger.ZERO
        val platformFee = total.multiply(BigInteger.valueOf(500L)).divide(BigInteger.valueOf(10_000L))
        val afterFee = total.subtract(platformFee)
        val royalty = if (royaltyBps > 0) {
            afterFee.multiply(BigInteger.valueOf(royaltyBps.toLong())).divide(BigInteger.valueOf(10_000L))
        } else {
            BigInteger.ZERO
        }
        val sellerPayout = total.subtract(platformFee).subtract(royalty)
        return CheckoutFeeBreakdown(
            priceJapRaw = total,
            platformFeeRaw = platformFee,
            royaltyAmountRaw = royalty,
            sellerPayoutRaw = sellerPayout,
            decimals = decimals
        )
    }
}
