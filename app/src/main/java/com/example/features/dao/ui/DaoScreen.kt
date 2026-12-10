package com.example.features.dao.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.HowToVote
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.network.BlockchainNetwork
import com.example.features.dao.data.DaoBlockingReason
import com.example.features.dao.data.DaoCause
import com.example.features.dao.data.DaoEligibilityState
import com.example.features.dao.data.DaoGovernanceRepositoryProvider
import com.example.features.dao.data.DaoVoteReceipt
import com.example.features.dao.data.VoteChoice
import com.example.features.wallet.data.WalletAssetRegistry
import com.example.ui.components.JapXBrandLogo
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Emerald500
import com.example.ui.theme.Emerald600
import com.example.ui.theme.Gold400
import com.example.ui.theme.Gold500
import com.example.ui.theme.Gold600
import com.example.ui.theme.Rose400
import com.example.ui.theme.Rose500
import com.example.ui.theme.Rose600
import com.example.ui.theme.Slate100
import com.example.ui.theme.Slate200
import com.example.ui.theme.Slate300
import com.example.ui.theme.Slate400
import com.example.ui.theme.Slate50
import com.example.ui.theme.Slate700
import com.example.ui.theme.Slate800
import com.example.ui.theme.Slate900
import com.example.ui.theme.Slate950
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DaoScreen(
    onBack: () -> Unit = {},
    onNavigateToWallet: () -> Unit = {},
    onNavigateToJapId: () -> Unit = {},
    injectedViewModel: DaoViewModel? = null
) {
    val context = LocalContext.current
    val resolvedViewModel: DaoViewModel = injectedViewModel ?: viewModel(
        factory = remember(context) {
            DaoViewModelFactory(DaoGovernanceRepositoryProvider.get(context))
        }
    )
    val state by resolvedViewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.statusMessage, state.errorMessage) {
        val msg = state.errorMessage ?: state.statusMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            resolvedViewModel.clearStatusMessage()
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("dao_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = Slate50
                        )
                    }
                },
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        JapXBrandLogo(modifier = Modifier.size(26.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "DAO Governance",
                                fontWeight = FontWeight.Bold,
                                color = Slate50,
                                fontSize = 18.sp
                            )
                            Text(
                                text = "JAP ID + JapX Wallet Voting",
                                color = Slate400,
                                fontSize = 11.sp
                            )
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = { resolvedViewModel.refresh() },
                        enabled = !state.isRefreshing,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("dao_refresh_button")
                    ) {
                        if (state.isRefreshing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = Gold400
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Refresh causes and balances",
                                tint = Gold400
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Slate950)
            )
        },
        containerColor = Slate950
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            TabRow(
                selectedTabIndex = state.activeTab.ordinal,
                containerColor = Slate950,
                contentColor = Gold400,
                indicator = { tabPositions ->
                    TabRowDefaults.SecondaryIndicator(
                        modifier = Modifier.tabIndicatorOffset(tabPositions[state.activeTab.ordinal]),
                        color = Gold500
                    )
                }
            ) {
                DaoTab.entries.forEach { tab ->
                    val label = if (tab == DaoTab.MY_VOTES) {
                        "My Votes (${state.votesByCauseId.size})"
                    } else {
                        "Ecosystem Causes (${state.causes.size})"
                    }
                    Tab(
                        selected = state.activeTab == tab,
                        onClick = { resolvedViewModel.selectTab(tab) },
                        text = {
                            Text(
                                text = label,
                                fontWeight = if (state.activeTab == tab) FontWeight.Bold else FontWeight.Medium,
                                color = if (state.activeTab == tab) Gold400 else Slate400
                            )
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag(
                                if (tab == DaoTab.ACTIVE_CAUSES) "dao_tab_active_causes" else "dao_tab_my_votes"
                            )
                    )
                }
            }

            if (state.activeTab == DaoTab.ACTIVE_CAUSES) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("dao_causes_list"),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item {
                        DaoReadinessCard(
                            state = state,
                            onConnectJapId = onNavigateToJapId,
                            onConnectWallet = onNavigateToWallet,
                            onSelectAsset = resolvedViewModel::selectAsset
                        )
                    }

                    item {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(vertical = 2.dp)
                        ) {
                            items(state.categories) { category ->
                                val selected = state.selectedCategory == category
                                FilterChip(
                                    selected = selected,
                                    onClick = { resolvedViewModel.selectCategory(category) },
                                    label = { Text(category, fontSize = 12.sp) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = Gold500.copy(alpha = 0.2f),
                                        selectedLabelColor = Gold400,
                                        containerColor = Slate900,
                                        labelColor = Slate300
                                    ),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("dao_category_${category.lowercase().replace(" ", "_")}")
                                )
                            }
                        }
                    }

                    items(state.filteredCauses, key = { it.id }) { cause ->
                        DaoCauseCard(
                            cause = cause,
                            existingVote = state.votesByCauseId[cause.id],
                            onVoteFor = { resolvedViewModel.requestVote(cause, VoteChoice.FOR) },
                            onVoteAgainst = { resolvedViewModel.requestVote(cause, VoteChoice.AGAINST) },
                            onViewReceipt = { receipt -> resolvedViewModel.openReceipt(receipt) }
                        )
                    }
                }
            } else {
                val visibleReceipts = if (state.profileState.isJapIdConnected) {
                    state.votes.filter {
                        it.voterJapId.equals(state.profileState.japIdDomain, ignoreCase = true)
                    }
                } else {
                    state.votes
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (visibleReceipts.isEmpty()) {
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = Slate900),
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.HowToVote,
                                        contentDescription = null,
                                        tint = Slate400,
                                        modifier = Modifier.size(40.dp)
                                    )
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Text(
                                        text = "No governance votes recorded yet",
                                        color = Slate50,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = "Connect your JAP ID and JapX Wallet, then vote For or Against on active ecosystem causes.",
                                        color = Slate400,
                                        fontSize = 13.sp
                                    )
                                    Spacer(modifier = Modifier.height(14.dp))
                                    Button(
                                        onClick = { resolvedViewModel.selectTab(DaoTab.ACTIVE_CAUSES) },
                                        colors = ButtonDefaults.buttonColors(containerColor = Gold600),
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Text("Browse Causes", color = Slate950, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    } else {
                        items(visibleReceipts, key = { it.id }) { receipt ->
                            DaoVoteReceiptSummaryCard(
                                receipt = receipt,
                                onClick = { resolvedViewModel.openReceipt(receipt) }
                            )
                        }
                    }
                }
            }
        }
    }

    if (state.blockerDialogReason != null) {
        val reason = state.blockerDialogReason!!
        AlertDialog(
            onDismissRequest = { resolvedViewModel.dismissBlockerDialog() },
            containerColor = Slate900,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (reason == DaoBlockingReason.MISSING_JAP_ID) {
                            Icons.Default.Badge
                        } else {
                            Icons.Default.AccountBalanceWallet
                        },
                        contentDescription = null,
                        tint = Gold400
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (reason == DaoBlockingReason.MISSING_JAP_ID) {
                            "JAP ID Required"
                        } else {
                            "JapX Wallet Required"
                        },
                        color = Slate50,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            text = {
                Text(
                    text = state.blockerDialogMessage.orEmpty(),
                    color = Slate300,
                    fontSize = 14.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        resolvedViewModel.dismissBlockerDialog()
                        if (reason == DaoBlockingReason.MISSING_JAP_ID) {
                            onNavigateToJapId()
                        } else {
                            onNavigateToWallet()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Gold600),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag(
                            if (reason == DaoBlockingReason.MISSING_JAP_ID) {
                                "dao_blocker_connect_japid"
                            } else {
                                "dao_blocker_connect_wallet"
                            }
                        )
                ) {
                    Text(
                        text = if (reason == DaoBlockingReason.MISSING_JAP_ID) {
                            "Connect JAP ID"
                        } else {
                            "Open JapX Wallet"
                        },
                        color = Slate950,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { resolvedViewModel.dismissBlockerDialog() },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Cancel", color = Slate400)
                }
            }
        )
    }

    val pending = state.pendingVote
    if (pending != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { resolvedViewModel.dismissPendingVote() },
            sheetState = sheetState,
            containerColor = Slate900
        ) {
            AuthorizeVoteSheetContent(
                pending = pending,
                eligibility = state.pendingVoteEligibility ?: state.eligibility,
                isCheckingEligibility = state.isCheckingEligibility,
                isSubmittingVote = state.isSubmittingVote,
                errorMessage = state.errorMessage,
                onConfirm = { resolvedViewModel.confirmPendingVote() },
                onCancel = { resolvedViewModel.dismissPendingVote() },
                onNavigateToWallet = {
                    resolvedViewModel.dismissPendingVote()
                    onNavigateToWallet()
                }
            )
        }
    }

    val receipt = state.lastConfirmedReceipt
    if (receipt != null) {
        DaoVoteReceiptDialog(
            receipt = receipt,
            onDismiss = { resolvedViewModel.dismissReceipt() }
        )
    }
}

