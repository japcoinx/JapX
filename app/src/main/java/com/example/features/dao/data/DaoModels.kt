package com.example.features.dao.data

import com.example.core.network.BlockchainNetwork
import com.example.core.network.BlockchainRpcClient
import com.example.core.network.CastDaoVoteRequest
import com.example.core.network.JapXCloudApiClient
import com.example.core.network.JapXCloudSessionStore
import com.example.core.network.SolanaTransferPlan
import com.example.features.wallet.data.AssetBalanceState
import com.example.features.wallet.data.ConfirmedTransferResult
import com.example.features.wallet.data.TurnkeyWalletManager
import com.example.features.wallet.data.WalletAssetRegistry
import com.example.features.wallet.data.WalletTokenConfig
import java.math.BigInteger

enum class VoteChoice(val label: String) {
    FOR("For"),
    AGAINST("Against")
}

enum class DaoBlockingReason {
    NONE,
    MISSING_JAP_ID,
    MISSING_WALLET,
    UNSUPPORTED_ASSET,
    TREASURY_UNCONFIGURED,
    MINT_UNVERIFIED,
    BALANCE_UNAVAILABLE,
    INSUFFICIENT_JAP_BALANCE,
    INSUFFICIENT_GAS_OR_RENT
}

data class DaoTreasuryConfig(
    val solanaTreasuryAddress: String = "",
    val ethereumTreasuryAddress: String = ""
) {
    fun addressFor(network: BlockchainNetwork): String? = when (network) {
        BlockchainNetwork.SOLANA -> solanaTreasuryAddress.trim().takeIf { it.isNotEmpty() }
        BlockchainNetwork.ETHEREUM -> ethereumTreasuryAddress.trim().takeIf { it.isNotEmpty() }
        else -> null
    }
}

data class DaoCause(
    val id: String,
    val proposalCode: String,
    val title: String,
    val summary: String,
    val category: String,
    val proposerJapId: String,
    val proposerDisplay: String,
    val impactHighlights: List<String>,
    val votingFeeJap: String,
    val votesFor: Int,
    val votesAgainst: Int,
    val quorumVotes: Int,
    val totalFeeCollectedRaw: String = "0",
    val feeDecimals: Int = 9,
    val status: String = "ACTIVE",
    val deadlineLabel: String = "Open Round",
    val closesAtEpochMs: Long
) {
    val totalVotes: Int
        get() = votesFor + votesAgainst

    val forRatio: Float
        get() = if (totalVotes <= 0) 0.5f else votesFor.toFloat() / totalVotes.toFloat()

    val quorumProgress: Float
        get() = if (quorumVotes <= 0) 1f else (totalVotes.toFloat() / quorumVotes.toFloat()).coerceIn(0f, 1f)

    fun formattedCollectedFees(): String {
        val raw = totalFeeCollectedRaw.toBigIntegerOrNull() ?: BigInteger.ZERO
        return WalletAssetRegistry.formatTokenBalance(raw, feeDecimals.coerceIn(0, 18))
    }
}

data class DaoVoteReceipt(
    val id: String,
    val causeId: String,
    val causeTitle: String,
    val proposalCode: String,
    val choice: VoteChoice,
    val voterJapId: String,
    val voterWalletAddress: String,
    val assetId: String,
    val networkName: String,
    val feeAmountJap: String,
    val feeAmountRaw: String,
    val feeDecimals: Int,
    val transactionSignature: String,
    val ballotSignatureProof: String,
    val idempotencyKey: String,
    val backendSyncStatus: String,
    val createdAtEpochMs: Long
)

data class DaoEligibilityState(
    val isJapIdConnected: Boolean,
    val japIdDomain: String,
    val japIdVerificationLevel: String,
    val isWalletConnected: Boolean,
    val walletAddress: String?,
    val selectedAsset: WalletTokenConfig,
    val treasuryAddress: String?,
    val spendableRawBalance: BigInteger = BigInteger.ZERO,
    val spendableDecimals: Int? = null,
    val spendableFormatted: String = "0.00",
    val requiredFeeRaw: BigInteger? = null,
    val requiredFeeDecimals: Int? = null,
    val requiredSolLamports: Long? = null,
    val senderSolLamports: Long? = null,
    val needsTreasuryAtaCreation: Boolean = false,
    val blockingReason: DaoBlockingReason = DaoBlockingReason.NONE,
    val blockingMessage: String? = null
) {
    val canVote: Boolean
        get() = blockingReason == DaoBlockingReason.NONE
}

/**
 * Abstraction over wallet signing, RPC fee inspection, and optional cloud DAO sync
 * so production code delegates to Turnkey + BlockchainRpcClient + Retrofit while tests can inject fakes.
 */
interface DaoGateway {
    suspend fun fetchCausesAndConfig(): Result<Pair<List<DaoCause>, DaoTreasuryConfig?>>
    suspend fun fetchMyVotes(): Result<List<DaoVoteReceipt>>
    suspend fun fetchFreshAssetBalance(asset: WalletTokenConfig): Result<AssetBalanceState>
    suspend fun previewSolanaFeePlan(
        treasuryAddress: String,
        mintAddress: String,
        rawAmount: BigInteger?
    ): Result<SolanaTransferPlan>

    suspend fun sendFeeTransferExact(
        asset: WalletTokenConfig,
        treasuryAddress: String,
        rawAmount: BigInteger
    ): Result<ConfirmedTransferResult>

    suspend fun signBallotProof(message: String, network: BlockchainNetwork): Result<String>
    suspend fun submitVoteReceipt(
        receipt: DaoVoteReceipt,
        ballotMessage: String
    ): Result<DaoVoteReceipt>
}

