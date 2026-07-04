package com.example.features.livestream.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*
import com.example.features.livestream.network.SolanaConfig
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LivestreamScreen(
    onBack: () -> Unit,
    followerCount: Int = 1050
) {
    var isLive by remember { mutableStateOf(false) }
    var earnedJap by remember { mutableDoubleStateOf(0.0) }
    var showTipDrawer by remember { mutableStateOf(false) }
    var tipAmount by remember { mutableStateOf("") }
    var isTipping by remember { mutableStateOf(false) }
    var tipSuccess by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        SolanaConfig.configureWalletConnection()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Slate950)
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = Slate50)
            }
            Text("Livestream Studio", color = Slate50, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        }

        if (followerCount < 1000) {
            Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = Slate900),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Rose500)
                ) {
                    Column(modifier = Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Default.Lock, contentDescription = null, tint = Rose400, modifier = Modifier.size(48.dp))
                        Spacer(modifier = Modifier.height(16.dp))
                        Text("1,000 Followers Required", color = Slate50, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("You currently have $followerCount followers.", color = Slate400, fontSize = 14.sp)
                        Spacer(modifier = Modifier.height(24.dp))
                        LinearProgressIndicator(progress = { followerCount / 1000f }, modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)), color = Rose400, trackColor = Slate800)
                    }
                }
            }
        } else if (!isLive) {
            Column(modifier = Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Icon(Icons.Default.Videocam, contentDescription = null, tint = Gold500, modifier = Modifier.size(80.dp))
                Spacer(modifier = Modifier.height(24.dp))
                Text("Ready to Go Live?", color = Slate50, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(12.dp))
                Text("Engage with your fans and earn JAP tokens instantly via Solana.", color = Slate400, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                
                Spacer(modifier = Modifier.height(32.dp))
                
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = Slate900),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Gold500.copy(alpha = 0.3f))
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.MonetizationOn, contentDescription = null, tint = Gold400)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Solana Rewards Enabled", color = Slate50, fontWeight = FontWeight.Bold)
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Contract: DRioahjnWPTukdnxzrEqSZGSSrAgi3Vgr7C1rc4TSjTz", color = Gold400, fontSize = 11.sp)
                    }
                }
                
                Spacer(modifier = Modifier.height(48.dp))
                
                Button(
                    onClick = {
                        isLive = true
                        coroutineScope.launch {
                            while (isLive) {
                                delay(3000)
                                earnedJap += (1..5).random() * 0.5
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Gold600),
                    shape = RoundedCornerShape(28.dp)
                ) {
                    Text("Start Livestream", color = Slate50, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
            }
        } else {
            // Live View
            Box(modifier = Modifier.fillMaxSize()) {
                // Simulated Video Background
                Box(modifier = Modifier.fillMaxSize().background(Color.DarkGray)) {
                    Column(modifier = Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        Icon(Icons.Default.Person, contentDescription = null, tint = Slate500, modifier = Modifier.size(120.dp))
                        Text("Camera Active", color = Slate400, fontSize = 18.sp)
                    }
                }
                
                // Top Overlay
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.background(Rose600, RoundedCornerShape(16.dp)).padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.size(8.dp).background(Slate50, CircleShape))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("LIVE", color = Slate50, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                    
                    Row(
                        modifier = Modifier.background(Slate900.copy(alpha = 0.6f), RoundedCornerShape(16.dp)).padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.RemoveRedEye, contentDescription = null, tint = Slate50, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("1.2k", color = Slate50, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
                
                // Bottom Overlay
                Column(
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(
                        brush = androidx.compose.ui.graphics.Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Slate950)
                        )
                    ).padding(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            // Livestream Rewards Tracker
                            Card(
                                colors = CardDefaults.cardColors(containerColor = Slate900.copy(alpha = 0.85f)),
                                border = androidx.compose.foundation.BorderStroke(1.dp, Gold500.copy(alpha = 0.5f)),
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.Stars, contentDescription = "Rewards", tint = Gold400, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Rewards Tracker (Solana)", color = Slate300, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.GeneratingTokens, contentDescription = null, tint = Gold500, modifier = Modifier.size(24.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("${String.format("%.1f", earnedJap)} JAP", color = Gold400, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(16.dp))
                            // Chat
                            Text("CryptoWhale: Awesome stream!", color = Slate50, fontSize = 14.sp)
                            Text("JapFan99: LFG \uD83D\uDE80", color = Slate50, fontSize = 14.sp)
                            Text("SatoshiNak: Sent 5 JAP via Solana!", color = Gold400, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                        
                        Spacer(modifier = Modifier.width(16.dp))
                        
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            IconButton(
                                onClick = { showTipDrawer = true },
                                modifier = Modifier.size(56.dp).background(Gold600, CircleShape)
                            ) {
                                Icon(Icons.Default.VolunteerActivism, contentDescription = "Tip", tint = Slate50)
                            }
                            Spacer(modifier = Modifier.height(16.dp))
                            IconButton(
                                onClick = { isLive = false },
                                modifier = Modifier.size(56.dp).background(Rose600, CircleShape)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "End Stream", tint = Slate50)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showTipDrawer) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showTipDrawer = false },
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
                if (tipSuccess) {
                    Icon(
                        Icons.Default.CheckCircle,
                        contentDescription = "Success",
                        tint = Emerald400,
                        modifier = Modifier.size(64.dp)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text("Tip Sent Successfully!", color = Slate50, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Transaction verified on Solana.", color = Emerald400, fontSize = 14.sp)
                    Spacer(modifier = Modifier.height(32.dp))
                    Button(
                        onClick = {
                            showTipDrawer = false
                            tipSuccess = false
                            tipAmount = ""
                        },
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Slate800)
                    ) {
                        Text("Done")
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Tip Streamer via Solana", color = Slate50, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Icon(Icons.Default.GeneratingTokens, contentDescription = null, tint = Gold400)
                    }
                    
                    Spacer(modifier = Modifier.height(24.dp))
                    
                    OutlinedTextField(
                        value = tipAmount,
                        onValueChange = { tipAmount = it.filter { char -> char.isDigit() } },
                        placeholder = { Text("Amount in JAP", color = Slate500) },
                        leadingIcon = { Text("JAP", color = Gold400, modifier = Modifier.padding(start = 16.dp, end = 8.dp), fontWeight = FontWeight.Bold) },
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
                    
                    Spacer(modifier = Modifier.height(24.dp))
                    
                    Button(
                        onClick = {
                            if (tipAmount.isNotEmpty() && tipAmount.toDouble() > 0) {
                                coroutineScope.launch {
                                    isTipping = true
                                    val result = SolanaConfig.processTipTransaction(tipAmount.toDouble())
                                    if (result.isSuccess) {
                                        tipSuccess = true
                                        earnedJap += tipAmount.toDouble()
                                    }
                                    isTipping = false
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(56.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Gold600),
                        shape = RoundedCornerShape(12.dp),
                        enabled = !isTipping && tipAmount.isNotEmpty()
                    ) {
                        if (isTipping) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp), color = Slate50, strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(12.dp))
                            Text("Processing via Solana...", color = Slate50, fontWeight = FontWeight.Medium)
                        } else {
                            Text("Send Tip", color = Slate50, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