@Composable
private fun DaoReadinessCard(
    state: DaoUiState,
    onConnectJapId: () -> Unit,
    onConnectWallet: () -> Unit,
    onSelectAsset: (com.example.features.wallet.data.WalletTokenConfig) -> Unit
) {
    val profile = state.profileState
    val wallet = state.walletState
    val japConnected = profile.isJapIdConnected && profile.japIdDomain.isNotBlank()
    val walletAddr = wallet.addressFor(state.selectedAsset.network)
    val walletConnected = wallet.isAuthenticated && !walletAddr.isNullOrBlank()

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("dao_readiness_card"),
        colors = CardDefaults.cardColors(containerColor = Slate900),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (japConnected && walletConnected) Emerald500.copy(alpha = 0.45f) else Gold500.copy(alpha = 0.45f)
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Security,
                        contentDescription = null,
                        tint = Gold400,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Voter Eligibility & Fee Rail",
                        color = Slate50,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                }
                Surface(
                    color = Slate800,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = "${state.votesByCauseId.size}/${state.causes.size} Voted",
                        color = Gold400,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            // Gate 1: JAP ID Identity
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (japConnected) Icons.Default.CheckCircle else Icons.Default.Badge,
                        contentDescription = "JAP ID status",
                        tint = if (japConnected) Emerald400 else Gold400,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = if (japConnected) profile.japIdDomain else "JAP ID not connected",
                            color = Slate50,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp
                        )
                        Text(
                            text = if (japConnected) {
                                "${profile.japIdVerificationLevel} · Score ${profile.japIdReputationScore}"
                            } else {
                                "Required for verified 1-ID-per-cause voting"
                            },
                            color = Slate400,
                            fontSize = 12.sp
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                OutlinedButton(
                    onClick = onConnectJapId,
                    border = BorderStroke(1.dp, if (japConnected) Slate700 else Gold500),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("dao_connect_japid_button")
                ) {
                    Text(
                        text = if (japConnected) "Manage" else "Connect ID",
                        color = if (japConnected) Slate200 else Gold400,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            HorizontalDivider(color = Slate800)

            // Gate 2: JapX Turnkey Wallet & Live $JAP Balance
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (walletConnected) Icons.Default.CheckCircle else Icons.Default.AccountBalanceWallet,
                        contentDescription = "JapX Wallet status",
                        tint = if (walletConnected) Emerald400 else Gold400,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = if (walletConnected) {
                                "Wallet ${walletAddr!!.take(6)}…${walletAddr.takeLast(4)}"
                            } else {
                                "JapX Wallet not connected"
                            },
                            color = Slate50,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp
                        )
                        Text(
                            text = if (walletConnected) {
                                "Spendable: ${state.eligibility.spendableFormatted} JAP (${state.selectedAsset.network.displayName})"
                            } else {
                                "Required to pay voting fee & sign ballot"
                            },
                            color = if (walletConnected) Emerald400 else Slate400,
                            fontSize = 12.sp
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                OutlinedButton(
                    onClick = onConnectWallet,
                    border = BorderStroke(1.dp, if (walletConnected) Slate700 else Gold500),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("dao_connect_wallet_button")
                ) {
                    Text(
                        text = if (walletConnected) "Wallet" else "Connect Wallet",
                        color = if (walletConnected) Slate200 else Gold400,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            // Supported Fee Rail Selection (Solana JAP vs Ethereum JAP)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val assets = listOf(WalletAssetRegistry.SOLANA_JAP, WalletAssetRegistry.ETHEREUM_JAP)
                assets.forEach { asset ->
                    val isSelected = state.selectedAsset.id == asset.id
                    FilterChip(
                        selected = isSelected,
                        onClick = { onSelectAsset(asset) },
                        label = {
                            Text(
                                text = if (asset.network == BlockchainNetwork.SOLANA) "Solana JAP" else "Ethereum JAP",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Emerald500.copy(alpha = 0.2f),
                            selectedLabelColor = Emerald400,
                            containerColor = Slate800,
                            labelColor = Slate300
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag(
                                if (asset.network == BlockchainNetwork.SOLANA) "dao_asset_sol_jap" else "dao_asset_eth_jap"
                            )
                    )
                }
            }

            if (state.eligibility.blockingReason == DaoBlockingReason.TREASURY_UNCONFIGURED) {
                Surface(
                    color = Rose600.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = null,
                            tint = Rose400,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = state.eligibility.blockingMessage.orEmpty(),
                            color = Rose400,
                            fontSize = 11.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DaoCauseCard(
    cause: DaoCause,
    existingVote: DaoVoteReceipt?,
    onVoteFor: () -> Unit,
    onVoteAgainst: () -> Unit,
    onViewReceipt: (DaoVoteReceipt) -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("dao_cause_card_${cause.id}"),
        colors = CardDefaults.cardColors(containerColor = Slate900),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (existingVote != null) Emerald500.copy(alpha = 0.4f) else Slate800
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = Gold500.copy(alpha = 0.18f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = cause.proposalCode,
                            color = Gold400,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    Surface(
                        color = Slate800,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = cause.category,
                            color = Slate300,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
                Surface(
                    color = Emerald500.copy(alpha = 0.15f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = "Fee: ${cause.votingFeeJap} JAP",
                        color = Emerald400,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Text(
                text = cause.title,
                color = Slate50,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            )

            Text(
                text = cause.summary,
                color = Slate300,
                fontSize = 13.sp,
                lineHeight = 19.sp
            )

            if (cause.impactHighlights.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    cause.impactHighlights.take(3).forEach { highlight ->
                        Text(
                            text = "• $highlight",
                            color = Slate400,
                            fontSize = 12.sp
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Proposer: ${cause.proposerJapId}",
                    color = Slate400,
                    fontSize = 11.sp
                )
                Text(
                    text = cause.deadlineLabel,
                    color = Slate400,
                    fontSize = 11.sp
                )
            }

            LinearProgressIndicator(
                progress = { cause.forRatio },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp)),
                color = Emerald500,
                trackColor = Rose500.copy(alpha = 0.7f)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "For: ${cause.votesFor}",
                    color = Emerald400,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Quorum ${cause.totalVotes}/${cause.quorumVotes}",
                    color = Slate400,
                    fontSize = 12.sp
                )
                Text(
                    text = "Against: ${cause.votesAgainst}",
                    color = Rose400,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            if (existingVote != null) {
                Surface(
                    color = Emerald600.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Voted ${existingVote.choice.label} · ${existingVote.feeAmountJap} JAP paid",
                                color = Emerald400,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                            Text(
                                text = "ID ${existingVote.voterJapId} · Tx ${existingVote.transactionSignature.take(10)}…",
                                color = Slate300,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        TextButton(
                            onClick = { onViewReceipt(existingVote) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("dao_view_receipt_${cause.id}")
                        ) {
                            Text("Receipt", color = Gold400, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onVoteFor,
                        colors = ButtonDefaults.buttonColors(containerColor = Emerald600),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("dao_vote_for_${cause.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.ThumbUp,
                            contentDescription = "Vote For ${cause.proposalCode}",
                            modifier = Modifier.size(16.dp),
                            tint = Slate50
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Vote For", color = Slate50, fontWeight = FontWeight.Bold)
                    }

                    Button(
                        onClick = onVoteAgainst,
                        colors = ButtonDefaults.buttonColors(containerColor = Rose600),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("dao_vote_against_${cause.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.ThumbDown,
                            contentDescription = "Vote Against ${cause.proposalCode}",
                            modifier = Modifier.size(16.dp),
                            tint = Slate50
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Against", color = Slate50, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun AuthorizeVoteSheetContent(
    pending: PendingVoteAction,
    eligibility: DaoEligibilityState,
    isCheckingEligibility: Boolean,
    isSubmittingVote: Boolean,
    errorMessage: String?,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    onNavigateToWallet: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp)
            .testTag("dao_confirm_vote_sheet"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Authorize Ecosystem Vote",
            color = Slate50,
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "${pending.cause.proposalCode}: ${pending.cause.title}",
            color = Slate300,
            fontSize = 14.sp
        )

        Card(
            colors = CardDefaults.cardColors(containerColor = Slate800),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SheetMetaRow(
                    label = "Your Vote",
                    value = pending.choice.label.uppercase(),
                    valueColor = if (pending.choice == VoteChoice.FOR) Emerald400 else Rose400
                )
                SheetMetaRow(
                    label = "Verified JAP ID",
                    value = "${eligibility.japIdDomain} (${eligibility.japIdVerificationLevel})",
                    valueColor = Gold400
                )
                SheetMetaRow(
                    label = "Wallet & Rail",
                    value = "${eligibility.selectedAsset.displayNetworkTitle} · ${eligibility.walletAddress?.take(6).orEmpty()}…${eligibility.walletAddress?.takeLast(4).orEmpty()}",
                    valueColor = Slate100
                )
                SheetMetaRow(
                    label = "Spendable Balance",
                    value = "${eligibility.spendableFormatted} JAP",
                    valueColor = Emerald400
                )
                SheetMetaRow(
                    label = "Voting Fee Deducted",
                    value = "${pending.cause.votingFeeJap} JAP",
                    valueColor = Gold400
                )
                eligibility.treasuryAddress?.let { treasury ->
                    SheetMetaRow(
                        label = "DAO Treasury",
                        value = "${treasury.take(8)}…${treasury.takeLast(6)}",
                        valueColor = Slate300
                    )
                }
            }
        }

        if (isCheckingEligibility) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = Gold400
                )
                Text(
                    text = "Verifying live on-chain balance and gas/rent requirements…",
                    color = Slate300,
                    fontSize = 12.sp
                )
            }
        } else if (!eligibility.canVote) {
            Surface(
                color = Rose600.copy(alpha = 0.16f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = eligibility.blockingMessage ?: "Account cannot complete this vote right now.",
                        color = Rose400,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                    if (eligibility.blockingReason == DaoBlockingReason.INSUFFICIENT_JAP_BALANCE ||
                        eligibility.blockingReason == DaoBlockingReason.INSUFFICIENT_GAS_OR_RENT
                    ) {
                        OutlinedButton(
                            onClick = onNavigateToWallet,
                            border = BorderStroke(1.dp, Gold500),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text("Open Wallet to Fund", color = Gold400, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        if (!errorMessage.isNullOrBlank()) {
            Text(
                text = errorMessage,
                color = Rose400,
                fontSize = 12.sp
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Lock,
                contentDescription = null,
                tint = Slate400,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = "Turnkey will deduct ${pending.cause.votingFeeJap} JAP to the DAO treasury and sign an immutable ballot proof.",
                color = Slate400,
                fontSize = 12.sp
            )
        }

        Button(
            onClick = onConfirm,
            enabled = !isCheckingEligibility && !isSubmittingVote && eligibility.canVote,
            colors = ButtonDefaults.buttonColors(containerColor = Gold600),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("dao_confirm_vote_button")
        ) {
            if (isSubmittingVote) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = Slate950
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Confirming Fee & Turnkey Signature…",
                    color = Slate950,
                    fontWeight = FontWeight.Bold
                )
            } else {
                Text(
                    text = "Pay ${pending.cause.votingFeeJap} JAP & Authorize Vote",
                    color = Slate950,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        TextButton(
            onClick = onCancel,
            enabled = !isSubmittingVote,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
        ) {
            Text("Cancel", color = Slate400)
        }
        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun SheetMetaRow(
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, color = Slate400, fontSize = 12.sp)
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = value,
            color = valueColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun DaoVoteReceiptSummaryCard(
    receipt: DaoVoteReceipt,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("dao_receipt_item_${receipt.causeId}"),
        colors = CardDefaults.cardColors(containerColor = Slate900),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, Slate800)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${receipt.proposalCode} · ${receipt.choice.label}",
                    color = if (receipt.choice == VoteChoice.FOR) Emerald400 else Rose400,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
                Text(
                    text = "-${receipt.feeAmountJap} JAP (${receipt.networkName})",
                    color = Gold400,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Text(
                text = receipt.causeTitle,
                color = Slate50,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp
            )
            Text(
                text = "JAP ID: ${receipt.voterJapId} · Tx: ${receipt.transactionSignature.take(14)}…",
                color = Slate400,
                fontSize = 12.sp
            )
            Text(
                text = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                    .format(Date(receipt.createdAtEpochMs)),
                color = Slate400,
                fontSize = 11.sp
            )
        }
    }
}

@Composable
private fun DaoVoteReceiptDialog(
    receipt: DaoVoteReceipt,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Slate900,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = "Vote verified",
                    tint = Emerald400
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Vote Verified & Recorded",
                    color = Slate50,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.testTag("dao_vote_receipt_dialog"),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "${receipt.proposalCode} — ${receipt.causeTitle}",
                    color = Slate100,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp
                )
                SheetMetaRow(
                    label = "Choice",
                    value = receipt.choice.label,
                    valueColor = if (receipt.choice == VoteChoice.FOR) Emerald400 else Rose400
                )
                SheetMetaRow(label = "JAP ID", value = receipt.voterJapId, valueColor = Gold400)
                SheetMetaRow(
                    label = "Fee Paid",
                    value = "${receipt.feeAmountJap} JAP (${receipt.networkName})",
                    valueColor = Emerald400
                )
                SheetMetaRow(
                    label = "Sync",
                    value = receipt.backendSyncStatus,
                    valueColor = Slate300
                )
                Text(
                    text = "On-Chain Tx: ${receipt.transactionSignature}",
                    color = Slate300,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = "Ballot Proof: ${receipt.ballotSignatureProof.take(36)}…",
                    color = Slate400,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = Emerald600),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("dao_receipt_done_button")
            ) {
                Text("Done", color = Slate50, fontWeight = FontWeight.Bold)
            }
        }
    )
}
