package com.example.features.livestream.gifts

import com.example.features.wallet.data.WalletAssetRegistry
import java.math.BigInteger

enum class GiftCategory(val label: String) {
    ALL("All"),
    STARTER("Starter"),
    SIGNATURE("Signature"),
    ROYAL("Royal"),
    MYTHIC("Mythic"),
    LEGENDARY("Legendary")
}

enum class GiftCelebrationType {
    NONE,
    SPARKLE_BURST,
    FLAME_BURST,
    GOLDEN_SHOCKWAVE,
    ROCKET_LAUNCH,
    COIN_SHOWER,
    SKY_LIGHT_BURST,
    DRAGON_FIRE,
    COSMIC_PORTAL,
    GREAT_ELEPHANT_EXTRAVAGANZA
}

enum class GiftTransactionStatus {
    PENDING,
    SIGNING,
    CONFIRMING,
    CONFIRMED,
    FAILED
}

enum class SupporterRankTier(
    val title: String,
    val minJap: Long
) {
    NEW_SUPPORTER("New Supporter", 0L),
    JAP_PATRON("Jap Patron", 500L),
    GOLDEN_KNIGHT("Golden Knight", 5_000L),
    ROYAL_GUARDIAN("Royal Guardian", 50_000L),
    ELEPHANT_LEGEND("Elephant Legend", 500_000L);

    companion object {
        fun fromLifetimeJap(totalJap: Long): SupporterRankTier = when {
            totalJap >= 500_000L -> ELEPHANT_LEGEND
            totalJap >= 50_000L -> ROYAL_GUARDIAN
            totalJap >= 5_000L -> GOLDEN_KNIGHT
            totalJap >= 500L -> JAP_PATRON
            else -> NEW_SUPPORTER
        }
    }
}

data class GiftCelebrationConfig(
    val dimOverlay: Boolean = false,
    val particleTheme: String = "gold_sparkle",
    val fireworks: Boolean = false,
    val champagne: Boolean = false,
    val confetti: Boolean = false,
    val elephantClubAward: Boolean = false
)

data class LiveGiftCatalogItem(
    val giftId: String,
    val name: String,
    val category: GiftCategory,
    val rarity: String,
    val priceJap: Long,
    val isFixedPrice: Boolean,
    val referenceIconUrl: String,
    val animationAssetKey: String,
    val soundAssetKey: String,
    val durationMs: Long,
    val celebrationType: GiftCelebrationType,
    val celebrationConfig: GiftCelebrationConfig = GiftCelebrationConfig(),
    val enabled: Boolean = true,
    val sortOrder: Int = 0
) {
    fun rawCostUnits(quantity: Int, verifiedDecimals: Int): BigInteger {
        require(quantity > 0) { "Gift quantity must be positive." }
        require(priceJap > 0L) { "Gift price must be positive." }
        require(verifiedDecimals in 0..18) { "Unsupported decimals: $verifiedDecimals" }
        val unitAmount = BigInteger.valueOf(priceJap)
            .multiply(BigInteger.valueOf(quantity.toLong()))
        return unitAmount.multiply(BigInteger.TEN.pow(verifiedDecimals))
    }

    fun formattedPrice(): String = "%,d JAP".format(priceJap)
}

data class LiveGiftSettings(
    val platformFeeBps: Int = 0,
    val commissionApproved: Boolean = false,
    val updatedByAdmin: String? = null
)

data class LiveGiftTransactionRecord(
    val id: String,
    val liveId: String,
    val senderUserId: String,
    val senderDisplayName: String,
    val creatorUserId: String,
    val creatorDisplayName: String,
    val senderSolanaAddress: String,
    val recipientSolanaAddress: String,
    val giftId: String,
    val giftName: String,
    val quantity: Int,
    val unitPriceJap: Long,
    val totalPriceJap: Long,
    val totalJapRaw: String,
    val decimals: Int,
    val platformFeeBps: Int,
    val platformFeeRaw: String,
    val creatorNetRaw: String,
    val mintOrContractAddress: String = WalletAssetRegistry.SOLANA_JAP_MINT,
    val transactionSignature: String?,
    val idempotencyKey: String,
    val status: GiftTransactionStatus,
    val failureReason: String? = null,
    val battleId: String? = null,
    val replayHighlight: Boolean = false,
    val createdAtEpochMs: Long = System.currentTimeMillis(),
    val confirmedAtEpochMs: Long? = null
)

