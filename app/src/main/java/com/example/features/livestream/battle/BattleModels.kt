package com.example.features.livestream.battle

import com.example.core.network.BattleIceServerDto
import com.example.core.network.BattleInvitationDto
import com.example.core.network.BattleMediaSessionDto
import com.example.core.network.BattleSfuSignalDto
import com.example.core.network.CreatorBattleParticipantDto
import com.example.core.network.CreatorBattleRoomDto
import java.time.Instant

enum class BattleMode(val wireValue: String, val displayLabel: String) {
    FFA("FFA", "Free-for-All (4 Creators)"),
    TWO_V_TWO("2V2", "2v2 Team Battle");

    companion object {
        fun fromWire(value: String?): BattleMode = when (value?.trim()?.uppercase()) {
            "2V2", "TWO_V_TWO" -> TWO_V_TWO
            else -> FFA
        }
    }
}

enum class BattleRoomStatus {
    LOBBY,
    ACTIVE,
    ENDED,
    CANCELLED;

    companion object {
        fun fromWire(value: String?): BattleRoomStatus = when (value?.trim()?.uppercase()) {
            "ACTIVE" -> ACTIVE
            "ENDED" -> ENDED
            "CANCELLED" -> CANCELLED
            else -> LOBBY
        }
    }
}

enum class BattleParticipantRole {
    HOST,
    CHALLENGER;

    companion object {
        fun fromWire(value: String?): BattleParticipantRole = when (value?.trim()?.uppercase()) {
            "HOST" -> HOST
            else -> CHALLENGER
        }
    }
}

enum class BattleParticipantStatus {
    INVITED,
    ACCEPTED,
    JOINED,
    REJECTED,
    LEFT,
    DISCONNECTED;

    companion object {
        fun fromWire(value: String?): BattleParticipantStatus = when (value?.trim()?.uppercase()) {
            "ACCEPTED" -> ACCEPTED
            "JOINED" -> JOINED
            "REJECTED" -> REJECTED
            "LEFT" -> LEFT
            "DISCONNECTED" -> DISCONNECTED
            else -> INVITED
        }
    }
}

enum class BattleConnectionState {
    CONNECTING,
    CONNECTED,
    RECONNECTING,
    DISCONNECTED;

    companion object {
        fun fromWire(value: String?): BattleConnectionState = when (value?.trim()?.uppercase()) {
            "CONNECTING" -> CONNECTING
            "CONNECTED" -> CONNECTED
            "RECONNECTING" -> RECONNECTING
            else -> DISCONNECTED
        }
    }
}

enum class BattleTeam(val wireValue: String, val displayLabel: String) {
    ALPHA("ALPHA", "Team Alpha"),
    BETA("BETA", "Team Beta");

    companion object {
        fun fromWire(value: String?): BattleTeam? = when (value?.trim()?.uppercase()) {
            "ALPHA" -> ALPHA
            "BETA" -> BETA
            else -> null
        }
    }
}

data class BattleInviteDraft(
    val userId: String,
    val displayName: String,
    val handle: String? = null,
    val team: BattleTeam? = null
)

data class BattleParticipant(
    val id: String,
    val battleId: String,
    val userId: String,
    val displayName: String,
    val handle: String? = null,
    val liveId: String? = null,
    val role: BattleParticipantRole = BattleParticipantRole.CHALLENGER,
    val team: BattleTeam? = null,
    val slotIndex: Int = 0,
    val status: BattleParticipantStatus = BattleParticipantStatus.INVITED,
    val connectionState: BattleConnectionState = BattleConnectionState.DISCONNECTED,
    val audioMuted: Boolean = false,
    val videoEnabled: Boolean = true,
    val scoreJap: Long = 0L,
    val solanaAddress: String? = null,
    val invitedAt: String = "",
    val acceptedAt: String? = null,
    val joinedAt: String? = null,
    val leftAt: String? = null
) {
    val isActiveSlot: Boolean
        get() = status == BattleParticipantStatus.JOINED ||
            status == BattleParticipantStatus.ACCEPTED ||
            status == BattleParticipantStatus.INVITED
}

