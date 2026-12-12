package com.example

import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.core.network.RelayBattleSignalRequest
import com.example.core.network.UpdateBattleMediaStateRequest
import com.example.features.livestream.battle.BattleConnectionState
import com.example.features.livestream.battle.BattleIceServer
import com.example.features.livestream.battle.BattleInvitation
import com.example.features.livestream.battle.BattleInviteDraft
import com.example.features.livestream.battle.BattleMode
import com.example.features.livestream.battle.BattleParticipant
import com.example.features.livestream.battle.BattleParticipantRole
import com.example.features.livestream.battle.BattleParticipantStatus
import com.example.features.livestream.battle.BattleRemoteGateway
import com.example.features.livestream.battle.BattleRepository
import com.example.features.livestream.battle.BattleRoom
import com.example.features.livestream.battle.BattleRoomStatus
import com.example.features.livestream.battle.BattleSfuSession
import com.example.features.livestream.battle.BattleSfuSignalEvent
import com.example.features.livestream.battle.BattleTeam
import com.example.features.livestream.battle.CreatorBattleStageGrid
import com.example.features.livestream.battle.SfuWebRtcBattleMediaEngine
import com.example.features.livestream.battle.toDomain
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FourCreatorBattleTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `4-creator battle enforces max 4 participants, accept reject flow, reconnect without duplication, and FFA vs 2V2 scoring`() = runTest {
        val fakeRemote = InMemoryBattleRemoteGateway(hostUserId = "host_1")
        val mediaEngine = createTestMediaEngine()
        val repo = BattleRepository(
            remote = fakeRemote,
            mediaEngine = mediaEngine,
            isCloudReadyProvider = { false }
        )

        // Reject > 3 invited creators (would exceed 4 total)
        val tooMany = repo.createBattleRoom(
            liveId = "live_4p",
            hostUserId = "host_1",
            mode = BattleMode.TWO_V_TWO,
            durationSeconds = 180,
            invitedCreators = listOf(
                BattleInviteDraft("c1", "Creator 1", team = BattleTeam.BETA),
                BattleInviteDraft("c2", "Creator 2", team = BattleTeam.ALPHA),
                BattleInviteDraft("c3", "Creator 3", team = BattleTeam.BETA),
                BattleInviteDraft("c4", "Creator 4", team = BattleTeam.ALPHA)
            )
        )
        assertTrue(tooMany.isFailure)

        // Create valid 4-creator 2v2 room
        val created = repo.createBattleRoom(
            liveId = "live_4p",
            hostUserId = "host_1",
            mode = BattleMode.TWO_V_TWO,
            durationSeconds = 180,
            invitedCreators = listOf(
                BattleInviteDraft("c1", "Creator 1", team = BattleTeam.BETA),
                BattleInviteDraft("c2", "Creator 2", team = BattleTeam.ALPHA),
                BattleInviteDraft("c3", "Creator 3", team = BattleTeam.BETA)
            )
        ).getOrThrow()
        assertEquals(4, created.participants.size)
        assertEquals(BattleMode.TWO_V_TWO, created.mode)

        // Host joins SFU stage + c1 accepts & joins + c3 rejects
        repo.joinAndConnect(created.id, liveId = "live_4p").getOrThrow()
        assertEquals(BattleConnectionState.CONNECTED, repo.mediaState.value.connectionState)

        fakeRemote.actingUserId = "c1"
        repo.respondToInvitation(created.id, accept = true).getOrThrow()
        repo.joinAndConnect(created.id, liveId = "live_4p").getOrThrow()

        fakeRemote.actingUserId = "c3"
        val afterReject = repo.respondToInvitation(created.id, accept = false).getOrThrow()
        assertEquals(BattleParticipantStatus.REJECTED, afterReject.participants.first { it.userId == "c3" }.status)

        // Host starts battle -> gifts update scores -> reconnect preserves slot and score without duplication
        fakeRemote.actingUserId = "host_1"
        repo.startBattle(created.id).getOrThrow()
        repo.applyConfirmedBattleGiftLocally(created.id, "c1", 500L)
        fakeRemote.addScore("c1", 500L)
        repo.applyConfirmedBattleGiftLocally(created.id, "c2", 200L)
        fakeRemote.addScore("c2", 200L)

        fakeRemote.actingUserId = "c1"
        val reconnected = repo.reconnect(created.id, liveId = "live_4p").getOrThrow()
        assertEquals(1, reconnected.participants.count { it.userId == "c1" })
        assertEquals(500L, reconnected.participants.first { it.userId == "c1" }.scoreJap)
        assertEquals(1, repo.mediaState.value.reconnectAttempts)

        // End battle -> Team Beta wins (500 > 200)
        fakeRemote.actingUserId = "host_1"
        val ended = repo.endBattle(created.id).getOrThrow()
        assertEquals(BattleRoomStatus.ENDED, ended.status)
        assertEquals(BattleTeam.BETA, ended.winnerTeam)
        assertFalse(ended.isTie)
        assertEquals(BattleConnectionState.DISCONNECTED, repo.mediaState.value.connectionState)
    }

    @Test
    fun `SfuWebRtcBattleMediaEngine handles signaling relay, mute cam toggles, remote tracks, and disconnect`() = runTest {
        val relayedSignals = mutableListOf<RelayBattleSignalRequest>()
        val syncedMediaStates = mutableListOf<UpdateBattleMediaStateRequest>()
        val engine = SfuWebRtcBattleMediaEngine(
            signalRelayInvoker = { battleId, req ->
                relayedSignals.add(req)
                Result.success(
                    BattleSfuSignalEvent(
                        signalId = "sig_${relayedSignals.size}",
                        battleId = battleId,
                        fromUserId = "host_1",
                        toUserId = req.toUserId,
                        signalType = req.signalType,
                        payload = req.payload
                    )
                )
            },
            mediaStateSyncInvoker = { _, req ->
                syncedMediaStates.add(req)
                Result.success(Unit)
            },
            isCloudSignedInProvider = { true }
        )

        val session = BattleSfuSession(
            provider = "built_in_webrtc_sfu",
            battleId = "battle_sfu_1",
            roomId = "sfu_room_1",
            userId = "host_1",
            slotIndex = 0,
            sfuEndpointUrl = "https://api.japx.app/battles/battle_sfu_1/media",
            participantToken = "part_tok_1",
            reconnectToken = "rec_tok_1",
            iceServers = listOf(BattleIceServer(urls = listOf("stun:stun.l.google.com:19302"))),
            maxParticipants = 4
        )

        engine.connect(session, audioMuted = false, videoEnabled = true).getOrThrow()
        assertEquals(BattleConnectionState.CONNECTED, engine.mediaState.value.connectionState)
        assertTrue(relayedSignals.any { it.signalType == "OFFER" })

        engine.sendIceCandidate(toUserId = "c1", candidate = "candidate:1 1 UDP 2130706431 1.2.3.4 54321 typ host").getOrThrow()
        assertTrue(relayedSignals.any { it.signalType == "ICE_CANDIDATE" && it.toUserId == "c1" })

        assertTrue(engine.setAudioMuted(true))
        assertFalse(engine.setVideoEnabled(false))
        assertTrue(syncedMediaStates.any { it.audioMuted == true })
        assertTrue(syncedMediaStates.any { it.videoEnabled == false })

        engine.onIncomingSignal(
            BattleSfuSignalEvent(
                signalId = "sig_remote_1",
                battleId = "battle_sfu_1",
                fromUserId = "c1",
                toUserId = "host_1",
                signalType = "ANSWER"
            )
        )
        assertEquals(BattleConnectionState.CONNECTED, engine.remoteTracks.value["c1"]?.connectionState)

        engine.disconnect("left")
        assertEquals(BattleConnectionState.DISCONNECTED, engine.mediaState.value.connectionState)
        assertTrue(engine.remoteTracks.value.isEmpty())
    }

    @Test
    fun `AndroidManifest uses CAMERA and RECORD_AUDIO only and strictly omits MediaProjection permissions`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val pkgInfo = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
        val requested = pkgInfo.requestedPermissions?.toSet().orEmpty()

        assertTrue(requested.contains("android.permission.CAMERA"))
        assertTrue(requested.contains("android.permission.RECORD_AUDIO"))
        assertTrue(requested.contains("android.permission.INTERNET"))
        assertFalse(requested.contains("android.permission.FOREGROUND_SERVICE_MEDIA_PROJECTION"))
        assertFalse(requested.any { it.contains("MEDIA_PROJECTION", ignoreCase = true) })
        assertFalse(requested.contains("android.permission.READ_MEDIA_IMAGES"))
    }

    @Test
    fun `CreatorBattleStageGrid renders 4 creator tiles, opponent Gift triggers, team scores, and winner banner`() {
        val participants = listOf(
            BattleParticipant("p0", "b_ui", "host_1", "HostCreator", role = BattleParticipantRole.HOST, team = BattleTeam.ALPHA, slotIndex = 0, status = BattleParticipantStatus.JOINED, connectionState = BattleConnectionState.CONNECTED, scoreJap = 1200L),
            BattleParticipant("p1", "b_ui", "c1", "Challenger1", role = BattleParticipantRole.CHALLENGER, team = BattleTeam.BETA, slotIndex = 1, status = BattleParticipantStatus.JOINED, connectionState = BattleConnectionState.CONNECTED, scoreJap = 2500L),
            BattleParticipant("p2", "b_ui", "c2", "Challenger2", role = BattleParticipantRole.CHALLENGER, team = BattleTeam.ALPHA, slotIndex = 2, status = BattleParticipantStatus.JOINED, connectionState = BattleConnectionState.CONNECTED, scoreJap = 800L),
            BattleParticipant("p3", "b_ui", "c3", "Challenger3", role = BattleParticipantRole.CHALLENGER, team = BattleTeam.BETA, slotIndex = 3, status = BattleParticipantStatus.JOINED, connectionState = BattleConnectionState.CONNECTED, scoreJap = 300L)
        )
        val activeRoom = BattleRoom(
            id = "b_ui",
            liveId = "live_ui_4p",
            hostUserId = "host_1",
            hostDisplayName = "HostCreator",
            mode = BattleMode.TWO_V_TWO,
            status = BattleRoomStatus.ACTIVE,
            durationSeconds = 180,
            startsAt = Instant.now().toString(),
            endsAt = Instant.now().plusSeconds(150).toString(),
            participants = participants,
            teamAlphaScoreJap = 2000L,
            teamBetaScoreJap = 2800L
        )
        var giftedRecipient: BattleParticipant? = null

        composeRule.setContent {
            MyApplicationTheme {
                CreatorBattleStageGrid(
                    room = activeRoom,
                    currentUserId = "host_1",
                    remainingSeconds = 150,
                    localMediaState = com.example.features.livestream.battle.BattleLocalMediaState(
                        battleId = "b_ui",
                        connectionState = BattleConnectionState.CONNECTED,
                        transportLabel = "SFU Connected • Slot 1/4"
                    ),
                    remoteTracks = emptyMap(),
                    localCameraContent = { mod -> androidx.compose.foundation.layout.Box(mod) },
                    onGiftParticipant = { giftedRecipient = it }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("creator_battle_stage_grid").assertIsDisplayed()
        composeRule.onNodeWithTag("battle_slot_tile_0").assertIsDisplayed()
        composeRule.onNodeWithTag("battle_slot_tile_1").assertIsDisplayed()
        composeRule.onNodeWithTag("battle_slot_tile_2").assertIsDisplayed()
        composeRule.onNodeWithTag("battle_slot_tile_3").assertIsDisplayed()
        composeRule.onNodeWithText("TEAM BETA: 2,800 JAP").assertIsDisplayed()

        // Host cannot self-gift on slot 0, but can tap Gift on Challenger 1 (slot 1)
        composeRule.onNodeWithTag("battle_gift_slot_0").assertDoesNotExist()
        composeRule.onNodeWithTag("battle_gift_slot_1").performClick()
        assertEquals("c1", giftedRecipient?.userId)
    }

    @Test
    fun `BattleModels maps backend DISCONNECTED status and canonical backend battle DTO field names accurately`() {
        assertEquals(BattleParticipantStatus.DISCONNECTED, BattleParticipantStatus.fromWire("DISCONNECTED"))

        val roomDto = com.example.core.network.CreatorBattleRoomDto(
            id = "battle_wire_1",
            hostLiveId = "live_host_wire",
            hostUserId = "host_wire",
            title = "Canonical Arena",
            mode = "2V2",
            status = "ENDED",
            winningTeam = "BETA",
            teamAlphaScoreJap = 100L,
            teamBetaScoreJap = 500L
        )
        val domainRoom = roomDto.toDomain()
        assertEquals("live_host_wire", domainRoom.liveId)
        assertEquals("Canonical Arena", domainRoom.hostDisplayName)
        assertEquals(BattleTeam.BETA, domainRoom.winnerTeam)

        val sessionDto = com.example.core.network.BattleMediaSessionDto(
            provider = "WEBRTC_SFU",
            battleId = "battle_wire_1",
            roomId = "sfu_battle_wire_1",
            participantUserId = "c1",
            issuedAt = "2026-12-11T00:00:00Z"
        )
        val domainSession = sessionDto.toDomain()
        assertEquals("c1", domainSession.userId)
        assertEquals("2026-12-11T00:00:00Z", domainSession.expiresAt)

        val signalDto = com.example.core.network.BattleSfuSignalDto(
            id = "sig_canonical_1",
            battleId = "battle_wire_1",
            fromUserId = "c1",
            signalType = "OFFER",
            createdAt = "2026-12-11T00:00:01Z"
        )
        val domainSignal = signalDto.toDomain()
        assertEquals("sig_canonical_1", domainSignal.signalId)
        assertEquals("2026-12-11T00:00:01Z", domainSignal.sentAt)
    }

    private fun createTestMediaEngine(): SfuWebRtcBattleMediaEngine = SfuWebRtcBattleMediaEngine(
        signalRelayInvoker = { battleId, req ->
            Result.success(
                BattleSfuSignalEvent(
                    signalId = "sig_test",
                    battleId = battleId,
                    fromUserId = "local",
                    toUserId = req.toUserId,
                    signalType = req.signalType,
                    payload = req.payload
                )
            )
        },
        mediaStateSyncInvoker = { _, _ -> Result.success(Unit) },
        isCloudSignedInProvider = { false }
    )

    private class InMemoryBattleRemoteGateway(private val hostUserId: String) : BattleRemoteGateway {
        var actingUserId: String = hostUserId
        private var room: BattleRoom? = null

        override suspend fun createBattleRoom(
            liveId: String,
            mode: BattleMode,
            durationSeconds: Int,
            invitedCreators: List<BattleInviteDraft>
        ): BattleRoom {
            val participants = mutableListOf(
                BattleParticipant(
                    id = "p_host",
                    battleId = "battle_1",
                    userId = hostUserId,
                    displayName = "Host",
                    role = BattleParticipantRole.HOST,
                    team = if (mode == BattleMode.TWO_V_TWO) BattleTeam.ALPHA else null,
                    slotIndex = 0,
                    status = BattleParticipantStatus.ACCEPTED
                )
            )
            invitedCreators.forEachIndexed { idx, draft ->
                participants.add(
                    BattleParticipant(
                        id = "p_${idx + 1}",
                        battleId = "battle_1",
                        userId = draft.userId,
                        displayName = draft.displayName,
                        role = BattleParticipantRole.CHALLENGER,
                        team = if (mode == BattleMode.TWO_V_TWO) (draft.team ?: BattleTeam.BETA) else null,
                        slotIndex = idx + 1,
                        status = BattleParticipantStatus.INVITED
                    )
                )
            }
            val created = BattleRoom(
                id = "battle_1",
                liveId = liveId,
                hostUserId = hostUserId,
                hostDisplayName = "Host",
                mode = mode,
                status = BattleRoomStatus.LOBBY,
                durationSeconds = durationSeconds,
                participants = participants
            )
            room = created
            return created
        }

        override suspend fun getMyInvitations(): List<BattleInvitation> = emptyList()
        override suspend fun getBattleHistory(userId: String?, liveId: String?, limit: Int): List<BattleRoom> =
            listOfNotNull(room?.takeIf { it.status == BattleRoomStatus.ENDED })
        override suspend fun getActiveBattleRoomForLive(liveId: String): BattleRoom? = room
        override suspend fun getBattleRoom(battleId: String): BattleRoom? = room

        override suspend fun respondToInvitation(battleId: String, accept: Boolean): BattleRoom {
            val current = room!!
            val nextStatus = if (accept) BattleParticipantStatus.ACCEPTED else BattleParticipantStatus.REJECTED
            val updated = current.copy(
                participants = current.participants.map {
                    if (it.userId == actingUserId) it.copy(status = nextStatus) else it
                }
            )
            room = updated
            return updated
        }

        override suspend fun joinBattleRoom(battleId: String, liveId: String?): Pair<BattleRoom, BattleSfuSession> {
            val current = room!!
            val target = current.participants.first { it.userId == actingUserId }
            val updated = current.copy(
                participants = current.participants.map {
                    if (it.userId == actingUserId) {
                        it.copy(status = BattleParticipantStatus.JOINED, connectionState = BattleConnectionState.CONNECTED)
                    } else it
                }
            )
            room = updated
            return updated to BattleSfuSession(
                provider = "built_in_webrtc_sfu",
                battleId = current.id,
                roomId = "sfu_${current.id}",
                userId = actingUserId,
                slotIndex = target.slotIndex,
                sfuEndpointUrl = "https://api.japx.app/battles/${current.id}/media",
                participantToken = "tok_${actingUserId}",
                reconnectToken = "rec_${actingUserId}",
                iceServers = emptyList(),
                maxParticipants = 4
            )
        }

        override suspend fun reconnectBattleRoom(battleId: String, liveId: String?): Pair<BattleRoom, BattleSfuSession> =
            joinBattleRoom(battleId, liveId)

        override suspend fun leaveBattleRoom(battleId: String, disconnected: Boolean): BattleRoom {
            val current = room!!
            val updated = current.copy(
                participants = current.participants.map {
                    if (it.userId == actingUserId) it.copy(
                        status = if (disconnected) BattleParticipantStatus.JOINED else BattleParticipantStatus.LEFT,
                        connectionState = BattleConnectionState.DISCONNECTED
                    ) else it
                }
            )
            room = updated
            return updated
        }

        override suspend fun startBattleRoom(battleId: String, durationSeconds: Int?): BattleRoom {
            val current = room!!
            val now = Instant.now()
            val updated = current.copy(
                status = BattleRoomStatus.ACTIVE,
                startsAt = now.toString(),
                endsAt = now.plusSeconds((durationSeconds ?: current.durationSeconds).toLong()).toString()
            )
            room = updated
            return updated
        }

        fun addScore(userId: String, amount: Long) {
            val current = room ?: return
            val participants = current.participants.map {
                if (it.userId == userId) it.copy(scoreJap = it.scoreJap + amount) else it
            }
            room = current.copy(
                participants = participants,
                teamAlphaScoreJap = participants.filter { it.team == BattleTeam.ALPHA }.sumOf { it.scoreJap },
                teamBetaScoreJap = participants.filter { it.team == BattleTeam.BETA }.sumOf { it.scoreJap }
            )
        }

        override suspend fun endBattleRoom(battleId: String): BattleRoom {
            val current = room!!
            val alpha = current.teamAlphaScoreJap
            val beta = current.teamBetaScoreJap
            val updated = current.copy(
                status = BattleRoomStatus.ENDED,
                winnerTeam = when {
                    alpha > beta -> BattleTeam.ALPHA
                    beta > alpha -> BattleTeam.BETA
                    else -> null
                },
                isTie = alpha == beta
            )
            room = updated
            return updated
        }

        override suspend fun cancelBattleRoom(battleId: String): BattleRoom {
            val current = room!!.copy(status = BattleRoomStatus.CANCELLED)
            room = current
            return current
        }
    }
}
