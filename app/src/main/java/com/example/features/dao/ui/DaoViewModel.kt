package com.example.features.dao.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.data.SocialProfileRepository
import com.example.core.data.UserProfileState
import com.example.features.dao.data.DaoBlockingReason
import com.example.features.dao.data.DaoCause
import com.example.features.dao.data.DaoEligibilityState
import com.example.features.dao.data.DaoGovernanceRepository
import com.example.features.dao.data.DaoTreasuryConfig
import com.example.features.dao.data.DaoVoteReceipt
import com.example.features.dao.data.VoteChoice
import com.example.features.wallet.data.TurnkeyWalletManager
import com.example.features.wallet.data.WalletAssetRegistry
import com.example.features.wallet.data.WalletTokenConfig
import com.example.features.wallet.data.WalletUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class DaoTab(val label: String) {
    ACTIVE_CAUSES("Active Causes"),
    MY_VOTES("My Votes")
}

data class PendingVoteAction(
    val cause: DaoCause,
    val choice: VoteChoice
)

data class DaoUiState(
    val causes: List<DaoCause> = emptyList(),
    val votes: List<DaoVoteReceipt> = emptyList(),
    val votesByCauseId: Map<String, DaoVoteReceipt> = emptyMap(),
    val profileState: UserProfileState = UserProfileState(),
    val walletState: WalletUiState = WalletUiState(),
    val selectedAsset: WalletTokenConfig = WalletAssetRegistry.SOLANA_JAP,
    val treasuryConfig: DaoTreasuryConfig = DaoTreasuryConfig(),
    val selectedCategory: String = "All",
    val activeTab: DaoTab = DaoTab.ACTIVE_CAUSES,
    val eligibility: DaoEligibilityState = DaoGovernanceRepository.evaluateEligibility(
        cause = null,
        profileState = UserProfileState(),
        walletState = WalletUiState(),
        selectedAsset = WalletAssetRegistry.SOLANA_JAP,
        treasuryConfig = DaoTreasuryConfig()
    ),
    val pendingVote: PendingVoteAction? = null,
    val pendingVoteEligibility: DaoEligibilityState? = null,
    val isCheckingEligibility: Boolean = false,
    val isSubmittingVote: Boolean = false,
    val isRefreshing: Boolean = false,
    val blockerDialogReason: DaoBlockingReason? = null,
    val blockerDialogMessage: String? = null,
    val lastConfirmedReceipt: DaoVoteReceipt? = null,
    val statusMessage: String? = null,
    val errorMessage: String? = null
) {
    val filteredCauses: List<DaoCause>
        get() = if (selectedCategory == "All") {
            causes
        } else {
            causes.filter { it.category.equals(selectedCategory, ignoreCase = true) }
        }

    val categories: List<String>
        get() = listOf("All") + causes.map { it.category }.distinct()
}

