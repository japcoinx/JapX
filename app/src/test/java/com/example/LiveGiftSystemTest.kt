package com.example

import com.example.core.data.CreatorWalletAddresses
import com.example.core.network.BlockchainNetwork
import com.example.core.network.LiveGiftTransactionDto
import com.example.core.network.RawTransactionBuilder
import com.example.core.network.RecordTipRequest
import com.example.core.network.SolanaMintInfo
import com.example.core.network.SolanaTransferPlan
import com.example.core.network.TipTransactionDto
import com.example.core.network.VerifiedRealtimeGiftEventDto
import com.example.features.livestream.gifts.GiftCelebrationType
import com.example.features.livestream.gifts.GiftTransactionStatus
import com.example.features.livestream.gifts.LiveGiftCatalogDefaults
import com.example.features.livestream.gifts.LiveGiftSoundEngine
import com.example.features.livestream.gifts.LiveGiftStore
import com.example.features.livestream.gifts.LiveGiftTransactionRecord
import com.example.features.livestream.gifts.SupporterRankTier
import com.example.features.wallet.data.AssetBalanceState
import com.example.features.wallet.data.AssetSyncStatus
import com.example.features.wallet.data.ConfirmedTransferResult
import com.example.features.wallet.data.WalletAssetRegistry
import com.example.features.wallet.data.WalletTokenConfig
import com.example.features.wallet.data.WalletUiState
import com.example.services.tipping.LiveGiftService
import com.example.services.tipping.TippingGateway
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.math.BigInteger

class LiveGiftSystemTest {

    private val viewerSolana = "9xQeWvG816bUx9EPjHmaT23yvVM2ZWbrrpZb9PusVFin"
    private val creatorSolana = "2xNweLHLqrbx44v7d1x8z9o3qX6v2c7a4B5k9d2E7mP4"
    private val fakeSig = "5eykt4UsFv8P8NJdTREpY1vzqKqZKvdpKuc147dw2N9d5eykt4UsFv8P8NJdTREpY1vzqKqZKvdpKuc147"

    @Before
    fun resetStore() {
        LiveGiftStore.clearInMemoryForTests()
        LiveGiftStore.setSoundMuted(false)
    }

    @Test
    fun `gift catalog defines all 15 gifts with fixed Blossom 10 and Elephant 500000 and escalating durations`() {
        val items = LiveGiftCatalogDefaults.initialItems
        assertEquals(15, items.size)

        val blossom = items.first { it.giftId == "jap_blossom" }
        val elephant = items.first { it.giftId == "great_elephant" }
        assertEquals(10L, blossom.priceJap)
        assertTrue(blossom.isFixedPrice)
        assertEquals(500_000L, elephant.priceJap)
        assertTrue(elephant.isFixedPrice)
        assertEquals(GiftCelebrationType.GREAT_ELEPHANT_EXTRAVAGANZA, elephant.celebrationType)
        assertTrue(elephant.durationMs in 12_000L..15_000L)

        // Durations strictly escalate from Blossom to Great Elephant
        for (i in 1 until items.size) {
            assertTrue(
                "${items[i].giftId} should outlast or equal ${items[i - 1].giftId}",
                items[i].durationMs > items[i - 1].durationMs
            )
        }
    }

    @Test
    fun `JAP raw cost conversion uses verified mint decimals and never confuses JAP with lamports`() {
        val elephant = LiveGiftCatalogDefaults.initialItems.first { it.giftId == "great_elephant" }
        // 500,000 JAP at 6 decimals = 500,000 * 10^6 = 500,000,000,000
        assertEquals(BigInteger("500000000000"), elephant.rawCostUnits(quantity = 1, verifiedDecimals = 6))
        // 500,000 JAP at 9 decimals = 500,000 * 10^9 = 500,000,000,000,000
        assertEquals(BigInteger("500000000000000"), elephant.rawCostUnits(quantity = 1, verifiedDecimals = 9))

        val crown = LiveGiftCatalogDefaults.initialItems.first { it.giftId == "creator_crown" }
        assertEquals(BigInteger("300000000"), crown.rawCostUnits(quantity = 3, verifiedDecimals = 6))
    }

