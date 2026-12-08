package com.example.services.messaging

import android.content.Context
import com.example.core.data.AppDatabase
import com.example.core.data.ChatDao
import com.example.core.data.ChatSessionEntity
import com.example.core.data.MessageEntity
import com.example.core.data.SocialProfileRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

data class RealConversation(
    val conversationId: String,
    val peerHandle: String,
    val peerDisplayName: String,
    val peerAvatarUrl: String,
    val isVerified: Boolean,
    val lastMessage: String,
    val timestamp: Long,
    val unreadCount: Int = 0,
    val isEncrypted: Boolean = true,
    val safetyNumber: String = ""
)

class JapXConversationRepository(
    private val context: Context,
    private val chatDao: ChatDao
) {

    private val encryptedService = JapXEncryptedMessageService(context)

    fun getAllConversations(): Flow<List<RealConversation>> {
        val myHandle = SocialProfileRepository.profileState.value.handle
        return chatDao.getAllSessions().map { sessions ->
            sessions.map { session ->
                val handle = if (session.contactName.startsWith("@")) session.contactName else "@${session.contactName}"
                val convId = JapXSessionManager.getConversationId(myHandle, handle)
                val sessionCrypto = JapXSessionManager.getOrCreateSession(context, myHandle, handle)

                val displayName = handle.removePrefix("@").replace("_", " ")
                    .split(" ").joinToString(" ") { it.replaceFirstChar { c -> c.uppercase() } }

                val avatarUrl = when {
                    handle.contains("satoshi", true) -> "https://images.unsplash.com/photo-1535713875002-d1d0cf377fde?w=500&q=80"
                    handle.contains("crypto", true) -> "https://images.unsplash.com/photo-1494790108377-be9c29b29330?w=500&q=80"
                    handle.contains("solana", true) -> "https://images.unsplash.com/photo-1570295999919-56ceb5ecca61?w=500&q=80"
                    handle.contains("vitalik", true) -> "https://images.unsplash.com/photo-1507003211169-0a1dd7228f2d?w=500&q=80"
                    else -> "https://images.unsplash.com/photo-1534528741775-53994a69daeb?w=500&q=80"
                }

                RealConversation(
                    conversationId = convId,
                    peerHandle = handle,
                    peerDisplayName = displayName,
                    peerAvatarUrl = avatarUrl,
                    isVerified = true,
                    lastMessage = session.lastMessage,
                    timestamp = session.timestamp,
                    unreadCount = 0,
                    isEncrypted = true,
                    safetyNumber = sessionCrypto.safetyNumber
                )
            }
        }
    }

    suspend fun getOrCreateConversation(peerHandle: String, initialMessage: String = "Hello!"): String {
        val myHandle = SocialProfileRepository.profileState.value.handle
        val convId = JapXSessionManager.getConversationId(myHandle, peerHandle)
        val existingSession = ChatSessionEntity(
            contactName = peerHandle,
            lastMessage = initialMessage,
            timestamp = System.currentTimeMillis()
        )
        chatDao.insertSession(existingSession)
        return convId
    }

    suspend fun deleteConversation(contactName: String) {
        val myHandle = SocialProfileRepository.profileState.value.handle
        val session = ChatSessionEntity(
            contactName = contactName,
            lastMessage = "Conversation cleared",
            timestamp = System.currentTimeMillis()
        )
        chatDao.insertSession(session)
    }
}
