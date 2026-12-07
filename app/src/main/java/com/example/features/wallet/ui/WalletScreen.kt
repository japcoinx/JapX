package com.example.features.wallet.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MarkEmailRead
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.network.BlockchainNetwork
import com.example.core.network.MultiNetworkProvider
import com.example.features.wallet.data.AssetBalanceState
import com.example.features.wallet.data.AssetSyncStatus
import com.example.features.wallet.data.TokenStandard
import com.example.features.wallet.data.TurnkeyWalletManager
import com.example.features.wallet.data.WalletAssetRegistry
import com.example.features.wallet.data.WalletTokenConfig
import com.example.features.wallet.data.WalletUiState
import com.example.ui.components.JapXBrandLogo
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Emerald500
import com.example.ui.theme.Gold400
import com.example.ui.theme.Gold500
import com.example.ui.theme.Gold600
import com.example.ui.theme.Rose400
import com.example.ui.theme.Slate300
import com.example.ui.theme.Slate400
import com.example.ui.theme.Slate50
import com.example.ui.theme.Slate500
import com.example.ui.theme.Slate700
import com.example.ui.theme.Slate800
import com.example.ui.theme.Slate900
import com.example.ui.theme.Slate950
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WalletScreen() {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val clipboard = LocalClipboardManager.current
    val coroutineScope = rememberCoroutineScope()
    val walletState by TurnkeyWalletManager.uiState.collectAsState()

    var selectedBalance by remember { mutableStateOf("Overview (USD)") }
    val balances = listOf("Overview (USD)", "BTC", "ETH", "SOL", "POL", "JAP", "USDT", "USDC")

    var selectedAssetFilter by remember { mutableStateOf("All") }
    val assetFilters = listOf("All", "Bitcoin", "Ethereum", "Solana", "Polygon", "JAP", "Stables")

    var showDisburseSheet by remember { mutableStateOf(false) }
    var disburseInitialNetwork by remember { mutableStateOf(BlockchainNetwork.SOLANA) }
    var disburseInitialAsset by remember { mutableStateOf<String?>(null) }

    var showDepositSheet by remember { mutableStateOf(false) }
    var depositInitialNetwork by remember { mutableStateOf(BlockchainNetwork.BITCOIN) }
    var depositInitialAsset by remember { mutableStateOf<String?>(null) }

    var showSwapSheet by remember { mutableStateOf(false) }
    var showHistorySheet by remember { mutableStateOf(false) }
    var historyInitialFilter by remember { mutableStateOf("All") }
    var showSignSheet by remember { mutableStateOf(false) }

    val filteredAssets = remember(selectedAssetFilter) {
        when (selectedAssetFilter) {
            "Bitcoin" -> WalletAssetRegistry.assetsForNetwork(BlockchainNetwork.BITCOIN)
            "Ethereum" -> WalletAssetRegistry.assetsForNetwork(BlockchainNetwork.ETHEREUM)
            "Solana" -> WalletAssetRegistry.assetsForNetwork(BlockchainNetwork.SOLANA)
            "Polygon" -> WalletAssetRegistry.assetsForNetwork(BlockchainNetwork.POLYGON)
            "JAP" -> WalletAssetRegistry.allAssets.filter { it.symbol == "JAP" }
            "Stables" -> WalletAssetRegistry.allAssets.filter { it.symbol == "USDT" || it.symbol == "USDC" }
            else -> WalletAssetRegistry.allAssets
        }
    }

    LaunchedEffect(Unit, walletState.isAuthenticated) {
        if (walletState.isAuthenticated) {
            TurnkeyWalletManager.refreshBalancesAndHistory()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        JapXBrandLogo(modifier = Modifier.size(28.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("JapX Wallet", fontWeight = FontWeight.Bold)
                    }
                },
                actions = {
                    if (walletState.isAuthenticated) {
                        IconButton(
                            onClick = {
                                coroutineScope.launch { TurnkeyWalletManager.refreshBalancesAndHistory() }
                            },
                            modifier = Modifier.testTag("wallet_refresh_button")
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = "Refresh Balances", tint = Gold400)
                        }
                        IconButton(
                            onClick = {
                                coroutineScope.launch { TurnkeyWalletManager.logout() }
                            },
                            modifier = Modifier.testTag("wallet_logout_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "Lock & Sign Out", tint = Slate300)
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Slate950,
                    titleContentColor = Slate50
                )
            )
        },
        containerColor = Slate950
    ) { padding ->
        if (!walletState.isAuthenticated) {
            WalletOnboardingContent(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                walletState = walletState,
                activity = activity
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(horizontal = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                item {
                    ScrollableTabRow(
                        selectedTabIndex = balances.indexOf(selectedBalance).coerceAtLeast(0),
                        containerColor = Color.Transparent,
                        contentColor = Gold400,
                        edgePadding = 0.dp,
                        indicator = { tabPositions ->
                            val idx = balances.indexOf(selectedBalance).coerceAtLeast(0)
                            TabRowDefaults.SecondaryIndicator(
                                Modifier.tabIndicatorOffset(tabPositions[idx]),
                                color = Gold400
                            )
                        },
                        divider = {}
                    ) {
                        balances.forEach { title ->
                            Tab(
                                selected = selectedBalance == title,
                                onClick = { selectedBalance = title },
                                text = {
                                    Text(
                                        title,
                                        color = if (selectedBalance == title) Gold400 else Slate400,
                                        fontWeight = if (selectedBalance == title) FontWeight.Bold else FontWeight.Normal
                                    )
                                }
                            )
                        }
                    }
                }

                item {
                    PortfolioHeaderCard(
                        walletState = walletState,
                        selectedTab = selectedBalance,
                        onRefresh = {
                            coroutineScope.launch { TurnkeyWalletManager.refreshBalancesAndHistory() }
                        }
                    )
                }

                // Multi-Chain Wallet Addresses
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = Slate900),
                        border = BorderStroke(1.dp, Slate800),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                "Wallet Addresses",
                                color = Slate50,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                            VaultAddressRow(
                                chain = "Bitcoin (Mainnet)",
                                address = walletState.bitcoinAddress,
                                onCopy = { addr ->
                                    clipboard.setText(AnnotatedString(addr))
                                    Toast.makeText(context, "Bitcoin address copied", Toast.LENGTH_SHORT).show()
                                }
                            )
                            VaultAddressRow(
                                chain = "Solana (Mainnet)",
                                address = walletState.solanaAddress,
                                onCopy = { addr ->
                                    clipboard.setText(AnnotatedString(addr))
                                    Toast.makeText(context, "Solana address copied", Toast.LENGTH_SHORT).show()
                                }
                            )
                            VaultAddressRow(
                                chain = "Ethereum / Polygon (EVM)",
                                address = walletState.ethereumAddress,
                                onCopy = { addr ->
                                    clipboard.setText(AnnotatedString(addr))
                                    Toast.makeText(context, "EVM address copied", Toast.LENGTH_SHORT).show()
                                }
                            )
                        }
                    }
                }

                item { Spacer(modifier = Modifier.height(20.dp)) }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        WalletActionButton(
                            icon = Icons.AutoMirrored.Filled.CallMade,
                            label = "Send",
                            onClick = {
                                disburseInitialNetwork = BlockchainNetwork.BITCOIN
                                disburseInitialAsset = "BTC"
                                showDisburseSheet = true
                            },
                            containerColor = Gold600,
                            contentColor = Slate950,
                            testTag = "wallet_send_button"
                        )
                        WalletActionButton(
                            icon = Icons.AutoMirrored.Filled.CallReceived,
                            label = "Receive",
                            onClick = {
                                depositInitialNetwork = BlockchainNetwork.BITCOIN
                                depositInitialAsset = "BTC"
                                showDepositSheet = true
                            },
                            containerColor = Slate800,
                            contentColor = Slate50,
                            testTag = "wallet_deposit_button"
                        )
                        WalletActionButton(
                            icon = Icons.Default.SwapHoriz,
                            label = "Transfer",
                            onClick = { showSwapSheet = true },
                            containerColor = Slate800,
                            contentColor = Slate50,
                            testTag = "wallet_swap_button"
                        )
                        WalletActionButton(
                            icon = Icons.Default.History,
                            label = "History",
                            onClick = {
                                historyInitialFilter = "All"
                                showHistorySheet = true
                            },
                            containerColor = Slate800,
                            contentColor = Slate50,
                            testTag = "wallet_history_button"
                        )
                    }
                }

                item { Spacer(modifier = Modifier.height(24.dp)) }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Multichain Assets", color = Slate50, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Text(
                            if (walletState.isRefreshingBalances) "Syncing…" else "Sync RPC",
                            color = Gold400,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    coroutineScope.launch { TurnkeyWalletManager.refreshBalancesAndHistory() }
                                }
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        assetFilters.forEach { filter ->
                            AssetChip(filter, selectedAssetFilter == filter) {
                                selectedAssetFilter = filter
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                }

                items(filteredAssets, key = { it.id }) { asset ->
                    val balanceState = walletState.assetState(asset.id)
                    val isSolJapVerified = asset.id != WalletAssetRegistry.SOLANA_JAP.id ||
                        (balanceState?.isMintVerified == true)
                    val isSendSupported = asset.isEnabled && isSolJapVerified

                    MultichainAssetCard(
                        asset = asset,
                        balanceState = balanceState,
                        canSend = isSendSupported,
                        onRetry = {
                            coroutineScope.launch { TurnkeyWalletManager.refreshBalancesAndHistory() }
                        },
                        onSendClick = {
                            disburseInitialNetwork = asset.network
                            disburseInitialAsset = asset.symbol
                            showDisburseSheet = true
                        },
                        onReceiveClick = {
                            depositInitialNetwork = asset.network
                            depositInitialAsset = asset.symbol
                            showDepositSheet = true
                        },
                        onCardClick = if (asset.isEnabled && (asset.symbol == "JAP" || asset.symbol == "BTC" || asset.symbol == "SOL")) {
                            {
                                historyInitialFilter = if (asset.symbol == "JAP") "JAP" else if (asset.symbol == "BTC") "BTC" else "Solana"
                                showHistorySheet = true
                            }
                        } else null,
                        modifier = Modifier
                            .padding(bottom = 12.dp)
                            .testTag("wallet_asset_${asset.id}_card")
                    )
                }

                item { Spacer(modifier = Modifier.height(14.dp)) }

                item {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            "Security & Verification",
                            color = Slate50,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        WalletFeatureItem(
                            icon = Icons.Default.Draw,
                            title = "Sign Ownership Message",
                            subtitle = "Prove wallet ownership without sharing private keys",
                            onClick = { showSignSheet = true }
                        )
                        WalletFeatureItem(
                            icon = Icons.Default.Lock,
                            title = "Self-Custody Key Protection",
                            subtitle = "Protected by device passkeys & hardware security",
                            onClick = { showSignSheet = true }
                        )
                    }
                }

                item { Spacer(modifier = Modifier.height(48.dp)) }
            }
        }
    }

    if (showDisburseSheet) {
        DisbursementBottomSheet(
            walletState = walletState,
            initialNetwork = disburseInitialNetwork,
            initialAsset = disburseInitialAsset,
            onDismiss = { showDisburseSheet = false }
        )
    }

    if (showDepositSheet) {
        DepositBottomSheet(
            walletState = walletState,
            initialNetwork = depositInitialNetwork,
            initialAssetSymbol = depositInitialAsset,
            onDismiss = { showDepositSheet = false }
        )
    }

    if (showSwapSheet) {
        SwapBottomSheet(
            walletState = walletState,
            onDismiss = { showSwapSheet = false }
        )
    }

    if (showHistorySheet) {
        HistoryBottomSheet(
            transactions = walletState.transactions,
            initialFilter = historyInitialFilter,
            onRefresh = {
                coroutineScope.launch { TurnkeyWalletManager.refreshBalancesAndHistory() }
            },
            onDismiss = { showHistorySheet = false }
        )
    }

    if (showSignSheet) {
        SignMessageBottomSheet(
            walletState = walletState,
            onDismiss = { showSignSheet = false }
        )
    }
}

