package com.example.core.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class NotificationItem(
    val id: String,
    val type: NotificationType,
    val message: String,
    val isRead: Boolean = false,
    val timestamp: Long = System.currentTimeMillis()
)

enum class NotificationType {
    LIKE, COMMENT, MESSAGE, SYSTEM
}

object NotificationManager {
    private val _notifications = MutableStateFlow<List<NotificationItem>>(
        listOf(
            NotificationItem("1", NotificationType.LIKE, "Alice liked your video.", false),
            NotificationItem("2", NotificationType.COMMENT, "Bob commented: 'Great content!'", false),
            NotificationItem("3", NotificationType.MESSAGE, "Charlie sent you a message.", true),
            NotificationItem("4", NotificationType.SYSTEM, "Your video was successfully uploaded.", false)
        )
    )
    val notifications: StateFlow<List<NotificationItem>> = _notifications.asStateFlow()

    fun markAsRead(id: String) {
        _notifications.update { list ->
            list.map { if (it.id == id) it.copy(isRead = true) else it }
        }
    }
    
    fun markAllAsRead() {
        _notifications.update { list ->
            list.map { it.copy(isRead = true) }
        }
    }

    fun addNotification(notification: NotificationItem) {
        _notifications.update { listOf(notification) + it }
    }
}