data class BattleRoom(
    val id: String,
    val liveId: String,
    val hostUserId: String,
    val hostDisplayName: String,
    val mode: BattleMode = BattleMode.FFA,
    val status: BattleRoomStatus = BattleRoomStatus.LOBBY,
    val durationSeconds: Int = 180,
    val winnerUserId: String? = null,
    val winnerTeam: BattleTeam? = null,
    val isTie: Boolean = false,
    val startsAt: String? = null,
    val endsAt: String? = null,
    val endedAt: String? = null,
    val createdAt: String = "",
    val updatedAt: String = "",
    val participants: List<BattleParticipant> = emptyList(),
    val teamAlphaScoreJap: Long = 0L,
    val teamBetaScoreJap: Long = 0L
) {
    val startsAtEpochMs: Long?
        get() = parseIsoEpochMs(startsAt)

    val endsAtEpochMs: Long?
        get() = parseIsoEpochMs(endsAt)

    fun remainingSeconds(nowEpochMs: Long = System.currentTimeMillis()): Int {
        if (status != BattleRoomStatus.ACTIVE) return durationSeconds
        val endMs = endsAtEpochMs ?: return durationSeconds
        return ((endMs - nowEpochMs).coerceAtLeast(0L) / 1000L).toInt()
    }

    fun joinedParticipants(): List<BattleParticipant> =
        participants.filter { it.status == BattleParticipantStatus.JOINED }.sortedBy { it.slotIndex }

    fun displaySlots(): List<BattleParticipant> =
        participants
            .filter { it.status != BattleParticipantStatus.REJECTED }
            .sortedBy { it.slotIndex }
            .take(4)

    fun isHost(userId: String): Boolean =
        userId.isNotBlank() && hostUserId.equals(userId.trim(), ignoreCase = true)

    fun participantForUser(userId: String): BattleParticipant? =
        participants.firstOrNull { it.userId.equals(userId.trim(), ignoreCase = true) }

    fun topScoreLeaders(): List<BattleParticipant> {
        val active = participants.filter { it.status != BattleParticipantStatus.REJECTED && it.status != BattleParticipantStatus.LEFT }
        val maxScore = active.maxOfOrNull { it.scoreJap } ?: return emptyList()
        if (maxScore <= 0L) return emptyList()
        return active.filter { it.scoreJap == maxScore }
    }
}

data class BattleInvitation(
    val battleId: String,
    val liveId: String,
    val hostUserId: String,
    val hostDisplayName: String,
    val mode: BattleMode,
    val durationSeconds: Int,
    val roomStatus: BattleRoomStatus,
    val participantStatus: BattleParticipantStatus,
    val slotIndex: Int,
    val team: BattleTeam? = null,
    val invitedAt: String = ""
)

data class BattleIceServer(
    val urls: List<String>,
    val username: String? = null,
    val credential: String? = null
)

data class BattleSfuSession(
    val provider: String,
    val battleId: String,
    val roomId: String,
    val userId: String,
    val slotIndex: Int,
    val sfuEndpointUrl: String,
    val participantToken: String,
    val reconnectToken: String,
    val iceServers: List<BattleIceServer>,
    val maxParticipants: Int = 4,
    val expiresAt: String = ""
)

data class BattleLocalMediaState(
    val battleId: String? = null,
    val connectionState: BattleConnectionState = BattleConnectionState.DISCONNECTED,
    val audioMuted: Boolean = false,
    val videoEnabled: Boolean = true,
    val reconnectAttempts: Int = 0,
    val transportLabel: String = "Idle",
    val lastError: String? = null,
    val activeSession: BattleSfuSession? = null
)

data class BattleRemoteTrackState(
    val userId: String,
    val connectionState: BattleConnectionState = BattleConnectionState.CONNECTING,
    val hasRemoteVideoFrame: Boolean = false,
    val hasRemoteAudio: Boolean = false,
    val videoTrack: io.livekit.android.room.track.VideoTrack? = null,
    val lastSignalAtEpochMs: Long = System.currentTimeMillis()
)

