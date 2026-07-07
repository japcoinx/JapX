package com.example.services.messaging

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import android.util.Base64
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.delay

data class EncryptedMessage(
    val id: String,
    val senderId: String,
    val recipientId: String,
    val encryptedContent: String,
    val timestamp: Long
)

interface IEncryptedMessagingService {
    suspend fun sendMessage(senderId: String, recipientId: String, content: String): Result<EncryptedMessage>
    fun receiveMessages(recipientId: String): Flow<EncryptedMessage>
    fun decryptMessage(encryptedMessage: EncryptedMessage, sharedSecret: String): String
}

class EncryptedMessagingService : IEncryptedMessagingService {
    private val messageFlow = MutableSharedFlow<EncryptedMessage>(replay = 100)

    override suspend fun sendMessage(senderId: String, recipientId: String, content: String): Result<EncryptedMessage> {
        return try {
            // Simulate symmetric encryption key derived from shared secret (for demo purposes)
            val sharedSecret = getSimulatedSharedSecret(senderId, recipientId)
            val encryptedContent = encrypt(content, sharedSecret)
            
            val message = EncryptedMessage(
                id = "msg_${System.currentTimeMillis()}",
                senderId = senderId,
                recipientId = recipientId,
                encryptedContent = encryptedContent,
                timestamp = System.currentTimeMillis()
            )
            
            delay(500) // Simulate network delay
            messageFlow.emit(message)
            Result.success(message)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override fun receiveMessages(recipientId: String): Flow<EncryptedMessage> {
        // Exposes the flow for subscribers
        return messageFlow.asSharedFlow()
    }

    override fun decryptMessage(encryptedMessage: EncryptedMessage, sharedSecret: String): String {
        return decrypt(encryptedMessage.encryptedContent, sharedSecret)
    }

    // Helper functions for AES encryption simulation
    private fun getSimulatedSharedSecret(userA: String, userB: String): String {
        // In a real P2P system, this would use ECDH (Elliptic Curve Diffie-Hellman)
        val combined = if (userA < userB) userA + userB else userB + userA
        val bytes = MessageDigest.getInstance("SHA-256").digest(combined.toByteArray())
        return Base64.encodeToString(bytes, Base64.NO_WRAP).substring(0, 16)
    }

    private fun encrypt(plainText: String, secret: String): String {
        val keySpec = SecretKeySpec(secret.toByteArray(Charsets.UTF_8).copyOf(16), "AES")
        val cipher = Cipher.getInstance("AES/ECB/PKCS5Padding")
        cipher.init(Cipher.ENCRYPT_MODE, keySpec)
        val encryptedBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(encryptedBytes, Base64.NO_WRAP)
    }

    private fun decrypt(encryptedText: String, secret: String): String {
        val keySpec = SecretKeySpec(secret.toByteArray(Charsets.UTF_8).copyOf(16), "AES")
        val cipher = Cipher.getInstance("AES/ECB/PKCS5Padding")
        cipher.init(Cipher.DECRYPT_MODE, keySpec)
        val decryptedBytes = cipher.doFinal(Base64.decode(encryptedText, Base64.NO_WRAP))
        return String(decryptedBytes, Charsets.UTF_8)
    }
}