data class LiveGiftDisplayEvent(
    val eventId: String,
    val liveId: String,
    val transactionId: String,
    val gift: LiveGiftCatalogItem,
    val quantity: Int,
    val totalPriceJap: Long,
    val senderUserId: String,
    val senderDisplayName: String,
    val creatorUserId: String,
    val creatorDisplayName: String,
    val transactionSignature: String,
    val streakCombo: Int = 1,
    val elephantClubAwarded: Boolean = false,
    val verifiedByBackend: Boolean = true,
    val receivedAtEpochMs: Long = System.currentTimeMillis()
)

data class GiftStreakState(
    val senderUserId: String,
    val giftId: String,
    val giftName: String,
    val comboCount: Int,
    val totalJapInStreak: Long,
    val expiresAtEpochMs: Long
)

data class LiveGiftGoal(
    val id: String,
    val liveId: String,
    val creatorUserId: String,
    val title: String,
    val goalType: String, // "JAP_TOTAL" or "GIFT_COUNT"
    val targetGiftId: String? = null,
    val targetAmount: Long,
    val currentAmount: Long = 0L,
    val status: String = "ACTIVE"
) {
    val progressFraction: Float
        get() = if (targetAmount <= 0L) 0f else (currentAmount.toFloat() / targetAmount.toFloat()).coerceIn(0f, 1f)
}

data class CreatorBattleState(
    val id: String,
    val liveId: String,
    val leftCreatorId: String,
    val leftCreatorName: String,
    val rightCreatorId: String,
    val rightCreatorName: String,
    val leftScoreJap: Long = 0L,
    val rightScoreJap: Long = 0L,
    val startsAtEpochMs: Long,
    val endsAtEpochMs: Long,
    val status: String = "ACTIVE"
)

data class SupporterLeaderboardEntry(
    val senderUserId: String,
    val senderDisplayName: String,
    val totalJap: Long,
    val giftCount: Int,
    val rank: SupporterRankTier,
    val isTopSupporter: Boolean = false
)

data class GiftMilestone(
    val id: String,
    val title: String,
    val thresholdJap: Long,
    val achieved: Boolean
)

data class ElephantClubBadge(
    val creatorUserId: String,
    val awardedBySenderId: String,
    val awardedBySenderName: String,
    val giftTransactionId: String,
    val awardedAtEpochMs: Long,
    val expiresAtEpochMs: Long
) {
    fun isActive(nowEpochMs: Long = System.currentTimeMillis()): Boolean = expiresAtEpochMs > nowEpochMs
}

data class CreatorGiftDashboardState(
    val creatorUserId: String,
    val totalConfirmedGifts: Int = 0,
    val totalGrossJap: Long = 0L,
    val totalCreatorNetJap: Long = 0L,
    val platformFeeBps: Int = 0,
    val commissionApproved: Boolean = false,
    val elephantClubBadge: ElephantClubBadge? = null,
    val topSupporters: List<SupporterLeaderboardEntry> = emptyList(),
    val milestones: List<GiftMilestone> = emptyList(),
    val recentConfirmedGifts: List<LiveGiftTransactionRecord> = emptyList(),
    val replayHighlights: List<LiveGiftTransactionRecord> = emptyList()
)