@Composable
private fun PortfolioHeaderCard(
    walletState: WalletUiState,
    selectedTab: String,
    onRefresh: () -> Unit
) {
    val timeFormat = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 14.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(Brush.linearGradient(listOf(Slate900, Slate800)))
            .padding(20.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.VerifiedUser,
                    contentDescription = null,
                    tint = Emerald400,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "${walletState.walletName ?: "JapX Wallet"} • $selectedTab",
                    style = MaterialTheme.typography.labelSmall,
                    color = Slate400,
                    letterSpacing = 0.8.sp
                )
            }
            Spacer(modifier = Modifier.height(10.dp))

            if (walletState.isRefreshingBalances && walletState.assetStates.isEmpty()) {
                CircularProgressIndicator(
                    modifier = Modifier.size(28.dp),
                    color = Gold400,
                    strokeWidth = 2.dp
                )
            } else {
                when (selectedTab) {
                    "BTC" -> {
                        val btcState = walletState.assetState(WalletAssetRegistry.BITCOIN_NATIVE.id)
                        Text(
                            text = "${btcState?.formattedBalance ?: walletState.btcFormattedBalance} BTC",
                            style = MaterialTheme.typography.displaySmall,
                            fontWeight = FontWeight.Bold,
                            color = Emerald400
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        val usdLabel = btcState?.usdValue?.let { String.format("$%,.2f USD", it) }
                            ?: if (walletState.btcBalance == 0.0) "$0.00 USD" else "USD quote unavailable"
                        Text("Bitcoin Mainnet • $usdLabel", color = Gold400, fontSize = 12.sp)
                    }

                    "ETH" -> {
                        val ethState = walletState.assetState(WalletAssetRegistry.ETHEREUM_NATIVE.id)
                        Text(
                            text = "${ethState?.formattedBalance ?: String.format("%.5f", walletState.ethBalance)} ETH",
                            style = MaterialTheme.typography.displaySmall,
                            fontWeight = FontWeight.Bold,
                            color = Emerald400
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        val usdLabel = ethState?.usdValue?.let { String.format("$%,.2f USD", it) }
                            ?: if (walletState.ethBalance == 0.0) "$0.00 USD" else "USD quote unavailable"
                        Text("Ethereum Mainnet • $usdLabel", color = Gold400, fontSize = 12.sp)
                    }

                    "SOL" -> {
                        val solState = walletState.assetState(WalletAssetRegistry.SOLANA_NATIVE.id)
                        Text(
                            text = "${solState?.formattedBalance ?: String.format("%.4f", walletState.solBalance)} SOL",
                            style = MaterialTheme.typography.displaySmall,
                            fontWeight = FontWeight.Bold,
                            color = Emerald400
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        val usdLabel = solState?.usdValue?.let { String.format("$%,.2f USD", it) }
                            ?: if (walletState.solBalance == 0.0) "$0.00 USD" else "USD quote unavailable"
                        Text("Solana Mainnet • $usdLabel", color = Gold400, fontSize = 12.sp)
                    }

                    "POL" -> {
                        val polState = walletState.assetState(WalletAssetRegistry.POLYGON_NATIVE.id)
                        Text(
                            text = "${polState?.formattedBalance ?: String.format("%.4f", walletState.polBalance)} POL",
                            style = MaterialTheme.typography.displaySmall,
                            fontWeight = FontWeight.Bold,
                            color = Emerald400
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        val usdLabel = polState?.usdValue?.let { String.format("$%,.2f USD", it) }
                            ?: if (walletState.polBalance == 0.0) "$0.00 USD" else "USD quote unavailable"
                        Text("Polygon Mainnet • $usdLabel", color = Gold400, fontSize = 12.sp)
                    }

                    "JAP" -> {
                        // Never combine JAP across chains into one number; show each deployment separately.
                        val ethJap = walletState.assetState(WalletAssetRegistry.ETHEREUM_JAP.id)
                        val solJap = walletState.assetState(WalletAssetRegistry.SOLANA_JAP.id)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            TokenLogo(asset = WalletAssetRegistry.ETHEREUM_JAP, size = 34.dp)
                            Text("Japcoin (JAP) by Network", color = Slate50, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        PerChainHeadlineRow(
                            networkLabel = "Ethereum ERC-20",
                            balanceText = "${ethJap?.formattedBalance ?: walletState.ethJapFormattedBalance} JAP",
                            usdText = ethJap?.usdValue?.let { String.format("$%,.2f", it) } ?: "USD N/A"
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        val solJapStd = if (solJap?.tokenProgramId == WalletAssetRegistry.SOLANA_TOKEN_2022_PROGRAM_ID) {
                            "Solana Token-2022"
                        } else {
                            "Solana SPL"
                        }
                        PerChainHeadlineRow(
                            networkLabel = solJapStd,
                            balanceText = "${solJap?.formattedBalance ?: "0.00"} JAP",
                            usdText = when {
                                solJap?.isMintVerified == false -> "Mint unverified"
                                solJap?.usdValue != null -> String.format("$%,.2f", solJap.usdValue)
                                else -> "USD N/A"
                            }
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        PerChainHeadlineRow(
                            networkLabel = "Polygon Mainnet",
                            balanceText = "Disabled",
                            usdText = "No verified contract"
                        )
                    }

                    "USDT" -> {
                        val ethUsdt = walletState.assetState(WalletAssetRegistry.ETHEREUM_USDT.id)
                        val polUsdt = walletState.assetState(WalletAssetRegistry.POLYGON_USDT.id)
                        val solUsdt = walletState.assetState(WalletAssetRegistry.SOLANA_USDT.id)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            TokenLogo(asset = WalletAssetRegistry.ETHEREUM_USDT, size = 34.dp)
                            Text("Tether (USDT) by Network", color = Slate50, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        PerChainHeadlineRow("Ethereum ERC-20", "${ethUsdt?.formattedBalance ?: "0.00"} USDT", ethUsdt?.usdValue?.let { String.format("$%,.2f", it) } ?: "$0.00")
                        Spacer(modifier = Modifier.height(4.dp))
                        PerChainHeadlineRow("Polygon ERC-20", "${polUsdt?.formattedBalance ?: "0.00"} USDT", polUsdt?.usdValue?.let { String.format("$%,.2f", it) } ?: "$0.00")
                        Spacer(modifier = Modifier.height(4.dp))
                        PerChainHeadlineRow("Solana SPL", "${solUsdt?.formattedBalance ?: "0.00"} USDT", solUsdt?.usdValue?.let { String.format("$%,.2f", it) } ?: "$0.00")
                    }

                    "USDC" -> {
                        val ethUsdc = walletState.assetState(WalletAssetRegistry.ETHEREUM_USDC.id)
                        val polUsdc = walletState.assetState(WalletAssetRegistry.POLYGON_USDC.id)
                        val solUsdc = walletState.assetState(WalletAssetRegistry.SOLANA_USDC.id)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            TokenLogo(asset = WalletAssetRegistry.ETHEREUM_USDC, size = 34.dp)
                            Text("USD Coin (USDC) by Network", color = Slate50, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        PerChainHeadlineRow("Ethereum ERC-20", "${ethUsdc?.formattedBalance ?: "0.00"} USDC", ethUsdc?.usdValue?.let { String.format("$%,.2f", it) } ?: "$0.00")
                        Spacer(modifier = Modifier.height(4.dp))
                        PerChainHeadlineRow("Polygon ERC-20", "${polUsdc?.formattedBalance ?: "0.00"} USDC", polUsdc?.usdValue?.let { String.format("$%,.2f", it) } ?: "$0.00")
                        Spacer(modifier = Modifier.height(4.dp))
                        PerChainHeadlineRow("Solana SPL", "${solUsdc?.formattedBalance ?: "0.00"} USDC", solUsdc?.usdValue?.let { String.format("$%,.2f", it) } ?: "$0.00")
                    }

                    else -> {
                        Text(
                            text = String.format("$%,.2f", walletState.totalUsdBalance),
                            style = MaterialTheme.typography.displaySmall,
                            fontWeight = FontWeight.Bold,
                            color = Emerald400
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "BTC • ETH • SOL • POL • JAP • USDT • USDC",
                            color = Gold400,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            val updatedText = walletState.lastUpdatedEpochMs?.let { ts ->
                "Updated ${timeFormat.format(Date(ts))}"
            } ?: "Syncing live mainnet balances…"
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = walletState.userEmail ?: "JapX Wallet",
                    style = MaterialTheme.typography.bodySmall,
                    color = Slate400
                )
                Text("•", color = Slate500, fontSize = 11.sp)
                Text(
                    text = updatedText,
                    style = MaterialTheme.typography.bodySmall,
                    color = Gold400,
                    modifier = Modifier.clickable { onRefresh() }
                )
            }
        }
    }
}

@Composable
private fun PerChainHeadlineRow(
    networkLabel: String,
    balanceText: String,
    usdText: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Slate950.copy(alpha = 0.6f))
            .padding(horizontal = 12.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(networkLabel, color = Slate300, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(balanceText, color = Emerald400, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Text(usdText, color = Slate400, fontSize = 11.sp)
        }
    }
}

@Composable
private fun MultichainAssetCard(
    asset: WalletTokenConfig,
    balanceState: AssetBalanceState?,
    canSend: Boolean,
    onRetry: () -> Unit,
    onSendClick: () -> Unit,
    onReceiveClick: () -> Unit,
    onCardClick: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val timeFormat = remember { SimpleDateFormat("HH:mm", Locale.US) }
    val status = balanceState?.status ?: if (!asset.isEnabled) AssetSyncStatus.DISABLED else AssetSyncStatus.LOADING

    Card(
        modifier = modifier
            .fillMaxWidth()
            .let { if (onCardClick != null) it.clickable { onCardClick() } else it },
        colors = CardDefaults.cardColors(
            containerColor = if (asset.isEnabled) Slate900 else Slate900.copy(alpha = 0.6f)
        ),
        border = BorderStroke(
            1.dp,
            if (asset.symbol == "JAP" && asset.isEnabled) Gold500.copy(alpha = 0.4f) else Slate800
        ),
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TokenLogo(asset = asset, size = 46.dp)
                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = if (asset.symbol == "JAP") asset.displayNetworkTitle else asset.name,
                            color = Slate50,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Surface(
                            color = Slate800,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = asset.symbol,
                                color = Gold400,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            color = networkBadgeColor(asset.network).copy(alpha = 0.16f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = asset.networkLabel,
                                color = networkBadgeColor(asset.network),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        Text(
                            text = buildString {
                                val resolvedStd = if (
                                    asset.id == WalletAssetRegistry.SOLANA_JAP.id &&
                                    balanceState?.tokenProgramId == WalletAssetRegistry.SOLANA_TOKEN_2022_PROGRAM_ID
                                ) {
                                    "Token-2022"
                                } else {
                                    asset.standard.label
                                }
                                append(resolvedStd)
                                balanceState?.decimals?.let { dec ->
                                    if (asset.decimalsDynamic) append(" · ${dec}d")
                                }
                                if (asset.id == WalletAssetRegistry.SOLANA_JAP.id && balanceState?.isMintVerified == true) {
                                    append(" · Verified")
                                }
                            },
                            color = Slate400,
                            fontSize = 10.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Column(horizontalAlignment = Alignment.End) {
                    when (status) {
                        AssetSyncStatus.DISABLED -> {
                            Text(
                                text = "Unavailable",
                                color = Slate400,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp
                            )
                            Text(
                                text = asset.statusNote ?: "Not deployed",
                                color = Slate500,
                                fontSize = 10.sp
                            )
                        }

                        AssetSyncStatus.LOADING -> {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp),
                                    color = Gold400,
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Syncing…", color = Slate400, fontSize = 12.sp)
                            }
                        }

                        AssetSyncStatus.ERROR -> {
                            if (balanceState?.isCachedFallback == true) {
                                Text(
                                    text = "${balanceState.formattedBalance} ${asset.symbol}",
                                    color = Slate50,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                                val tsLabel = balanceState.lastUpdatedEpochMs?.let {
                                    timeFormat.format(Date(it))
                                } ?: "prev"
                                Text(
                                    text = "Cached $tsLabel • Retry",
                                    color = Gold400,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.clickable { onRetry() }
                                )
                            } else {
                                Text("Sync error", color = Rose400, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                                Text(
                                    text = "Tap to retry",
                                    color = Gold400,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.clickable { onRetry() }
                                )
                            }
                        }

                        AssetSyncStatus.LOADED -> {
                            Text(
                                text = "${balanceState?.formattedBalance ?: "0.00"} ${asset.symbol}",
                                color = Slate50,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                            val fiatText = when {
                                balanceState?.usdValue != null -> String.format("$%,.2f", balanceState.usdValue)
                                (balanceState?.numericBalance ?: 0.0) == 0.0 -> "$0.00"
                                else -> "USD N/A"
                            }
                            Text(
                                text = fiatText,
                                color = Emerald400,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }

            if (asset.isEnabled) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (canSend) {
                        OutlinedButton(
                            onClick = onSendClick,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("asset_send_${asset.id}"),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            border = BorderStroke(1.dp, Gold500.copy(alpha = 0.5f)),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.CallMade,
                                contentDescription = "Send ${asset.symbol} on ${asset.networkLabel}",
                                tint = Gold400,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Send", color = Gold400, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    OutlinedButton(
                        onClick = onReceiveClick,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("asset_receive_${asset.id}"),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        border = BorderStroke(1.dp, Slate700),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.CallReceived,
                            contentDescription = "Receive ${asset.symbol} on ${asset.networkLabel}",
                            tint = Slate300,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Receive", color = Slate300, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

private fun networkBadgeColor(network: BlockchainNetwork): Color = when (network) {
    BlockchainNetwork.BITCOIN -> Color(0xFFF7931A)
    BlockchainNetwork.ETHEREUM -> Color(0xFF7B93FF)
    BlockchainNetwork.SOLANA -> Color(0xFF14F195)
    BlockchainNetwork.POLYGON -> Color(0xFFB388FF)
}

@Composable
private fun WalletOnboardingContent(
    modifier: Modifier = Modifier,
    walletState: WalletUiState,
    activity: Activity?
) {
    val coroutineScope = rememberCoroutineScope()
    var emailInput by remember { mutableStateOf("") }
    var otpCodeInput by remember { mutableStateOf("") }

    LazyColumn(
        modifier = modifier.padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item { Spacer(modifier = Modifier.height(8.dp)) }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = Slate900),
                border = BorderStroke(1.dp, Gold500.copy(alpha = 0.35f)),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        JapXBrandLogo(modifier = Modifier.size(44.dp))
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                "JapX Wallet",
                                color = Slate50,
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp
                            )
                            Text(
                                "Simple & Secure Multi-Chain Wallet",
                                color = Emerald400,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        "Manage your BTC, ETH, SOL, POL, JAP, USDT, and USDC across Bitcoin, Ethereum, Solana, and Polygon with self-custody protection. Sign in or create your wallet below.",
                        color = Slate300,
                        fontSize = 13.sp,
                        lineHeight = 18.sp
                    )
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = Slate900),
                border = BorderStroke(1.dp, Slate800),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.MarkEmailRead, contentDescription = null, tint = Gold400)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            "Sign In / Create Wallet via Email OTP",
                            color = Slate50,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                    }

                    OutlinedTextField(
                        value = emailInput,
                        onValueChange = { emailInput = it },
                        label = { Text("Email Address", color = Slate400) },
                        placeholder = { Text("you@example.com", color = Slate500) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Slate50,
                            unfocusedTextColor = Slate50,
                            focusedBorderColor = Gold500,
                            unfocusedBorderColor = Slate700,
                            focusedContainerColor = Slate950,
                            unfocusedContainerColor = Slate950
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("wallet_email_input")
                    )

                    Button(
                        onClick = {
                            coroutineScope.launch {
                                TurnkeyWalletManager.sendEmailOtp(emailInput)
                            }
                        },
                        enabled = !walletState.isBusy && emailInput.isNotBlank(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("wallet_send_otp_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Gold600,
                            contentColor = Slate950
                        ),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        if (walletState.isBusy && walletState.pendingOtpId == null) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Slate950, strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Sending Code…", fontWeight = FontWeight.Bold)
                        } else {
                            Text(
                                if (walletState.pendingOtpId == null) "Send Verification Code" else "Resend Code",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    if (walletState.pendingOtpId != null) {
                        OutlinedTextField(
                            value = otpCodeInput,
                            onValueChange = { otpCodeInput = it.trim() },
                            label = { Text("6-Character Email OTP Code", color = Slate400) },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Slate50,
                                unfocusedTextColor = Slate50,
                                focusedBorderColor = Emerald400,
                                unfocusedBorderColor = Slate700,
                                focusedContainerColor = Slate950,
                                unfocusedContainerColor = Slate950
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("wallet_otp_input")
                        )

                        Button(
                            onClick = {
                                coroutineScope.launch {
                                    TurnkeyWalletManager.verifyEmailOtp(otpCodeInput)
                                }
                            },
                            enabled = !walletState.isBusy && otpCodeInput.isNotBlank(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("wallet_verify_otp_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Emerald500,
                                contentColor = Slate950
                            ),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Verify & Unlock Wallet", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = Slate900),
                border = BorderStroke(1.dp, Slate800),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Fingerprint, contentDescription = null, tint = Gold400)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            "Passkey Sign In",
                            color = Slate50,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                    }
                    Text(
                        "Use your device biometrics or passkey to quickly unlock or create your JapX Wallet.",
                        color = Slate400,
                        fontSize = 12.sp
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                if (activity != null) {
                                    coroutineScope.launch {
                                        TurnkeyWalletManager.signInWithPasskey(activity)
                                    }
                                }
                            },
                            enabled = !walletState.isBusy && activity != null,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("wallet_passkey_signin_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = Slate800, contentColor = Slate50),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Passkey Sign In", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                        OutlinedButton(
                            onClick = {
                                if (activity != null) {
                                    coroutineScope.launch {
                                        TurnkeyWalletManager.signUpWithPasskey(activity)
                                    }
                                }
                            },
                            enabled = !walletState.isBusy && activity != null,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("wallet_passkey_create_button"),
                            border = BorderStroke(1.dp, Gold500),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("New Passkey", color = Gold400, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        if (walletState.statusMessage != null) {
            item {
                Text(
                    text = walletState.statusMessage!!,
                    color = Emerald400,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        if (walletState.errorMessage != null) {
            item {
                Text(
                    text = walletState.errorMessage!!,
                    color = Rose400,
                    fontSize = 13.sp
                )
            }
        }

        item { Spacer(modifier = Modifier.height(32.dp)) }
    }
}

@Composable
private fun VaultAddressRow(
    chain: String,
    address: String?,
    onCopy: (String) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Slate950)
            .clickable(enabled = !address.isNullOrBlank()) {
                address?.let(onCopy)
            }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(chain, color = Slate400, fontSize = 11.sp)
            Text(
                text = address ?: "Provisioning…",
                color = if (address != null) Gold400 else Slate500,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (address != null) {
            Icon(
                Icons.Default.ContentCopy,
                contentDescription = "Copy $chain address",
                tint = Slate400,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DisbursementBottomSheet(
    walletState: WalletUiState,
    initialNetwork: BlockchainNetwork = BlockchainNetwork.BITCOIN,
    initialAsset: String? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedNetwork by remember(initialNetwork) { mutableStateOf(initialNetwork.displayName) }

    val activeNetEnum = MultiNetworkProvider.fromName(selectedNetwork)
    val assetsForNetwork = remember(activeNetEnum, walletState.assetStates) {
        WalletAssetRegistry.enabledAssetsForNetwork(activeNetEnum)
            .filter { asset ->
                if (asset.id == WalletAssetRegistry.SOLANA_JAP.id) {
                    walletState.assetState(asset.id)?.isMintVerified == true
                } else {
                    true
                }
            }
            .map { it.symbol }
    }

    var selectedAsset by remember(initialNetwork, initialAsset) {
        val preferred = initialAsset?.takeIf { sym ->
            assetsForNetwork.any { it.equals(sym, ignoreCase = true) }
        }
        mutableStateOf(preferred ?: activeNetEnum.nativeSymbol)
    }

    val selectedTokenConfig = remember(activeNetEnum, selectedAsset) {
        WalletAssetRegistry.enabledAssetsForNetwork(activeNetEnum)
            .firstOrNull { it.symbol.equals(selectedAsset, ignoreCase = true) }
    }
    val selectedBalanceState = selectedTokenConfig?.let { walletState.assetState(it.id) }

    var address by remember { mutableStateOf("") }
    var showQRScanner by remember { mutableStateOf(false) }
    var amount by remember { mutableStateOf("") }
    var isProcessing by remember { mutableStateOf(false) }
    var broadcastTxHash by remember { mutableStateOf<String?>(null) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var showConfirmModal by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Slate950,
        dragHandle = { BottomSheetDefaults.DragHandle(color = Slate700) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp)
        ) {
            if (broadcastTxHash != null) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        Icons.Default.CheckCircle,
                        contentDescription = "Success",
                        tint = Emerald400,
                        modifier = Modifier.size(64.dp)
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Text("Transaction Sent!", color = Slate50, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        "Broadcast on ${activeNetEnum.mainnetLabel}",
                        color = Emerald400,
                        fontSize = 13.sp
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        broadcastTxHash!!,
                        color = Gold400,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse(activeNetEnum.explorerUrl(broadcastTxHash!!)))
                                )
                            }
                        },
                        border = BorderStroke(1.dp, Gold500),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, tint = Gold400)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("View on Explorer", color = Gold400)
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = onDismiss,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Slate800)
                    ) {
                        Text("Done", color = Slate50)
                    }
                }
            } else {
                Text("Send Funds", color = Slate50, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(10.dp))

                // Prominent Selected Asset & Network Banner
                Surface(
                    color = Slate900,
                    border = BorderStroke(1.dp, Gold500.copy(alpha = 0.4f)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (selectedTokenConfig != null) {
                            TokenLogo(asset = selectedTokenConfig, size = 40.dp)
                        } else {
                            TokenLogoBySymbol(symbol = selectedAsset, size = 40.dp)
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${selectedTokenConfig?.name ?: selectedAsset} ($selectedAsset)",
                                color = Slate50,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                            Text(
                                text = activeNetEnum.mainnetLabel,
                                color = Gold400,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "From: ${walletState.addressFor(activeNetEnum)?.take(14) ?: "Unavailable"}…",
                                color = Slate400,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("Available", color = Slate400, fontSize = 10.sp)
                            Text(
                                text = "${selectedBalanceState?.formattedBalance ?: "0.00"} $selectedAsset",
                                color = Emerald400,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
                Text("Select Network", color = Slate300, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BlockchainNetwork.entries.forEach { net ->
                        AssetChip(net.displayName, selectedNetwork == net.displayName) {
                            selectedNetwork = net.displayName
                            selectedAsset = net.nativeSymbol
                            errorText = null
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                Text("Select Asset", color = Slate300, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    assetsForNetwork.forEach { asset ->
                        AssetChip(asset, selectedAsset == asset) { selectedAsset = asset }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it.trim() },
                    placeholder = { Text("${activeNetEnum.mainnetLabel} Recipient Address", color = Slate500) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Slate50,
                        unfocusedTextColor = Slate50,
                        focusedBorderColor = Gold500,
                        unfocusedBorderColor = Slate700,
                        focusedContainerColor = Slate900,
                        unfocusedContainerColor = Slate900
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                    trailingIcon = {
                        Row {
                            IconButton(onClick = { showQRScanner = true }) {
                                Icon(Icons.Default.QrCodeScanner, contentDescription = "Scan QR", tint = Gold400)
                            }
                            IconButton(onClick = {
                                val pasted = clipboard.getText()?.text?.trim().orEmpty()
                                if (pasted.isNotEmpty()) {
                                    address = pasted
                                }
                            }) {
                                Icon(Icons.Default.ContentPaste, contentDescription = "Paste Address", tint = Gold400)
                            }
                        }
                    }
                )

                Spacer(modifier = Modifier.height(14.dp))

                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = it.filter { c -> c.isDigit() || c == '.' } },
                    placeholder = { Text("Amount", color = Slate500) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Slate50,
                        unfocusedTextColor = Slate50,
                        focusedBorderColor = Gold500,
                        unfocusedBorderColor = Slate700,
                        focusedContainerColor = Slate900,
                        unfocusedContainerColor = Slate900
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                    trailingIcon = {
                        Text(
                            selectedAsset,
                            color = Gold400,
                            modifier = Modifier.padding(end = 16.dp),
                            fontWeight = FontWeight.Bold
                        )
                    }
                )

                if (errorText != null) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(errorText!!, color = Rose400, fontSize = 12.sp)
                }

                Spacer(modifier = Modifier.height(22.dp))

                Button(
                    onClick = {
                        errorText = null
                        if (address.isNotBlank() && (amount.toDoubleOrNull() ?: 0.0) > 0.0) {
                            showConfirmModal = true
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Gold600, contentColor = Slate950),
                    shape = RoundedCornerShape(12.dp),
                    enabled = !isProcessing && address.isNotBlank() && (amount.toDoubleOrNull() ?: 0.0) > 0.0
                ) {
                    if (isProcessing) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), color = Slate950, strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(12.dp))
                        Text("Sending…", fontWeight = FontWeight.Medium)
                    } else {
                        Text("Review & Send $selectedAsset", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    if (showQRScanner) {
        QRScannerDialog(
            onScanResult = { scannedAddress ->
                address = scannedAddress.trim()
            },
            onDismiss = { showQRScanner = false }
        )
    }

    if (showConfirmModal) {
        AlertDialog(
            onDismissRequest = { showConfirmModal = false },
            containerColor = Slate900,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TokenLogoBySymbol(symbol = selectedAsset, size = 32.dp)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Confirm $selectedAsset Transfer",
                        color = Slate50,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Asset", color = Slate400)
                        Text(
                            "${selectedTokenConfig?.name ?: selectedAsset} ($selectedAsset)",
                            color = Slate50,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Network", color = Slate400)
                        Text(activeNetEnum.mainnetLabel, color = Gold400, fontWeight = FontWeight.Bold)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Amount", color = Slate400)
                        Text("$amount $selectedAsset", color = Emerald400, fontWeight = FontWeight.Bold)
                    }
                    Text("To Address:", color = Slate400)
                    Text(address, color = Slate50, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showConfirmModal = false
                        coroutineScope.launch {
                            isProcessing = true
                            errorText = null
                            val token = selectedTokenConfig
                            val resolvedDecimals = selectedBalanceState?.decimals ?: token?.fixedDecimals
                            val exactRaw = if (token != null && resolvedDecimals != null) {
                                WalletAssetRegistry.parseExactDecimalToRawUnits(amount, resolvedDecimals)
                            } else null

                            val result = if (token != null && exactRaw != null) {
                                TurnkeyWalletManager.sendAssetTransferExact(
                                    asset = token,
                                    toAddress = address,
                                    rawAmount = exactRaw
                                ).map { it.signatureOrHash }
                            } else {
                                MultiNetworkProvider.processTransaction(
                                    asset = selectedAsset,
                                    amount = amount.toDoubleOrNull() ?: 0.0,
                                    toAddress = address,
                                    networkOverride = selectedNetwork
                                )
                            }
                            isProcessing = false
                            result.onSuccess { hash ->
                                broadcastTxHash = hash
                            }.onFailure { err ->
                                errorText = err.localizedMessage ?: "Signing or broadcast failed."
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Gold600, contentColor = Slate950)
                ) {
                    Text("Sign & Send", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmModal = false }) {
                    Text("Cancel", color = Slate400)
                }
            }
        )
    }
}

@Composable
fun AssetChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .heightIn(min = 38.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(if (selected) Gold600 else Slate800)
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            color = if (selected) Slate950 else Slate300,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp
        )
    }
}

@Composable
fun WalletFeatureItem(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Slate900),
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(
            modifier = Modifier
                .padding(16.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(Slate800),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = Gold400)
            }
            Spacer(modifier = Modifier.width(16.dp))
            Column {
                Text(title, color = Slate50, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Spacer(modifier = Modifier.height(4.dp))
                Text(subtitle, color = Slate400, fontSize = 12.sp)
            }
        }
    }
}

@Composable
fun WalletActionButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    containerColor: Color,
    contentColor: Color,
    testTag: String = ""
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(
            onClick = onClick,
            modifier = Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(containerColor)
                .let { if (testTag.isNotEmpty()) it.testTag(testTag) else it }
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = contentColor
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(text = label, style = MaterialTheme.typography.labelMedium, color = Slate300)
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
