package com.example.features.livestream.battle

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Gold400
import com.example.ui.theme.Gold500
import com.example.ui.theme.Gold600
import com.example.ui.theme.Purple400
import com.example.ui.theme.Rose400
import com.example.ui.theme.Rose500
import com.example.ui.theme.Rose600
import com.example.ui.theme.Slate200
import com.example.ui.theme.Slate300
import com.example.ui.theme.Slate400
import com.example.ui.theme.Slate50
import com.example.ui.theme.Slate700
import com.example.ui.theme.Slate800
import com.example.ui.theme.Slate900
import com.example.ui.theme.Slate950

@Composable
fun CreatorBattleStageGrid(
    room: BattleRoom,
    currentUserId: String,
    remainingSeconds: Int,
    localMediaState: BattleLocalMediaState,
    remoteTracks: Map<String, BattleRemoteTrackState>,
    isBusy: Boolean = false,
    modifier: Modifier = Modifier,
    localCameraContent: @Composable (Modifier) -> Unit,
    onGiftParticipant: (BattleParticipant) -> Unit,
    onAcceptInvitation: (String) -> Unit = {},
    onRejectInvitation: (String) -> Unit = {},
    onJoinStage: (String) -> Unit = {},
    onReconnectStage: (String) -> Unit = {},
    onLeaveStage: (String) -> Unit = {},
    onStartBattle: (String) -> Unit = {},
    onEndBattle: (String) -> Unit = {},
    onCancelBattle: (String) -> Unit = {},
    onToggleMute: () -> Unit = {},
    onToggleVideo: () -> Unit = {},
    onOpenHistory: () -> Unit = {},
    onDismissEnded: () -> Unit = {},
    liveKitRoom: io.livekit.android.room.Room? = null,
    onFirstFrameRendered: (String) -> Unit = {}
) {
    val slots = room.displaySlots()
    val isHost = room.isHost(currentUserId)
    val myParticipant = room.participantForUser(currentUserId)
    val maxScore = slots.maxOfOrNull { it.scoreJap } ?: 0L

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Slate950)
            .testTag("creator_battle_stage_grid")
    ) {
        // Battle Status + Countdown + Team Bar
        Surface(
            color = Slate900,
            border = BorderStroke(1.dp, Gold500.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            color = when (room.status) {
                                BattleRoomStatus.ACTIVE -> Rose600
                                BattleRoomStatus.LOBBY -> Gold600
                                BattleRoomStatus.ENDED -> Emerald400
                                BattleRoomStatus.CANCELLED -> Slate700
                            },
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(
                                text = when (room.status) {
                                    BattleRoomStatus.ACTIVE -> "BATTLE LIVE • ${room.mode.wireValue}"
                                    BattleRoomStatus.LOBBY -> "LOBBY • ${room.mode.wireValue}"
                                    BattleRoomStatus.ENDED -> "FINISHED"
                                    BattleRoomStatus.CANCELLED -> "CANCELLED"
                                },
                                color = if (room.status == BattleRoomStatus.LOBBY || room.status == BattleRoomStatus.ENDED) Slate950 else Slate50,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                        val mins = remainingSeconds / 60
                        val secs = remainingSeconds % 60
                        Text(
                            text = String.format("%02d:%02d", mins, secs),
                            color = Gold400,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.testTag("battle_countdown_timer")
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = localMediaState.transportLabel,
                            color = if (localMediaState.connectionState == BattleConnectionState.CONNECTED) Emerald400 else Slate300,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        IconButton(
                            onClick = onOpenHistory,
                            modifier = Modifier
                                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                .testTag("battle_history_button")
                        ) {
                            Icon(Icons.Default.History, contentDescription = "Battle History", tint = Gold400)
                        }
                    }
                }

                if (room.mode == BattleMode.TWO_V_TWO) {
                    val total = (room.teamAlphaScoreJap + room.teamBetaScoreJap).coerceAtLeast(1L)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            text = "TEAM ALPHA: %,d JAP".format(room.teamAlphaScoreJap),
                            color = Gold400,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 12.sp
                        )
                        Text(
                            text = "TEAM BETA: %,d JAP".format(room.teamBetaScoreJap),
                            color = Emerald400,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 12.sp
                        )
                    }
                    LinearProgressIndicator(
                        progress = {
                            if (room.teamAlphaScoreJap + room.teamBetaScoreJap == 0L) 0.5f
                            else room.teamAlphaScoreJap.toFloat() / total.toFloat()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = Gold400,
                        trackColor = Emerald400
                    )
                }
            }
        }

        // Invitation / Join Action Bar if viewer is invited or accepted
        if (myParticipant != null && myParticipant.status == BattleParticipantStatus.INVITED && room.status != BattleRoomStatus.ENDED && room.status != BattleRoomStatus.CANCELLED) {
            Surface(
                color = Gold600.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, Gold500),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${room.hostDisplayName} invited you to Battle!",
                            color = Slate50,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                        Text(
                            text = "Slot ${myParticipant.slotIndex + 1} • ${room.mode.displayLabel}",
                            color = Gold400,
                            fontSize = 11.sp
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { onRejectInvitation(room.id) },
                            enabled = !isBusy,
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("battle_invite_reject_button")
                        ) {
                            Text("Decline", color = Rose400)
                        }
                        Button(
                            onClick = { onAcceptInvitation(room.id) },
                            enabled = !isBusy,
                            colors = ButtonDefaults.buttonColors(containerColor = Emerald400, contentColor = Slate950),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("battle_invite_accept_button")
                        ) {
                            Text("Accept", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        } else if (myParticipant != null && myParticipant.status == BattleParticipantStatus.ACCEPTED && room.status != BattleRoomStatus.ENDED && room.status != BattleRoomStatus.CANCELLED) {
            Button(
                onClick = { onJoinStage(room.id) },
                enabled = !isBusy,
                colors = ButtonDefaults.buttonColors(containerColor = Gold500, contentColor = Slate950),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 6.dp)
                    .height(48.dp)
                    .testTag("battle_join_stage_button")
            ) {
                Icon(Icons.Default.Groups, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Join 4-Creator Live Stage", fontWeight = FontWeight.ExtraBold)
            }
        }

        // Winner / Tie Banner when ENDED
        if (room.status == BattleRoomStatus.ENDED) {
            val winnerLabel = when {
                room.isTie -> "BATTLE TIE! Equal \$JAP Support"
                room.mode == BattleMode.TWO_V_TWO && room.winnerTeam != null -> "${room.winnerTeam.displayLabel} WINS!"
                room.winnerUserId != null -> {
                    val winnerName = room.participants.firstOrNull { it.userId == room.winnerUserId }?.displayName ?: room.winnerUserId
                    "$winnerName WINS THE BATTLE!"
                }
                else -> "Battle Ended"
            }
            Surface(
                color = Emerald400.copy(alpha = 0.16f),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.5.dp, Gold400),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 6.dp)
                    .testTag("battle_winner_banner")
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.EmojiEvents, contentDescription = "Battle Winner", tint = Gold400, modifier = Modifier.size(28.dp))
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(winnerLabel, color = Slate50, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                            Text("All scores settled from verified Solana \$JAP gifts.", color = Emerald400, fontSize = 11.sp)
                        }
                    }
                    TextButton(
                        onClick = onDismissEnded,
                        modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    ) {
                        Text("Exit Stage", color = Gold400, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Responsive 2x2 Quad Grid of Creator Stage Tiles
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(8.dp)
        ) {
            val rows = listOf(0..1, 2..3)
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                rows.forEach { range ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        range.forEach { slotIdx ->
                            val participant = slots.firstOrNull { it.slotIndex == slotIdx }
                            if (participant != null) {
                                val isLocal = participant.userId.equals(currentUserId, ignoreCase = true)
                                val remoteTrack = remoteTracks[participant.userId]
                                BattleCreatorTile(
                                    participant = participant,
                                    isLocal = isLocal,
                                    isLeading = maxScore > 0L && participant.scoreJap == maxScore,
                                    localMediaState = if (isLocal) localMediaState else null,
                                    remoteTrack = remoteTrack,
                                    liveKitRoom = liveKitRoom,
                                    onFirstFrameRendered = onFirstFrameRendered,
                                    canGift = !isLocal && room.status == BattleRoomStatus.ACTIVE,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxSize()
                                        .testTag("battle_slot_tile_$slotIdx"),
                                    localCameraContent = localCameraContent,
                                    onGiftClick = { onGiftParticipant(participant) }
                                )
                            } else {
                                EmptyBattleSlotTile(
                                    slotIndex = slotIdx,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxSize()
                                        .testTag("battle_empty_slot_$slotIdx")
                                )
                            }
                        }
                    }
                }
            }
        }

        // Bottom Controls Bar (Host lifecycle + Local SFU audio/video/reconnect/leave)
        Surface(
            color = Slate900,
            border = BorderStroke(1.dp, Slate800),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (myParticipant != null &&
                    (myParticipant.status == BattleParticipantStatus.JOINED ||
                        myParticipant.status == BattleParticipantStatus.DISCONNECTED ||
                        myParticipant.status == BattleParticipantStatus.LEFT) &&
                    room.status != BattleRoomStatus.ENDED &&
                    room.status != BattleRoomStatus.CANCELLED
                ) {
                    if (myParticipant.status == BattleParticipantStatus.JOINED) {
                        OutlinedButton(
                            onClick = onToggleMute,
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("battle_mute_button")
                        ) {
                            Icon(
                                if (localMediaState.audioMuted) Icons.Default.MicOff else Icons.Default.Mic,
                                contentDescription = if (localMediaState.audioMuted) "Unmute microphone" else "Mute microphone",
                                tint = if (localMediaState.audioMuted) Rose400 else Emerald400
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (localMediaState.audioMuted) "Muted" else "Mic On", color = Slate50, fontSize = 12.sp)
                        }

                        OutlinedButton(
                            onClick = onToggleVideo,
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("battle_camera_toggle_button")
                        ) {
                            Icon(
                                if (localMediaState.videoEnabled) Icons.Default.Videocam else Icons.Default.VideocamOff,
                                contentDescription = if (localMediaState.videoEnabled) "Disable camera" else "Enable camera",
                                tint = if (localMediaState.videoEnabled) Emerald400 else Rose400
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (localMediaState.videoEnabled) "Cam On" else "Cam Off", color = Slate50, fontSize = 12.sp)
                        }
                    }

                    OutlinedButton(
                        onClick = { onReconnectStage(room.id) },
                        enabled = !isBusy,
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("battle_reconnect_button")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Reconnect battle stage", tint = Gold400)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Reconnect", color = Gold400, fontSize = 12.sp)
                    }

                    if (!isHost && myParticipant.status == BattleParticipantStatus.JOINED) {
                        OutlinedButton(
                            onClick = { onLeaveStage(room.id) },
                            enabled = !isBusy,
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("battle_leave_button")
                        ) {
                            Text("Leave", color = Rose400, fontSize = 12.sp)
                        }
                    }
                }

                if (isHost && room.status == BattleRoomStatus.LOBBY) {
                    Button(
                        onClick = { onStartBattle(room.id) },
                        enabled = !isBusy,
                        colors = ButtonDefaults.buttonColors(containerColor = Gold500, contentColor = Slate950),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("battle_start_button")
                    ) {
                        Text("Start Battle", fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = { onCancelBattle(room.id) },
                        enabled = !isBusy,
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("battle_cancel_button")
                    ) {
                        Text("Cancel", color = Rose400, fontSize = 12.sp)
                    }
                }

                if (isHost && room.status == BattleRoomStatus.ACTIVE) {
                    Button(
                        onClick = { onEndBattle(room.id) },
                        enabled = !isBusy,
                        colors = ButtonDefaults.buttonColors(containerColor = Rose600, contentColor = Slate50),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("battle_end_button")
                    ) {
                        Text("End Battle", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun BattleCreatorTile(
    participant: BattleParticipant,
    isLocal: Boolean,
    isLeading: Boolean,
    localMediaState: BattleLocalMediaState?,
    remoteTrack: BattleRemoteTrackState?,
    liveKitRoom: io.livekit.android.room.Room? = null,
    onFirstFrameRendered: (String) -> Unit = {},
    canGift: Boolean,
    modifier: Modifier = Modifier,
    localCameraContent: @Composable (Modifier) -> Unit,
    onGiftClick: () -> Unit
) {
    val effectiveMuted = if (isLocal) (localMediaState?.audioMuted ?: participant.audioMuted) else participant.audioMuted
    val effectiveVideo = if (isLocal) (localMediaState?.videoEnabled ?: participant.videoEnabled) else participant.videoEnabled
    val effectiveConn = if (isLocal) {
        localMediaState?.connectionState ?: participant.connectionState
    } else {
        remoteTrack?.connectionState ?: participant.connectionState
    }

    val borderColor = when {
        isLeading -> Gold400
        participant.team == BattleTeam.ALPHA -> Gold500.copy(alpha = 0.7f)
        participant.team == BattleTeam.BETA -> Emerald400.copy(alpha = 0.7f)
        else -> Slate700
    }

    Surface(
        color = Slate900,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(if (isLeading) 2.dp else 1.2.dp, borderColor),
        modifier = modifier
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Video Surface: Real CameraX for local participant when cam enabled; LiveKit video track for remote
            if (isLocal && effectiveVideo) {
                localCameraContent(Modifier.fillMaxSize())
            } else if (!isLocal && effectiveVideo && remoteTrack?.videoTrack != null && liveKitRoom != null) {
                Box(modifier = Modifier.fillMaxSize()) {
                    LiveKitRemoteVideoRenderer(
                        room = liveKitRoom,
                        videoTrack = remoteTrack.videoTrack,
                        onFirstFrame = { onFirstFrameRendered(participant.userId) },
                        modifier = Modifier.fillMaxSize()
                    )
                    if (!remoteTrack.hasRemoteVideoFrame) {
                        Surface(
                            color = Slate950.copy(alpha = 0.75f),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "Subscribed • Awaiting Frame…",
                                    color = Gold400,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            } else {
                val gradientColors = when (participant.slotIndex) {
                    0 -> listOf(Color(0xFF281B0D), Slate950)
                    1 -> listOf(Color(0xFF0E2922), Slate950)
                    2 -> listOf(Color(0xFF211738), Slate950)
                    else -> listOf(Color(0xFF331424), Slate950)
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Brush.verticalGradient(gradientColors)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Surface(
                            color = Slate800.copy(alpha = 0.85f),
                            shape = CircleShape,
                            border = BorderStroke(1.dp, borderColor),
                            modifier = Modifier.size(52.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (effectiveVideo) Icons.Default.Person else Icons.Default.VideocamOff,
                                    contentDescription = "${participant.displayName} video slot",
                                    tint = if (effectiveVideo) Gold400 else Rose400,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }
                        Text(
                            text = when {
                                participant.status == BattleParticipantStatus.INVITED -> "Invite Pending"
                                participant.status == BattleParticipantStatus.ACCEPTED -> "Ready to Join"
                                participant.status == BattleParticipantStatus.DISCONNECTED -> "Disconnected"
                                participant.status == BattleParticipantStatus.LEFT -> "Left Stage"
                                !effectiveVideo -> "Camera Off"
                                effectiveConn == BattleConnectionState.RECONNECTING -> "Reconnecting…"
                                effectiveConn == BattleConnectionState.CONNECTING -> "Connecting…"
                                isLocal -> "Live (Local Camera)"
                                remoteTrack?.hasRemoteVideoFrame == true -> "Live (Video Frame Decoded)"
                                remoteTrack?.videoTrack != null -> "Subscribed (Waiting for Frame)"
                                effectiveConn == BattleConnectionState.CONNECTED -> "Connected (Waiting for Video)"
                                else -> effectiveConn.name
                            },
                            color = if (remoteTrack?.hasRemoteVideoFrame == true || (isLocal && effectiveVideo)) Gold400 else Slate300,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            // Top badges: Role / Team + Audio & Connection indicators
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Slate950.copy(alpha = 0.85f), Color.Transparent)))
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        color = if (participant.role == BattleParticipantRole.HOST) Gold500 else Slate800,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = if (isLocal) "${participant.role.name} • YOU" else participant.role.name,
                            color = if (participant.role == BattleParticipantRole.HOST) Slate950 else Slate200,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                        )
                    }
                    participant.team?.let { team ->
                        Surface(
                            color = if (team == BattleTeam.ALPHA) Gold600.copy(alpha = 0.3f) else Emerald400.copy(alpha = 0.25f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = team.wireValue,
                                color = if (team == BattleTeam.ALPHA) Gold400 else Emerald400,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (isLeading) {
                        Icon(
                            Icons.Default.EmojiEvents,
                            contentDescription = "Stage Leader",
                            tint = Gold400,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    if (effectiveMuted) {
                        Icon(
                            Icons.Default.MicOff,
                            contentDescription = "Muted",
                            tint = Rose400,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }

            // Bottom overlay: Creator name + $JAP score + Gift Opponent CTA (>= 48dp touch target)
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Slate950.copy(alpha = 0.92f))))
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = participant.displayName,
                        color = Slate50,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "%,d JAP".format(participant.scoreJap),
                        color = Gold400,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 13.sp,
                        modifier = Modifier.testTag("battle_slot_score_${participant.slotIndex}")
                    )
                }

                if (canGift) {
                    Surface(
                        color = Gold500,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onGiftClick)
                            .testTag("battle_gift_slot_${participant.slotIndex}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                Icons.Default.CardGiftcard,
                                contentDescription = "Gift ${participant.displayName}",
                                tint = Slate950,
                                modifier = Modifier.size(15.dp)
                            )
                            Text("Gift", color = Slate950, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyBattleSlotTile(
    slotIndex: Int,
    modifier: Modifier = Modifier
) {
    Surface(
        color = Slate900.copy(alpha = 0.6f),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, Slate800),
        modifier = modifier
    ) {
        Box(contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(Icons.Default.Groups, contentDescription = null, tint = Slate700, modifier = Modifier.size(28.dp))
                Text("Open Slot ${slotIndex + 1}", color = Slate400, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
fun CreateBattleRoomDialog(
    hostUserId: String,
    isSubmitting: Boolean,
    errorMessage: String?,
    onDismiss: () -> Unit,
    onCreateBattle: (mode: BattleMode, durationSeconds: Int, invites: List<BattleInviteDraft>) -> Unit
) {
    BackHandler(onBack = onDismiss)

    var selectedMode by remember { mutableStateOf(BattleMode.FFA) }
    var durationSeconds by remember { mutableIntStateOf(180) }
    val invites = remember {
        mutableStateListOf(
            BattleInviteDraft(userId = "challenger_1", displayName = "Challenger 1", team = BattleTeam.BETA),
            BattleInviteDraft(userId = "challenger_2", displayName = "Challenger 2", team = BattleTeam.ALPHA),
            BattleInviteDraft(userId = "challenger_3", displayName = "Challenger 3", team = BattleTeam.BETA)
        )
    }
    var newCreatorInput by remember { mutableStateOf("") }
    var newCreatorTeam by remember { mutableStateOf(BattleTeam.BETA) }
    var localError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        containerColor = Slate900,
        modifier = Modifier.testTag("battle_create_dialog"),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Groups, contentDescription = null, tint = Gold400)
                Text("4-Creator Live Battle", color = Slate50, fontWeight = FontWeight.ExtraBold)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "Invite up to 3 creators (4 max on stage). Scores count verified Solana \$JAP gifts only.",
                    color = Slate300,
                    fontSize = 12.sp
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = selectedMode == BattleMode.FFA,
                        onClick = { selectedMode = BattleMode.FFA },
                        label = { Text("FFA (4P)") },
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("battle_mode_ffa"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Gold500,
                            selectedLabelColor = Slate950
                        )
                    )
                    FilterChip(
                        selected = selectedMode == BattleMode.TWO_V_TWO,
                        onClick = { selectedMode = BattleMode.TWO_V_TWO },
                        label = { Text("2v2 Teams") },
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("battle_mode_2v2"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Emerald400,
                            selectedLabelColor = Slate950
                        )
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(60 to "1m", 180 to "3m", 300 to "5m").forEach { (secs, label) ->
                        FilterChip(
                            selected = durationSeconds == secs,
                            onClick = { durationSeconds = secs },
                            label = { Text(label) },
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Purple400,
                                selectedLabelColor = Slate950
                            )
                        )
                    }
                }

                Text("Invited Challengers (${invites.size}/3)", color = Gold400, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                invites.forEachIndexed { idx, draft ->
                    Surface(
                        color = Slate950,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, Slate800),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(draft.displayName, color = Slate50, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                Text(
                                    text = buildString {
                                        append("@${draft.userId}")
                                        if (selectedMode == BattleMode.TWO_V_TWO) {
                                            append(" • ${draft.team?.displayLabel ?: "Team Beta"}")
                                        }
                                    },
                                    color = Slate400,
                                    fontSize = 11.sp
                                )
                            }
                            IconButton(
                                onClick = { invites.removeAt(idx) },
                                modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Remove invite", tint = Rose400)
                            }
                        }
                    }
                }

                if (invites.size < 3) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = newCreatorInput,
                            onValueChange = {
                                newCreatorInput = it
                                localError = null
                            },
                            label = { Text("Creator handle / ID", color = Slate400) },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Slate50, unfocusedTextColor = Slate50),
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = {
                                val clean = newCreatorInput.trim().removePrefix("@")
                                when {
                                    clean.isEmpty() -> localError = "Enter a creator handle or ID."
                                    clean.equals(hostUserId, ignoreCase = true) -> localError = "Cannot invite yourself."
                                    invites.any { it.userId.equals(clean, ignoreCase = true) } -> localError = "Creator already invited."
                                    else -> {
                                        invites.add(
                                            BattleInviteDraft(
                                                userId = clean,
                                                displayName = clean,
                                                handle = "@$clean",
                                                team = if (selectedMode == BattleMode.TWO_V_TWO) newCreatorTeam else null
                                            )
                                        )
                                        newCreatorInput = ""
                                    }
                                }
                            },
                            modifier = Modifier
                                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                .background(Gold500, CircleShape)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "Add creator invite", tint = Slate950)
                        }
                    }
                    if (selectedMode == BattleMode.TWO_V_TWO) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(BattleTeam.ALPHA, BattleTeam.BETA).forEach { team ->
                                FilterChip(
                                    selected = newCreatorTeam == team,
                                    onClick = { newCreatorTeam = team },
                                    label = { Text(team.displayLabel, fontSize = 11.sp) }
                                )
                            }
                        }
                    }
                }

                (localError ?: errorMessage)?.let { err ->
                    Text(err, color = Rose400, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isSubmitting && invites.size in 1..3,
                onClick = {
                    val prepared = if (selectedMode == BattleMode.TWO_V_TWO) {
                        invites.mapIndexed { idx, draft ->
                            draft.copy(team = draft.team ?: if (idx == 1) BattleTeam.ALPHA else BattleTeam.BETA)
                        }
                    } else {
                        invites.map { it.copy(team = null) }
                    }
                    onCreateBattle(selectedMode, durationSeconds, prepared)
                },
                colors = ButtonDefaults.buttonColors(containerColor = Gold500, contentColor = Slate950),
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("battle_create_submit_button")
            ) {
                Text("Create Stage (${invites.size + 1}P)", fontWeight = FontWeight.ExtraBold)
            }
        },
        dismissButton = {
            TextButton(
                enabled = !isSubmitting,
                onClick = onDismiss,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
            ) {
                Text("Cancel", color = Slate300)
            }
        }
    )
}

@Composable
fun BattleHistoryDialog(
    history: List<BattleRoom>,
    onDismiss: () -> Unit
) {
    BackHandler(onBack = onDismiss)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Slate900,
        modifier = Modifier.testTag("battle_history_dialog"),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.History, contentDescription = null, tint = Gold400)
                Text("Battle Results & History", color = Slate50, fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (history.isEmpty()) {
                    Text("No completed 4-creator battles recorded yet.", color = Slate400, fontSize = 12.sp)
                } else {
                    history.forEach { room ->
                        Surface(
                            color = Slate950,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, Slate800),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("${room.mode.wireValue} • ${room.participants.size} Creators", color = Gold400, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    Text(room.status.name, color = Emerald400, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                                Text(
                                    text = when {
                                        room.isTie -> "Result: Tie"
                                        room.winnerTeam != null -> "Winner: ${room.winnerTeam.displayLabel}"
                                        room.winnerUserId != null -> "Winner: ${room.winnerUserId}"
                                        else -> "Completed"
                                    },
                                    color = Slate50,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = room.participants.sortedByDescending { it.scoreJap }
                                        .joinToString(" • ") { "${it.displayName}: %,d JAP".format(it.scoreJap) },
                                    color = Slate300,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = Gold500, contentColor = Slate950),
                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
            ) {
                Text("Close", fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
fun LiveKitRemoteVideoRenderer(
    room: io.livekit.android.room.Room,
    videoTrack: io.livekit.android.room.track.VideoTrack,
    onFirstFrame: () -> Unit,
    modifier: Modifier = Modifier
) {
    val currentOnFirstFrame by rememberUpdatedState(onFirstFrame)
    var rendererInstance by remember { mutableStateOf<io.livekit.android.renderer.TextureViewRenderer?>(null) }

    DisposableEffect(room, videoTrack) {
        onDispose {
            rendererInstance?.let { renderer ->
                videoTrack.removeRenderer(renderer)
                renderer.release()
            }
            rendererInstance = null
        }
    }

    AndroidView(
        factory = { ctx ->
            io.livekit.android.renderer.TextureViewRenderer(ctx).apply {
                room.initVideoRenderer(this)
                addFrameListener({ _ ->
                    currentOnFirstFrame()
                }, 1.0f)
                videoTrack.addRenderer(this)
                rendererInstance = this
            }
        },
        modifier = modifier
    )
}

