package com.example.features.livestream.battle

import com.example.core.network.BattleInviteInputDto
import com.example.core.network.CreateCreatorBattleRoomRequest
import com.example.core.network.JapXCloudApiClient
import com.example.core.network.JapXCloudSessionStore
import com.example.core.network.JoinBattleRoomRequest
import com.example.core.network.LeaveBattleRoomRequest
import com.example.core.network.RespondBattleInvitationRequest
import com.example.core.network.StartBattleRoomRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.Request
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.time.Instant

interface BattleRemoteGateway {
    suspend fun createBattleRoom(
        liveId: String,
        mode: BattleMode,
        durationSeconds: Int,
        invitedCreators: List<BattleInviteDraft>
    ): BattleRoom

    suspend fun getMyInvitations(): List<BattleInvitation>

    suspend fun getBattleHistory(
        userId: String? = null,
        liveId: String? = null,
        limit: Int = 20
    ): List<BattleRoom>

    suspend fun getActiveBattleRoomForLive(liveId: String): BattleRoom?

    suspend fun getBattleRoom(battleId: String): BattleRoom?

    suspend fun respondToInvitation(battleId: String, accept: Boolean): BattleRoom

    suspend fun joinBattleRoom(battleId: String, liveId: String? = null): Pair<BattleRoom, BattleSfuSession>

    suspend fun reconnectBattleRoom(battleId: String, liveId: String? = null): Pair<BattleRoom, BattleSfuSession>

    suspend fun leaveBattleRoom(battleId: String, disconnected: Boolean = false): BattleRoom

    suspend fun startBattleRoom(battleId: String, durationSeconds: Int? = null): BattleRoom

    suspend fun endBattleRoom(battleId: String): BattleRoom

    suspend fun cancelBattleRoom(battleId: String): BattleRoom
}

object CloudBattleRemoteGateway : BattleRemoteGateway {
    override suspend fun createBattleRoom(
        liveId: String,
        mode: BattleMode,
        durationSeconds: Int,
        invitedCreators: List<BattleInviteDraft>
    ): BattleRoom {
        val resp = JapXCloudApiClient.api().createCreatorBattleRoom(
            CreateCreatorBattleRoomRequest(
                liveId = liveId,
                mode = mode.wireValue,
                durationSeconds = durationSeconds,
                invitedCreators = invitedCreators.map {
                    BattleInviteInputDto(
                        userId = it.userId.trim(),
                        displayName = it.displayName.trim(),
                        handle = it.handle?.trim()?.takeIf { h -> h.isNotEmpty() },
                        team = it.team?.wireValue
                    )
                }
            )
        )
        return JapXCloudApiClient.unwrap(resp, "Create 4-creator battle room").room.toDomain()
    }

    override suspend fun getMyInvitations(): List<BattleInvitation> {
        val resp = JapXCloudApiClient.api().getMyBattleInvitations()
        return JapXCloudApiClient.unwrap(resp, "Load battle invitations").items.map { it.toDomain() }
    }

    override suspend fun getBattleHistory(userId: String?, liveId: String?, limit: Int): List<BattleRoom> {
        val resp = JapXCloudApiClient.api().getBattleHistory(userId = userId, liveId = liveId, limit = limit)
        return JapXCloudApiClient.unwrap(resp, "Load battle history").items.map { it.toDomain() }
    }

    override suspend fun getActiveBattleRoomForLive(liveId: String): BattleRoom? {
        val resp = JapXCloudApiClient.api().getActiveBattleRoomForLive(liveId)
        return JapXCloudApiClient.unwrap(resp, "Load live battle room").room?.toDomain()
    }

    override suspend fun getBattleRoom(battleId: String): BattleRoom? {
        val resp = JapXCloudApiClient.api().getBattleRoom(battleId)
        return JapXCloudApiClient.unwrap(resp, "Load battle room").room?.toDomain()
    }

