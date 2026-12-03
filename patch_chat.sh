cat << 'INNER_EOF' > app/src/main/java/com/example/features/chat/ui/ChatViewModel.kt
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

    fun sendMessage(contactName: String, text: String, isFromMe: Boolean = true, tipAmount: Int = 0, isPrivateMedia: Boolean = false, mediaPrice: Int = 0, mediaUrl: String = "") {
        viewModelScope.launch {
            repository.sendMessage(contactName, text, isFromMe, tipAmount, isPrivateMedia, mediaPrice, mediaUrl)
            // Simulate reply
            if (isFromMe) {
                kotlinx.coroutines.delay(1000)
                if (tipAmount > 0) {
                    repository.sendMessage(contactName, "Wow! Thanks for the $tipAmount \$JAP tip! 😘", false)
                } else if (isPrivateMedia) {
                    repository.sendMessage(contactName, "Ooh, I'll unlock this soon... 😏", false)
                } else {
                    repository.sendMessage(contactName, "Thanks for your DM! (Auto-reply)", false)
                }
            }
        }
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
INNER_EOF