    @Test
    fun `LiveGiftService rejects non-Solana-JAP tokens, insufficient balances, and unconfirmed signing`() = runTest {
        val gateway = MockGiftGateway(
            solJapRaw = BigInteger("100000000"), // 100.000000 JAP
            solLamports = 5_000_000L
        )
        val service = LiveGiftService(gateway)
        val blossom = LiveGiftCatalogDefaults.initialItems.first { it.giftId == "jap_blossom" }
        val phoenix = LiveGiftCatalogDefaults.initialItems.first { it.giftId == "phoenix_flame" } // 500 JAP

        // Reject USDC, ETH JAP, SOL, and wrong mint
        for (forbidden in listOf(
            WalletAssetRegistry.SOLANA_USDC,
            WalletAssetRegistry.ETHEREUM_JAP,
            WalletAssetRegistry.SOLANA_NATIVE,
            WalletAssetRegistry.POLYGON_JAP
        )) {
            val res = service.prepareGiftPurchase(
                liveId = "live_1",
                gift = blossom,
                quantity = 1,
                creatorUserId = "creator_1",
                creatorDisplayName = "Creator",
                creatorSolanaAddress = creatorSolana,
                senderUserId = "viewer_1",
                senderDisplayName = "Viewer",
                selectedAsset = forbidden
            )
            assertTrue("Expected ${forbidden.id} rejection", res.isFailure)
        }

        // Insufficient JAP balance (100 < 500)
        val lowBal = service.prepareGiftPurchase(
            liveId = "live_1",
            gift = phoenix,
            quantity = 1,
            creatorUserId = "creator_1",
            creatorDisplayName = "Creator",
            creatorSolanaAddress = creatorSolana,
            senderUserId = "viewer_1",
            senderDisplayName = "Viewer"
        )
        assertTrue(lowBal.isFailure)
        assertTrue(lowBal.exceptionOrNull()!!.message!!.contains("Insufficient Solana \$JAP"))

        // Valid quote succeeds & requires explicit user confirmation before Turnkey signing
        val quote = service.prepareGiftPurchase(
            liveId = "live_1",
            gift = blossom,
            quantity = 2,
            creatorUserId = "creator_1",
            creatorDisplayName = "Creator",
            creatorSolanaAddress = creatorSolana,
            senderUserId = "viewer_1",
            senderDisplayName = "Viewer"
        ).getOrThrow()
        assertEquals(20L, quote.totalPriceJap)
        assertEquals(BigInteger("20000000"), quote.totalJapRaw)

        // Without explicit confirmation, Turnkey wallet signing MUST NOT fire
        val unconfirmed = service.confirmAndSendGift(quote, userConfirmedExplicitly = false)
        assertTrue(unconfirmed.isFailure)
        assertEquals(0, gateway.signCalls)

        // With explicit confirmation, executes Turnkey signing & records confirmed transaction
        val executed = service.confirmAndSendGift(quote, userConfirmedExplicitly = true).getOrThrow()
        assertEquals(1, gateway.signCalls)
        assertEquals(GiftTransactionStatus.CONFIRMED, executed.transaction.status)
        assertEquals(1, LiveGiftStore.confirmedTransactions.value.size)
        assertEquals(1, LiveGiftStore.animationQueue.value.size)
    }

