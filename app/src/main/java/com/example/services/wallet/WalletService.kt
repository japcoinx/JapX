package com.example.services.wallet

import com.example.core.network.BlockchainNetwork
import com.example.core.network.MultiNetworkProvider
import com.example.features.wallet.data.TurnkeyWalletManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class WalletService {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val balance: StateFlow<Double> = TurnkeyWalletManager.uiState
        .map { it.totalUsdBalance }
        .stateIn(serviceScope, SharingStarted.Eagerly, 0.0)

    suspend fun sendTip(creatorAddress: String, amount: Double): Boolean {
        val result = MultiNetworkProvider.processTransaction(
            asset = "JAP",
            amount = amount,
            toAddress = creatorAddress,
            networkOverride = BlockchainNetwork.SOLANA.displayName
        )
        return result.isSuccess
    }
}
