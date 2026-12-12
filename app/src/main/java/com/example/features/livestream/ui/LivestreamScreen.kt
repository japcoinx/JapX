package com.example.features.livestream.ui

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.material.icons.filled.Groups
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
import com.example.core.network.JapXCloudSessionStore
import com.example.features.livestream.battle.BattleHistoryDialog
import com.example.features.livestream.battle.BattleMediaEngine
import com.example.features.livestream.battle.BattleParticipant
import com.example.features.livestream.battle.BattleParticipantStatus
import com.example.features.livestream.battle.BattleRepository
import com.example.features.livestream.battle.BattleRoomStatus
import com.example.features.livestream.battle.CreateBattleRoomDialog
import com.example.features.livestream.battle.CreatorBattleStageGrid
import com.example.features.livestream.gifts.LiveGiftStore
import com.example.features.livestream.gifts.ui.BattleGiftRecipientOption
import com.example.features.livestream.gifts.ui.GiftOverlayStage
import com.example.features.livestream.gifts.ui.LiveGiftSheet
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
    liveId: String = "live_studio_main",
    creatorUserId: String? = null,
    creatorSolanaAddress: String? = null,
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
    var showGiftDrawer by remember { mutableStateOf(false) }
    var showCreateBattleDialog by remember { mutableStateOf(false) }
    var showBattleHistoryDialog by remember { mutableStateOf(false) }
    var giftTargetParticipant by remember { mutableStateOf<BattleParticipant?>(null) }

    val battleRepository = remember {
        BattleRepository.shared.apply { bindLiveKitEngine(context) }
    }
    val activeBattleRoom by battleRepository.activeRoom.collectAsState()
    val battleRemainingSeconds by battleRepository.remainingSeconds.collectAsState()
    val battleMediaState by battleRepository.mediaState.collectAsState()
    val battleRemoteTracks by battleRepository.remoteTracks.collectAsState()
    val battleHistory by battleRepository.battleHistory.collectAsState()
    val battleBusy by battleRepository.isBusy.collectAsState()
    val battleError by battleRepository.lastError.collectAsState()
    val pendingInvitations by battleRepository.pendingInvitations.collectAsState()

    val giftQueue by LiveGiftStore.animationQueue.collectAsState()
    val reducedMotion by LiveGiftStore.reducedMotionEnabled.collectAsState()
    val giftSoundMuted by LiveGiftStore.soundMuted.collectAsState()
    val liveGoals by LiveGiftStore.goals.collectAsState()
    val activeBattle by LiveGiftStore.activeBattle.collectAsState()
    val activeStreak by LiveGiftStore.activeStreak.collectAsState()
    val elephantClubBadges by LiveGiftStore.elephantClubBadges.collectAsState()

    val currentSession = JapXCloudSessionStore.sessionFlow.collectAsState().value
    val resolvedCreatorId = creatorUserId
        ?: currentSession?.userId?.takeIf { it.isNotBlank() }
        ?: walletState.userEmail?.substringBefore("@")?.ifBlank { null }
        ?: "japx_host"
    val currentParticipantUserId = currentSession?.userId?.takeIf { it.isNotBlank() } ?: resolvedCreatorId

    var pendingBattleJoinId by remember { mutableStateOf<String?>(null) }
    val battlePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val allGranted = grants.values.all { it }
        val targetBattleId = pendingBattleJoinId
        pendingBattleJoinId = null
        if (allGranted && targetBattleId != null) {
            coroutineScope.launch {
                battleRepository.joinAndConnect(targetBattleId, liveId = liveId)
                    .onFailure { err ->
                        Toast.makeText(context, err.localizedMessage ?: "Unable to join battle stage.", Toast.LENGTH_SHORT).show()
                    }
            }
        } else if (!allGranted) {
            Toast.makeText(context, "Camera and microphone permissions are required for 4-creator battles.", Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(liveId, resolvedCreatorId) {
        LiveGiftStore.init(context)
        LiveGiftStore.syncLivestreamGiftsFromCloud(liveId, resolvedCreatorId)
        if (JapXCloudSessionStore.isCloudConfigured() && JapXCloudSessionStore.isSignedIn()) {
            battleRepository.syncForLive(liveId)
            battleRepository.refreshInvitations()
        }
    }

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
                // Real CameraX live viewfinder before going live (TikTok-style upright 9:16 portrait)
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val targetWidth = (maxHeight * (9f / 16f)).coerceAtMost(maxWidth)
                    val targetHeight = (targetWidth * (16f / 9f)).coerceAtMost(maxHeight)
                    sharedCameraPreview(
                        Modifier
                            .size(width = targetWidth, height = targetHeight)
                            .clip(RoundedCornerShape(20.dp)),
                        false,
                        isMuted
                    )
                }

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
            // Live Broadcast Stage over real CameraX Preview (or 4-Creator WebRTC SFU Quad Stage when Battle active)
            Box(modifier = Modifier.fillMaxSize()) {
                val room = activeBattleRoom
                if (room != null) {
                    CreatorBattleStageGrid(
                        room = room,
                        currentUserId = currentParticipantUserId,
                        remainingSeconds = battleRemainingSeconds,
                        localMediaState = battleMediaState,
                        remoteTracks = battleRemoteTracks,
                        liveKitRoom = battleRepository.mediaEngine.getLiveKitRoom(),
                        onFirstFrameRendered = { userId ->
                            battleRepository.mediaEngine.notifyFirstFrameRendered(userId)
                        },
                        isBusy = battleBusy,
                        modifier = Modifier.fillMaxSize(),
                        localCameraContent = { tileMod ->
                            sharedCameraPreview(tileMod, broadcastRequested, isMuted)
                        },
                        onGiftParticipant = { opponent ->
                            giftTargetParticipant = opponent
                            showGiftDrawer = true
                        },
                        onAcceptInvitation = { battleId ->
                            coroutineScope.launch {
                                battleRepository.respondToInvitation(battleId, accept = true)
                            }
                        },
                        onRejectInvitation = { battleId ->
                            coroutineScope.launch {
                                battleRepository.respondToInvitation(battleId, accept = false)
                            }
                        },
                        onJoinStage = { battleId ->
                            if (BattleMediaEngine.hasRequiredPermissions(context)) {
                                coroutineScope.launch {
                                    battleRepository.joinAndConnect(battleId, liveId = liveId)
                                        .onFailure { err ->
                                            Toast.makeText(context, err.localizedMessage ?: "Failed to join battle stage.", Toast.LENGTH_SHORT).show()
                                        }
                                }
                            } else {
                                pendingBattleJoinId = battleId
                                battlePermissionLauncher.launch(BattleMediaEngine.REQUIRED_PERMISSIONS)
                            }
                        },
                        onReconnectStage = { battleId ->
                            coroutineScope.launch {
                                battleRepository.reconnect(battleId, liveId = liveId)
                            }
                        },
                        onLeaveStage = { battleId ->
                            coroutineScope.launch {
                                battleRepository.leaveBattleRoom(battleId)
                            }
                        },
                        onStartBattle = { battleId ->
                            coroutineScope.launch {
                                battleRepository.startBattle(battleId)
                            }
                        },
                        onEndBattle = { battleId ->
                            coroutineScope.launch {
                                battleRepository.endBattle(battleId)
                            }
                        },
                        onCancelBattle = { battleId ->
                            coroutineScope.launch {
                                battleRepository.cancelBattle(battleId)
                            }
                        },
                        onToggleMute = {
                            coroutineScope.launch {
                                isMuted = battleRepository.toggleAudioMute()
                            }
                        },
                        onToggleVideo = {
                            coroutineScope.launch {
                                battleRepository.toggleVideoEnabled()
                            }
                        },
                        onOpenHistory = {
                            coroutineScope.launch {
                                battleRepository.refreshBattleHistory(liveId = liveId)
                                showBattleHistoryDialog = true
                            }
                        },
                        onDismissEnded = {
                            battleRepository.dismissCompletedRoom()
                        }
                    )
                } else {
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

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    battleRepository.clearError()
                                    showCreateBattleDialog = true
                                },
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = Slate900.copy(alpha = 0.85f),
                                    contentColor = Gold400
                                ),
                                border = BorderStroke(1.dp, Gold500.copy(alpha = 0.7f)),
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("livestream_battle_button")
                            ) {
                                Icon(Icons.Default.Groups, contentDescription = "Launch 4-Creator Battle", tint = Gold400, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("4P Battle", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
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
                    }

                    if (pendingInvitations.isNotEmpty()) {
                        val invite = pendingInvitations.first()
                        Surface(
                            color = Slate900.copy(alpha = 0.95f),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, Gold400),
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 68.dp, start = 16.dp, end = 16.dp)
                                .fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${invite.hostDisplayName} invited you to ${invite.mode.wireValue} Battle!",
                                    color = Slate50,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f)
                                )
                                Button(
                                    onClick = {
                                        coroutineScope.launch {
                                            battleRepository.respondToInvitation(invite.battleId, accept = true)
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = Emerald400, contentColor = Slate950),
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                ) {
                                    Text("Accept", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                // Animated 3D Live Gift & Great Elephant Celebrations (non-blocking)
                GiftOverlayStage(
                    queue = giftQueue,
                    reducedMotion = reducedMotion,
                    modifier = Modifier.fillMaxSize()
                )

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
                        showTipDrawer = true
                    },
                    onGiftClick = {
                        giftTargetParticipant = activeBattleRoom?.participants
                            ?.firstOrNull { !it.userId.equals(currentParticipantUserId, ignoreCase = true) }
                        showGiftDrawer = true
                    },
                    onCloseClick = { showEndConfirmDialog = true },
                    onLikeSent = { heartCount += 1 },
                    isMuted = isMuted,
                    onToggleMute = { isMuted = !isMuted },
                    isGiftSoundMuted = giftSoundMuted,
                    onToggleGiftSoundMute = { LiveGiftStore.toggleSoundMuted() },
                    activeGoal = liveGoals.firstOrNull { it.liveId == liveId && it.status == "ACTIVE" },
                    activeBattle = activeBattle?.takeIf { it.liveId == liveId },
                    activeStreak = activeStreak,
                    elephantClubBadge = elephantClubBadges[resolvedCreatorId],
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
                    Text("Verified Solana JAP tips: ${String.format("%.2f", earnedJap)} JAP", color = Gold400, fontWeight = FontWeight.Bold)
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
        val resolvedCreatorSolana = creatorSolanaAddress ?: walletState.solanaAddress
        LivestreamJapTipSheet(
            liveId = liveId,
            creatorUserId = resolvedCreatorId,
            creatorSolanaAddress = resolvedCreatorSolana,
            walletState = walletState,
            onTipConfirmed = { result ->
                val amtDouble = result.formattedAmount.toDoubleOrNull() ?: 0.0
                earnedJap += amtDouble
                chatMessages = chatMessages + ChatMessage(
                    id = "tip_${System.currentTimeMillis()}",
                    username = "Solana JAP",
                    message = "Confirmed ${result.formattedAmount} JAP tip (${result.transactionSignature.take(10)}…)",
                    isSystem = true,
                    color = Gold400
                )
            },
            onDismiss = { showTipDrawer = false }
        )
    }

    if (showGiftDrawer) {
        val targetCreator = giftTargetParticipant
        val targetCreatorId = targetCreator?.userId ?: resolvedCreatorId
        val targetCreatorName = targetCreator?.displayName
            ?: walletState.userEmail?.substringBefore("@")?.ifBlank { null }
            ?: resolvedCreatorId
        val targetCreatorSolana = targetCreator?.solanaAddress ?: creatorSolanaAddress ?: walletState.solanaAddress
        val battleRecipientOptions = activeBattleRoom
            ?.participants
            ?.filter { it.status != BattleParticipantStatus.REJECTED && it.status != BattleParticipantStatus.LEFT }
            ?.map { p ->
                BattleGiftRecipientOption(
                    userId = p.userId,
                    displayName = p.displayName,
                    solanaAddress = p.solanaAddress,
                    team = p.team?.wireValue,
                    isSelf = p.userId.equals(currentParticipantUserId, ignoreCase = true)
                )
            }
            .orEmpty()

        LiveGiftSheet(
            liveId = liveId,
            creatorUserId = targetCreatorId,
            creatorDisplayName = targetCreatorName,
            creatorSolanaAddress = targetCreatorSolana,
            walletState = walletState,
            battleId = activeBattleRoom?.takeIf { it.status == BattleRoomStatus.ACTIVE }?.id,
            battleRecipients = battleRecipientOptions,
            onGiftConfirmed = { result ->
                val tx = result.transaction
                earnedJap += tx.totalPriceJap.toDouble()
                tx.battleId?.let { bId ->
                    battleRepository.applyConfirmedBattleGiftLocally(bId, tx.creatorUserId, tx.totalPriceJap)
                }
                val clubText = if (result.displayEvent.elephantClubAwarded) " • ELEPHANT CLUB UNLOCKED!" else ""
                chatMessages = chatMessages + ChatMessage(
                    id = "gift_${tx.id}",
                    username = "Solana JAP Gift",
                    message = "${tx.senderDisplayName} sent ${tx.quantity}x ${tx.giftName} to ${tx.creatorDisplayName} (%,d JAP)$clubText".format(tx.totalPriceJap),
                    isSystem = true,
                    color = Gold400
                )
                showGiftDrawer = false
                giftTargetParticipant = null
            },
            onOpenCustomTip = {
                showGiftDrawer = false
                giftTargetParticipant = null
                showTipDrawer = true
            },
            onDismiss = {
                showGiftDrawer = false
                giftTargetParticipant = null
            }
        )
    }

    if (showCreateBattleDialog) {
        CreateBattleRoomDialog(
            hostUserId = currentParticipantUserId,
            isSubmitting = battleBusy,
            errorMessage = battleError,
            onDismiss = { showCreateBattleDialog = false },
            onCreateBattle = { mode, durationSeconds, invites ->
                coroutineScope.launch {
                    battleRepository.createBattleRoom(
                        liveId = liveId,
                        hostUserId = currentParticipantUserId,
                        mode = mode,
                        durationSeconds = durationSeconds,
                        invitedCreators = invites
                    ).onSuccess { room ->
                        showCreateBattleDialog = false
                        if (BattleMediaEngine.hasRequiredPermissions(context)) {
                            battleRepository.joinAndConnect(room.id, liveId = liveId)
                        } else {
                            pendingBattleJoinId = room.id
                            battlePermissionLauncher.launch(BattleMediaEngine.REQUIRED_PERMISSIONS)
                        }
                    }
                }
            }
        )
    }

    if (showBattleHistoryDialog) {
        BattleHistoryDialog(
            history = battleHistory,
            onDismiss = { showBattleHistoryDialog = false }
        )
    }
}
