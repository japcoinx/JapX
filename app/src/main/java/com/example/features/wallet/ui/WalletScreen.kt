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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CallMade
import androidx.compose.material.icons.filled.CallReceived
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MarkEmailRead
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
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
import com.example.features.wallet.data.TurnkeyWalletManager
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WalletScreen() {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val clipboard = LocalClipboardManager.current
    val coroutineScope = rememberCoroutineScope()
    val walletState by TurnkeyWalletManager.uiState.collectAsState()

    var selectedBalance by remember { mutableStateOf("Total (USD)") }
    val balances = listOf("Total (USD)", "SOL", "JAP", "USDT", "USDC", "ETH", "POL")

    var showDisburseSheet by remember { mutableStateOf(false) }
    var showDepositSheet by remember { mutableStateOf(false) }
    var showSwapSheet by remember { mutableStateOf(false) }
    var showHistorySheet by remember { mutableStateOf(false) }
    var showSignSheet by remember { mutableStateOf(false) }

    LaunchedEffect(walletState.isAuthenticated) {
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
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 14.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .background(Brush.linearGradient(listOf(Slate900, Slate800)))
                            .padding(22.dp)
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
                                    text = "${walletState.walletName ?: "JapX Wallet"} • ${selectedBalance.replace("Total ", "")}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Slate400,
                                    letterSpacing = 0.8.sp
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))

                            if (walletState.isRefreshingBalances) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(28.dp),
                                    color = Gold400,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                val headlineBalance = when (selectedBalance) {
                                    "SOL" -> String.format("%.4f SOL", walletState.solBalance)
                                    "JAP" -> String.format("%,.2f JAP", walletState.japBalance)
                                    "USDT" -> String.format("%,.2f USDT", walletState.usdtBalance)
                                    "USDC" -> String.format("%,.2f USDC", walletState.usdcBalance)
                                    "ETH" -> String.format("%.5f ETH", walletState.ethBalance)
                                    "POL" -> String.format("%.4f POL", walletState.polBalance)
                                    else -> String.format("$%,.2f", walletState.totalUsdBalance)
                                }
                                Text(
                                    text = headlineBalance,
                                    style = MaterialTheme.typography.displaySmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Emerald400
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = walletState.userEmail ?: "JapX Wallet Account",
                                style = MaterialTheme.typography.bodySmall,
                                color = Slate400
                            )
                        }
                    }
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
                                chain = "Solana",
                                address = walletState.solanaAddress,
                                onCopy = { addr ->
                                    clipboard.setText(AnnotatedString(addr))
                                    Toast.makeText(context, "Solana address copied", Toast.LENGTH_SHORT).show()
                                }
                            )
                            VaultAddressRow(
                                chain = "Ethereum / Polygon",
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
                            icon = Icons.Default.CallMade,
                            label = "Send",
                            onClick = { showDisburseSheet = true },
                            containerColor = Gold600,
                            contentColor = Slate950,
                            testTag = "wallet_send_button"
                        )
                        WalletActionButton(
                            icon = Icons.Default.CallReceived,
                            label = "Deposit",
                            onClick = { showDepositSheet = true },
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
                            onClick = { showHistorySheet = true },
                            containerColor = Slate800,
                            contentColor = Slate50,
                            testTag = "wallet_history_button"
                        )
                    }
                }

                item { Spacer(modifier = Modifier.height(26.dp)) }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Live Mainnet Assets", color = Slate50, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Text(
                            if (walletState.isRefreshingBalances) "Syncing…" else "Sync RPC",
                            color = Gold400,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.clickable {
                                coroutineScope.launch { TurnkeyWalletManager.refreshBalancesAndHistory() }
                            }
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                }

                item {
                    AssetListItem(
                        name = "Solana",
                        symbol = "SOL",
                        amount = String.format("%.4f", walletState.solBalance),
                        value = "Mainnet-Beta",
                        iconColor = Color(0xFF14F195)
                    )
                }
                item { Spacer(modifier = Modifier.height(10.dp)) }
                item {
                    AssetListItem(
                        name = "JAP Token",
                        symbol = "JAP",
                        amount = String.format("%,.2f", walletState.japBalance),
                        value = String.format("$%,.2f", walletState.japBalance),
                        iconColor = Gold500
                    )
                }
                item { Spacer(modifier = Modifier.height(10.dp)) }
                item {
                    AssetListItem(
                        name = "USD Coin",
                        symbol = "USDC",
                        amount = String.format("%,.2f", walletState.usdcBalance),
                        value = String.format("$%,.2f", walletState.usdcBalance),
                        iconColor = Color(0xFF3B82F6)
                    )
                }
                item { Spacer(modifier = Modifier.height(10.dp)) }
                item {
                    AssetListItem(
                        name = "Tether",
                        symbol = "USDT",
                        amount = String.format("%,.2f", walletState.usdtBalance),
                        value = String.format("$%,.2f", walletState.usdtBalance),
                        iconColor = Emerald500
                    )
                }
                item { Spacer(modifier = Modifier.height(10.dp)) }
                item {
                    AssetListItem(
                        name = "Ethereum",
                        symbol = "ETH",
                        amount = String.format("%.5f", walletState.ethBalance),
                        value = "Mainnet",
                        iconColor = Color(0xFF627EEA)
                    )
                }
                item { Spacer(modifier = Modifier.height(10.dp)) }
                item {
                    AssetListItem(
                        name = "Polygon",
                        symbol = "POL",
                        amount = String.format("%.4f", walletState.polBalance),
                        value = "PoS Mainnet",
                        iconColor = Color(0xFF8247E5)
                    )
                }

                item { Spacer(modifier = Modifier.height(26.dp)) }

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
            onDismiss = { showDisburseSheet = false }
        )
    }

    if (showDepositSheet) {
        DepositBottomSheet(
            walletState = walletState,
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
                        "Manage your SOL, JAP, ETH, POL, USDC, and USDT in one place with self-custody protection. Sign in or create your wallet below.",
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
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedNetwork by remember { mutableStateOf("Solana") }
    var selectedAsset by remember { mutableStateOf("SOL") }
    var address by remember { mutableStateOf("") }
    var showQRScanner by remember { mutableStateOf(false) }
    var amount by remember { mutableStateOf("") }
    var isProcessing by remember { mutableStateOf(false) }
    var broadcastTxHash by remember { mutableStateOf<String?>(null) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var showConfirmModal by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()

    val assetsForNetwork = remember(selectedNetwork) {
        when (selectedNetwork) {
            "Polygon" -> listOf("POL", "USDC", "USDT")
            "Ethereum" -> listOf("ETH", "USDC", "USDT")
            else -> listOf("SOL")
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Slate950,
        dragHandle = { BottomSheetDefaults.DragHandle(color = Slate700) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp)
        ) {
            if (broadcastTxHash != null) {
                val netEnum = MultiNetworkProvider.fromName(selectedNetwork)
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
                        "Broadcast on $selectedNetwork",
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
                                    Intent(Intent.ACTION_VIEW, Uri.parse(netEnum.explorerUrl(broadcastTxHash!!)))
                                )
                            }
                        },
                        border = BorderStroke(1.dp, Gold500),
                        modifier = Modifier.fillMaxWidth()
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
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    "From: ${walletState.addressFor(MultiNetworkProvider.fromName(selectedNetwork))?.take(12) ?: "N/A"}…",
                    color = Slate400,
                    fontSize = 13.sp,
                    fontFamily = FontFamily.Monospace
                )

                Spacer(modifier = Modifier.height(18.dp))
                Text("Select Network", color = Slate300, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Solana", "Polygon", "Ethereum").forEach { net ->
                        AssetChip(net, selectedNetwork == net) {
                            selectedNetwork = net
                            selectedAsset = when (net) {
                                "Polygon" -> "POL"
                                "Ethereum" -> "ETH"
                                else -> "SOL"
                            }
                            errorText = null
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
                Text("Select Asset", color = Slate300, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    assetsForNetwork.forEach { asset ->
                        AssetChip(asset, selectedAsset == asset) { selectedAsset = asset }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it.trim() },
                    placeholder = { Text("$selectedNetwork Recipient Address", color = Slate500) },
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
                        Text("Review & Send", fontSize = 16.sp, fontWeight = FontWeight.Bold)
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
                Text(
                    text = "Confirm Transaction",
                    color = Slate50,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Network", color = Slate400)
                        Text(selectedNetwork, color = Slate50, fontWeight = FontWeight.Bold)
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
                            val result = MultiNetworkProvider.processTransaction(
                                asset = selectedAsset,
                                amount = amount.toDoubleOrNull() ?: 0.0,
                                toAddress = address,
                                networkOverride = selectedNetwork
                            )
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
            .clip(RoundedCornerShape(20.dp))
            .background(if (selected) Gold600 else Slate800)
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Text(
            label,
            color = if (selected) Slate950 else Slate300,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp
        )
    }
}

@Composable
fun AssetListItem(name: String, symbol: String, amount: String, value: String, iconColor: Color) {
    Card(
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
                    .background(iconColor.copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center
            ) {
                Text(symbol.first().toString(), color = iconColor, fontWeight = FontWeight.Bold, fontSize = 20.sp)
            }
            Spacer(modifier = Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(name, color = Slate50, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text("$amount $symbol", color = Slate400, fontSize = 14.sp)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(value, color = Slate50, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
        }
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