    @Test
    fun `LiveGiftStore updates streaks, goals, battles, supporter ranks, Elephant Club, and admin price guards`() = runTest {
        val blossom = LiveGiftCatalogDefaults.initialItems.first { it.giftId == "jap_blossom" }
        val elephant = LiveGiftCatalogDefaults.initialItems.first { it.giftId == "great_elephant" }

        LiveGiftStore.createGoal(
            liveId = "live_g",
            creatorUserId = "creator_a",
            title = "Elephant Target",
            goalType = "JAP_TOTAL",
            targetAmount = 500_000L
        )
        val battle = LiveGiftStore.startBattle(
            liveId = "live_g",
            leftCreatorId = "creator_a",
            leftCreatorName = "Creator A",
            rightCreatorId = "creator_b",
            rightCreatorName = "Creator B"
        ).getOrThrow()

        val tx1 = LiveGiftTransactionRecord(
            id = "tx_1",
            liveId = "live_g",
            senderUserId = "fan_1",
            senderDisplayName = "FanOne",
            creatorUserId = "creator_a",
            creatorDisplayName = "Creator A",
            senderSolanaAddress = viewerSolana,
            recipientSolanaAddress = creatorSolana,
            giftId = blossom.giftId,
            giftName = blossom.name,
            quantity = 3,
            unitPriceJap = 10L,
            totalPriceJap = 30L,
            totalJapRaw = "30000000",
            decimals = 6,
            platformFeeBps = 0,
            platformFeeRaw = "0",
            creatorNetRaw = "30000000",
            transactionSignature = fakeSig,
            idempotencyKey = "idem_1",
            status = GiftTransactionStatus.CONFIRMED,
            battleId = battle.id
        )
        LiveGiftStore.recordConfirmedGift(tx1, blossom)
        // Replay same signature must be ignored (no double credit)
        LiveGiftStore.recordConfirmedGift(tx1.copy(id = "tx_dup", idempotencyKey = "idem_dup"), blossom)

        assertEquals(1, LiveGiftStore.confirmedTransactions.value.size)
        assertEquals(3, LiveGiftStore.activeStreak.value?.comboCount)
        assertEquals(30L, LiveGiftStore.goals.value.first().currentAmount)
        assertEquals(30L, LiveGiftStore.activeBattle.value?.leftScoreJap)

        // Elephant unlocks Elephant Club badge & Legend supporter tier & completes goal
        val eleTx = tx1.copy(
            id = "tx_ele",
            giftId = elephant.giftId,
            giftName = elephant.name,
            quantity = 1,
            unitPriceJap = 500_000L,
            totalPriceJap = 500_000L,
            totalJapRaw = "500000000000",
            transactionSignature = fakeSig + "9",
            idempotencyKey = "idem_ele",
            replayHighlight = true
        )
        LiveGiftStore.recordConfirmedGift(eleTx, elephant)

        assertNotNull(LiveGiftStore.elephantClubBadges.value["creator_a"])
        assertEquals("COMPLETED", LiveGiftStore.goals.value.first().status)
        val board = LiveGiftStore.getLeaderboardForLive("live_g")
        assertEquals(SupporterRankTier.ELEPHANT_LEGEND, board.first().rank)
        assertTrue(board.first().isTopSupporter)

        // Fixed prices rejected on admin update, editable price accepted
        assertTrue(LiveGiftStore.updateAdminCatalogPrice("jap_blossom", 99L).isFailure)
        assertTrue(LiveGiftStore.updateAdminCatalogPrice("great_elephant", 999L).isFailure)
        assertEquals(77L, LiveGiftStore.updateAdminCatalogPrice("golden_butterfly", 77L).getOrThrow().priceJap)
    }

    @Test
    fun `Sound engine synthesizes non-empty distinctive PCM waves for all 15 gifts and toggles mute`() {
        for (gift in LiveGiftCatalogDefaults.initialItems) {
            val pcm = LiveGiftSoundEngine.synthesizePcm(gift.soundAssetKey)
            assertTrue("Expected PCM samples for ${gift.soundAssetKey}", pcm.size > 5_000)
            assertTrue("Expected non-silent waveform for ${gift.soundAssetKey}", pcm.any { it.toInt() != 0 })
        }
        assertFalse(LiveGiftSoundEngine.isMuted.value)
        assertTrue(LiveGiftSoundEngine.toggleMute())
        assertTrue(LiveGiftSoundEngine.isMuted.value)
        assertFalse(LiveGiftSoundEngine.toggleMute())
    }

