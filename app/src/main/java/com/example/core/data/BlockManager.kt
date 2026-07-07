package com.example.core.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

object BlockManager {
    private val _blockedUsers = MutableStateFlow<Set<String>>(emptySet())
    val blockedUsers: StateFlow<Set<String>> = _blockedUsers.asStateFlow()

    fun blockUser(userId: String) {
        _blockedUsers.update { it + userId }
    }

    fun unblockUser(userId: String) {
        _blockedUsers.update { it - userId }
    }

    fun isUserBlocked(userId: String): Boolean {
        return _blockedUsers.value.contains(userId)
    }
}
