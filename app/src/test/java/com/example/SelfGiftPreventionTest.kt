package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.core.data.CreatorWalletAddresses
import com.example.core.network.BlockchainNetwork
import com.example.core.network.LiveGiftIntentResponseDto
import com.example.core.network.RawTransactionBuilder
import com.example.core.network.RecordTipRequest
import com.example.core.network.SolanaMintInfo
import com.example.core.network.SolanaTransferPlan
import com.example.core.network.TipTransactionDto
import com.example.features.livestream.gifts.GiftTransactionStatus
import com.example.features.livestream.gifts.LiveGiftCatalogDefaults
import com.example.features.livestream.gifts.LiveGiftStore
import com.example.features.livestream.gifts.LiveGiftTransactionRecord
import com.example.features.livestream.gifts.ui.LiveGiftSheetContent
import com.example.features.wallet.data.AssetBalanceState
import com.example.features.wallet.data.AssetSyncStatus
import com.example.features.wallet.data.ConfirmedTransferResult
import com.example.features.wallet.data.WalletAssetRegistry
import com.example.features.wallet.data.WalletTokenConfig
import com.example.features.wallet.data.WalletUiState
import com.example.services.tipping.LiveGiftService
import com.example.services.tipping.LiveTipService
import com.example.services.tipping.SELF_GIFT_NOT_ALLOWED_CODE
import com.example.services.tipping.SelfGiftNotAllowedException
import com.example.services.tipping.TippingGateway
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.math.BigInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SelfGiftPreventionTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val walletA = "9xQeWvG816bUx9EPjHmaT23yvVM2ZWbrrpZb9PusVFin"
    private val walletB = "2xNweLHLqrbx44v7d1x8z9o3qX6v2c7a4B5k9d2E7mP4"
    private val walletC = "7AyX49YBLEBT8YQ4YgpfrzcXyUCaevwSnYEvDTUjhzCK"
    private val fakeSig = "5eykt4UsFv8P8NJdTREpY1vzqKqZKvdpKuc147dw2N9d5eykt4UsFv8P8NJdTREpY1vzqKqZKvdpKuc147"

    @Before
    fun setup() {
        LiveGiftStore.clearInMemoryForTests()
    }

    @Test
    fun `rejects gifting own account, own wallet, linked wallet, and session alias before Turnkey signing`() = runTest {
        val gateway = SelfGiftFakeGateway(senderSolana = walletA, creatorSolana = walletB)
        val blossom = LiveGiftCatalogDefaults.initialItems.first { it.giftId == "jap_blossom" }

        val service = LiveGiftService(
            gateway = gateway,
            authenticatedAliasesProvider = { setOf("alice_auth", "alice@japx.app") },
            boundWalletsProvider = { setOf(walletA, walletC) },
            isCloudActiveProvider = { false }
        )

        // 1. Same account ID
        val sameUser = service.prepareGiftPurchase(
            liveId = "live_self_1",
            gift = blossom,
            quantity = 1,
            creatorUserId = "creator_1",
            creatorDisplayName = "Creator One",
            creatorSolanaAddress = walletB,
            senderUserId = "creator_1",
            senderDisplayName = "Creator One"
        )
        assertTrue(sameUser.isFailure)
        assertTrue(sameUser.exceptionOrNull() is SelfGiftNotAllowedException)

        // 2. Spoofed senderUserId matching authenticated session alias
        val sessionAliasMatch = service.prepareGiftPurchase(
            liveId = "live_self_2",
            gift = blossom,
            quantity = 1,
            creatorUserId = "@alice_auth",
            creatorDisplayName = "Alice",
            creatorSolanaAddress = walletB,
            senderUserId = "forged_viewer",
            senderDisplayName = "Viewer"
        )
        assertTrue(sessionAliasMatch.isFailure)
        assertTrue(sessionAliasMatch.exceptionOrNull() is SelfGiftNotAllowedException)

        // 3. Same Solana wallet across different usernames
        val sameWallet = service.prepareGiftPurchase(
            liveId = "live_self_3",
            gift = blossom,
            quantity = 1,
            creatorUserId = "other_creator",
            creatorDisplayName = "Other",
            creatorSolanaAddress = walletA,
            senderUserId = "distinct_sender",
            senderDisplayName = "Sender"
        )
        assertTrue(sameWallet.isFailure)
        assertTrue(sameWallet.exceptionOrNull() is SelfGiftNotAllowedException)

        // 4. Secondary linked wallet (walletC)
        val linkedWallet = service.prepareGiftPurchase(
            liveId = "live_self_4",
            gift = blossom,
            quantity = 1,
            creatorUserId = "other_creator",
            creatorDisplayName = "Other",
            creatorSolanaAddress = walletC,
            senderUserId = "distinct_sender",
            senderDisplayName = "Sender"
        )
        assertTrue(linkedWallet.isFailure)
        assertTrue(linkedWallet.exceptionOrNull() is SelfGiftNotAllowedException)
        assertEquals(0, gateway.signCalls)

        // 5. Distinct sender + distinct creator + distinct wallet succeeds
        val validQuote = service.prepareGiftPurchase(
            liveId = "live_valid_1",
            gift = blossom,
            quantity = 1,
            creatorUserId = "bob_creator",
            creatorDisplayName = "Bob",
            creatorSolanaAddress = walletB,
            senderUserId = "viewer_dan",
            senderDisplayName = "Dan"
        ).getOrThrow()
        val result = service.confirmAndSendGift(validQuote, userConfirmedExplicitly = true).getOrThrow()
        assertEquals(1, gateway.signCalls)
        assertEquals(GiftTransactionStatus.CONFIRMED, result.transaction.status)
    }

    @Test
    fun `backend HTTP 403 SELF_GIFT_NOT_ALLOWED intent rejection aborts before Turnkey signing`() = runTest {
        val gateway = SelfGiftFakeGateway(senderSolana = walletA, creatorSolana = walletB)
        val blossom = LiveGiftCatalogDefaults.initialItems.first { it.giftId == "jap_blossom" }

        val service = LiveGiftService(
            gateway = gateway,
            authenticatedAliasesProvider = { setOf("viewer_dan") },
            boundWalletsProvider = { setOf(walletA) },
            isCloudActiveProvider = { true },
            cloudIntentCreator = { _, _ ->
                throw IllegalStateException(
                    "Create live gift intent failed (403): {\"code\":\"SELF_GIFT_NOT_ALLOWED\",\"message\":\"Linked wallet belongs to recipient creator.\"}"
                )
            }
        )

        val quote = service.prepareGiftPurchase(
            liveId = "live_server_reject",
            gift = blossom,
            quantity = 1,
            creatorUserId = "bob_creator",
            creatorDisplayName = "Bob",
            creatorSolanaAddress = walletB,
            senderUserId = "viewer_dan",
            senderDisplayName = "Dan"
        ).getOrThrow()

        val result = service.confirmAndSendGift(quote, userConfirmedExplicitly = true)
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is SelfGiftNotAllowedException)
        assertTrue(result.exceptionOrNull()!!.message!!.contains(SELF_GIFT_NOT_ALLOWED_CODE))
        assertEquals(0, gateway.signCalls)
        assertEquals(0, LiveGiftStore.confirmedTransactions.value.size)
    }

    @Test
    fun `backend HTTP 403 SELF_GIFT_NOT_ALLOWED at confirm endpoint aborts local LiveGiftStore mutation`() = runTest {
        val gateway = SelfGiftFakeGateway(senderSolana = walletA, creatorSolana = walletB)
        val blossom = LiveGiftCatalogDefaults.initialItems.first { it.giftId == "jap_blossom" }

        val service = LiveGiftService(
            gateway = gateway,
            authenticatedAliasesProvider = { setOf("viewer_dan") },
            boundWalletsProvider = { setOf(walletA) },
            isCloudActiveProvider = { true },
            cloudIntentCreator = { _, _ ->
                LiveGiftIntentResponseDto()
            },
            cloudGiftConfirmer = { _, _ ->
                throw IllegalStateException(
                    "Confirm live gift failed (403): {\"code\":\"SELF_GIFT_NOT_ALLOWED\",\"message\":\"Stale intent blocked at confirm.\"}"
                )
            }
        )

        val quote = service.prepareGiftPurchase(
            liveId = "live_confirm_reject",
            gift = blossom,
            quantity = 1,
            creatorUserId = "bob_creator",
            creatorDisplayName = "Bob",
            creatorSolanaAddress = walletB,
            senderUserId = "viewer_dan",
            senderDisplayName = "Dan"
        ).getOrThrow()

        val result = service.confirmAndSendGift(quote, userConfirmedExplicitly = true)
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is SelfGiftNotAllowedException)
        assertEquals(0, LiveGiftStore.confirmedTransactions.value.size)
    }

    @Test
    fun `LiveGiftStore recordConfirmedGift rejects self-gift at persistence layer`() {
        val blossom = LiveGiftCatalogDefaults.initialItems.first { it.giftId == "jap_blossom" }
        val selfTx = LiveGiftTransactionRecord(
            id = "tx_self_store",
            liveId = "live_store",
            senderUserId = "creator_x",
            senderDisplayName = "CreatorX",
            creatorUserId = "@creator_x",
            creatorDisplayName = "CreatorX",
            senderSolanaAddress = walletA,
            recipientSolanaAddress = walletB,
            giftId = blossom.giftId,
            giftName = blossom.name,
            quantity = 1,
            unitPriceJap = 10L,
            totalPriceJap = 10L,
            totalJapRaw = "10000000",
            decimals = 6,
            platformFeeBps = 0,
            platformFeeRaw = "0",
            creatorNetRaw = "10000000",
            transactionSignature = fakeSig,
            idempotencyKey = "idem_self_store",
            status = GiftTransactionStatus.CONFIRMED
        )
        val caught = runCatching { LiveGiftStore.recordConfirmedGift(selfTx, blossom) }
        assertTrue(caught.isFailure)
        assertTrue(caught.exceptionOrNull()!!.message!!.contains(SELF_GIFT_NOT_ALLOWED_CODE))
    }

    @Test
    fun `LiveGiftSheetContent displays SELF_GIFT_NOT_ALLOWED banner and blocks Turnkey signing when creator matches sender wallet`() {
        val gateway = SelfGiftFakeGateway(senderSolana = walletA, creatorSolana = walletA)
        val service = LiveGiftService(
            gateway = gateway,
            authenticatedAliasesProvider = { emptySet() },
            boundWalletsProvider = { setOf(walletA) },
            isCloudActiveProvider = { false }
        )

        composeRule.setContent {
            MyApplicationTheme {
                LiveGiftSheetContent(
                    liveId = "live_self_ui",
                    creatorUserId = "host_creator",
                    creatorDisplayName = "HostCreator",
                    creatorSolanaAddress = walletA,
                    walletState = gateway.currentWalletState(),
                    liveGiftService = service,
                    liveTipService = LiveTipService(gateway),
                    onGiftConfirmed = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("live_gift_self_gift_error").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("live_gift_send_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("live_gift_confirm_sign_dialog").assertDoesNotExist()
        assertEquals(0, gateway.signCalls)
    }

    private class SelfGiftFakeGateway(
        private val senderSolana: String,
        private val creatorSolana: String
    ) : TippingGateway {
        var signCalls = 0
        private val rawBal = BigInteger("1000000000")
        private val state = WalletUiState(
            isAuthenticated = true,
            userEmail = "viewer_dan@japx.app",
            solanaAddress = senderSolana,
            assetStates = mapOf(
                WalletAssetRegistry.SOLANA_JAP.id to AssetBalanceState(
                    assetId = WalletAssetRegistry.SOLANA_JAP.id,
                    rawBalance = rawBal,
                    decimals = 6,
                    formattedBalance = WalletAssetRegistry.formatTokenBalance(rawBal, 6),
                    status = AssetSyncStatus.LOADED,
                    tokenProgramId = WalletAssetRegistry.SOLANA_TOKEN_PROGRAM_ID,
                    isMintVerified = true
                )
            )
        )

        override fun currentWalletState(): WalletUiState = state
        override suspend fun refreshBalances() = Unit
        override suspend fun fetchFreshSpendableBalance(asset: WalletTokenConfig): Result<AssetBalanceState> =
            Result.success(state.assetState(asset.id)!!)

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
            senderTokenRawBalance = rawBal,
            senderSolLamports = 5_000_000L,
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
                    signatureOrHash = "5eykt4UsFv8P8NJdTREpY1vzqKqZKvdpKuc147dw2N9d5eykt4UsFv8P8NJdTREpY1vzqKqZKvdpKuc147",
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
