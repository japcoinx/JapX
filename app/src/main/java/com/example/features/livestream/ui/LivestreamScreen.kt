package com.example.features.livestream.ui

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.GeneratingTokens
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.RadioButtonChecked
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.features.livestream.network.SolanaConfig
import com.example.features.wallet.data.TurnkeyWalletManager
import com.example.ui.components.JapXBrandLogo
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Gold400
import com.example.ui.theme.Gold500
import com.example.ui.theme.Gold600
import com.example.ui.theme.Rose400
import com.example.ui.theme.Rose500
import com.example.ui.theme.Rose600
import com.example.ui.theme.Slate300
import com.example.ui.theme.Slate400
import com.example.ui.theme.Slate50
import com.example.ui.theme.Slate500
import com.example.ui.theme.Slate700
import com.example.ui.theme.Slate800
import com.example.ui.theme.Slate900
import com.example.ui.theme.Slate950
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LivestreamScreen(
    onBack: () -> Unit,
    followerCount: Int = 1050,
    onUploadReplay: ((Uri) -> Unit)? = null
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val walletState by TurnkeyWalletManager.uiState.collectAsState()

    var cameraReady by remember { mutableStateOf(false) }
    var broadcastRequested by remember { mutableStateOf(false) }
    var isLiveConfirmed by remember { mutableStateOf(false) }
    var isMuted by remember { mutableStateOf(false) }
    var elapsedSeconds by remember { mutableIntStateOf(0) }

    var streamTitle by remember { mutableStateOf("JapX Creator Live") }
    var selectedCategory by remember { mutableStateOf("Web3") }
    val categories = remember { listOf("Web3", "Creator", "Music", "Trading", "Q&A") }

    var earnedJap by remember { mutableDoubleStateOf(0.0) }
    var heartCount by remember { mutableIntStateOf(0) }
    var chatMessages by remember {
        mutableStateOf(
            listOf(
                ChatMessage(
                    id = "sys_welcome",
                    username = "Studio",
                    message = "Interactive chat & verified Solana tips go live once your camera begins.",
                    isSystem = true,
                    color = Gold400
                )
            )
        )
    }

    var savedReplayUri by remember { mutableStateOf<Uri?>(null) }
    var replayError by remember { mutableStateOf<String?>(null) }
    var showSummaryDialog by remember { mutableStateOf(false) }
    var showEndConfirmDialog by remember { mutableStateOf(false) }

    var showTipDrawer by remember { mutableStateOf(false) }
    var tipAmount by remember { mutableStateOf("") }
    var isTipping by remember { mutableStateOf(false) }
    var tipSuccessTx by remember { mutableStateOf<String?>(null) }
    var tipError by remember { mutableStateOf<String?>(null) }

    BackHandler(enabled = broadcastRequested) {
        showEndConfirmDialog = true
    }

    val sharedCameraPreview = remember {
        movableContentOf<Modifier, Boolean, Boolean> { previewModifier, liveFlag, mutedFlag ->
            LivestreamCameraPreview(
                modifier = previewModifier,
                isLive = liveFlag,
                isMuted = mutedFlag,
                showBuiltInControls = true,
                onCameraReady = { ready -> cameraReady = ready },
                onRecordingStarted = {
                    isLiveConfirmed = true
                    chatMessages = chatMessages + ChatMessage(
                        id = "sys_live_${System.currentTimeMillis()}",
                        username = "Studio",
                        message = "Camera stream & local MP4 replay recording started.",
                        isSystem = true,
                        color = Emerald400
                    )
                },
                onRecordingFinalized = { uri, error ->
                    isLiveConfirmed = false
                    broadcastRequested = false
                    savedReplayUri = uri
                    replayError = error
                    showSummaryDialog = true
                }
            )
        }
    }

    LaunchedEffect(isLiveConfirmed) {
        if (isLiveConfirmed) {
            elapsedSeconds = 0
            while (isLiveConfirmed) {
                delay(1000)
                elapsedSeconds += 1
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Slate950)
    ) {
        if (!broadcastRequested) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("livestream_back_button")
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = Slate50
                    )
                }
                JapXBrandLogo(modifier = Modifier.size(28.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    "Livestream Studio",
                    color = Slate50,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    color = if (cameraReady) Emerald400.copy(alpha = 0.16f) else Slate800,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        text = if (cameraReady) "CAM READY" else "INIT CAM",
                        color = if (cameraReady) Emerald400 else Slate400,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }

        if (followerCount < 1000) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = Slate900),
                    border = BorderStroke(1.dp, Rose500)
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            Icons.Default.Lock,
                            contentDescription = null,
                            tint = Rose400,
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            "1,000 Followers Required",
                            color = Slate50,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            "You currently have $followerCount followers.",
                            color = Slate400,
                            fontSize = 14.sp
                        )
                        Spacer(modifier = Modifier.height(24.dp))
                        LinearProgressIndicator(
                            progress = { (followerCount / 1000f).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            color = Rose400,
                            trackColor = Slate800
                        )
                    }
                }
            }
        } else if (!broadcastRequested) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Real CameraX live viewfinder before going live
                sharedCameraPreview(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(20.dp)),
                    false,
                    isMuted
                )

                OutlinedTextField(
                    value = streamTitle,
                    onValueChange = { streamTitle = it },
                    label = { Text("Stream Title", color = Slate400) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Slate50,
                        unfocusedTextColor = Slate50,
                        focusedBorderColor = Gold500,
                        unfocusedBorderColor = Slate700,
                        focusedContainerColor = Slate900,
                        unfocusedContainerColor = Slate900
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("livestream_title_input")
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    categories.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = { Text(cat) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Gold500,
                                selectedLabelColor = Slate950,
                                containerColor = Slate900,
                                labelColor = Slate300
                            )
                        )
                    }
                }

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = Slate900),
                    border = BorderStroke(1.dp, Gold500.copy(alpha = 0.3f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.MonetizationOn, contentDescription = null, tint = Gold400)
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "JapX Wallet Payouts",
                                color = Slate50,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                            Text(
                                text = walletState.solanaAddress?.let {
                                    "Wallet: ${it.take(8)}…${it.takeLast(6)}"
                                } ?: "Sign in on Wallet tab for on-chain JAP/SOL tips",
                                color = Gold400,
                                fontSize = 11.sp
                            )
                        }
                    }
                }

                Button(
                    onClick = {
                        if (cameraReady) {
                            savedReplayUri = null
                            replayError = null
                            isLiveConfirmed = false
                            broadcastRequested = true
                        }
                    },
                    enabled = cameraReady && streamTitle.isNotBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .testTag("livestream_start_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Gold600,
                        contentColor = Slate950,
                        disabledContainerColor = Slate800,
                        disabledContentColor = Slate400
                    ),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Icon(Icons.Default.RadioButtonChecked, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (cameraReady) "Start Livestream" else "Preparing camera…",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
            }
        } else {
            // Live Broadcast Stage over real CameraX Preview + GPU MediaCodec Recorder
            Box(modifier = Modifier.fillMaxSize()) {
                sharedCameraPreview(
                    Modifier.fillMaxSize(),
                    broadcastRequested,
                    isMuted
                )

                // Top Live Status Scrim
                val liveBadgeColor by animateColorAsState(
                    targetValue = if (isLiveConfirmed) Rose600 else Gold600,
                    label = "live_badge"
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(Slate950.copy(alpha = 0.8f), Color.Transparent)
                            )
                        )
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .background(liveBadgeColor, RoundedCornerShape(16.dp))
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .background(Slate50, CircleShape)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isLiveConfirmed) "LIVE" else "STARTING",
                                color = Slate50,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                        }

                        Surface(
                            color = Slate900.copy(alpha = 0.75f),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            val mins = elapsedSeconds / 60
                            val secs = elapsedSeconds % 60
                            Text(
                                text = String.format("%02d:%02d • %s", mins, secs, selectedCategory),
                                color = Slate50,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }

                    if (isMuted) {
                        Surface(
                            color = Rose600.copy(alpha = 0.9f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.MicOff, contentDescription = null, tint = Slate50, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("MUTED", color = Slate50, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // Bottom Interactive Overlay
                LivestreamInteractionOverlay(
                    modifier = Modifier.align(Alignment.BottomCenter),
                    messages = chatMessages,
                    onSendMessage = { text ->
                        chatMessages = chatMessages + ChatMessage(
                            id = "msg_${System.currentTimeMillis()}_${chatMessages.size}",
                            username = walletState.userEmail?.substringBefore("@") ?: "Host",
                            message = text
                        )
                    },
                    onTipClick = {
                        tipError = null
                        tipSuccessTx = null
                        showTipDrawer = true
                    },
                    onCloseClick = { showEndConfirmDialog = true },
                    onLikeSent = { heartCount += 1 },
                    isMuted = isMuted,
                    onToggleMute = { isMuted = !isMuted },
                    earnedJap = earnedJap,
                    heartCount = heartCount
                )
            }
        }
    }

    if (showEndConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showEndConfirmDialog = false },
            containerColor = Slate900,
            title = { Text("End Livestream?", color = Slate50, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Ending now stops CameraX broadcast capture and saves your local MP4 replay to Movies/JapX Live.",
                    color = Slate300
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showEndConfirmDialog = false
                        broadcastRequested = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Rose600)
                ) {
                    Text("End Broadcast", color = Slate50)
                }
            },
            dismissButton = {
                TextButton(onClick = { showEndConfirmDialog = false }) {
                    Text("Keep Streaming", color = Gold400)
                }
            }
        )
    }

    if (showSummaryDialog) {
        AlertDialog(
            onDismissRequest = { showSummaryDialog = false },
            containerColor = Slate900,
            title = { Text("Broadcast Summary", color = Slate50, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Title: $streamTitle", color = Slate300, fontWeight = FontWeight.SemiBold)
                    val mins = elapsedSeconds / 60
                    val secs = elapsedSeconds % 60
                    Text("Duration: ${String.format("%02d:%02d", mins, secs)}", color = Slate300)
                    Text("Chat messages: ${chatMessages.size}", color = Slate300)
                    Text("Reactions: $heartCount", color = Slate300)
                    Text("Verified Solana tips: ${String.format("%.2f", earnedJap)} SOL", color = Gold400, fontWeight = FontWeight.Bold)
                    if (savedReplayUri != null) {
                        Text("Replay saved to Movies/JapX Live", color = Emerald400, fontSize = 12.sp)
                    } else if (replayError != null) {
                        Text(replayError!!, color = Rose400, fontSize = 12.sp)
                    }
                }
            },
            confirmButton = {
                if (savedReplayUri != null && onUploadReplay != null) {
                    Button(
                        onClick = {
                            val uri = savedReplayUri!!
                            showSummaryDialog = false
                            onUploadReplay(uri)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Gold500, contentColor = Slate950)
                    ) {
                        Text("Open Replay Editor", fontWeight = FontWeight.Bold)
                    }
                } else {
                    Button(
                        onClick = { showSummaryDialog = false },
                        colors = ButtonDefaults.buttonColors(containerColor = Gold500, contentColor = Slate950)
                    ) {
                        Text("Done", fontWeight = FontWeight.Bold)
                    }
                }
            },
            dismissButton = {
                if (savedReplayUri != null && onUploadReplay != null) {
                    TextButton(onClick = { showSummaryDialog = false }) {
                        Text("Close", color = Slate300)
                    }
                }
            }
        )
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
                if (tipSuccessTx != null) {
                    Icon(
                        Icons.Default.CheckCircle,
                        contentDescription = "Success",
                        tint = Emerald400,
                        modifier = Modifier.size(64.dp)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text("Tip Broadcast!", color = Slate50, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        "Solana Tx: ${tipSuccessTx!!.take(16)}…",
                        color = Emerald400,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                    Button(
                        onClick = {
                            showTipDrawer = false
                            tipSuccessTx = null
                            tipAmount = ""
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Slate800)
                    ) {
                        Text("Done", color = Slate50)
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Send On-Chain Tip (SOL)", color = Slate50, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Icon(Icons.Default.GeneratingTokens, contentDescription = null, tint = Gold400)
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = if (walletState.isAuthenticated) {
                            "Sending from JapX Wallet (${walletState.solanaAddress?.take(8)}…)"
                        } else {
                            "Sign in on the Wallet tab first to send on-chain tips."
                        },
                        color = if (walletState.isAuthenticated) Slate400 else Rose400,
                        fontSize = 12.sp,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    OutlinedTextField(
                        value = tipAmount,
                        onValueChange = { tipAmount = it.filter { c -> c.isDigit() || c == '.' } },
                        placeholder = { Text("Amount in SOL (e.g. 0.01)", color = Slate500) },
                        leadingIcon = {
                            Text(
                                "SOL",
                                color = Gold400,
                                modifier = Modifier.padding(start = 16.dp, end = 8.dp),
                                fontWeight = FontWeight.Bold
                            )
                        },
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

                    if (tipError != null) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = tipError!!,
                            color = Rose400,
                            fontSize = 12.sp,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    Button(
                        onClick = {
                            val amt = tipAmount.toDoubleOrNull() ?: 0.0
                            if (amt > 0.0) {
                                coroutineScope.launch {
                                    isTipping = true
                                    tipError = null
                                    val result = SolanaConfig.processTipTransaction(amt)
                                    isTipping = false
                                    result.onSuccess { txHash ->
                                        tipSuccessTx = txHash
                                        earnedJap += amt
                                        chatMessages = chatMessages + ChatMessage(
                                            id = "tip_${System.currentTimeMillis()}",
                                            username = "Solana",
                                            message = "Verified $amt SOL tip (${txHash.take(10)}…)",
                                            isSystem = true,
                                            color = Gold400
                                        )
                                        Toast.makeText(context, "Tip sent", Toast.LENGTH_SHORT).show()
                                    }.onFailure { err ->
                                        tipError = err.localizedMessage ?: "Failed to send tip."
                                    }
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Gold600, contentColor = Slate950),
                        shape = RoundedCornerShape(12.dp),
                        enabled = !isTipping && (tipAmount.toDoubleOrNull() ?: 0.0) > 0.0 && walletState.isAuthenticated
                    ) {
                        if (isTipping) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                color = Slate950,
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text("Sending tip…", fontWeight = FontWeight.Medium)
                        } else {
                            Text("Send Tip", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
