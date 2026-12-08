package com.example.services.messaging

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

data class EncryptedMessageEnvelope(
    val messageId: String,
    val conversationId: String,
    val senderUserId: String,
    val senderDeviceId: String,
    val recipientUserId: String,
    val recipientDeviceId: String,
    val protocolVersion: String = "JAPX-E2EE-V2",
    val messageType: String = "TEXT", // TEXT, IMAGE, VIDEO, VOICE, TIP
    val ciphertext: String,
    val iv: String,
    val sequenceNumber: Int,
    val createdAt: Long = System.currentTimeMillis(),
    val deliveryStatus: String = "SENT", // SENT, DELIVERED, READ
    val tipAmount: Int = 0,
    val isPrivateMedia: Boolean = false,
    val mediaPrice: Int = 0,
    val mediaUrl: String = "",
    val voiceDuration: String = "",
    val reactions: Map<String, String> = emptyMap(),
    val replyToId: String = ""
)

data class TypingIndicatorEvent(
    val conversationId: String,
    val userId: String,
    val isTyping: Boolean
)

data class DeliveryReceiptEvent(
    val conversationId: String,
    val messageId: String,
    val status: String, // DELIVERED, READ
    val timestamp: Long = System.currentTimeMillis()
)

object JapXRealtimeMessagingService {

    private val _messageFlow = MutableSharedFlow<EncryptedMessageEnvelope>(replay = 50)
    val messageFlow: Flow<EncryptedMessageEnvelope> = _messageFlow.asSharedFlow()

    private val _typingFlow = MutableSharedFlow<TypingIndicatorEvent>(replay = 10)
    val typingFlow: Flow<TypingIndicatorEvent> = _typingFlow.asSharedFlow()

    private val _receiptFlow = MutableSharedFlow<DeliveryReceiptEvent>(replay = 20)
    val receiptFlow: Flow<DeliveryReceiptEvent> = _receiptFlow.asSharedFlow()

    suspend fun emitMessage(envelope: EncryptedMessageEnvelope) {
        _messageFlow.emit(envelope)
    }

    suspend fun emitTyping(conversationId: String, userId: String, isTyping: Boolean) {
        _typingFlow.emit(TypingIndicatorEvent(conversationId, userId, isTyping))
    }

    suspend fun emitReceipt(conversationId: String, messageId: String, status: String) {
        _receiptFlow.emit(DeliveryReceiptEvent(conversationId, messageId, status))
    }
}