    override suspend fun respondToInvitation(battleId: String, accept: Boolean): BattleRoom {
        val resp = JapXCloudApiClient.api().respondToBattleInvitation(
            battleId = battleId,
            body = RespondBattleInvitationRequest(accept = accept)
        )
        return JapXCloudApiClient.unwrap(resp, "Respond to battle invitation").room?.toDomain()
            ?: error("Missing updated battle room.")
    }

    override suspend fun joinBattleRoom(battleId: String, liveId: String?): Pair<BattleRoom, BattleSfuSession> {
        val resp = JapXCloudApiClient.api().joinBattleRoom(
            battleId = battleId,
            body = JoinBattleRoomRequest(liveId = liveId)
        )
        val dto = JapXCloudApiClient.unwrap(resp, "Join battle room")
        return dto.room.toDomain() to dto.mediaSession.toDomain()
    }

    override suspend fun reconnectBattleRoom(battleId: String, liveId: String?): Pair<BattleRoom, BattleSfuSession> {
        val resp = JapXCloudApiClient.api().reconnectBattleRoom(
            battleId = battleId,
            body = JoinBattleRoomRequest(liveId = liveId)
        )
        val dto = JapXCloudApiClient.unwrap(resp, "Reconnect battle room")
        return dto.room.toDomain() to dto.mediaSession.toDomain()
    }

    override suspend fun leaveBattleRoom(battleId: String, disconnected: Boolean): BattleRoom {
        val resp = JapXCloudApiClient.api().leaveBattleRoom(
            battleId = battleId,
            body = LeaveBattleRoomRequest(disconnected = disconnected)
        )
        return JapXCloudApiClient.unwrap(resp, "Leave battle room").room?.toDomain()
            ?: error("Missing updated battle room.")
    }

    override suspend fun startBattleRoom(battleId: String, durationSeconds: Int?): BattleRoom {
        val resp = JapXCloudApiClient.api().startBattleRoom(
            battleId = battleId,
            body = StartBattleRoomRequest(durationSeconds = durationSeconds)
        )
        return JapXCloudApiClient.unwrap(resp, "Start battle room").room?.toDomain()
            ?: error("Missing started battle room.")
    }

    override suspend fun endBattleRoom(battleId: String): BattleRoom {
        val resp = JapXCloudApiClient.api().endBattleRoom(battleId)
        return JapXCloudApiClient.unwrap(resp, "End battle room").room?.toDomain()
            ?: error("Missing ended battle room.")
    }

    override suspend fun cancelBattleRoom(battleId: String): BattleRoom {
        val resp = JapXCloudApiClient.api().cancelBattleRoom(battleId)
        return JapXCloudApiClient.unwrap(resp, "Cancel battle room").room?.toDomain()
            ?: error("Missing cancelled battle room.")
    }
}

