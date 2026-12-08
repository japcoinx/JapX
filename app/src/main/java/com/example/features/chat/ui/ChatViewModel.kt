package com.example.features.chat.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.data.ChatRepository
import com.example.core.data.ChatSessionEntity
import com.example.core.data.MessageEntity
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ChatViewModel(private val repository: ChatRepository) : ViewModel() {
    val sessions: StateFlow<List<ChatSessionEntity>> = repository.allSessions.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    fun getMessages(contactName: String): StateFlow<List<MessageEntity>> {
        return repository.getMessages(contactName).stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )
    }

    fun sendMessage(
        contactName: String,
        text: String,
        isFromMe: Boolean = true,
        tipAmount: Int = 0,
        isPrivateMedia: Boolean = false,
        mediaPrice: Int = 0,
        mediaUrl: String = ""
    ) {
        viewModelScope.launch {
            repository.sendMessage(contactName, text, isFromMe, tipAmount, isPrivateMedia, mediaPrice, mediaUrl)
        }
    }

    fun getSafetyNumber(context: android.content.Context, contactName: String): String {
        val myHandle = com.example.core.data.SocialProfileRepository.profileState.value.handle
        val session = com.example.services.messaging.JapXSessionManager.getOrCreateSession(context, myHandle, contactName)
        return session.safetyNumber
    }

    fun isContactVerified(context: android.content.Context, contactName: String): Boolean {
        val myHandle = com.example.core.data.SocialProfileRepository.profileState.value.handle
        val session = com.example.services.messaging.JapXSessionManager.getOrCreateSession(context, myHandle, contactName)
        return session.isVerified
    }

    fun setContactVerified(context: android.content.Context, contactName: String, verified: Boolean) {
        val myHandle = com.example.core.data.SocialProfileRepository.profileState.value.handle
        val convId = com.example.services.messaging.JapXSessionManager.getConversationId(myHandle, contactName)
        com.example.services.messaging.JapXSessionManager.setContactVerified(context, convId, verified)
    }
}

class ChatViewModelFactory(private val repository: ChatRepository) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(ChatViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return ChatViewModel(repository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
