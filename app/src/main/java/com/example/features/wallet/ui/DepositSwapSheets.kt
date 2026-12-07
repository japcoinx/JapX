package com.example.features.wallet.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import com.example.core.network.CrossChainBridge
import com.example.core.network.OnChainTransactionItem
import com.example.features.wallet.data.TokenStandard
import com.example.features.wallet.data.TurnkeyWalletManager
import com.example.features.wallet.data.WalletAssetRegistry
import com.example.features.wallet.data.WalletUiState
import com.example.ui.theme.Emerald400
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
fun DepositBottomSheet(
    walletState: WalletUiState,
    initialNetwork: BlockchainNetwork = BlockchainNetwork.BITCOIN,
    initialAssetSymbol: String? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedNetwork by remember(initialNetwork) { mutableStateOf(initialNetwork) }
    val enabledForNet = remember(selectedNetwork) {
        WalletAssetRegistry.enabledAssetsForNetwork(selectedNetwork)
    }
    var selectedAssetSymbol by remember(selectedNetwork, initialAssetSymbol) {
        val preferred = initialAssetSymbol?.takeIf { sym ->
            enabledForNet.any { it.symbol.equals(sym, ignoreCase = true) }
        }
        mutableStateOf(preferred ?: selectedNetwork.nativeSymbol)
    }

    val activeAddress = walletState.addressFor(selectedNetwork).orEmpty()
    val qrBitmap = remember(activeAddress) {
        if (activeAddress.isNotBlank()) QrCodeHelper.generateQrBitmap(activeAddress, 512) else null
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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TokenLogoBySymbol(symbol = selectedAssetSymbol, size = 40.dp)
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Receive $selectedAssetSymbol",
                        color = Slate50,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        selectedNetwork.mainnetLabel,
                        color = Gold400,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                "Select Network",
                color = Slate300,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.Start)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BlockchainNetwork.entries.forEach { net ->
                    AssetChip(net.displayName, selectedNetwork == net) {
                        selectedNetwork = net
                    }
                }
            }

            if (enabledForNet.size > 1) {
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    enabledForNet.forEach { token ->
                        AssetChip(
                            label = token.symbol,
                            selected = selectedAssetSymbol.equals(token.symbol, ignoreCase = true)
                        ) {
                            selectedAssetSymbol = token.symbol
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            Box(
                modifier = Modifier
                    .size(204.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.White)
                    .padding(12.dp),
                contentAlignment = Alignment.Center
            ) {
                if (qrBitmap != null) {
                    Image(
                        bitmap = qrBitmap,
                        contentDescription = "${selectedNetwork.mainnetLabel} Receive QR Code",
                        modifier = Modifier.size(180.dp)
                    )
                } else {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Default.QrCode2,
                            contentDescription = "No active wallet address",
                            modifier = Modifier.size(64.dp),
                            tint = Color.DarkGray
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("Address provisioning…", color = Color.DarkGray, fontSize = 12.sp)
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            Text(
                "Your ${selectedNetwork.mainnetLabel} Address",
                color = Slate400,
                fontSize = 13.sp
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Slate900)
                    .clickable(enabled = activeAddress.isNotBlank()) {
                        clipboard.setText(AnnotatedString(activeAddress))
                        Toast.makeText(
                            context,
                            "${selectedNetwork.mainnetLabel} address copied",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                    .padding(14.dp)
                    .testTag("deposit_copy_address_row"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = activeAddress.ifBlank { "Sign in to provision address" },
                    color = if (activeAddress.isNotBlank()) Gold400 else Slate500,
                    fontSize = 13.sp,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Icon(
                    Icons.Default.ContentCopy,
                    contentDescription = "Copy Address",
                    tint = Gold400,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            Surface(
                color = Slate900,
                border = BorderStroke(1.dp, Gold500.copy(alpha = 0.28f)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Only send $selectedAssetSymbol on ${selectedNetwork.mainnetLabel} to this address. Sending on another network may result in permanent loss.",
                    color = Slate300,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SwapBottomSheet(
    walletState: WalletUiState,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedAsset by remember { mutableStateOf("SOL") }
    var fromNetwork by remember { mutableStateOf("Solana") }
    var toNetwork by remember { mutableStateOf("Solana") }
    var targetAddress by remember {
        mutableStateOf(walletState.addressFor(BlockchainNetwork.SOLANA).orEmpty())
    }
    var amount by remember { mutableStateOf("") }
    var isProcessing by remember { mutableStateOf(false) }
    var txHashResult by remember { mutableStateOf<String?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    val coroutineScope = rememberCoroutineScope()

    val availableAssets = remember(fromNetwork) {
        val net = com.example.core.network.MultiNetworkProvider.fromName(fromNetwork)
        WalletAssetRegistry.enabledAssetsForNetwork(net)
            .filter { it.network != BlockchainNetwork.SOLANA || it.standard == TokenStandard.NATIVE }
            .map { it.symbol }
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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp)
        ) {
            if (txHashResult != null) {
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
                    Text("Transfer Broadcast!", color = Slate50, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        "Tx: ${txHashResult!!}",
                        color = Emerald400,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace
                    )
                    Spacer(modifier = Modifier.height(24.dp))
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
                Text("Transfer Assets", color = Slate50, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    "Send BTC, ETH, SOL, POL, JAP, USDC, or USDT across supported networks.",
                    color = Slate400,
                    fontSize = 12.sp
                )
                Spacer(modifier = Modifier.height(18.dp))

                Text("From Network", color = Slate300, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BlockchainNetwork.entries.forEach { net ->
                        AssetChip(net.displayName, fromNetwork == net.displayName) {
                            fromNetwork = net.displayName
                            selectedAsset = net.nativeSymbol
                            if (toNetwork == fromNetwork) {
                                targetAddress = walletState.addressFor(net).orEmpty()
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Text("Asset", color = Slate300, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    availableAssets.forEach { asset ->
                        AssetChip(asset, selectedAsset == asset) { selectedAsset = asset }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.SwapVert, contentDescription = null, tint = Gold400, modifier = Modifier.size(26.dp))
                }
                Spacer(modifier = Modifier.height(8.dp))

                Text("To Network", color = Slate300, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BlockchainNetwork.entries.forEach { net ->
                        AssetChip(net.displayName, toNetwork == net.displayName) {
                            toNetwork = net.displayName
                            targetAddress = walletState.addressFor(net).orEmpty()
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                OutlinedTextField(
                    value = targetAddress,
                    onValueChange = { targetAddress = it },
                    label = { Text("Destination Address", color = Slate400) },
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
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(12.dp))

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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(end = 12.dp)
                        ) {
                            TokenLogoBySymbol(symbol = selectedAsset, size = 22.dp)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                selectedAsset,
                                color = Gold400,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                )

                if (errorMsg != null) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(errorMsg!!, color = Rose400, fontSize = 12.sp)
                }

                Spacer(modifier = Modifier.height(20.dp))

                Button(
                    onClick = {
                        val parsed = amount.toDoubleOrNull() ?: 0.0
                        if (parsed > 0.0) {
                            coroutineScope.launch {
                                isProcessing = true
                                errorMsg = null
                                val result = CrossChainBridge.bridgeAsset(
                                    asset = selectedAsset,
                                    amount = parsed,
                                    fromNetwork = fromNetwork,
                                    toNetwork = toNetwork,
                                    targetAddress = targetAddress
                                )
                                isProcessing = false
                                result.onSuccess { hash ->
                                    txHashResult = hash
                                }.onFailure { err ->
                                    errorMsg = err.localizedMessage ?: "Transfer failed."
                                }
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Gold600, contentColor = Slate950),
                    shape = RoundedCornerShape(12.dp),
                    enabled = !isProcessing && (amount.toDoubleOrNull() ?: 0.0) > 0.0
                ) {
                    if (isProcessing) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), color = Slate950, strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(12.dp))
                        Text("Signing & Broadcasting…", fontWeight = FontWeight.Medium)
                    } else {
                        Text("Sign & Execute", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryBottomSheet(
    transactions: List<OnChainTransactionItem>,
    initialFilter: String = "All",
    onRefresh: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val dateFmt = remember { SimpleDateFormat("MMM d, HH:mm", Locale.US) }
    var selectedFilter by remember(initialFilter) { mutableStateOf(initialFilter) }

    val filteredTransactions = remember(transactions, selectedFilter) {
        when (selectedFilter) {
            "BTC" -> transactions.filter { it.assetSymbol.equals("BTC", ignoreCase = true) }
            "JAP" -> transactions.filter { it.assetSymbol.equals("JAP", ignoreCase = true) }
            "Bitcoin" -> transactions.filter { it.network == BlockchainNetwork.BITCOIN }
            "Ethereum" -> transactions.filter { it.network == BlockchainNetwork.ETHEREUM }
            "Solana" -> transactions.filter { it.network == BlockchainNetwork.SOLANA }
            else -> transactions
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
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.History, contentDescription = null, tint = Gold400)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("On-Chain Activity", color = Slate50, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                }
                Text(
                    "Refresh",
                    color = Gold400,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable { onRefresh() }
                )
            }
            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("All", "BTC", "JAP", "Bitcoin", "Ethereum", "Solana").forEach { filter ->
                    AssetChip(filter, selectedFilter == filter) {
                        selectedFilter = filter
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (filteredTransactions.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Slate900),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        when (selectedFilter) {
                            "JAP" -> "No Ethereum JAP transfers found for this wallet yet."
                            "BTC", "Bitcoin" -> "No Bitcoin Mainnet transactions found for this wallet yet."
                            else -> "No transactions found for this wallet yet."
                        },
                        color = Slate400,
                        fontSize = 13.sp
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filteredTransactions, key = { "${it.signatureOrHash}_${it.assetSymbol}_${it.direction}" }) { item ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = Slate900),
                            border = BorderStroke(1.dp, Slate800),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TokenLogoBySymbol(symbol = item.assetSymbol, size = 36.dp)
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            item.network.displayName,
                                            color = Gold400,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Surface(
                                            color = Slate800,
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Text(
                                                item.assetSymbol,
                                                color = Slate300,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                        if (item.direction.isNotBlank()) {
                                            Spacer(modifier = Modifier.width(6.dp))
                                            val isIncoming = item.direction.equals("IN", ignoreCase = true)
                                            Surface(
                                                color = if (isIncoming) Emerald400.copy(alpha = 0.18f) else Gold500.copy(alpha = 0.18f),
                                                shape = RoundedCornerShape(8.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Icon(
                                                        imageVector = if (isIncoming) {
                                                            Icons.AutoMirrored.Filled.CallReceived
                                                        } else {
                                                            Icons.AutoMirrored.Filled.CallMade
                                                        },
                                                        contentDescription = if (isIncoming) "Incoming" else "Outgoing",
                                                        tint = if (isIncoming) Emerald400 else Gold400,
                                                        modifier = Modifier.size(11.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(3.dp))
                                                    Text(
                                                        text = if (isIncoming) "IN" else "OUT",
                                                        color = if (isIncoming) Emerald400 else Gold400,
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }
                                        }
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Surface(
                                            color = if (item.status == "Failed") Rose400.copy(alpha = 0.2f) else Emerald400.copy(alpha = 0.16f),
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Text(
                                                item.status,
                                                color = if (item.status == "Failed") Rose400 else Emerald400,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        item.signatureOrHash,
                                        color = Slate50,
                                        fontSize = 12.sp,
                                        fontFamily = FontFamily.Monospace,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val timeStr = item.timestampSeconds?.let {
                                        dateFmt.format(Date(it * 1000L))
                                    } ?: "Pending confirmation"
                                    Text("${item.summary} • $timeStr", color = Slate400, fontSize = 11.sp)
                                }
                                IconButton(
                                    onClick = {
                                        runCatching {
                                            context.startActivity(
                                                Intent(Intent.ACTION_VIEW, Uri.parse(item.explorerUrl))
                                            )
                                        }
                                    }
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.OpenInNew,
                                        contentDescription = "View on Explorer",
                                        tint = Gold400
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SignMessageBottomSheet(
    walletState: WalletUiState,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val coroutineScope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedNetwork by remember { mutableStateOf(BlockchainNetwork.SOLANA) }
    var message by remember { mutableStateOf("JapX Wallet Ownership Proof") }
    var isSigning by remember { mutableStateOf(false) }
    var signatureHex by remember { mutableStateOf<String?>(null) }
    var signError by remember { mutableStateOf<String?>(null) }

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
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Draw, contentDescription = null, tint = Gold400)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Sign Ownership Message", color = Slate50, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                "Verify ownership of your JapX Wallet without sharing private keys.",
                color = Slate400,
                fontSize = 12.sp
            )
            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AssetChip("Bitcoin", selectedNetwork == BlockchainNetwork.BITCOIN) {
                    selectedNetwork = BlockchainNetwork.BITCOIN
                }
                AssetChip("Solana", selectedNetwork == BlockchainNetwork.SOLANA) {
                    selectedNetwork = BlockchainNetwork.SOLANA
                }
                AssetChip("Ethereum / Polygon", selectedNetwork == BlockchainNetwork.ETHEREUM || selectedNetwork == BlockchainNetwork.POLYGON) {
                    selectedNetwork = BlockchainNetwork.ETHEREUM
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            OutlinedTextField(
                value = message,
                onValueChange = { message = it },
                label = { Text("Message Payload", color = Slate400) },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Slate50,
                    unfocusedTextColor = Slate50,
                    focusedBorderColor = Gold500,
                    unfocusedBorderColor = Slate700,
                    focusedContainerColor = Slate900,
                    unfocusedContainerColor = Slate900
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            if (signatureHex != null) {
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Slate900)
                        .clickable {
                            clipboard.setText(AnnotatedString(signatureHex!!))
                            Toast.makeText(context, "Signature copied", Toast.LENGTH_SHORT).show()
                        }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = signatureHex!!,
                        color = Emerald400,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Icon(Icons.Default.ContentCopy, contentDescription = "Copy Signature", tint = Gold400)
                }
            }

            if (signError != null) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(signError!!, color = Rose400, fontSize = 12.sp)
            }

            Spacer(modifier = Modifier.height(18.dp))

            Button(
                onClick = {
                    if (message.isNotBlank()) {
                        coroutineScope.launch {
                            isSigning = true
                            signError = null
                            val res = TurnkeyWalletManager.signProofMessage(message, selectedNetwork)
                            isSigning = false
                            res.onSuccess { sig -> signatureHex = sig }
                                .onFailure { err -> signError = err.localizedMessage ?: "Signing failed." }
                        }
                    }
                },
                enabled = !isSigning && message.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Gold600, contentColor = Slate950),
                shape = RoundedCornerShape(12.dp)
            ) {
                if (isSigning) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Slate950, strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Signing…")
                } else {
                    Text("Sign Message", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }
            }
        }
    }
}