class BattleRepository(
    private val remote: BattleRemoteGateway = CloudBattleRemoteGateway,
    var mediaEngine: BattleMediaEngine = SfuWebRtcBattleMediaEngine(),
    private val isCloudReadyProvider: () -> Boolean = {
        JapXCloudSessionStore.isCloudConfigured() && JapXCloudSessionStore.isSignedIn()
    }
) {
    fun bindLiveKitEngine(context: android.content.Context) {
        if (mediaEngine !is LiveKitNativeBattleMediaEngine) {
            mediaEngine = LiveKitNativeBattleMediaEngine(context.applicationContext)
        }
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _activeRoom = MutableStateFlow<BattleRoom?>(null)
    val activeRoom: StateFlow<BattleRoom?> = _activeRoom.asStateFlow()

    private val _pendingInvitations = MutableStateFlow<List<BattleInvitation>>(emptyList())
    val pendingInvitations: StateFlow<List<BattleInvitation>> = _pendingInvitations.asStateFlow()

    private val _battleHistory = MutableStateFlow<List<BattleRoom>>(emptyList())
    val battleHistory: StateFlow<List<BattleRoom>> = _battleHistory.asStateFlow()

    private val _remainingSeconds = MutableStateFlow(0)
    val remainingSeconds: StateFlow<Int> = _remainingSeconds.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    val mediaState: StateFlow<BattleLocalMediaState> = mediaEngine.mediaState
    val remoteTracks: StateFlow<Map<String, BattleRemoteTrackState>> = mediaEngine.remoteTracks

    private var countdownJob: Job? = null
    private var sseJob: Job? = null
    private var observedBattleId: String? = null

    suspend fun createBattleRoom(
        liveId: String,
        hostUserId: String,
        mode: BattleMode,
        durationSeconds: Int,
        invitedCreators: List<BattleInviteDraft>
    ): Result<BattleRoom> = runCatching {
        val cleanInvites = invitedCreators
            .map { it.copy(userId = it.userId.trim(), displayName = it.displayName.trim()) }
            .filter { it.userId.isNotEmpty() }
            .distinctBy { it.userId.lowercase() }

        require(cleanInvites.size in 1..3) {
            "Invite 1 to 3 challenger creators (max 4 active creators on stage)."
        }
        require(cleanInvites.none { it.userId.equals(hostUserId.trim(), ignoreCase = true) }) {
            "Host cannot invite themselves to a creator battle."
        }
        require(durationSeconds in 30..1800) {
            "Battle duration must be between 30 seconds and 30 minutes."
        }

        _isBusy.value = true
        _lastError.value = null
        try {
            val room = remote.createBattleRoom(
                liveId = liveId,
                mode = mode,
                durationSeconds = durationSeconds,
                invitedCreators = cleanInvites
            )
            applyRoomUpdate(room)
            room
        } finally {
            _isBusy.value = false
        }
    }.onFailure { _lastError.value = it.localizedMessage }

    suspend fun refreshInvitations(): Result<List<BattleInvitation>> = runCatching {
        val list = remote.getMyInvitations()
        _pendingInvitations.value = list
        list
    }

    suspend fun refreshBattleHistory(userId: String? = null, liveId: String? = null): Result<List<BattleRoom>> =
        runCatching {
            val history = remote.getBattleHistory(userId = userId, liveId = liveId, limit = 20)
            _battleHistory.value = history
            history
        }

    suspend fun syncForLive(liveId: String): Result<BattleRoom?> = runCatching {
        val room = remote.getActiveBattleRoomForLive(liveId)
        if (room != null) {
            applyRoomUpdate(room)
        }
        room
    }

    suspend fun refreshRoom(battleId: String): Result<BattleRoom?> = runCatching {
        val room = remote.getBattleRoom(battleId)
        if (room != null) {
            applyRoomUpdate(room)
        }
        room
    }

    suspend fun respondToInvitation(battleId: String, accept: Boolean): Result<BattleRoom> = runCatching {
        _isBusy.value = true
        _lastError.value = null
        try {
            val room = remote.respondToInvitation(battleId, accept)
            _pendingInvitations.update { list -> list.filterNot { it.battleId == battleId } }
            if (accept) {
                applyRoomUpdate(room)
            }
            room
        } finally {
            _isBusy.value = false
        }
    }.onFailure { _lastError.value = it.localizedMessage }

    suspend fun joinAndConnect(
        battleId: String,
        liveId: String? = null,
        audioMuted: Boolean = false,
        videoEnabled: Boolean = true
    ): Result<BattleRoom> = runCatching {
        _isBusy.value = true
        _lastError.value = null
        try {
            val (room, session) = remote.joinBattleRoom(battleId, liveId)
            mediaEngine.connect(
                session = session,
                audioMuted = audioMuted,
                videoEnabled = videoEnabled
            ).getOrThrow()
            applyRoomUpdate(room)
            room
        } finally {
            _isBusy.value = false
        }
    }.onFailure { _lastError.value = it.localizedMessage }

    suspend fun reconnect(battleId: String, liveId: String? = null): Result<BattleRoom> = runCatching {
        _isBusy.value = true
        _lastError.value = null
        try {
            val (room, session) = remote.reconnectBattleRoom(battleId, liveId)
            mediaEngine.reconnect(session).getOrThrow()
            applyRoomUpdate(room)
            room
        } finally {
            _isBusy.value = false
        }
    }.onFailure { _lastError.value = it.localizedMessage }

    suspend fun leaveBattleRoom(battleId: String, disconnected: Boolean = false): Result<BattleRoom> = runCatching {
        _isBusy.value = true
        _lastError.value = null
        try {
            mediaEngine.disconnect(if (disconnected) "network_drop" else "left_stage")
            val room = remote.leaveBattleRoom(battleId, disconnected)
            applyRoomUpdate(room)
            room
        } finally {
            _isBusy.value = false
        }
    }.onFailure { _lastError.value = it.localizedMessage }

    suspend fun startBattle(battleId: String, durationSeconds: Int? = null): Result<BattleRoom> = runCatching {
        _isBusy.value = true
        _lastError.value = null
        try {
            val room = remote.startBattleRoom(battleId, durationSeconds)
            applyRoomUpdate(room)
            room
        } finally {
            _isBusy.value = false
        }
    }.onFailure { _lastError.value = it.localizedMessage }

    suspend fun endBattle(battleId: String): Result<BattleRoom> = runCatching {
        _isBusy.value = true
        _lastError.value = null
        try {
            val room = remote.endBattleRoom(battleId)
            applyRoomUpdate(room)
            mediaEngine.disconnect("battle_ended")
            room
        } finally {
            _isBusy.value = false
        }
    }.onFailure { _lastError.value = it.localizedMessage }

    suspend fun cancelBattle(battleId: String): Result<BattleRoom> = runCatching {
        _isBusy.value = true
        _lastError.value = null
        try {
            val room = remote.cancelBattleRoom(battleId)
            applyRoomUpdate(room)
            mediaEngine.disconnect("battle_cancelled")
            room
        } finally {
            _isBusy.value = false
        }
    }.onFailure { _lastError.value = it.localizedMessage }

    suspend fun toggleAudioMute(): Boolean {
        val next = !mediaState.value.audioMuted
        mediaEngine.setAudioMuted(next)
        return next
    }

    suspend fun toggleVideoEnabled(): Boolean {
        val next = !mediaState.value.videoEnabled
        mediaEngine.setVideoEnabled(next)
        return next
    }

    fun applyConfirmedBattleGiftLocally(battleId: String, recipientUserId: String, amountJap: Long) {
        if (amountJap <= 0L) return
        _activeRoom.update { room ->
            if (room == null || room.id != battleId || room.status != BattleRoomStatus.ACTIVE) return@update room
            val updatedParticipants = room.participants.map { p ->
                if (p.userId.equals(recipientUserId, ignoreCase = true)) {
                    p.copy(scoreJap = p.scoreJap + amountJap)
                } else {
                    p
                }
            }
            val alphaScore = updatedParticipants.filter { it.team == BattleTeam.ALPHA }.sumOf { it.scoreJap }
            val betaScore = updatedParticipants.filter { it.team == BattleTeam.BETA }.sumOf { it.scoreJap }
            room.copy(
                participants = updatedParticipants,
                teamAlphaScoreJap = alphaScore,
                teamBetaScoreJap = betaScore
            )
        }
    }

    fun dismissCompletedRoom() {
        val current = _activeRoom.value
        if (current != null && (current.status == BattleRoomStatus.ENDED || current.status == BattleRoomStatus.CANCELLED)) {
            _activeRoom.value = null
            countdownJob?.cancel()
            sseJob?.cancel()
            observedBattleId = null
        }
    }

    fun clearError() {
        _lastError.value = null
    }

    fun applyRoomUpdate(room: BattleRoom) {
        _activeRoom.value = room
        _remainingSeconds.value = room.remainingSeconds()
        mediaEngine.onRemoteParticipantsUpdated(room.participants)

        if (room.status == BattleRoomStatus.ENDED || room.status == BattleRoomStatus.CANCELLED) {
            _battleHistory.update { list ->
                (listOf(room) + list.filterNot { it.id == room.id }).take(20)
            }
        }

        ensureCountdownRunning(room)
        if (room.status == BattleRoomStatus.LOBBY || room.status == BattleRoomStatus.ACTIVE) {
            ensureSseListening(room.id)
        } else {
            sseJob?.cancel()
            observedBattleId = null
        }
    }

    private fun ensureCountdownRunning(room: BattleRoom) {
        countdownJob?.cancel()
        if (room.status != BattleRoomStatus.ACTIVE) return
        countdownJob = scope.launch {
            while (isActive) {
                val current = _activeRoom.value ?: break
                if (current.id != room.id || current.status != BattleRoomStatus.ACTIVE) break
                val rem = current.remainingSeconds()
                _remainingSeconds.value = rem
                if (rem <= 0 && isCloudReadyProvider()) {
                    runCatching { remote.getBattleRoom(current.id) }
                        .getOrNull()
                        ?.let { refreshed -> applyRoomUpdate(refreshed) }
                    break
                }
                delay(1000L)
            }
        }
    }

    private fun ensureSseListening(battleId: String) {
        if (!isCloudReadyProvider()) return
        if (observedBattleId == battleId && sseJob?.isActive == true) return
        observedBattleId = battleId
        sseJob?.cancel()
        sseJob = scope.launch {
            val baseUrl = JapXCloudSessionStore.currentBaseUrl().trimEnd('/')
            if (baseUrl.isBlank()) return@launch
            val eventsUrl = "$baseUrl/battles/$battleId/events"
            while (isActive && _activeRoom.value?.id == battleId &&
                (_activeRoom.value?.status == BattleRoomStatus.LOBBY || _activeRoom.value?.status == BattleRoomStatus.ACTIVE)
            ) {
                runCatching {
                    val req = Request.Builder()
                        .url(eventsUrl)
                        .header("Accept", "text/event-stream")
                        .build()
                    JapXCloudApiClient.httpClient.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) return@use
                        val body = resp.body ?: return@use
                        BufferedReader(InputStreamReader(body.byteStream())).use { reader ->
                            var line: String?
                            while (isActive) {
                                line = reader.readLine() ?: break
                                if (line.startsWith("data:")) {
                                    val jsonText = line.removePrefix("data:").trim()
                                    handleSsePayload(battleId, jsonText)
                                }
                            }
                        }
                    }
                }
                delay(2000L)
                runCatching { remote.getBattleRoom(battleId) }.getOrNull()?.let { latest ->
                    applyRoomUpdate(latest)
                }
            }
        }
    }

    private suspend fun handleSsePayload(battleId: String, jsonText: String) {
        if (jsonText.isBlank()) return
        runCatching {
            val obj = JSONObject(jsonText)
            val eventType = obj.optString("eventType").ifBlank { obj.optString("type") }
            when (eventType) {
                "WEBRTC_SIGNAL" -> {
                    val sig = obj.optJSONObject("signal")
                    if (sig != null) {
                        mediaEngine.onIncomingSignal(
                            BattleSfuSignalEvent(
                                signalId = sig.optString("signalId").ifBlank { sig.optString("id") },
                                battleId = sig.optString("battleId", battleId),
                                fromUserId = sig.optString("fromUserId"),
                                toUserId = sig.optString("toUserId").takeIf { it.isNotBlank() },
                                signalType = sig.optString("signalType", "MEDIA_STATE"),
                                sentAt = sig.optString("sentAt").ifBlank { sig.optString("createdAt") }
                            )
                        )
                    }
                }
                else -> {
                    remote.getBattleRoom(battleId)?.let { latest ->
                        applyRoomUpdate(latest)
                    }
                }
            }
        }
    }

    fun release() {
        countdownJob?.cancel()
        sseJob?.cancel()
        observedBattleId = null
        mediaEngine.release()
    }

    companion object {
        val shared: BattleRepository by lazy { BattleRepository() }
    }
}
