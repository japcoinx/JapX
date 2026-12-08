package com.example.services.messaging

import android.content.Context
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

class JapXEncryptedMessageService(private val context: Context) : IEncryptedMessagingService {

    suspend fun sendEncryptedEnvelope(
        senderUserId: String,
        recipientUserId: String,
        plainText: String,
        messageType: String = "TEXT",
        tipAmount: Int = 0,
        isPrivateMedia: Boolean = false,
        mediaPrice: Int = 0,
        mediaUrl: String = "",
        voiceDuration: String = "",
        replyToId: String = ""
    ): EncryptedMessageEnvelope {
        val session = JapXSessionManager.getOrCreateSession(context, senderUserId, recipientUserId)
        val messageKey = JapXSessionManager.stepSendRatchet(context, session)
        val encrypted = JapXEncryptionManager.encryptAesGcm(plainText, messageKey)
        val deviceId = JapXDeviceKeyManager.getOrCreateDeviceId(context)

        val envelope = EncryptedMessageEnvelope(
            messageId = "msg_" + UUID.randomUUID().toString().replace("-", "").take(16),
            conversationId = session.conversationId,
            senderUserId = senderUserId,
            senderDeviceId = deviceId,
            recipientUserId = recipientUserId,
            recipientDeviceId = "recipient_primary",
            protocolVersion = "JAPX-E2EE-V2",
            messageType = messageType,
            ciphertext = encrypted.ciphertextBase64,
            iv = encrypted.ivBase64,
            sequenceNumber = session.sendSequence,
            createdAt = System.currentTimeMillis(),
            deliveryStatus = "SENT",
            tipAmount = tipAmount,
            isPrivateMedia = isPrivateMedia,
            mediaPrice = mediaPrice,
            mediaUrl = mediaUrl,
            voiceDuration = voiceDuration,
            replyToId = replyToId
        )

        JapXRealtimeMessagingService.emitMessage(envelope)
        return envelope
    }

    fun decryptEnvelope(envelope: EncryptedMessageEnvelope, myUserId: String): String {
        return runCatching {
            val peerId = if (envelope.senderUserId == myUserId) envelope.recipientUserId else envelope.senderUserId
            val session = JapXSessionManager.getOrCreateSession(context, myUserId, peerId)
            val messageKey = if (envelope.senderUserId == myUserId) {
                // Sent by me: decrypt with current send key snapshot
                session.sendChainKey.copyOf(32)
            } else {
                JapXSessionManager.stepRecvRatchet(context, session)
            }
            JapXEncryptionManager.decryptAesGcm(envelope.ciphertext, envelope.iv, messageKey)
        }.getOrElse {
            "[End-to-End Encrypted Message]"
        }
    }

    // --- Backward Compatibility with IEncryptedMessagingService ---

    override suspend fun sendMessage(senderId: String, recipientId: String, content: String): Result<EncryptedMessage> {
        return runCatching {
            val envelope = sendEncryptedEnvelope(senderId, recipientId, content)
            EncryptedMessage(
                id = envelope.messageId,
                senderId = envelope.senderUserId,
                recipientId = envelope.recipientUserId,
                encryptedContent = envelope.ciphertext,
                timestamp = envelope.createdAt
            )
        }
    }

    override fun receiveMessages(recipientId: String): Flow<EncryptedMessage> {
        return JapXRealtimeMessagingService.messageFlow.map { env ->
            EncryptedMessage(
                id = env.messageId,
                senderId = env.senderUserId,
                recipientId = env.recipientUserId,
                encryptedContent = env.ciphertext,
                timestamp = env.createdAt
            )
        }
    }

    override fun decryptMessage(encryptedMessage: EncryptedMessage, sharedSecret: String): String {
        return runCatching {
            val session = JapXSessionManager.getOrCreateSession(context, encryptedMessage.recipientId, encryptedMessage.senderId)
            JapXEncryptionManager.decryptAesGcm(encryptedMessage.encryptedContent, "", session.recvChainKey)
        }.getOrElse {
            "[Encrypted Content]"
        }
    }
}
