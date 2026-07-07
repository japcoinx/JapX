package com.example.features.wallet.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.IconButton
import com.example.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WalletScreen() {
    var showDisburseSheet by remember { mutableStateOf(false) }
    var selectedBalance by remember { mutableStateOf("Total (USD)") }
    val balances = listOf("Total (USD)", "JAP", "USDT", "USDC")

    var showDepositSheet by remember { mutableStateOf(false) }
    var showSwapSheet by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { 
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        coil.compose.AsyncImage(
                            model = "https://www.image2url.com/r2/default/images/1782652196178-24284c21-de3a-45b3-8564-be4c97c15989.png",
                            contentDescription = "JapX Logo",
                            modifier = Modifier.height(28.dp),
                            contentScale = androidx.compose.ui.layout.ContentScale.Fit
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Wallet Portfolio", fontWeight = FontWeight.Bold)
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
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            item {
                ScrollableTabRow(
                    selectedTabIndex = balances.indexOf(selectedBalance),
                    containerColor = Color.Transparent,
                    contentColor = Gold400,
                    edgePadding = 0.dp,
                    indicator = { tabPositions ->
                        TabRowDefaults.SecondaryIndicator(
                            Modifier.tabIndicatorOffset(tabPositions[balances.indexOf(selectedBalance)]),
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
                        .padding(vertical = 16.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Slate900, Slate800)))
                        .padding(24.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "BALANCE (${selectedBalance.replace("Total ", "")})",
                            style = MaterialTheme.typography.labelSmall,
                            color = Slate400,
                            letterSpacing = 1.sp
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = when (selectedBalance) {
                                "JAP" -> "10,000.00 JAP"
                                "USDT" -> "1,200.50 USDT"
                                "USDC" -> "1,249.50 USDC"
                                else -> "$12,450.00"
                            },
                            style = MaterialTheme.typography.displaySmall,
                            fontWeight = FontWeight.Bold,
                            color = Emerald400
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        if (selectedBalance == "Total (USD)") {
                            Text(
                                text = "+$450.00 (24h)",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Emerald400
                            )
                        } else {
                            Text(
                                text = when (selectedBalance) {
                                    "JAP" -> "≈ $10,000.00 USD"
                                    "USDT" -> "≈ $1,200.50 USD"
                                    "USDC" -> "≈ $1,249.50 USD"
                                    else -> ""
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = Slate400
                            )
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    WalletActionButton(
                        icon = Icons.Default.CallMade,
                        label = "Disburse",
                        onClick = { showDisburseSheet = true },
                        containerColor = Gold600,
                        contentColor = Slate50
                    )
                    WalletActionButton(
                        icon = Icons.Default.CallReceived,
                        label = "Deposit",
                        onClick = { showDepositSheet = true },
                        containerColor = Slate800,
                        contentColor = Slate50
                    )
                    WalletActionButton(
                        icon = Icons.Default.SwapHoriz,
                        label = "Swap",
                        onClick = { showSwapSheet = true },
                        containerColor = Slate800,
                        contentColor = Slate50
                    )
                    WalletActionButton(
                        icon = Icons.Default.History,
                        label = "History",
                        onClick = { },
                        containerColor = Slate800,
                        contentColor = Slate50
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(32.dp)) }

            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Your Assets", color = Slate50, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text("View All", color = Gold400, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                }
                Spacer(modifier = Modifier.height(16.dp))
            }

            item { AssetListItem("JAP Coin", "JAP", "10,000", "$10,000.00", Gold500) }
            item { Spacer(modifier = Modifier.height(12.dp)) }
            item { AssetListItem("Tether", "USDT", "1,200.50", "$1,200.50", Emerald500) }
            item { Spacer(modifier = Modifier.height(12.dp)) }
            item { AssetListItem("USD Coin", "USDC", "1,249.50", "$1,249.50", Color(0xFF3B82F6)) }

            item { Spacer(modifier = Modifier.height(32.dp)) }

            item {
                Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text("Platform Features", color = Slate50, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    WalletFeatureItem(
                        icon = Icons.Default.Lock,
                        title = "Content Ownership Vault",
                        subtitle = "Manage your digital licenses & content rights",
                        onClick = {}
                    )
                    WalletFeatureItem(
                        icon = Icons.Default.Group,
                        title = "Digital Legacy / Inheritance",
                        subtitle = "Manage beneficiaries for your digital assets",
                        onClick = {}
                    )
                }
            }
            
            item { Spacer(modifier = Modifier.height(48.dp)) }
        }
    }

    if (showDisburseSheet) {
        DisbursementBottomSheet(onDismiss = { showDisburseSheet = false })
    }
    
    if (showDepositSheet) {
        DepositBottomSheet(onDismiss = { showDepositSheet = false })
    }
    
    if (showSwapSheet) {
        SwapBottomSheet(onDismiss = { showSwapSheet = false })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DisbursementBottomSheet(onDismiss: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedAsset by remember { mutableStateOf("USDT") }
    var selectedNetwork by remember { mutableStateOf("Solana") }
    var address by remember { mutableStateOf("") }
    var showQRScanner by remember { mutableStateOf(false) }
    var amount by remember { mutableStateOf("") }
    var isProcessing by remember { mutableStateOf(false) }
    var success by remember { mutableStateOf(false) }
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
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp)
        ) {
            if (success) {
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
                    Spacer(modifier = Modifier.height(16.dp))
                    Text("Disbursement Successful!", color = Slate50, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Funds have been sent via $selectedNetwork Network.", color = Emerald400, fontSize = 14.sp)
                    Spacer(modifier = Modifier.height(32.dp))
                    Button(
                        onClick = onDismiss,
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Slate800)
                    ) {
                        Text("Done")
                    }
                }
            } else {
                Text("Disburse Funds", color = Slate50, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(8.dp))
                Text("Withdraw stablecoins or JAP to your wallet.", color = Slate400, fontSize = 14.sp)

                Spacer(modifier = Modifier.height(24.dp))
                
                Text("Select Network", color = Slate300, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AssetChip("Solana", selectedNetwork == "Solana") { selectedNetwork = "Solana" }
                    AssetChip("Polygon", selectedNetwork == "Polygon") { selectedNetwork = "Polygon" }
                    AssetChip("Ethereum", selectedNetwork == "Ethereum") { selectedNetwork = "Ethereum" }
                }

                Spacer(modifier = Modifier.height(24.dp))
                
                Text("Select Asset", color = Slate300, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AssetChip("USDT", selectedAsset == "USDT") { selectedAsset = "USDT" }
                    AssetChip("USDC", selectedAsset == "USDC") { selectedAsset = "USDC" }
                    AssetChip("JAP", selectedAsset == "JAP") { selectedAsset = "JAP" }
                }

                Spacer(modifier = Modifier.height(24.dp))

                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    placeholder = { Text("$selectedNetwork Wallet Address", color = Slate500) },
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
                            IconButton(onClick = { /* Paste action */ }) {
                                Icon(Icons.Default.ContentPaste, contentDescription = "Paste", tint = Gold400)
                            }
                        }
                    }
                )

                Spacer(modifier = Modifier.height(16.dp))

                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = it.filter { char -> char.isDigit() || char == '.' } },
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
                    trailingIcon = { Text(selectedAsset, color = Gold400, modifier = Modifier.padding(end = 16.dp), fontWeight = FontWeight.Bold) }
                )

                Spacer(modifier = Modifier.height(32.dp))

                Button(
                    onClick = {
                        if (address.isNotEmpty() && amount.isNotEmpty()) {
                            showConfirmModal = true
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Gold600),
                    shape = RoundedCornerShape(12.dp),
                    enabled = !isProcessing && address.isNotEmpty() && amount.isNotEmpty()
                ) {
                    if (isProcessing) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), color = Slate50, strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(12.dp))
                        Text("Processing via $selectedNetwork...", color = Slate50, fontWeight = FontWeight.Medium)
                    } else {
                        Text("Review Disbursement", color = Slate50, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    if (showQRScanner) {
        QRScannerDialog(
            onScanResult = { scannedAddress ->
                address = scannedAddress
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
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Network", color = Slate400)
                        Text(selectedNetwork, color = Slate50, fontWeight = FontWeight.Bold)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Asset", color = Slate400)
                        Text(selectedAsset, color = Slate50, fontWeight = FontWeight.Bold)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Amount", color = Slate400)
                        Text("$amount $selectedAsset", color = Emerald400, fontWeight = FontWeight.Bold)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("USD Equivalent", color = Slate400)
                        val usdValue = (amount.toDoubleOrNull() ?: 0.0) * if (selectedAsset == "JAP") 1.0 else 1.0
                        Text("≈ $${String.format("%.2f", usdValue)}", color = Slate50, fontWeight = FontWeight.Bold)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("To Address:", color = Slate400)
                    Text(address, color = Slate50, fontSize = 12.sp)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showConfirmModal = false
                        coroutineScope.launch {
                            isProcessing = true
                            val result = com.example.core.network.MultiNetworkProvider.processTransaction(
                                asset = selectedAsset, 
                                amount = amount.toDoubleOrNull() ?: 0.0, 
                                toAddress = address, 
                                networkOverride = selectedNetwork
                            )
                            isProcessing = false
                            if (result.isSuccess) {
                                success = true
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Gold600)
                ) {
                    Text("Confirm", color = Slate50)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showConfirmModal = false }
                ) {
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
        Text(label, color = if (selected) Slate950 else Slate300, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun AssetListItem(name: String, symbol: String, amount: String, value: String, iconColor: Color) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Slate900),
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(modifier = Modifier.padding(16.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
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
                Text(amount + " " + symbol, color = Slate400, fontSize = 14.sp)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(value, color = Slate50, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
        }
    }
}

@Composable
fun WalletFeatureItem(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Slate900),
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(modifier = Modifier.padding(16.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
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
                Text(title, color = Slate50, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Spacer(modifier = Modifier.height(4.dp))
                Text(subtitle, color = Slate400, fontSize = 12.sp)
            }
        }
    }
}

@Composable
fun WalletActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    containerColor: androidx.compose.ui.graphics.Color,
    contentColor: androidx.compose.ui.graphics.Color
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(
            onClick = onClick,
            modifier = Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(containerColor)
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
