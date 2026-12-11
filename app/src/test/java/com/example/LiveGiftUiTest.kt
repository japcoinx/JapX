package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.core.data.CreatorWalletAddresses
import com.example.core.network.BlockchainNetwork
import com.example.core.network.RawTransactionBuilder
import com.example.core.network.RecordTipRequest
import com.example.core.network.SolanaMintInfo
import com.example.core.network.SolanaTransferPlan
import com.example.core.network.TipTransactionDto
import com.example.features.livestream.gifts.LiveGiftCatalogDefaults
import com.example.features.livestream.gifts.LiveGiftDisplayEvent
import com.example.features.livestream.gifts.LiveGiftStore
import com.example.features.livestream.gifts.ui.GiftOverlayStage
import com.example.features.livestream.gifts.ui.LiveGiftSheetContent
import com.example.features.wallet.data.AssetBalanceState
import com.example.features.wallet.data.AssetSyncStatus
import com.example.features.wallet.data.ConfirmedTransferResult
import com.example.features.wallet.data.WalletAssetRegistry
import com.example.features.wallet.data.WalletTokenConfig
import com.example.features.wallet.data.WalletUiState
import com.example.services.tipping.LiveGiftService
import com.example.services.tipping.LiveTipService
import com.example.services.tipping.TippingGateway
import com.example.ui.theme.MyApplicationTheme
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
class LiveGiftUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val viewerSolana = "9xQeWvG816bUx9EPjHmaT23yvVM2ZWbrrpZb9PusVFin"
    private val creatorSolana = "2xNweLHLqrbx44v7d1x8z9o3qX6v2c7a4B5k9d2E7mP4"
    private val fakeSig = "5eykt4UsFv8P8NJdTREpY1vzqKqZKvdpKuc147dw2N9d5eykt4UsFv8P8NJdTREpY1vzqKqZKvdpKuc147"

    @Before
    fun setup() {
        LiveGiftStore.clearInMemoryForTests()
    }

    @Test
    fun `LiveGiftSheet opens explicit confirmation modal before Turnkey signing and warns on insufficient balance`() {
        val gateway = UiFakeGateway(solJapRaw = BigInteger("150000000")) // 150 JAP
        val walletState = gateway.currentWalletState()

        composeRule.setContent {
            MyApplicationTheme {
                LiveGiftSheetContent(
                    liveId = "live_ui_1",
                    creatorUserId = "creator_ui",
                    creatorDisplayName = "CreatorUI",
                    creatorSolanaAddress = creatorSolana,
                    walletState = walletState,
                    liveGiftService = LiveGiftService(gateway),
                    liveTipService = LiveTipService(gateway),
                    onGiftConfirmed = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("JapX Live Gifts").assertIsDisplayed()
        composeRule.onNodeWithTag("live_gift_item_jap_blossom").assertIsDisplayed()

        // Select Great Elephant (500,000 JAP) -> exceeds 150 JAP balance -> displays clear warning
        composeRule.onNodeWithTag("live_gift_item_great_elephant").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("live_gift_insufficient_balance_text").performScrollTo().assertIsDisplayed()

        // Select Creator Crown (100 JAP) -> within 150 JAP balance -> tap Send -> opens explicit confirmation dialog
        composeRule.onNodeWithTag("live_gift_item_creator_crown").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("live_gift_send_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("live_gift_confirm_sign_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("live_gift_confirm_sign_button").assertIsDisplayed()
        assertTrue(gateway.signCalls == 0)
    }

    @Test
    fun `Great Elephant celebration renders banner, honors reduced motion, and does not block underlying controls`() {
        val elephant = LiveGiftCatalogDefaults.initialItems.first { it.giftId == "great_elephant" }
        val event = LiveGiftDisplayEvent(
            eventId = "evt_ele_ui",
            liveId = "live_ui_2",
            transactionId = "tx_ele_ui",
            gift = elephant,
            quantity = 1,
            totalPriceJap = 500_000L,
            senderUserId = "whale_ui",
            senderDisplayName = "WhaleUser",
            creatorUserId = "creator_ui",
            creatorDisplayName = "CreatorUI",
            transactionSignature = fakeSig,
            elephantClubAwarded = true
        )

        var underlyingTapped = false
        composeRule.setContent {
            MyApplicationTheme {
                var buttonTapped by remember { mutableStateOf(false) }
                Box(modifier = Modifier.fillMaxSize()) {
                    Button(
                        onClick = {
                            underlyingTapped = true
                            buttonTapped = true
                        },
                        modifier = Modifier.align(Alignment.BottomCenter)
                    ) {
                        Text(if (buttonTapped) "Control Clicked" else "Live Control")
                    }
                    GiftOverlayStage(
                        queue = listOf(event),
                        reducedMotion = true,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        composeRule.onNodeWithTag("great_elephant_celebration_overlay").assertIsDisplayed()
        composeRule.onNodeWithText("THE GREAT ELEPHANT!").assertIsDisplayed()
        composeRule.onNodeWithText("WhaleUser sent 500,000 JAP to CreatorUI").assertIsDisplayed()

        // Verify celebration overlay does not block livestream controls underneath
        composeRule.onNodeWithText("Live Control").performClick()
        composeRule.onNodeWithText("Control Clicked").assertIsDisplayed()
        assertTrue(underlyingTapped)
    }

    private inner class UiFakeGateway(
        private val solJapRaw: BigInteger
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
            senderTokenRawBalance = solJapRaw,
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
