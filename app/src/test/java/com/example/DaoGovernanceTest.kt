package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToKey
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.data.AppDatabase
import com.example.core.data.SocialProfileRepository
import com.example.core.data.UserProfileState
import com.example.core.network.BlockchainNetwork
import com.example.core.network.SolanaMintInfo
import com.example.core.network.SolanaTransferPlan
import com.example.features.dao.data.DaoBlockingReason
import com.example.features.dao.data.DaoCause
import com.example.features.dao.data.DaoGateway
import com.example.features.dao.data.DaoGovernanceRepository
import com.example.features.dao.data.DaoTreasuryConfig
import com.example.features.dao.data.DaoVoteReceipt
import com.example.features.dao.data.VoteChoice
import com.example.features.dao.ui.DaoScreen
import com.example.features.dao.ui.DaoViewModel
import com.example.features.wallet.data.AssetBalanceState
import com.example.features.wallet.data.AssetSyncStatus
import com.example.features.wallet.data.ConfirmedTransferResult
import com.example.features.wallet.data.WalletAssetRegistry
import com.example.features.wallet.data.WalletTokenConfig
import com.example.features.wallet.data.WalletUiState
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.math.BigInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
class DaoGovernanceTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var db: AppDatabase

    private val testSolSender = "2xNweLHLqrbx44v7d1x8z9o3qX6v2c7a4B5k9d2E7mP4"
    private val testSolTreasury = "9xQeWvG816bUx9EPjHmaT23yvVM2ZWbrrpZb9PusVFin"
    private val testEthSender = "0x71C7656EC7ab88b098defB751B7401B5f6d8976F"
    private val testEthTreasury = "0xAb5801a7D398351b8bE11C439e05C5B3259aeC9B"

    @Before
    fun setUp() {
        SocialProfileRepository.resetForTest()
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
        SocialProfileRepository.resetForTest()
    }

    @Test
    fun `socialProfileRepository connects validates and disconnects JAP ID`() {
        val reservedResult = SocialProfileRepository.connectJapId("japx.jap")
        assertTrue(reservedResult.isFailure)

        val invalidResult = SocialProfileRepository.connectJapId("a")
        assertTrue(invalidResult.isFailure)

        val connected = SocialProfileRepository.connectJapId(
            rawDomain = "@creator1.kenya",
            verificationLevel = "Verified Creator",
            boundWalletAddress = testSolSender,
            identityProof = "sig_proof_123"
        )
        assertTrue(connected.isSuccess)
        val state = SocialProfileRepository.profileState.value
        assertTrue(state.isJapIdConnected)
        assertEquals("creator1.kenya", state.japIdDomain)
        assertEquals("Verified Creator", state.japIdVerificationLevel)
        assertEquals(testSolSender, state.japIdBoundWallet)
        assertTrue(state.japIdReputationScore >= 920)

        SocialProfileRepository.disconnectJapId()
        assertFalse(SocialProfileRepository.profileState.value.isJapIdConnected)
        assertEquals("", SocialProfileRepository.profileState.value.japIdDomain)
    }

    @Test
    fun `evaluateEligibility enforces JAP ID, wallet, supported asset, treasury, JAP balance, and SOL gas`() {
        val cause = DaoGovernanceRepository.defaultEcosystemCauses().first()
        val treasuryConfig = DaoTreasuryConfig(
            solanaTreasuryAddress = testSolTreasury,
            ethereumTreasuryAddress = testEthTreasury
        )

        val noJapId = DaoGovernanceRepository.evaluateEligibility(
            cause = cause,
            profileState = UserProfileState(isJapIdConnected = false, japIdDomain = ""),
            walletState = connectedWalletState(),
            selectedAsset = WalletAssetRegistry.SOLANA_JAP,
            treasuryConfig = treasuryConfig
        )
        assertEquals(DaoBlockingReason.MISSING_JAP_ID, noJapId.blockingReason)
        assertFalse(noJapId.canVote)

        val noWallet = DaoGovernanceRepository.evaluateEligibility(
            cause = cause,
            profileState = connectedJapProfile(),
            walletState = WalletUiState(isAuthenticated = false),
            selectedAsset = WalletAssetRegistry.SOLANA_JAP,
            treasuryConfig = treasuryConfig
        )
        assertEquals(DaoBlockingReason.MISSING_WALLET, noWallet.blockingReason)

        val polygonBlocked = DaoGovernanceRepository.evaluateEligibility(
            cause = cause,
            profileState = connectedJapProfile(),
            walletState = connectedWalletState(),
            selectedAsset = WalletAssetRegistry.POLYGON_JAP,
            treasuryConfig = treasuryConfig
        )
        assertEquals(DaoBlockingReason.UNSUPPORTED_ASSET, polygonBlocked.blockingReason)

        val noTreasury = DaoGovernanceRepository.evaluateEligibility(
            cause = cause,
            profileState = connectedJapProfile(),
            walletState = connectedWalletState(),
            selectedAsset = WalletAssetRegistry.SOLANA_JAP,
            treasuryConfig = DaoTreasuryConfig()
        )
        assertEquals(DaoBlockingReason.TREASURY_UNCONFIGURED, noTreasury.blockingReason)

        val insufficientJap = DaoGovernanceRepository.evaluateEligibility(
            cause = cause,
            profileState = connectedJapProfile(),
            walletState = connectedWalletState(solJapRaw = BigInteger("200000000")), // 0.2 JAP < 1 JAP
            selectedAsset = WalletAssetRegistry.SOLANA_JAP,
            treasuryConfig = treasuryConfig
        )
        assertEquals(DaoBlockingReason.INSUFFICIENT_JAP_BALANCE, insufficientJap.blockingReason)

        val insufficientSolGas = DaoGovernanceRepository.evaluateEligibility(
            cause = cause,
            profileState = connectedJapProfile(),
            walletState = connectedWalletState(),
            selectedAsset = WalletAssetRegistry.SOLANA_JAP,
            treasuryConfig = treasuryConfig,
            solanaPlan = sampleSolanaPlan(senderSolLamports = 1_000L, ataRentLamports = 2_039_280L)
        )
        assertEquals(DaoBlockingReason.INSUFFICIENT_GAS_OR_RENT, insufficientSolGas.blockingReason)

        val ready = DaoGovernanceRepository.evaluateEligibility(
            cause = cause,
            profileState = connectedJapProfile(),
            walletState = connectedWalletState(),
            selectedAsset = WalletAssetRegistry.SOLANA_JAP,
            treasuryConfig = treasuryConfig,
            solanaPlan = sampleSolanaPlan(senderSolLamports = 50_000_000L, ataRentLamports = 2_039_280L)
        )
        assertEquals(DaoBlockingReason.NONE, ready.blockingReason)
        assertTrue(ready.canVote)
        assertEquals(BigInteger("1000000000"), ready.requiredFeeRaw)
    }

    @Test
    fun `castVote deducts exact fee on-chain, signs Turnkey ballot, updates Room tallies, and allows voting across multiple causes`() = runBlocking {
        val gateway = FakeDaoGateway(
            treasuryConfig = DaoTreasuryConfig(
                solanaTreasuryAddress = testSolTreasury,
                ethereumTreasuryAddress = testEthTreasury
            )
        )
        val repo = DaoGovernanceRepository(db.daoGovernanceDao(), gateway)
        repo.ensureSeededCauses()

        val profile = connectedJapProfile("alice.jap")
        val wallet = connectedWalletState()
        val treasury = gateway.treasuryConfig!!

        val vote1 = repo.castVote(
            causeId = "cause-jip-101-creator-pool",
            choice = VoteChoice.FOR,
            profileState = profile,
            walletState = wallet,
            selectedAsset = WalletAssetRegistry.SOLANA_JAP,
            treasuryConfig = treasury
        )
        assertTrue(vote1.isSuccess)
        val receipt1 = vote1.getOrThrow()
        assertEquals(VoteChoice.FOR, receipt1.choice)
        assertEquals("1000000000", receipt1.feeAmountRaw)
        assertEquals("alice.jap", receipt1.voterJapId)
        assertTrue(receipt1.ballotSignatureProof.startsWith("turnkey_sig_"))

        // Duplicate vote by the same JAP ID on the same cause must fail without charging a 2nd fee
        val dupVote1 = repo.castVote(
            causeId = "cause-jip-101-creator-pool",
            choice = VoteChoice.AGAINST,
            profileState = profile,
            walletState = wallet,
            selectedAsset = WalletAssetRegistry.SOLANA_JAP,
            treasuryConfig = treasury
        )
        assertTrue(dupVote1.isFailure)
        assertEquals(1, gateway.transfersSent.size)

        // Same user can vote on a second cause (0.5 JAP fee = 500_000_000 raw units)
        val vote2 = repo.castVote(
            causeId = "cause-jip-102-east-africa-fund",
            choice = VoteChoice.AGAINST,
            profileState = profile,
            walletState = wallet,
            selectedAsset = WalletAssetRegistry.SOLANA_JAP,
            treasuryConfig = treasury
        )
        assertTrue(vote2.isSuccess)
        val receipt2 = vote2.getOrThrow()
        assertEquals(VoteChoice.AGAINST, receipt2.choice)
        assertEquals("500000000", receipt2.feeAmountRaw)
        assertEquals(2, gateway.transfersSent.size)

        val persistedCauses = repo.causesFlow.first()
        val c1 = persistedCauses.first { it.id == "cause-jip-101-creator-pool" }
        val c2 = persistedCauses.first { it.id == "cause-jip-102-east-africa-fund" }
        assertEquals(185, c1.votesFor)
        assertEquals("1000000000", c1.totalFeeCollectedRaw)
        assertEquals(20, c2.votesAgainst)
        assertEquals("500000000", c2.totalFeeCollectedRaw)
    }

    @Test
    fun `daoScreen blocks missing JAP ID and missing wallet then allows eligible user to authorize vote`() {
        val treasury = DaoTreasuryConfig(
            solanaTreasuryAddress = testSolTreasury,
            ethereumTreasuryAddress = testEthTreasury
        )
        val gateway = FakeDaoGateway(treasuryConfig = treasury)
        val repo = DaoGovernanceRepository(db.daoGovernanceDao(), gateway)
        val profileFlow = MutableStateFlow(UserProfileState(isJapIdConnected = false, japIdDomain = ""))
        val walletFlow = MutableStateFlow(WalletUiState(isAuthenticated = false))
        val vm = DaoViewModel(repo, profileFlow, walletFlow)

        var japIdNavCount = 0
        var walletNavCount = 0

        composeRule.setContent {
            MyApplicationTheme {
                DaoScreen(
                    onBack = {},
                    onNavigateToWallet = { walletNavCount++ },
                    onNavigateToJapId = { japIdNavCount++ },
                    injectedViewModel = vm
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dao_readiness_card").assertIsDisplayed()

        // 1) Try voting without JAP ID -> JAP ID blocker dialog opens and routes to JAP ID screen
        composeRule.onNodeWithTag("dao_vote_for_cause-jip-101-creator-pool").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dao_blocker_connect_japid").assertIsDisplayed().performClick()
        assertEquals(1, japIdNavCount)

        // 2) Connect JAP ID without Wallet -> Wallet blocker dialog opens and routes to Wallet screen
        profileFlow.value = connectedJapProfile("alice.jap")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dao_vote_for_cause-jip-101-creator-pool").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dao_blocker_connect_wallet").assertIsDisplayed().performClick()
        assertEquals(1, walletNavCount)

        // 3) Connect JapX Wallet -> Authorize Vote sheet opens, pays exact fee, and displays receipt
        walletFlow.value = connectedWalletState()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dao_vote_for_cause-jip-101-creator-pool").performClick()
        composeRule.waitForIdle()

        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithTag("dao_confirm_vote_button").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("dao_confirm_vote_sheet").assertIsDisplayed()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            !vm.uiState.value.isCheckingEligibility
        }
        composeRule.onNodeWithTag("dao_confirm_vote_button").assertIsEnabled().performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithTag("dao_vote_receipt_dialog").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithTag("dao_vote_receipt_dialog").assertIsDisplayed()
        composeRule.onNodeWithText("Vote Verified & Recorded").assertIsDisplayed()
        composeRule.onNodeWithTag("dao_receipt_done_button").performClick()
        composeRule.waitForIdle()

        // Cause 1 now shows receipt button instead of Vote For, while Cause 2 remains voteable
        composeRule.onNodeWithTag("dao_causes_list")
            .performScrollToKey("cause-jip-101-creator-pool")
        composeRule.onNodeWithTag("dao_view_receipt_cause-jip-101-creator-pool")
            .assertIsDisplayed()

        composeRule.onNodeWithTag("dao_causes_list")
            .performScrollToKey("cause-jip-102-east-africa-fund")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dao_vote_against_cause-jip-102-east-africa-fund")
            .performScrollTo()
            .assertIsDisplayed()
    }

    private fun connectedJapProfile(domain: String = "alice.jap"): UserProfileState =
        UserProfileState(
            handle = "@alice",
            displayName = "Alice",
            isJapIdConnected = true,
            japIdDomain = domain,
            japIdVerificationLevel = "Verified Human",
            japIdReputationScore = 910
        )

    private fun connectedWalletState(
        solJapRaw: BigInteger = BigInteger("25000000000"), // 25 JAP
        ethJapRaw: BigInteger = BigInteger("25000000000000000000") // 25 JAP
    ): WalletUiState = WalletUiState(
        isAuthenticated = true,
        solanaAddress = testSolSender,
        ethereumAddress = testEthSender,
        solJapRawBalance = solJapRaw,
        solJapDecimals = 9,
        solJapMintVerified = true,
        solJapFormattedBalance = WalletAssetRegistry.formatTokenBalance(solJapRaw, 9),
        ethJapRawBalance = ethJapRaw,
        ethJapDecimals = 18,
        ethJapFormattedBalance = WalletAssetRegistry.formatTokenBalance(ethJapRaw, 18),
        assetStates = mapOf(
            WalletAssetRegistry.SOLANA_JAP.id to AssetBalanceState(
                assetId = WalletAssetRegistry.SOLANA_JAP.id,
                rawBalance = solJapRaw,
                formattedBalance = WalletAssetRegistry.formatTokenBalance(solJapRaw, 9),
                numericBalance = 25.0,
                decimals = 9,
                status = AssetSyncStatus.LOADED,
                isMintVerified = true
            ),
            WalletAssetRegistry.ETHEREUM_JAP.id to AssetBalanceState(
                assetId = WalletAssetRegistry.ETHEREUM_JAP.id,
                rawBalance = ethJapRaw,
                formattedBalance = WalletAssetRegistry.formatTokenBalance(ethJapRaw, 18),
                numericBalance = 25.0,
                decimals = 18,
                status = AssetSyncStatus.LOADED,
                isMintVerified = true
            )
        )
    )

    private fun sampleSolanaPlan(
        senderSolLamports: Long,
        ataRentLamports: Long
    ): SolanaTransferPlan = SolanaTransferPlan(
        mintInfo = SolanaMintInfo(
            mintAddress = WalletAssetRegistry.SOLANA_JAP_MINT,
            tokenProgramId = WalletAssetRegistry.SOLANA_TOKEN_PROGRAM_ID,
            isToken2022 = false,
            decimals = 9,
            supplyRaw = BigInteger("1000000000000000"),
            isInitialized = true,
            isVerified = true
        ),
        senderOwner = testSolSender,
        sourceTokenAccount = "SourceTokenAcct11111111111111111111111111111",
        senderTokenRawBalance = BigInteger("25000000000"),
        senderSolLamports = senderSolLamports,
        recipientOwner = testSolTreasury,
        recipientAta = "DestAta1111111111111111111111111111111111111",
        needsAtaCreation = ataRentLamports > 0L,
        estimatedNetworkFeeLamports = 5_000L,
        ataCreationRentLamports = ataRentLamports
    )

    private inner class FakeDaoGateway(
        val treasuryConfig: DaoTreasuryConfig?
    ) : DaoGateway {
        val transfersSent = mutableListOf<Triple<WalletTokenConfig, String, BigInteger>>()
        private var txCounter = 0

        override suspend fun fetchCausesAndConfig(): Result<Pair<List<DaoCause>, DaoTreasuryConfig?>> =
            Result.success(DaoGovernanceRepository.defaultEcosystemCauses() to treasuryConfig)

        override suspend fun fetchMyVotes(): Result<List<DaoVoteReceipt>> =
            Result.success(emptyList())

        override suspend fun fetchFreshAssetBalance(asset: WalletTokenConfig): Result<AssetBalanceState> {
            val state = connectedWalletState().assetState(asset.id)
                ?: return Result.failure(IllegalStateException("Missing asset ${asset.id}"))
            return Result.success(state)
        }

        override suspend fun previewSolanaFeePlan(
            treasuryAddress: String,
            mintAddress: String,
            rawAmount: BigInteger?
        ): Result<SolanaTransferPlan> = Result.success(
            sampleSolanaPlan(senderSolLamports = 100_000_000L, ataRentLamports = 0L)
        )

        override suspend fun sendFeeTransferExact(
            asset: WalletTokenConfig,
            treasuryAddress: String,
            rawAmount: BigInteger
        ): Result<ConfirmedTransferResult> {
            txCounter++
            transfersSent.add(Triple(asset, treasuryAddress, rawAmount))
            return Result.success(
                ConfirmedTransferResult(
                    signatureOrHash = "tx_dao_confirmed_$txCounter",
                    network = asset.network,
                    assetId = asset.id,
                    symbol = asset.symbol,
                    rawAmount = rawAmount,
                    decimals = if (asset.network == BlockchainNetwork.SOLANA) 9 else 18,
                    mintOrContractAddress = asset.contractAddress,
                    confirmationStatus = "confirmed"
                )
            )
        }

        override suspend fun signBallotProof(message: String, network: BlockchainNetwork): Result<String> =
            Result.success("turnkey_sig_${network.name.lowercase()}_${message.hashCode()}")

        override suspend fun submitVoteReceipt(
            receipt: DaoVoteReceipt,
            ballotMessage: String
        ): Result<DaoVoteReceipt> = Result.success(
            receipt.copy(backendSyncStatus = "SYNCED_BACKEND")
        )
    }
}