class DaoViewModel(
    private val repository: DaoGovernanceRepository,
    private val profileFlow: StateFlow<UserProfileState> = SocialProfileRepository.profileState,
    private val walletFlow: StateFlow<WalletUiState> = TurnkeyWalletManager.uiState
) : ViewModel() {

    private val selectedAssetFlow = MutableStateFlow(WalletAssetRegistry.SOLANA_JAP)
    private val treasuryConfigFlow = MutableStateFlow(DaoTreasuryConfig())

    private val _uiState = MutableStateFlow(
        DaoUiState(
            profileState = profileFlow.value,
            walletState = walletFlow.value,
            eligibility = DaoGovernanceRepository.evaluateEligibility(
                cause = null,
                profileState = profileFlow.value,
                walletState = walletFlow.value,
                selectedAsset = WalletAssetRegistry.SOLANA_JAP,
                treasuryConfig = DaoTreasuryConfig()
            )
        )
    )
    val uiState: StateFlow<DaoUiState> = _uiState.asStateFlow()

    init {
        observeState()
        refresh()
    }

    private fun observeState() {
        viewModelScope.launch {
            combine(
                repository.causesFlow,
                repository.votesFlow,
                profileFlow,
                walletFlow,
                selectedAssetFlow
            ) { causes, votes, profile, wallet, asset ->
                val normalizedJapId = profile.japIdDomain.trim().lowercase()
                val scopedVotes = if (normalizedJapId.isNotBlank()) {
                    votes.filter { it.voterJapId.equals(normalizedJapId, ignoreCase = true) }
                } else {
                    votes
                }
                val byCause = scopedVotes.associateBy { it.causeId }
                val config = treasuryConfigFlow.value
                val baseEligibility = DaoGovernanceRepository.evaluateEligibility(
                    cause = _uiState.value.pendingVote?.cause ?: causes.firstOrNull(),
                    profileState = profile,
                    walletState = wallet,
                    selectedAsset = asset,
                    treasuryConfig = config
                )
                Triple(
                    Pair(causes, votes),
                    Pair(byCause, baseEligibility),
                    Triple(profile, wallet, asset)
                )
            }.collect { (causesAndVotes, votesMapAndElig, identityTriple) ->
                val (causes, votes) = causesAndVotes
                val (byCause, eligibility) = votesMapAndElig
                val (profile, wallet, asset) = identityTriple
                _uiState.update { current ->
                    current.copy(
                        causes = causes,
                        votes = votes,
                        votesByCauseId = byCause,
                        profileState = profile,
                        walletState = wallet,
                        selectedAsset = asset,
                        treasuryConfig = treasuryConfigFlow.value,
                        eligibility = eligibility
                    )
                }
            }
        }
    }

    fun refresh() {
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshing = true, errorMessage = null) }
            repository.ensureSeededCauses()
            val remoteConfig = repository.refreshFromCloud()
            if (remoteConfig != null) {
                treasuryConfigFlow.value = remoteConfig
            }
            val current = _uiState.value
            val refreshedElig = repository.refreshAssetEligibility(
                cause = current.pendingVote?.cause ?: current.causes.firstOrNull(),
                profileState = current.profileState,
                walletState = current.walletState,
                selectedAsset = current.selectedAsset,
                treasuryConfig = treasuryConfigFlow.value
            )
            _uiState.update {
                it.copy(
                    isRefreshing = false,
                    treasuryConfig = treasuryConfigFlow.value,
                    eligibility = refreshedElig
                )
            }
        }
    }

    fun selectCategory(category: String) {
        _uiState.update { it.copy(selectedCategory = category) }
    }

    fun selectTab(tab: DaoTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun selectAsset(asset: WalletTokenConfig) {
        if (asset !in DaoGovernanceRepository.SUPPORTED_VOTING_ASSETS) return
        selectedAssetFlow.value = asset
        viewModelScope.launch {
            _uiState.update { it.copy(isCheckingEligibility = true, errorMessage = null) }
            val current = _uiState.value
            val updatedEligibility = repository.refreshAssetEligibility(
                cause = current.pendingVote?.cause ?: current.causes.firstOrNull(),
                profileState = current.profileState,
                walletState = current.walletState,
                selectedAsset = asset,
                treasuryConfig = treasuryConfigFlow.value
            )
            _uiState.update {
                it.copy(
                    selectedAsset = asset,
                    eligibility = updatedEligibility,
                    pendingVoteEligibility = if (it.pendingVote != null) updatedEligibility else null,
                    isCheckingEligibility = false
                )
            }
        }
    }

    fun requestVote(cause: DaoCause, choice: VoteChoice) {
        val current = _uiState.value
        val existingVote = current.votesByCauseId[cause.id]
        if (existingVote != null && current.profileState.isJapIdConnected) {
            _uiState.update {
                it.copy(
                    lastConfirmedReceipt = existingVote,
                    statusMessage = "${current.profileState.japIdDomain} already voted ${existingVote.choice.label} on ${cause.proposalCode}."
                )
            }
            return
        }

        if (!current.profileState.isJapIdConnected || current.profileState.japIdDomain.isBlank()) {
            _uiState.update {
                it.copy(
                    blockerDialogReason = DaoBlockingReason.MISSING_JAP_ID,
                    blockerDialogMessage = "To cast a valid JapX ecosystem vote, connect your JAP ID handle first so each cause stays sybil-resistant."
                )
            }
            return
        }

        val asset = current.selectedAsset
        val walletConnected = current.walletState.isAuthenticated &&
            !current.walletState.addressFor(asset.network).isNullOrBlank()
        if (!walletConnected) {
            _uiState.update {
                it.copy(
                    blockerDialogReason = DaoBlockingReason.MISSING_WALLET,
                    blockerDialogMessage = "Connect your JapX Wallet on ${asset.network.displayName} to pay the ${cause.votingFeeJap} JAP voting fee and sign your Turnkey ballot proof."
                )
            }
            return
        }

        val initialElig = DaoGovernanceRepository.evaluateEligibility(
            cause = cause,
            profileState = current.profileState,
            walletState = current.walletState,
            selectedAsset = asset,
            treasuryConfig = treasuryConfigFlow.value
        )

        _uiState.update {
            it.copy(
                pendingVote = PendingVoteAction(cause = cause, choice = choice),
                pendingVoteEligibility = initialElig,
                isCheckingEligibility = true,
                errorMessage = null,
                statusMessage = null
            )
        }

        viewModelScope.launch {
            val freshElig = repository.refreshAssetEligibility(
                cause = cause,
                profileState = _uiState.value.profileState,
                walletState = _uiState.value.walletState,
                selectedAsset = _uiState.value.selectedAsset,
                treasuryConfig = treasuryConfigFlow.value
            )
            _uiState.update { state ->
                if (state.pendingVote?.cause?.id == cause.id) {
                    state.copy(
                        eligibility = freshElig,
                        pendingVoteEligibility = freshElig,
                        isCheckingEligibility = false
                    )
                } else {
                    state.copy(isCheckingEligibility = false)
                }
            }
        }
    }

    fun confirmPendingVote() {
        val current = _uiState.value
        val pending = current.pendingVote ?: return
        if (current.isSubmittingVote) return

        viewModelScope.launch {
            _uiState.update { it.copy(isSubmittingVote = true, errorMessage = null, statusMessage = null) }
            val result = repository.castVote(
                causeId = pending.cause.id,
                choice = pending.choice,
                profileState = _uiState.value.profileState,
                walletState = _uiState.value.walletState,
                selectedAsset = _uiState.value.selectedAsset,
                treasuryConfig = treasuryConfigFlow.value
            )
            result.onSuccess { receipt ->
                _uiState.update {
                    it.copy(
                        isSubmittingVote = false,
                        pendingVote = null,
                        pendingVoteEligibility = null,
                        lastConfirmedReceipt = receipt,
                        statusMessage = "Vote ${receipt.choice.label} confirmed on ${receipt.proposalCode} (${receipt.feeAmountJap} JAP fee paid)."
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isSubmittingVote = false,
                        errorMessage = err.localizedMessage ?: "Unable to authorize and submit vote."
                    )
                }
            }
        }
    }

    fun dismissPendingVote() {
        if (_uiState.value.isSubmittingVote) return
        _uiState.update { it.copy(pendingVote = null, pendingVoteEligibility = null, errorMessage = null) }
    }

    fun dismissBlockerDialog() {
        _uiState.update { it.copy(blockerDialogReason = null, blockerDialogMessage = null) }
    }

    fun openReceipt(receipt: DaoVoteReceipt) {
        _uiState.update { it.copy(lastConfirmedReceipt = receipt) }
    }

    fun dismissReceipt() {
        _uiState.update { it.copy(lastConfirmedReceipt = null) }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null, errorMessage = null) }
    }
}

class DaoViewModelFactory(
    private val repository: DaoGovernanceRepository
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(DaoViewModel::class.java)) {
            return DaoViewModel(repository = repository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