    @Test
    fun `Realtime ingestion rejects unsigned events, deduplicates replays, prioritizes Great Elephant, and reconciles missed gifts on reconnect`() = runTest {
        val blossom = LiveGiftCatalogDefaults.initialItems.first { it.giftId == "jap_blossom" }
        val butterfly = LiveGiftCatalogDefaults.initialItems.first { it.giftId == "golden_butterfly" }
        val elephant = LiveGiftCatalogDefaults.initialItems.first { it.giftId == "great_elephant" }

        // 1. Unsigned / unverified realtime event MUST fail and NOT trigger animation or credit
        val forged = VerifiedRealtimeGiftEventDto(
            eventId = "evt_forged",
            liveId = "live_rt",
            transactionId = "tx_forged",
            giftId = "great_elephant",
            giftName = "THE GREAT ELEPHANT",
            quantity = 1,
            totalPriceJap = 500_000L,
            senderUserId = "attacker",
            senderDisplayName = "Attacker",
            creatorUserId = "creator_rt",
            creatorDisplayName = "CreatorRT",
            transactionSignature = fakeSig,
            serverSignature = ""
        )
        assertTrue(LiveGiftStore.ingestVerifiedRealtimeEvent(forged).isFailure)
        assertEquals(0, LiveGiftStore.confirmedTransactions.value.size)
        assertEquals(0, LiveGiftStore.animationQueue.value.size)

        // 2. Simultaneous gifts + Great Elephant priority placement behind active head
        val evt1 = VerifiedRealtimeGiftEventDto(
            eventId = "evt_rt_1",
            liveId = "live_rt",
            transactionId = "tx_rt_1",
            giftId = blossom.giftId,
            giftName = blossom.name,
            quantity = 1,
            totalPriceJap = 10L,
            senderUserId = "fan_a",
            senderDisplayName = "FanA",
            creatorUserId = "creator_rt",
            creatorDisplayName = "CreatorRT",
            transactionSignature = fakeSig,
            serverSignature = "hmac_verified_1"
        )
        val evt2 = evt1.copy(
            eventId = "evt_rt_2",
            transactionId = "tx_rt_2",
            giftId = butterfly.giftId,
            giftName = butterfly.name,
            totalPriceJap = 50L,
            senderUserId = "fan_b",
            senderDisplayName = "FanB",
            transactionSignature = fakeSig + "2",
            serverSignature = "hmac_verified_2"
        )
        val evtEle = evt1.copy(
            eventId = "evt_rt_ele",
            transactionId = "tx_rt_ele",
            giftId = elephant.giftId,
            giftName = elephant.name,
            totalPriceJap = 500_000L,
            senderUserId = "whale_c",
            senderDisplayName = "WhaleC",
            elephantClubAwarded = true,
            transactionSignature = fakeSig + "3",
            serverSignature = "hmac_verified_3"
        )

        assertTrue(LiveGiftStore.ingestVerifiedRealtimeEvent(evt1).getOrThrow())
        assertTrue(LiveGiftStore.ingestVerifiedRealtimeEvent(evt2).getOrThrow())
        assertTrue(LiveGiftStore.ingestVerifiedRealtimeEvent(evtEle).getOrThrow())

        // Duplicate event ID or signature suppressed cleanly
        assertFalse(LiveGiftStore.ingestVerifiedRealtimeEvent(evtEle).getOrThrow())

        // Head stays evt1, Great Elephant is prioritized ahead of evt2
        val queueIds = LiveGiftStore.animationQueue.value.map { it.eventId }
        assertEquals(listOf("evt_tx_rt_1", "evt_tx_rt_ele", "evt_tx_rt_2"), queueIds)

        // 3. Network-loss reconciliation merges missed confirmed gifts once, ignores pending/failed/duplicates
        val missedConfirmed = LiveGiftTransactionDto(
            id = "tx_missed_1",
            liveId = "live_rt",
            senderUserId = "fan_offline",
            senderDisplayName = "OfflineFan",
            creatorUserId = "creator_rt",
            creatorDisplayName = "CreatorRT",
            giftId = "creator_crown",
            giftName = "Creator Crown",
            quantity = 1,
            unitPriceJap = 100L,
            totalPriceJap = 100L,
            totalJapRaw = "100000000",
            decimals = 6,
            platformFeeBps = 0,
            platformFeeRaw = "0",
            creatorNetRaw = "100000000",
            transactionSignature = fakeSig + "99",
            idempotencyKey = "idem_missed_1",
            status = "CONFIRMED"
        )
        val pendingShouldIgnore = missedConfirmed.copy(
            id = "tx_pending_ignore",
            transactionSignature = fakeSig + "88",
            status = "PENDING"
        )
        val alreadySeen = missedConfirmed.copy(
            id = "tx_rt_1",
            transactionSignature = fakeSig
        )
        val mergedCount = LiveGiftStore.reconcileCloudGifts(listOf(alreadySeen, pendingShouldIgnore, missedConfirmed))
        assertEquals(1, mergedCount)
        assertEquals(4, LiveGiftStore.confirmedTransactions.value.size)

        // 4. Financial integrity on dashboard: default 0 bps -> 100% creator credit; approved 500 bps -> 95%
        val dashZeroFee = LiveGiftStore.getCreatorDashboard("creator_rt")
        assertEquals(0, dashZeroFee.platformFeeBps)
        assertEquals(500_160L, dashZeroFee.totalGrossJap)
        assertEquals(500_160L, dashZeroFee.totalCreatorNetJap)

        LiveGiftStore.updateCommissionSettings(platformFeeBps = 500, commissionApproved = true, adminUserId = "admin_test")
        val dashSplit = LiveGiftStore.getCreatorDashboard("creator_rt")
        assertEquals(500, dashSplit.platformFeeBps)
        assertTrue(dashSplit.commissionApproved)
        val expectedPerTxNet =
            (500_000L - (500_000L * 500L) / 10_000L) +
                (100L - (100L * 500L) / 10_000L) +
                (50L - (50L * 500L) / 10_000L) +
                (10L - (10L * 500L) / 10_000L)
        assertEquals(expectedPerTxNet, dashSplit.totalCreatorNetJap)
    }