data class BattleSfuSignalEvent(
    val signalId: String,
    val battleId: String,
    val fromUserId: String,
    val toUserId: String?,
    val signalType: String,
    val payload: Map<String, Any?> = emptyMap(),
    val sentAt: String = ""
)

fun CreatorBattleParticipantDto.toDomain(): BattleParticipant = BattleParticipant(
    id = id,
    battleId = battleId,
    userId = userId,
    displayName = displayName.ifBlank { userId },
    handle = handle,
    liveId = liveId,
    role = BattleParticipantRole.fromWire(role),
    team = BattleTeam.fromWire(team),
    slotIndex = slotIndex.coerceIn(0, 3),
    status = BattleParticipantStatus.fromWire(status),
    connectionState = BattleConnectionState.fromWire(connectionState),
    audioMuted = audioMuted,
    videoEnabled = videoEnabled,
    scoreJap = scoreJap,
    invitedAt = invitedAt,
    acceptedAt = acceptedAt,
    joinedAt = joinedAt,
    leftAt = leftAt
)

fun CreatorBattleRoomDto.toDomain(): BattleRoom = BattleRoom(
    id = id,
    liveId = liveId.ifBlank { hostLiveId.orEmpty() },
    hostUserId = hostUserId,
    hostDisplayName = hostDisplayName.ifBlank { title?.takeIf { it.isNotBlank() } ?: hostUserId },
    mode = BattleMode.fromWire(mode),
    status = BattleRoomStatus.fromWire(status),
    durationSeconds = durationSeconds.coerceAtLeast(30),
    winnerUserId = winnerUserId,
    winnerTeam = BattleTeam.fromWire(winnerTeam ?: winningTeam),
    isTie = isTie,
    startsAt = startsAt,
    endsAt = endsAt,
    endedAt = endedAt,
    createdAt = createdAt,
    updatedAt = updatedAt,
    participants = participants.map { it.toDomain() },
    teamAlphaScoreJap = teamAlphaScoreJap,
    teamBetaScoreJap = teamBetaScoreJap
)

fun BattleInvitationDto.toDomain(): BattleInvitation = BattleInvitation(
    battleId = battleId,
    liveId = liveId.ifBlank { hostLiveId.orEmpty() },
    hostUserId = hostUserId,
    hostDisplayName = hostDisplayName.ifBlank { title?.takeIf { it.isNotBlank() } ?: hostUserId },
    mode = BattleMode.fromWire(mode),
    durationSeconds = durationSeconds,
    roomStatus = BattleRoomStatus.fromWire(roomStatus),
    participantStatus = BattleParticipantStatus.fromWire(participantStatus),
    slotIndex = slotIndex,
    team = BattleTeam.fromWire(team),
    invitedAt = invitedAt
)

fun BattleIceServerDto.toDomain(): BattleIceServer = BattleIceServer(
    urls = urls,
    username = username,
    credential = credential
)

fun BattleMediaSessionDto.toDomain(): BattleSfuSession = BattleSfuSession(
    provider = provider,
    battleId = battleId,
    roomId = roomId,
    userId = userId.ifBlank { participantUserId.orEmpty() },
    slotIndex = slotIndex,
    sfuEndpointUrl = sfuEndpointUrl,
    participantToken = participantToken,
    reconnectToken = reconnectToken,
    iceServers = iceServers.map { it.toDomain() },
    maxParticipants = maxParticipants,
    expiresAt = expiresAt.ifBlank { issuedAt.orEmpty() }
)

fun BattleSfuSignalDto.toDomain(): BattleSfuSignalEvent = BattleSfuSignalEvent(
    signalId = signalId.ifBlank { id.orEmpty() },
    battleId = battleId,
    fromUserId = fromUserId,
    toUserId = toUserId,
    signalType = signalType,
    payload = payload,
    sentAt = sentAt.ifBlank { createdAt.orEmpty() }
)

private fun parseIsoEpochMs(iso: String?): Long? {
    val clean = iso?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    return runCatching { Instant.parse(clean).toEpochMilli() }.getOrNull()
}
