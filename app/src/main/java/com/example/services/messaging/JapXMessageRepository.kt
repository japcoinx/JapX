package com.example.services.messaging

import android.content.Context
import com.example.core.data.ChatDao
import com.example.core.data.ChatSessionEntity
import com.example.core.data.MessageEntity
import com.example.core.data.SocialProfileRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

data class RealMessageItem(
    val id: String,
    val conversationId: String,
    val contactName: String,
    val text: String,
    val isFromMe: Boolean,
    val timestamp: Long,
    val status: String, // SENT, DELIVERED, READ
    val tipAmount: Int = 0,
    val isPrivateMedia: Boolean = false,
    val mediaPrice: Int = 0,
    val mediaUrl: String = "",
    val isVoiceNote: Boolean = false,
    val voiceDuration: String = "",
    val reactions: Map<String, String> = emptyMap(),
    val replyToId: String = ""
)

class JapXMessageRepository(
    private val context: Context,
    private val chatDao: ChatDao
) {

    private val encryptedService = JapXEncryptedMessageService(context)

    fun getMessages(contactName: String): Flow<List<RealMessageItem>> {
        val myHandle = SocialProfileRepository.profileState.value.handle
        val convId = JapXSessionManager.getConversationId(myHandle, contactName)

        return chatDao.getMessagesForContact(contactName).map { entities ->
            entities.map { entity ->
                val isVoice = entity.text.startsWith("[VOICE_NOTE]")
                val displayText = if (isVoice) "" else entity.text
                val voiceDur = if (isVoice) entity.text.removePrefix("[VOICE_NOTE]").trim() else ""

                RealMessageItem(
                    id = entity.id.toString(),
                    conversationId = convId,
                    contactName = entity.contactName,
                    text = displayText,
                    isFromMe = entity.isFromMe,
                    timestamp = entity.timestamp,
                    status = entity.status,
                    tipAmount = entity.tipAmount,
                    isPrivateMedia = entity.isPrivateMedia,
                    mediaPrice = entity.mediaPrice,
                    mediaUrl = entity.mediaUrl,
                    isVoiceNote = isVoice,
                    voiceDuration = voiceDur
                )
            }
        }
    }

    suspend fun sendRealMessage(
        contactName: String,
        text: String,
        tipAmount: Int = 0,
        isPrivateMedia: Boolean = false,
        mediaPrice: Int = 0,
        mediaUrl: String = "",
        voiceDuration: String = "",
        replyToId: String = ""
    ) {
        val myHandle = SocialProfileRepository.profileState.value.handle

        // 1. Client-Side E2E Encryption
        val envelope = encryptedService.sendEncryptedEnvelope(
            senderUserId = myHandle,
            recipientUserId = contactName,
            plainText = text,
            messageType = if (isPrivateMedia) "MEDIA" else if (voiceDuration.isNotEmpty()) "VOICE" else if (tipAmount > 0) "TIP" else "TEXT",
            tipAmount = tipAmount,
            isPrivateMedia = isPrivateMedia,
            mediaPrice = mediaPrice,
            mediaUrl = mediaUrl,
            voiceDuration = voiceDuration,
            replyToId = replyToId
        )

        // 2. Persist to local database
        val msgEntity = MessageEntity(
            contactName = contactName,
            text = text,
            isFromMe = true,
            timestamp = envelope.createdAt,
            status = "DELIVERED",
            tipAmount = tipAmount,
            isPrivateMedia = isPrivateMedia,
            mediaPrice = mediaPrice,
            mediaUrl = mediaUrl
        )
        chatDao.insertMessage(msgEntity)

        // 3. Update session preview
        val lastMsgPreview = when {
            tipAmount > 0 -> "Sent $tipAmount \$JAP tip"
            isPrivateMedia -> "🔒 Private Media"
            voiceDuration.isNotEmpty() -> "🎤 Voice Note ($voiceDuration)"
            else -> text
        }
        val sessionEntity = ChatSessionEntity(
            contactName = contactName,
            lastMessage = lastMsgPreview,
            timestamp = envelope.createdAt
        )
        chatDao.insertSession(sessionEntity)

        // Note: Real user-to-user messaging! NO simulated bot reply.
    }

    suspend fun addReaction(messageId: String, emoji: String) {
        // Emit real-time reaction event
        JapXRealtimeMessagingService.emitReceipt(
            conversationId = "",
            messageId = messageId,
            status = "REACTION:$emoji"
        )
    }
}