    private inner class MockGiftGateway(
        private val solJapRaw: BigInteger,
        private val solLamports: Long
    ) : TippingGateway {
        var signCalls = 0
        private val state = WalletUiState(
            isAuthenticated = true,
            userEmail = "viewer@japx.io",
            solanaAddress = viewerSolana,
            assetStates = mapOf(
                WalletAssetRegistry.SOLANA_JAP.id to AssetBalanceState(
                    assetId = WalletAssetRegistry.SOLANA_JAP.id,
                    rawBalance = solJapRaw,
                    decimals = 6,
                    formattedBalance = WalletAssetRegistry.formatTokenBalance(solJapRaw, 6),
                    status = AssetSyncStatus.LOADED,
                    tokenProgramId = WalletAssetRegistry.SOLANA_TOKEN_PROGRAM_ID,
                    isMintVerified = true
                )
            )
        )

        override fun currentWalletState(): WalletUiState = state
        override suspend fun refreshBalances() = Unit
        override suspend fun fetchFreshSpendableBalance(asset: WalletTokenConfig): Result<AssetBalanceState> {
            val item = state.assetState(asset.id)
                ?: return Result.failure(IllegalStateException("Missing asset ${asset.id}"))
            return Result.success(item)
        }

        override suspend fun verifySolanaMint(mintAddress: String): SolanaMintInfo = SolanaMintInfo(
            mintAddress = mintAddress,
            tokenProgramId = WalletAssetRegistry.SOLANA_TOKEN_PROGRAM_ID,
            isToken2022 = false,
            decimals = 6,
            supplyRaw = BigInteger("1000000000000"),
            isInitialized = true,
            isVerified = true
        )

        override suspend fun prepareSolanaTokenTransferPlan(
            senderOwner: String,
            recipientOwner: String,
            mintAddress: String,
            rawAmount: BigInteger?
        ): SolanaTransferPlan = SolanaTransferPlan(
            mintInfo = verifySolanaMint(mintAddress),
            senderOwner = senderOwner,
            sourceTokenAccount = RawTransactionBuilder.deriveAssociatedTokenAddress(senderOwner, mintAddress),
            senderTokenRawBalance = solJapRaw,
            senderSolLamports = solLamports,
            recipientOwner = recipientOwner,
            recipientAta = RawTransactionBuilder.deriveAssociatedTokenAddress(recipientOwner, mintAddress),
            needsAtaCreation = false,
            estimatedNetworkFeeLamports = 5_000L,
            ataCreationRentLamports = 0L
        )

        override suspend fun resolveCreatorWallets(
            creatorUserIdOrHandle: String,
            fallbackSolanaAddress: String?
        ): CreatorWalletAddresses = CreatorWalletAddresses(solanaAddress = creatorSolana)

        override suspend fun sendAssetTransferExact(
            asset: WalletTokenConfig,
            toAddress: String,
            rawAmount: BigInteger
        ): Result<ConfirmedTransferResult> {
            signCalls += 1
            return Result.success(
                ConfirmedTransferResult(
                    signatureOrHash = fakeSig,
                    network = BlockchainNetwork.SOLANA,
                    assetId = asset.id,
                    symbol = asset.symbol,
                    rawAmount = rawAmount,
                    decimals = 6,
                    mintOrContractAddress = WalletAssetRegistry.SOLANA_JAP_MINT,
                    confirmationStatus = "confirmed"
                )
            )
        }

        override suspend fun recordLivestreamTip(liveId: String, request: RecordTipRequest): Result<TipTransactionDto> =
            Result.failure(UnsupportedOperationException())

        override suspend fun recordPostTip(postId: String, request: RecordTipRequest): Result<TipTransactionDto> =
            Result.failure(UnsupportedOperationException())
    }
}
