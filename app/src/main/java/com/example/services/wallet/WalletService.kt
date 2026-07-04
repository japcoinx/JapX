package com.example.services.wallet

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import com.example.core.network.MultiNetworkProvider

class WalletService {
    private val _balance = MutableStateFlow(1240.50)
    val balance: StateFlow<Double> = _balance.asStateFlow()

    suspend fun sendTip(creatorId: String, amount: Double): Boolean {
        delay(1000) // Simulate local processing
        val currentBalance = _balance.value
        if (currentBalance >= amount) {
            _balance.value = currentBalance - amount
            // Simulate processing on the current network
            val result = MultiNetworkProvider.processTransaction("JAP", amount, creatorId)
            return result.isSuccess
        }
        return false
    }
}