object LiveGiftCatalogDefaults {
    val initialItems: List<LiveGiftCatalogItem> = listOf(
        LiveGiftCatalogItem(
            giftId = "jap_blossom",
            name = "Jap Blossom",
            category = GiftCategory.STARTER,
            rarity = "Common",
            priceJap = 10L,
            isFixedPrice = true,
            referenceIconUrl = "https://twemoji.maxcdn.com/2/svg/1f338.svg",
            animationAssetKey = "anim_jap_blossom_3d",
            soundAssetKey = "sfx_blossom_chime",
            durationMs = 900L,
            celebrationType = GiftCelebrationType.NONE,
            celebrationConfig = GiftCelebrationConfig(particleTheme = "petals_gold"),
            sortOrder = 1
        ),
        LiveGiftCatalogItem(
            giftId = "golden_butterfly",
            name = "Golden Butterfly",
            category = GiftCategory.STARTER,
            rarity = "Common",
            priceJap = 50L,
            isFixedPrice = false,
            referenceIconUrl = "https://twemoji.maxcdn.com/2/svg/1f98b.svg",
            animationAssetKey = "anim_golden_butterfly_3d",
            soundAssetKey = "sfx_butterfly_flutter",
            durationMs = 1200L,
            celebrationType = GiftCelebrationType.NONE,
            celebrationConfig = GiftCelebrationConfig(particleTheme = "gold_sparkle"),
            sortOrder = 2
        ),
        LiveGiftCatalogItem(
            giftId = "creator_crown",
            name = "Creator Crown",
            category = GiftCategory.SIGNATURE,
            rarity = "Uncommon",
            priceJap = 100L,
            isFixedPrice = false,
            referenceIconUrl = "https://twemoji.maxcdn.com/2/svg/1f451.svg",
            animationAssetKey = "anim_creator_crown_3d",
            soundAssetKey = "sfx_royal_bell",
            durationMs = 1500L,
            celebrationType = GiftCelebrationType.SPARKLE_BURST,
            celebrationConfig = GiftCelebrationConfig(particleTheme = "crown_sparkles"),
            sortOrder = 3
        ),
        LiveGiftCatalogItem(
            giftId = "rhythm_drum",
            name = "Rhythm Drum",
            category = GiftCategory.SIGNATURE,
            rarity = "Uncommon",
            priceJap = 250L,
            isFixedPrice = false,
            referenceIconUrl = "https://twemoji.maxcdn.com/2/svg/1f941.svg",
            animationAssetKey = "anim_rhythm_drum_3d",
            soundAssetKey = "sfx_drum_beat",
            durationMs = 2000L,
            celebrationType = GiftCelebrationType.SPARKLE_BURST,
            celebrationConfig = GiftCelebrationConfig(particleTheme = "pulse_rings"),
            sortOrder = 4
        ),
        LiveGiftCatalogItem(
            giftId = "phoenix_flame",
            name = "Phoenix Flame",
            category = GiftCategory.SIGNATURE,
            rarity = "Rare",
            priceJap = 500L,
            isFixedPrice = false,
            referenceIconUrl = "https://twemoji.maxcdn.com/2/svg/1f525.svg",
            animationAssetKey = "anim_phoenix_flame_3d",
            soundAssetKey = "sfx_phoenix_whoosh",
            durationMs = 2500L,
            celebrationType = GiftCelebrationType.FLAME_BURST,
            celebrationConfig = GiftCelebrationConfig(particleTheme = "phoenix_embers"),
            sortOrder = 5
        ),
        LiveGiftCatalogItem(
            giftId = "heart_of_jap",
            name = "Heart of Jap",
            category = GiftCategory.SIGNATURE,
            rarity = "Rare",
            priceJap = 1_000L,
            isFixedPrice = false,
            referenceIconUrl = "https://twemoji.maxcdn.com/2/svg/2764-fe0f.svg",
            animationAssetKey = "anim_heart_of_jap_3d",
            soundAssetKey = "sfx_heart_harmony",
            durationMs = 3000L,
            celebrationType = GiftCelebrationType.SPARKLE_BURST,
            celebrationConfig = GiftCelebrationConfig(particleTheme = "ruby_gold_hearts"),
            sortOrder = 6
        ),
        LiveGiftCatalogItem(
            giftId = "royal_lion",
            name = "Royal Lion",
            category = GiftCategory.ROYAL,
            rarity = "Epic",
            priceJap = 2_500L,
            isFixedPrice = false,
            referenceIconUrl = "https://twemoji.maxcdn.com/2/svg/1f981.svg",
            animationAssetKey = "anim_royal_lion_3d",
            soundAssetKey = "sfx_lion_roar",
            durationMs = 3500L,
            celebrationType = GiftCelebrationType.GOLDEN_SHOCKWAVE,
            celebrationConfig = GiftCelebrationConfig(particleTheme = "golden_shockwave"),
            sortOrder = 7
        ),
        LiveGiftCatalogItem(
            giftId = "japx_rocket",
            name = "JapX Rocket",
            category = GiftCategory.ROYAL,
            rarity = "Epic",
            priceJap = 5_000L,
            isFixedPrice = false,
            referenceIconUrl = "https://twemoji.maxcdn.com/2/svg/1f680.svg",
            animationAssetKey = "anim_japx_rocket_3d",
            soundAssetKey = "sfx_rocket_launch",
            durationMs = 4000L,
            celebrationType = GiftCelebrationType.ROCKET_LAUNCH,
            celebrationConfig = GiftCelebrationConfig(particleTheme = "rocket_exhaust", fireworks = true),
            sortOrder = 8
        ),
        LiveGiftCatalogItem(
            giftId = "ocean_voyager",
            name = "Ocean Voyager",
            category = GiftCategory.ROYAL,
            rarity = "Epic",
            priceJap = 10_000L,
            isFixedPrice = false,
            referenceIconUrl = "https://twemoji.maxcdn.com/2/svg/26f5.svg",
            animationAssetKey = "anim_ocean_voyager_3d",
            soundAssetKey = "sfx_ocean_horn",
            durationMs = 5000L,
            celebrationType = GiftCelebrationType.SKY_LIGHT_BURST,
            celebrationConfig = GiftCelebrationConfig(particleTheme = "ocean_spray_gold"),
            sortOrder = 9
        ),
        LiveGiftCatalogItem(
            giftId = "treasure_drop",
            name = "Treasure Drop",
            category = GiftCategory.ROYAL,
            rarity = "Epic",
            priceJap = 15_000L,
            isFixedPrice = false,
            referenceIconUrl = "https://twemoji.maxcdn.com/2/svg/1f4b0.svg",
            animationAssetKey = "anim_treasure_drop_3d",
            soundAssetKey = "sfx_treasure_coins",
            durationMs = 5500L,
            celebrationType = GiftCelebrationType.COIN_SHOWER,
            celebrationConfig = GiftCelebrationConfig(particleTheme = "jap_coin_shower", confetti = true),
            sortOrder = 10
        ),
        LiveGiftCatalogItem(
            giftId = "sky_emperor",
            name = "Sky Emperor",
            category = GiftCategory.MYTHIC,
            rarity = "Mythic",
            priceJap = 25_000L,
            isFixedPrice = false,
            referenceIconUrl = "https://twemoji.maxcdn.com/2/svg/1f985.svg",
            animationAssetKey = "anim_sky_emperor_3d",
            soundAssetKey = "sfx_eagle_cry",
            durationMs = 6000L,
            celebrationType = GiftCelebrationType.SKY_LIGHT_BURST,
            celebrationConfig = GiftCelebrationConfig(particleTheme = "sky_rays", fireworks = true),
            sortOrder = 11
        ),
        LiveGiftCatalogItem(
            giftId = "dragon_spirit",
            name = "Dragon Spirit",
            category = GiftCategory.MYTHIC,
            rarity = "Mythic",
            priceJap = 50_000L,
            isFixedPrice = false,
            referenceIconUrl = "https://twemoji.maxcdn.com/2/svg/1f409.svg",
            animationAssetKey = "anim_dragon_spirit_3d",
            soundAssetKey = "sfx_dragon_roar",
            durationMs = 7000L,
            celebrationType = GiftCelebrationType.DRAGON_FIRE,
            celebrationConfig = GiftCelebrationConfig(
                dimOverlay = true,
                particleTheme = "dragon_fire_sparks",
                fireworks = true
            ),
            sortOrder = 12
        ),
        LiveGiftCatalogItem(
            giftId = "tree_of_life",
            name = "Tree of Life",
            category = GiftCategory.MYTHIC,
            rarity = "Mythic",
            priceJap = 75_000L,
            isFixedPrice = false,
            referenceIconUrl = "https://twemoji.maxcdn.com/2/svg/1f333.svg",
            animationAssetKey = "anim_tree_of_life_3d",
            soundAssetKey = "sfx_tree_orchestral",
            durationMs = 8000L,
            celebrationType = GiftCelebrationType.GOLDEN_SHOCKWAVE,
            celebrationConfig = GiftCelebrationConfig(
                dimOverlay = true,
                particleTheme = "emerald_gold_leaves",
                fireworks = true,
                confetti = true
            ),
            sortOrder = 13
        ),
        LiveGiftCatalogItem(
            giftId = "galaxy_throne",
            name = "Galaxy Throne",
            category = GiftCategory.LEGENDARY,
            rarity = "Legendary",
            priceJap = 100_000L,
            isFixedPrice = false,
            referenceIconUrl = "https://twemoji.maxcdn.com/2/svg/1f30c.svg",
            animationAssetKey = "anim_galaxy_throne_3d",
            soundAssetKey = "sfx_galaxy_impact",
            durationMs = 9000L,
            celebrationType = GiftCelebrationType.COSMIC_PORTAL,
            celebrationConfig = GiftCelebrationConfig(
                dimOverlay = true,
                particleTheme = "cosmic_stardust",
                fireworks = true,
                confetti = true
            ),
            sortOrder = 14
        ),
        LiveGiftCatalogItem(
            giftId = "great_elephant",
            name = "THE GREAT ELEPHANT",
            category = GiftCategory.LEGENDARY,
            rarity = "Grand Sovereign",
            priceJap = 500_000L,
            isFixedPrice = true,
            referenceIconUrl = "https://twemoji.maxcdn.com/2/svg/1f418.svg",
            animationAssetKey = "anim_great_elephant_3d",
            soundAssetKey = "sfx_great_elephant_fanfare",
            durationMs = 13500L,
            celebrationType = GiftCelebrationType.GREAT_ELEPHANT_EXTRAVAGANZA,
            celebrationConfig = GiftCelebrationConfig(
                dimOverlay = true,
                particleTheme = "elephant_golden_burst",
                fireworks = true,
                champagne = true,
                confetti = true,
                elephantClubAward = true
            ),
            sortOrder = 15
        )
    )
}
