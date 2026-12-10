package com.example.features.dao.data

import android.content.Context
import com.example.BuildConfig
import com.example.core.data.AppDatabase
import com.example.core.data.DaoCauseEntity
import com.example.core.data.DaoGovernanceDao
import com.example.core.data.DaoVoteEntity
import com.example.core.data.UserProfileState
import com.example.core.network.BlockchainNetwork
import com.example.core.network.JapXCloudApiClient
import com.example.core.network.RawTransactionBuilder
import com.example.core.network.SolanaTransferPlan
import com.example.features.wallet.data.AssetBalanceState
import com.example.features.wallet.data.AssetSyncStatus
import com.example.features.wallet.data.WalletAssetRegistry
import com.example.features.wallet.data.WalletTokenConfig
import com.example.features.wallet.data.WalletUiState
import com.squareup.moshi.Types
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.math.BigInteger
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class DaoGovernanceRepository(
    private val dao: DaoGovernanceDao,
    private val gateway: DaoGateway = DefaultDaoGateway()
) {
    private val voteMutexes = ConcurrentHashMap<String, Mutex>()

    private val stringListAdapter = JapXCloudApiClient.moshi.adapter<List<String>>(
        Types.newParameterizedType(List::class.java, String::class.java)
    )

    val causesFlow: Flow<List<DaoCause>> = dao.observeAllCauses().map { entities ->
        entities.map { it.toModel() }
    }

    val votesFlow: Flow<List<DaoVoteReceipt>> = dao.observeAllVotes().map { entities ->
        entities.map { it.toModel() }
    }

    suspend fun ensureSeededCauses() = withContext(Dispatchers.IO) {
        val existing = dao.getAllCausesOnce()
        if (existing.isEmpty()) {
            dao.upsertCauses(defaultEcosystemCauses().map { it.toEntity() })
        }
    }

    suspend fun refreshFromCloud(): DaoTreasuryConfig? = withContext(Dispatchers.IO) {
        ensureSeededCauses()
        val causesResult = gateway.fetchCausesAndConfig().getOrNull()
        if (causesResult != null) {
            val (remoteCauses, remoteConfig) = causesResult
            if (remoteCauses.isNotEmpty()) {
                val localById = dao.getAllCausesOnce().associateBy { it.id }
                val merged = remoteCauses.map { remote ->
                    val local = localById[remote.id]
                    if (local != null && (local.votesFor > remote.votesFor || local.votesAgainst > remote.votesAgainst)) {
                        remote.copy(
                            votesFor = maxOf(remote.votesFor, local.votesFor),
                            votesAgainst = maxOf(remote.votesAgainst, local.votesAgainst),
                            totalFeeCollectedRaw = maxBigIntString(
                                remote.totalFeeCollectedRaw,
                                local.totalFeeCollectedRaw
                            )
                        )
                    } else {
                        remote
                    }.toEntity()
                }
                dao.upsertCauses(merged)
            }
            val remoteVotes = gateway.fetchMyVotes().getOrNull().orEmpty()
            if (remoteVotes.isNotEmpty()) {
                dao.upsertVotes(remoteVotes.map { it.toEntity() })
            }
            return@withContext remoteConfig
        }
        null
    }

    suspend fun refreshAssetEligibility(
        cause: DaoCause?,
        profileState: UserProfileState,
        walletState: WalletUiState,
        selectedAsset: WalletTokenConfig,
        treasuryConfig: DaoTreasuryConfig
    ): DaoEligibilityState {
        val initial = evaluateEligibility(
            cause = cause,
            profileState = profileState,
            walletState = walletState,
            selectedAsset = selectedAsset,
            treasuryConfig = treasuryConfig,
            assetBalanceOverride = walletState.assetState(selectedAsset.id),
            solanaPlan = null
        )
        if (!profileState.isJapIdConnected || profileState.japIdDomain.isBlank()) {
            return initial
        }
        if (!walletState.isAuthenticated || walletState.addressFor(selectedAsset.network).isNullOrBlank()) {
            return initial
        }
        val treasuryAddr = resolveTreasuryAddress(selectedAsset.network, treasuryConfig)
        if (treasuryAddr.isNullOrBlank()) {
            return initial
        }

        val freshBalance = gateway.fetchFreshAssetBalance(selectedAsset).getOrElse { err ->
            return evaluateEligibility(
                cause = cause,
                profileState = profileState,
                walletState = walletState,
                selectedAsset = selectedAsset,
                treasuryConfig = treasuryConfig,
                assetBalanceOverride = AssetBalanceState(
                    assetId = selectedAsset.id,
                    status = AssetSyncStatus.ERROR,
                    errorMessage = err.localizedMessage
                ),
                solanaPlan = null
            )
        }

        val decimals = freshBalance.decimals ?: selectedAsset.fixedDecimals
        val requiredFeeRaw = if (cause != null && decimals != null) {
            WalletAssetRegistry.parseExactDecimalToRawUnits(cause.votingFeeJap, decimals)
        } else {
            null
        }

        val solPlan = if (
            selectedAsset.id == WalletAssetRegistry.SOLANA_JAP.id &&
            selectedAsset.contractAddress != null &&
            isValidTreasuryAddress(selectedAsset.network, treasuryAddr)
        ) {
            gateway.previewSolanaFeePlan(
                treasuryAddress = treasuryAddr,
                mintAddress = selectedAsset.contractAddress,
                rawAmount = requiredFeeRaw
            ).getOrNull()
        } else {
            null
        }

        return evaluateEligibility(
            cause = cause,
            profileState = profileState,
            walletState = walletState,
            selectedAsset = selectedAsset,
            treasuryConfig = treasuryConfig,
            assetBalanceOverride = freshBalance,
            solanaPlan = solPlan
        )
    }

    /**
     * Enforces dual-gate authorization (connected JAP ID + authenticated JapX Wallet + verified spendable $JAP)
     * before deducting the on-chain governance voting fee, signing the Turnkey ballot proof, and recording the vote.
     */
    suspend fun castVote(
        causeId: String,
        choice: VoteChoice,
        profileState: UserProfileState,
        walletState: WalletUiState,
        selectedAsset: WalletTokenConfig,
        treasuryConfig: DaoTreasuryConfig
    ): Result<DaoVoteReceipt> = withContext(Dispatchers.IO) {
        ensureSeededCauses()
        val cause = dao.getCauseById(causeId)?.toModel()
            ?: return@withContext Result.failure(IllegalArgumentException("Governance cause not found."))

        if (!cause.status.equals("ACTIVE", ignoreCase = true)) {
            return@withContext Result.failure(IllegalStateException("${cause.proposalCode} is closed for voting."))
        }

        val mutex = voteMutexes.computeIfAbsent("${causeId}:${profileState.japIdDomain}") { Mutex() }
        mutex.withLock {
            val normalizedJapId = profileState.japIdDomain.trim().lowercase()
            if (!profileState.isJapIdConnected || normalizedJapId.isBlank()) {
                return@withLock Result.failure(
                    IllegalStateException("Connect your JAP ID before casting a governance vote.")
                )
            }

            val existingVote = dao.getVoteForCauseAndJapId(causeId, normalizedJapId)
            if (existingVote != null) {
                return@withLock Result.failure(
                    IllegalStateException(
                        "JAP ID $normalizedJapId has already voted ${existingVote.choice} on ${cause.proposalCode}."
                    )
                )
            }

            val eligibility = refreshAssetEligibility(
                cause = cause,
                profileState = profileState,
                walletState = walletState,
                selectedAsset = selectedAsset,
                treasuryConfig = treasuryConfig
            )
            if (!eligibility.canVote) {
                return@withLock Result.failure(
                    IllegalStateException(
                        eligibility.blockingMessage ?: "Account not yet eligible to cast vote."
                    )
                )
            }

            val treasuryAddress = eligibility.treasuryAddress
                ?: return@withLock Result.failure(
                    IllegalStateException("Missing DAO treasury wallet for ${selectedAsset.network.displayName}.")
                )
            val voterWalletAddress = eligibility.walletAddress
                ?: return@withLock Result.failure(
                    IllegalStateException("Connect your JapX Wallet first.")
                )
            val requiredFeeRaw = eligibility.requiredFeeRaw
                ?: return@withLock Result.failure(
                    IllegalStateException("Unable to resolve exact raw fee for ${cause.votingFeeJap} JAP.")
                )

            // 1) Deduct exact on-chain $JAP voting fee via Turnkey hardware enclave + RPC confirmation
            val transferResult = gateway.sendFeeTransferExact(
                asset = selectedAsset,
                treasuryAddress = treasuryAddress,
                rawAmount = requiredFeeRaw
            ).getOrElse { err ->
                return@withLock Result.failure(err)
            }

            val nowMs = System.currentTimeMillis()
            val idempotencyKey = "dao_${cause.proposalCode}_${normalizedJapId}_${UUID.randomUUID()}"
            val ballotMessage = buildCanonicalBallotMessage(
                causeId = cause.id,
                proposalCode = cause.proposalCode,
                choice = choice,
                japIdDomain = normalizedJapId,
                walletAddress = voterWalletAddress,
                assetId = selectedAsset.id,
                feeAmountRaw = requiredFeeRaw.toString(),
                transactionSignature = transferResult.signatureOrHash,
                timestampEpochMs = nowMs
            )

            // 2) Cryptographically authorize ballot using Turnkey enclave signature
            val ballotProof = gateway.signBallotProof(
                message = ballotMessage,
                network = selectedAsset.network
            ).getOrElse { err ->
                // On-chain fee already confirmed; fall back cleanly or fail loudly so user retains tx signature
                return@withLock Result.failure(
                    IllegalStateException(
                        "Fee tx confirmed (${transferResult.signatureOrHash.take(12)}…), " +
                            "but Turnkey ballot authorization failed: ${err.localizedMessage}"
                    )
                )
            }

            val initialReceipt = DaoVoteReceipt(
                id = UUID.randomUUID().toString(),
                causeId = cause.id,
                causeTitle = cause.title,
                proposalCode = cause.proposalCode,
                choice = choice,
                voterJapId = normalizedJapId,
                voterWalletAddress = voterWalletAddress,
                assetId = selectedAsset.id,
                networkName = selectedAsset.network.displayName,
                feeAmountJap = cause.votingFeeJap,
                feeAmountRaw = requiredFeeRaw.toString(),
                feeDecimals = transferResult.decimals,
                transactionSignature = transferResult.signatureOrHash,
                ballotSignatureProof = ballotProof,
                idempotencyKey = idempotencyKey,
                backendSyncStatus = "CONFIRMED_ON_CHAIN_LOCAL",
                createdAtEpochMs = nowMs
            )

            // 3) Persist verified vote receipt & increment cause tally atomically in Room
            dao.recordVoteAtomically(initialReceipt.toEntity(), requiredFeeRaw)

            // 4) Sync vote proof to NestJS/PostgreSQL backend when reachable
            val syncedReceipt = gateway.submitVoteReceipt(initialReceipt, ballotMessage).getOrNull()
            if (syncedReceipt != null) {
                dao.updateVoteSyncStatus(initialReceipt.id, syncedReceipt.backendSyncStatus)
                return@withLock Result.success(syncedReceipt)
            }

            Result.success(initialReceipt)
        }
    }

    companion object {
        val SUPPORTED_VOTING_ASSETS: List<WalletTokenConfig> = listOf(
            WalletAssetRegistry.SOLANA_JAP,
            WalletAssetRegistry.ETHEREUM_JAP
        )

        fun resolveTreasuryAddress(
            network: BlockchainNetwork,
            treasuryConfig: DaoTreasuryConfig
        ): String? {
            val fromBackend = treasuryConfig.addressFor(network)
            if (!fromBackend.isNullOrBlank()) return fromBackend
            val fromBuildConfig = when (network) {
                BlockchainNetwork.SOLANA -> BuildConfig.DAO_TREASURY_SOLANA.trim()
                BlockchainNetwork.ETHEREUM -> BuildConfig.DAO_TREASURY_ETHEREUM.trim()
                else -> ""
            }
            return fromBuildConfig.takeIf { it.isNotEmpty() }
        }

        fun isValidTreasuryAddress(network: BlockchainNetwork, address: String?): Boolean {
            val trimmed = address?.trim().orEmpty()
            if (trimmed.isEmpty()) return false
            return when (network) {
                BlockchainNetwork.SOLANA -> RawTransactionBuilder.isValidSolanaAddress(trimmed)
                BlockchainNetwork.ETHEREUM -> RawTransactionBuilder.isValidEvmAddress(trimmed)
                else -> false
            }
        }

        fun buildCanonicalBallotMessage(
            causeId: String,
            proposalCode: String,
            choice: VoteChoice,
            japIdDomain: String,
            walletAddress: String,
            assetId: String,
            feeAmountRaw: String,
            transactionSignature: String,
            timestampEpochMs: Long
        ): String = listOf(
            "JAPX-DAO-VOTE",
            "v1",
            causeId,
            proposalCode,
            choice.name,
            japIdDomain.trim().lowercase(),
            walletAddress.trim(),
            assetId,
            feeAmountRaw,
            transactionSignature,
            timestampEpochMs.toString()
        ).joinToString("|")

        fun evaluateEligibility(
            cause: DaoCause?,
            profileState: UserProfileState,
            walletState: WalletUiState,
            selectedAsset: WalletTokenConfig,
            treasuryConfig: DaoTreasuryConfig,
            assetBalanceOverride: AssetBalanceState? = walletState.assetState(selectedAsset.id),
            solanaPlan: SolanaTransferPlan? = null
        ): DaoEligibilityState {
            val japDomain = profileState.japIdDomain.trim().lowercase()
            val japConnected = profileState.isJapIdConnected && japDomain.isNotBlank()
            val walletAddress = walletState.addressFor(selectedAsset.network)
            val walletConnected = walletState.isAuthenticated && !walletAddress.isNullOrBlank()
            val treasuryAddress = resolveTreasuryAddress(selectedAsset.network, treasuryConfig)
            val balanceState = assetBalanceOverride
            val decimals = balanceState?.decimals ?: selectedAsset.fixedDecimals
            val requiredFeeRaw = if (cause != null && decimals != null) {
                WalletAssetRegistry.parseExactDecimalToRawUnits(cause.votingFeeJap, decimals)
            } else {
                null
            }
            val spendableRaw = balanceState?.rawBalance ?: BigInteger.ZERO
            val spendableFormatted = balanceState?.formattedBalance ?: "0.00"

            if (!japConnected) {
                return DaoEligibilityState(
                    isJapIdConnected = false,
                    japIdDomain = "",
                    japIdVerificationLevel = profileState.japIdVerificationLevel,
                    isWalletConnected = walletConnected,
                    walletAddress = walletAddress,
                    selectedAsset = selectedAsset,
                    treasuryAddress = treasuryAddress,
                    spendableRawBalance = spendableRaw,
                    spendableDecimals = decimals,
                    spendableFormatted = spendableFormatted,
                    requiredFeeRaw = requiredFeeRaw,
                    requiredFeeDecimals = decimals,
                    blockingReason = DaoBlockingReason.MISSING_JAP_ID,
                    blockingMessage = "Connect a verified JAP ID handle to prevent sybil voting."
                )
            }

            val isSupportedJapAsset = selectedAsset.isEnabled &&
                (selectedAsset.id == WalletAssetRegistry.SOLANA_JAP.id ||
                    selectedAsset.id == WalletAssetRegistry.ETHEREUM_JAP.id)
            if (!isSupportedJapAsset) {
                return DaoEligibilityState(
                    isJapIdConnected = true,
                    japIdDomain = japDomain,
                    japIdVerificationLevel = profileState.japIdVerificationLevel,
                    isWalletConnected = walletConnected,
                    walletAddress = walletAddress,
                    selectedAsset = selectedAsset,
                    treasuryAddress = treasuryAddress,
                    spendableRawBalance = spendableRaw,
                    spendableDecimals = decimals,
                    spendableFormatted = spendableFormatted,
                    requiredFeeRaw = requiredFeeRaw,
                    requiredFeeDecimals = decimals,
                    blockingReason = DaoBlockingReason.UNSUPPORTED_ASSET,
                    blockingMessage = selectedAsset.statusNote
                        ?: "${selectedAsset.displayNetworkTitle} is not enabled for DAO voting. Use Solana JAP or Ethereum JAP."
                )
            }

            if (!walletConnected) {
                return DaoEligibilityState(
                    isJapIdConnected = true,
                    japIdDomain = japDomain,
                    japIdVerificationLevel = profileState.japIdVerificationLevel,
                    isWalletConnected = false,
                    walletAddress = null,
                    selectedAsset = selectedAsset,
                    treasuryAddress = treasuryAddress,
                    spendableRawBalance = spendableRaw,
                    spendableDecimals = decimals,
                    spendableFormatted = spendableFormatted,
                    requiredFeeRaw = requiredFeeRaw,
                    requiredFeeDecimals = decimals,
                    blockingReason = DaoBlockingReason.MISSING_WALLET,
                    blockingMessage = "Connect your JapX Wallet (${selectedAsset.network.displayName}) to deduct voting fees and sign your ballot."
                )
            }

            if (!isValidTreasuryAddress(selectedAsset.network, treasuryAddress)) {
                return DaoEligibilityState(
                    isJapIdConnected = true,
                    japIdDomain = japDomain,
                    japIdVerificationLevel = profileState.japIdVerificationLevel,
                    isWalletConnected = true,
                    walletAddress = walletAddress,
                    selectedAsset = selectedAsset,
                    treasuryAddress = treasuryAddress,
                    spendableRawBalance = spendableRaw,
                    spendableDecimals = decimals,
                    spendableFormatted = spendableFormatted,
                    requiredFeeRaw = requiredFeeRaw,
                    requiredFeeDecimals = decimals,
                    blockingReason = DaoBlockingReason.TREASURY_UNCONFIGURED,
                    blockingMessage = "DAO treasury address for ${selectedAsset.network.displayName} is not configured (DAO_TREASURY_${selectedAsset.network.name})."
                )
            }

            if (balanceState == null ||
                balanceState.status != AssetSyncStatus.LOADED ||
                balanceState.isCachedFallback ||
                decimals == null
            ) {
                return DaoEligibilityState(
                    isJapIdConnected = true,
                    japIdDomain = japDomain,
                    japIdVerificationLevel = profileState.japIdVerificationLevel,
                    isWalletConnected = true,
                    walletAddress = walletAddress,
                    selectedAsset = selectedAsset,
                    treasuryAddress = treasuryAddress,
                    spendableRawBalance = spendableRaw,
                    spendableDecimals = decimals,
                    spendableFormatted = spendableFormatted,
                    requiredFeeRaw = requiredFeeRaw,
                    requiredFeeDecimals = decimals,
                    blockingReason = DaoBlockingReason.BALANCE_UNAVAILABLE,
                    blockingMessage = balanceState?.errorMessage
                        ?: "Syncing live ${selectedAsset.displayNetworkTitle} balance from RPC…"
                )
            }

            if (selectedAsset.id == WalletAssetRegistry.SOLANA_JAP.id && !balanceState.isMintVerified) {
                return DaoEligibilityState(
                    isJapIdConnected = true,
                    japIdDomain = japDomain,
                    japIdVerificationLevel = profileState.japIdVerificationLevel,
                    isWalletConnected = true,
                    walletAddress = walletAddress,
                    selectedAsset = selectedAsset,
                    treasuryAddress = treasuryAddress,
                    spendableRawBalance = spendableRaw,
                    spendableDecimals = decimals,
                    spendableFormatted = spendableFormatted,
                    requiredFeeRaw = requiredFeeRaw,
                    requiredFeeDecimals = decimals,
                    blockingReason = DaoBlockingReason.MINT_UNVERIFIED,
                    blockingMessage = balanceState.mintVerificationNote
                        ?: "Solana JAP mint could not be verified on-chain."
                )
            }

            if (requiredFeeRaw != null && spendableRaw < requiredFeeRaw) {
                return DaoEligibilityState(
                    isJapIdConnected = true,
                    japIdDomain = japDomain,
                    japIdVerificationLevel = profileState.japIdVerificationLevel,
                    isWalletConnected = true,
                    walletAddress = walletAddress,
                    selectedAsset = selectedAsset,
                    treasuryAddress = treasuryAddress,
                    spendableRawBalance = spendableRaw,
                    spendableDecimals = decimals,
                    spendableFormatted = spendableFormatted,
                    requiredFeeRaw = requiredFeeRaw,
                    requiredFeeDecimals = decimals,
                    blockingReason = DaoBlockingReason.INSUFFICIENT_JAP_BALANCE,
                    blockingMessage = "Need ${cause?.votingFeeJap} JAP (${selectedAsset.network.displayName}) voting fee. Available: $spendableFormatted JAP."
                )
            }

            if (solanaPlan != null && solanaPlan.senderSolLamports < solanaPlan.totalSolLamportsRequired) {
                val neededSol = WalletAssetRegistry.rawUnitsToDecimal(
                    BigInteger.valueOf(solanaPlan.totalSolLamportsRequired),
                    9
                ).stripTrailingZeros().toPlainString()
                return DaoEligibilityState(
                    isJapIdConnected = true,
                    japIdDomain = japDomain,
                    japIdVerificationLevel = profileState.japIdVerificationLevel,
                    isWalletConnected = true,
                    walletAddress = walletAddress,
                    selectedAsset = selectedAsset,
                    treasuryAddress = treasuryAddress,
                    spendableRawBalance = spendableRaw,
                    spendableDecimals = decimals,
                    spendableFormatted = spendableFormatted,
                    requiredFeeRaw = requiredFeeRaw,
                    requiredFeeDecimals = decimals,
                    requiredSolLamports = solanaPlan.totalSolLamportsRequired,
                    senderSolLamports = solanaPlan.senderSolLamports,
                    needsTreasuryAtaCreation = solanaPlan.needsAtaCreation,
                    blockingReason = DaoBlockingReason.INSUFFICIENT_GAS_OR_RENT,
                    blockingMessage = "Need ~$neededSol SOL for Solana voting fee transaction" +
                        if (solanaPlan.needsAtaCreation) " and treasury ATA rent." else "."
                )
            }

            return DaoEligibilityState(
                isJapIdConnected = true,
                japIdDomain = japDomain,
                japIdVerificationLevel = profileState.japIdVerificationLevel,
                isWalletConnected = true,
                walletAddress = walletAddress,
                selectedAsset = selectedAsset,
                treasuryAddress = treasuryAddress,
                spendableRawBalance = spendableRaw,
                spendableDecimals = decimals,
                spendableFormatted = spendableFormatted,
                requiredFeeRaw = requiredFeeRaw,
                requiredFeeDecimals = decimals,
                requiredSolLamports = solanaPlan?.totalSolLamportsRequired,
                senderSolLamports = solanaPlan?.senderSolLamports,
                needsTreasuryAtaCreation = solanaPlan?.needsAtaCreation == true,
                blockingReason = DaoBlockingReason.NONE,
                blockingMessage = null
            )
        }

        fun defaultEcosystemCauses(nowMs: Long = System.currentTimeMillis()): List<DaoCause> {
            val dayMs = 86_400_000L
            return listOf(
                DaoCause(
                    id = "cause-jip-101-creator-pool",
                    proposalCode = "JIP-101",
                    title = "Boost Creator Live Tipping & Video Reward Pool",
                    summary = "Route an extra 5% of verified ecosystem marketplace fees to active creators publishing upright short-form video and hosting moderated livestreams.",
                    category = "Creator Economy",
                    proposerJapId = "creators.jap",
                    proposerDisplay = "JapX Creator Guild",
                    impactHighlights = listOf(
                        "+5% fee share allocated to verified live & video creators",
                        "Weekly automatic settlement to linked Turnkey wallets",
                        "Requires verified JAP ID anti-bot threshold for recipients"
                    ),
                    votingFeeJap = "1000",
                    votesFor = 184,
                    votesAgainst = 22,
                    quorumVotes = 250,
                    totalFeeCollectedRaw = "0",
                    feeDecimals = 9,
                    status = "ACTIVE",
                    deadlineLabel = "Ends in 6 days",
                    closesAtEpochMs = nowMs + 6 * dayMs
                ),
                DaoCause(
                    id = "cause-jip-102-east-africa-fund",
                    proposalCode = "JIP-102",
                    title = "East Africa & MENA Emerging Creator Grant Fund",
                    summary = "Establish a transparent multi-milestone treasury grant pool onboarding mobile-first filmmakers, musicians, and Web3 educators across Nairobi, Lagos, and Dubai.",
                    category = "Community Impact",
                    proposerJapId = "nairobi.kenya",
                    proposerDisplay = "Nairobi Digital Collective",
                    impactHighlights = listOf(
                        "Quarterly micro-grants disbursed on Solana JAP",
                        "Open public ledger audits via JapX DAO receipts",
                        "Supports 150 verified onboarding cohorts"
                    ),
                    votingFeeJap = "1000",
                    votesFor = 142,
                    votesAgainst = 19,
                    quorumVotes = 200,
                    totalFeeCollectedRaw = "0",
                    feeDecimals = 9,
                    status = "ACTIVE",
                    deadlineLabel = "Ends in 9 days",
                    closesAtEpochMs = nowMs + 9 * dayMs
                ),
                DaoCause(
                    id = "cause-jip-103-marketplace-fee-tier",
                    proposalCode = "JIP-103",
                    title = "Lower Verified Seller Marketplace Fee to 1.5%",
                    summary = "Reduce platform commission on Marketplace V2 commercial music, video, and NFT rights sales from 2.5% to 1.5% for sellers holding a verified JAP ID.",
                    category = "Protocol Fees",
                    proposerJapId = "studios.dubai",
                    proposerDisplay = "Marketplace V2 Working Group",
                    impactHighlights = listOf(
                        "2.5% -> 1.5% fee discount for JAP ID verified creators",
                        "Preserves creator royalty splits on every resale",
                        "Applies uniformly to Solana & Ethereum JAP checkouts"
                    ),
                    votingFeeJap = "1500",
                    votesFor = 211,
                    votesAgainst = 31,
                    quorumVotes = 300,
                    totalFeeCollectedRaw = "0",
                    feeDecimals = 9,
                    status = "ACTIVE",
                    deadlineLabel = "Ends in 11 days",
                    closesAtEpochMs = nowMs + 11 * dayMs
                ),
                DaoCause(
                    id = "cause-jip-104-royalty-audit",
                    proposalCode = "JIP-104",
                    title = "Independent Smart Contract & Escrow Security Audit",
                    summary = "Fund an external security audit covering Marketplace V2 escrow release proofs, on-chain JAP settlement verification, and anti-replay ballot verification.",
                    category = "Security",
                    proposerJapId = "security.jap",
                    proposerDisplay = "JapX Security Council",
                    impactHighlights = listOf(
                        "Covers Solana SPL & Ethereum ERC-20 settlement paths",
                        "Public vulnerability disclosure bounty pool",
                        "Audit report published directly in-app"
                    ),
                    votingFeeJap = "2000",
                    votesFor = 165,
                    votesAgainst = 8,
                    quorumVotes = 200,
                    totalFeeCollectedRaw = "0",
                    feeDecimals = 9,
                    status = "ACTIVE",
                    deadlineLabel = "Ends in 14 days",
                    closesAtEpochMs = nowMs + 14 * dayMs
                ),
                DaoCause(
                    id = "cause-jip-105-hls-cdn",
                    proposalCode = "JIP-105",
                    title = "Low-Latency Adaptive HLS & Vertical Stream Relay",
                    summary = "Upgrade global edge transcoding and CDN nodes so portrait creator livestreams and 4K feeds load instantaneously across mobile networks.",
                    category = "Infrastructure",
                    proposerJapId = "infra.singapore",
                    proposerDisplay = "Edge Streaming Taskforce",
                    impactHighlights = listOf(
                        "Adaptive bitrate streaming for low-bandwidth regions",
                        "Portrait aspect-ratio preservation from capture to replay",
                        "Zero extra cost to creator uploads"
                    ),
                    votingFeeJap = "1000",
                    votesFor = 119,
                    votesAgainst = 27,
                    quorumVotes = 220,
                    totalFeeCollectedRaw = "0",
                    feeDecimals = 9,
                    status = "ACTIVE",
                    deadlineLabel = "Ends in 16 days",
                    closesAtEpochMs = nowMs + 16 * dayMs
                ),
                DaoCause(
                    id = "cause-jip-106-copyright-shield",
                    proposalCode = "JIP-106",
                    title = "Creator Copyright Arbitration & Appeal Board",
                    summary = "Establish an elected 5-seat panel of verified JAP ID music and visual artists to fast-track marketplace rights disputes and model release appeals.",
                    category = "Creator Rights",
                    proposerJapId = "rights.jap",
                    proposerDisplay = "Open Rights Coalition",
                    impactHighlights = listOf(
                        "48-hour SLA on escrow dispute reviews",
                        "Protects model releases & split-sheet collaborators",
                        "Quarterly juror rotation voted by DAO members"
                    ),
                    votingFeeJap = "1500",
                    votesFor = 94,
                    votesAgainst = 14,
                    quorumVotes = 180,
                    totalFeeCollectedRaw = "0",
                    feeDecimals = 9,
                    status = "ACTIVE",
                    deadlineLabel = "Ends in 20 days",
                    closesAtEpochMs = nowMs + 20 * dayMs
                )
            )
        }
    }

    private fun DaoCauseEntity.toModel(): DaoCause {
        val highlights = runCatching { stringListAdapter.fromJson(impactHighlightsJson) }
            .getOrNull()
            .orEmpty()
        return DaoCause(
            id = id,
            proposalCode = proposalCode,
            title = title,
            summary = summary,
            category = category,
            proposerJapId = proposerJapId,
            proposerDisplay = proposerDisplay,
            impactHighlights = highlights,
            votingFeeJap = votingFeeJap,
            votesFor = votesFor,
            votesAgainst = votesAgainst,
            quorumVotes = quorumVotes,
            totalFeeCollectedRaw = totalFeeCollectedRaw,
            feeDecimals = feeDecimals,
            status = status,
            deadlineLabel = deadlineLabel,
            closesAtEpochMs = closesAtEpochMs
        )
    }

    private fun DaoCause.toEntity(): DaoCauseEntity = DaoCauseEntity(
        id = id,
        proposalCode = proposalCode,
        title = title,
        summary = summary,
        category = category,
        proposerJapId = proposerJapId,
        proposerDisplay = proposerDisplay,
        impactHighlightsJson = runCatching { stringListAdapter.toJson(impactHighlights) }.getOrDefault("[]"),
        votingFeeJap = votingFeeJap,
        votesFor = votesFor,
        votesAgainst = votesAgainst,
        quorumVotes = quorumVotes,
        totalFeeCollectedRaw = totalFeeCollectedRaw,
        feeDecimals = feeDecimals,
        status = status,
        deadlineLabel = deadlineLabel,
        closesAtEpochMs = closesAtEpochMs,
        updatedAtEpochMs = System.currentTimeMillis()
    )

    private fun DaoVoteEntity.toModel(): DaoVoteReceipt = DaoVoteReceipt(
        id = id,
        causeId = causeId,
        causeTitle = causeTitle,
        proposalCode = proposalCode,
        choice = if (choice.equals("AGAINST", ignoreCase = true)) VoteChoice.AGAINST else VoteChoice.FOR,
        voterJapId = voterJapId,
        voterWalletAddress = voterWalletAddress,
        assetId = assetId,
        networkName = networkName,
        feeAmountJap = feeAmountJap,
        feeAmountRaw = feeAmountRaw,
        feeDecimals = feeDecimals,
        transactionSignature = transactionSignature,
        ballotSignatureProof = ballotSignatureProof,
        idempotencyKey = idempotencyKey,
        backendSyncStatus = backendSyncStatus,
        createdAtEpochMs = createdAtEpochMs
    )

    private fun DaoVoteReceipt.toEntity(): DaoVoteEntity = DaoVoteEntity(
        id = id,
        causeId = causeId,
        causeTitle = causeTitle,
        proposalCode = proposalCode,
        choice = choice.name,
        voterJapId = voterJapId.trim().lowercase(),
        voterWalletAddress = voterWalletAddress,
        assetId = assetId,
        networkName = networkName,
        feeAmountJap = feeAmountJap,
        feeAmountRaw = feeAmountRaw,
        feeDecimals = feeDecimals,
        transactionSignature = transactionSignature,
        ballotSignatureProof = ballotSignatureProof,
        idempotencyKey = idempotencyKey,
        backendSyncStatus = backendSyncStatus,
        createdAtEpochMs = createdAtEpochMs
    )

    private fun maxBigIntString(first: String, second: String): String {
        val a = first.toBigIntegerOrNull() ?: BigInteger.ZERO
        val b = second.toBigIntegerOrNull() ?: BigInteger.ZERO
        return if (a >= b) a.toString() else b.toString()
    }
}

object DaoGovernanceRepositoryProvider {
    @Volatile
    private var instance: DaoGovernanceRepository? = null

    fun get(context: Context): DaoGovernanceRepository {
        return instance ?: synchronized(this) {
            instance ?: DaoGovernanceRepository(
                dao = AppDatabase.getDatabase(context).daoGovernanceDao(),
                gateway = DefaultDaoGateway()
            ).also { instance = it }
        }
    }
}
