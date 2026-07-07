package com.example.features.wallet.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.network.CrossChainBridge
import com.example.ui.theme.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DepositBottomSheet(onDismiss: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedAsset by remember { mutableStateOf("JAP") }
    var selectedNetwork by remember { mutableStateOf("Solana") }
    
    val dummyAddress = when (selectedNetwork) {
        "Solana" -> "HN7cABqLq46Zs1Wig1ENy..."
        "Polygon" -> "0x71C7656EC7ab88b098defB751B7401B5f6d8976F"
        "Ethereum" -> "0x220866B1A2219f40e72f5c628B65D54268cA3A9D"
        else -> "..."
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
                .padding(bottom = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("Deposit Funds", color = Slate50, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.Start))
            Spacer(modifier = Modifier.height(24.dp))
            
            Text("Select Asset", color = Slate300, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.Start))
            Spacer(modifier = Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AssetChip("JAP", selectedAsset == "JAP") { selectedAsset = "JAP" }
                AssetChip("USDT", selectedAsset == "USDT") { selectedAsset = "USDT" }
                AssetChip("USDC", selectedAsset == "USDC") { selectedAsset = "USDC" }
            }

            Spacer(modifier = Modifier.height(24.dp))
            
            Text("Select Network", color = Slate300, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.Start))
            Spacer(modifier = Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AssetChip("Solana", selectedNetwork == "Solana") { selectedNetwork = "Solana" }
                AssetChip("Polygon", selectedNetwork == "Polygon") { selectedNetwork = "Polygon" }
                AssetChip("Ethereum", selectedNetwork == "Ethereum") { selectedNetwork = "Ethereum" }
            }

            Spacer(modifier = Modifier.height(32.dp))
            
            Box(
                modifier = Modifier
                    .size(200.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.White),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.QrCode,
                    contentDescription = "QR Code",
                    modifier = Modifier.size(180.dp),
                    tint = Color.Black
                )
            }
            
            Spacer(modifier = Modifier.height(24.dp))
            
            Text("Your $selectedNetwork Deposit Address", color = Slate400, fontSize = 14.sp)
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Slate900)
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(dummyAddress, color = Gold400, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                Icon(Icons.Default.ContentCopy, contentDescription = "Copy", tint = Slate400, modifier = Modifier.size(20.dp).clickable { })
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SwapBottomSheet(onDismiss: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var fromAsset by remember { mutableStateOf("JAP") }
    var toAsset by remember { mutableStateOf("USDT") }
    var fromNetwork by remember { mutableStateOf("Solana") }
    var toNetwork by remember { mutableStateOf("Polygon") }
    var amount by remember { mutableStateOf("") }
    var isProcessing by remember { mutableStateOf(false) }
    var success by remember { mutableStateOf(false) }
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
                    Text("Swap Successful!", color = Slate50, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Swapped $amount $fromAsset to $toAsset across networks.", color = Emerald400, fontSize = 14.sp)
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
                Text("Cross-Chain Swap & Bridge", color = Slate50, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(24.dp))
                
                // From Section
                Text("From", color = Slate300, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AssetChip("JAP", fromAsset == "JAP") { fromAsset = "JAP" }
                    AssetChip("USDT", fromAsset == "USDT") { fromAsset = "USDT" }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AssetChip("Solana", fromNetwork == "Solana") { fromNetwork = "Solana" }
                    AssetChip("Polygon", fromNetwork == "Polygon") { fromNetwork = "Polygon" }
                    AssetChip("Ethereum", fromNetwork == "Ethereum") { fromNetwork = "Ethereum" }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.SwapVert, contentDescription = "Swap", tint = Gold400, modifier = Modifier.size(32.dp))
                }

                Spacer(modifier = Modifier.height(16.dp))
                
                // To Section
                Text("To", color = Slate300, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AssetChip("JAP", toAsset == "JAP") { toAsset = "JAP" }
                    AssetChip("USDT", toAsset == "USDT") { toAsset = "USDT" }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AssetChip("Solana", toNetwork == "Solana") { toNetwork = "Solana" }
                    AssetChip("Polygon", toNetwork == "Polygon") { toNetwork = "Polygon" }
                    AssetChip("Ethereum", toNetwork == "Ethereum") { toNetwork = "Ethereum" }
                }

                Spacer(modifier = Modifier.height(24.dp))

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
                    trailingIcon = { Text(fromAsset, color = Gold400, modifier = Modifier.padding(end = 16.dp), fontWeight = FontWeight.Bold) }
                )

                Spacer(modifier = Modifier.height(32.dp))

                Button(
                    onClick = {
                        if (amount.isNotEmpty()) {
                            coroutineScope.launch {
                                isProcessing = true
                                val result = CrossChainBridge.bridgeAsset(
                                    asset = fromAsset,
                                    amount = amount.toDoubleOrNull() ?: 0.0,
                                    fromNetwork = fromNetwork,
                                    toNetwork = toNetwork,
                                    targetAddress = "dummy_address"
                                )
                                isProcessing = false
                                if (result.isSuccess) {
                                    success = true
                                }
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Gold600),
                    shape = RoundedCornerShape(12.dp),
                    enabled = !isProcessing && amount.isNotEmpty()
                ) {
                    if (isProcessing) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), color = Slate50, strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(12.dp))
                        Text("Bridging Assets...", color = Slate50, fontWeight = FontWeight.Medium)
                    } else {
                        Text("Confirm Swap & Bridge", color = Slate50, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