class DefaultDaoGateway : DaoGateway {

    override suspend fun fetchCausesAndConfig(): Result<Pair<List<DaoCause>, DaoTreasuryConfig?>> {
        if (!JapXCloudSessionStore.isCloudConfigured()) {
            return Result.failure(IllegalStateException("Cloud service is not configured."))
        }
        return runCatching {
            val response = JapXCloudApiClient.api().getDaoCauses()
            val payload = JapXCloudApiClient.unwrap(response, "Fetch DAO causes")
            val causes = payload.items.map { dto ->
                DaoCause(
                    id = dto.id,
                    proposalCode = dto.proposalCode,
                    title = dto.title,
                    summary = dto.summary,
                    category = dto.category,
                    proposerJapId = dto.proposerJapId,
                    proposerDisplay = dto.proposerDisplay,
                    impactHighlights = dto.impactHighlights,
                    votingFeeJap = dto.votingFeeJap,
                    votesFor = dto.votesFor,
                    votesAgainst = dto.votesAgainst,
                    quorumVotes = dto.quorumVotes,
                    totalFeeCollectedRaw = dto.totalFeeCollectedRaw,
                    feeDecimals = dto.feeDecimals,
                    status = dto.status,
                    deadlineLabel = dto.deadlineLabel,
                    closesAtEpochMs = dto.closesAtEpochMs
                )
            }
            val config = payload.treasuryConfig?.let {
                DaoTreasuryConfig(
                    solanaTreasuryAddress = it.solanaTreasuryAddress,
                    ethereumTreasuryAddress = it.ethereumTreasuryAddress
                )
            }
            causes to config
        }
    }

    override suspend fun fetchMyVotes(): Result<List<DaoVoteReceipt>> {
        if (!JapXCloudSessionStore.isCloudConfigured() || !JapXCloudSessionStore.isSignedIn()) {
            return Result.success(emptyList())
        }
        return runCatching {
            val response = JapXCloudApiClient.api().getMyDaoVotes()
            val payload = JapXCloudApiClient.unwrap(response, "Fetch DAO vote receipts")
            payload.items.map { dto ->
                DaoVoteReceipt(
                    id = dto.id,
                    causeId = dto.causeId,
                    causeTitle = dto.causeTitle,
                    proposalCode = dto.proposalCode,
                    choice = if (dto.choice.equals("AGAINST", ignoreCase = true)) VoteChoice.AGAINST else VoteChoice.FOR,
                    voterJapId = dto.voterJapId,
                    voterWalletAddress = dto.voterWalletAddress,
                    assetId = dto.assetId,
                    networkName = dto.network,
                    feeAmountJap = dto.feeAmountJap,
                    feeAmountRaw = dto.feeAmountRaw,
                    feeDecimals = dto.feeDecimals,
                    transactionSignature = dto.transactionSignature,
                    ballotSignatureProof = dto.ballotSignatureProof,
                    idempotencyKey = dto.idempotencyKey,
                    backendSyncStatus = "SYNCED_BACKEND",
                    createdAtEpochMs = dto.createdAtEpochMs
                )
            }
        }
    }

    override suspend fun fetchFreshAssetBalance(asset: WalletTokenConfig): Result<AssetBalanceState> =
        TurnkeyWalletManager.fetchFreshSpendableBalance(asset)

    override suspend fun previewSolanaFeePlan(
        treasuryAddress: String,
        mintAddress: String,
        rawAmount: BigInteger?
    ): Result<SolanaTransferPlan> =
        TurnkeyWalletManager.previewSolanaTokenTransfer(
            toAddress = treasuryAddress,
            mintAddress = mintAddress,
            rawAmount = rawAmount
        )

    override suspend fun sendFeeTransferExact(
        asset: WalletTokenConfig,
        treasuryAddress: String,
        rawAmount: BigInteger
    ): Result<ConfirmedTransferResult> =
        TurnkeyWalletManager.sendAssetTransferExact(
            asset = asset,
            toAddress = treasuryAddress,
            rawAmount = rawAmount,
            waitForConfirmation = true
        )

    override suspend fun signBallotProof(message: String, network: BlockchainNetwork): Result<String> =
        TurnkeyWalletManager.signProofMessage(message = message, network = network)

    override suspend fun submitVoteReceipt(
        receipt: DaoVoteReceipt,
        ballotMessage: String
    ): Result<DaoVoteReceipt> {
        if (!JapXCloudSessionStore.isCloudConfigured() || !JapXCloudSessionStore.isSignedIn()) {
            return Result.failure(IllegalStateException("Cloud session unavailable for backend sync."))
        }
        return runCatching {
            val response = JapXCloudApiClient.api().castDaoVote(
                causeId = receipt.causeId,
                body = CastDaoVoteRequest(
                    choice = receipt.choice.name,
                    japIdDomain = receipt.voterJapId,
                    voterWalletAddress = receipt.voterWalletAddress,
                    assetId = receipt.assetId,
                    network = receipt.networkName,
                    feeAmountRaw = receipt.feeAmountRaw,
                    feeDecimals = receipt.feeDecimals,
                    transactionSignature = receipt.transactionSignature,
                    ballotMessage = ballotMessage,
                    ballotSignatureProof = receipt.ballotSignatureProof,
                    idempotencyKey = receipt.idempotencyKey
                )
            )
            val saved = JapXCloudApiClient.unwrap(response, "Record DAO vote")
            receipt.copy(
                id = saved.id.ifBlank { receipt.id },
                backendSyncStatus = "SYNCED_BACKEND"
            )
        }
    }
}
