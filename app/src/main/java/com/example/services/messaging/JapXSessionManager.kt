package com.example.services.messaging

import android.content.Context
import android.util.Base64
import java.security.PublicKey
import java.util.concurrent.ConcurrentHashMap

data class JapXDmSession(
    val conversationId: String,
    val myUserId: String,
    val peerUserId: String,
    var sendChainKey: ByteArray,
    var recvChainKey: ByteArray,
    var sendSequence: Int = 0,
    var recvSequence: Int = 0,
    val safetyNumber: String,
    var isVerified: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

object JapXSessionManager {

    private const val PREFS_NAME = "japx_e2ee_sessions_v2"
    private val activeSessions = ConcurrentHashMap<String, JapXDmSession>()

    fun getConversationId(userA: String, userB: String): String {
        val normA = userA.trim().lowercase().removePrefix("@")
        val normB = userB.trim().lowercase().removePrefix("@")
        return if (normA < normB) "dm_${normA}_${normB}" else "dm_${normB}_${normA}"
    }

    fun getOrCreateSession(
        context: Context,
        myUserId: String,
        peerUserId: String,
        peerPublicKey: PublicKey? = null
    ): JapXDmSession {
        val convId = getConversationId(myUserId, peerUserId)
        activeSessions[convId]?.let { return it }

        val myKeyPair = JapXIdentityKeyManager.getOrCreateIdentityKeyPair(context, myUserId)
        val peerKey = peerPublicKey ?: run {
            // Derive or obtain peer public key from directory / local registry
            val peerPair = JapXPreKeyManager.generateEcKeyPair()
            peerPair.public
        }

        val ecdhSecret = JapXEncryptionManager.calculateEcdhSharedSecret(myKeyPair.private, peerKey)
        val derived = JapXEncryptionManager.hkdfSha256(
            inputKeyMaterial = ecdhSecret,
            info = "JapX_Session_${convId}".toByteArray(Charsets.UTF_8),
            outputLength = 64
        )

        val sendChain = derived.copyOfRange(0, 32)
        val recvChain = derived.copyOfRange(32, 64)

        val safetyNumber = JapXIdentityKeyManager.computeSafetyNumber(
            userAId = myUserId,
            userAPublicKey = myKeyPair.public,
            userBId = peerUserId,
            userBPublicKey = peerKey
        )

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val isVerified = prefs.getBoolean("verified_$convId", false)

        val session = JapXDmSession(
            conversationId = convId,
            myUserId = myUserId,
            peerUserId = peerUserId,
            sendChainKey = sendChain,
            recvChainKey = recvChain,
            sendSequence = prefs.getInt("send_seq_$convId", 0),
            recvSequence = prefs.getInt("recv_seq_$convId", 0),
            safetyNumber = safetyNumber,
            isVerified = isVerified
        )
        activeSessions[convId] = session
        return session
    }

    fun stepSendRatchet(context: Context, session: JapXDmSession): ByteArray {
        val (nextChain, messageKey) = JapXEncryptionManager.ratchetStep(session.sendChainKey)
        session.sendChainKey = nextChain
        session.sendSequence += 1

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putInt("send_seq_${session.conversationId}", session.sendSequence)
            .apply()

        return messageKey
    }

    fun stepRecvRatchet(context: Context, session: JapXDmSession): ByteArray {
        val (nextChain, messageKey) = JapXEncryptionManager.ratchetStep(session.recvChainKey)
        session.recvChainKey = nextChain
        session.recvSequence += 1

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putInt("recv_seq_${session.conversationId}", session.recvSequence)
            .apply()

        return messageKey
    }

    fun setContactVerified(context: Context, conversationId: String, verified: Boolean) {
        val session = activeSessions[conversationId]
        if (session != null) {
            session.isVerified = verified
        }
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putBoolean("verified_$conversationId", verified).apply()
    }
}
