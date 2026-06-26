package com.example.services.wallet

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class WalletService {
    private val _balance = MutableStateFlow(1240.50)
    val balance: StateFlow<Double> = _balance.asStateFlow()

    suspend fun sendTip(creatorId: String, amount: Double): Boolean {
        delay(1000) // Simulate network delay
        val currentBalance = _balance.value
        if (currentBalance >= amount) {
            _balance.value = currentBalance - amount
            return true
        }
        return false
    }
}
