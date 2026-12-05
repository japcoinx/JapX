package com.example.features.livestream.network

import com.example.core.network.BlockchainNetwork
import com.example.core.network.BlockchainRpcClient
import com.example.core.network.MultiNetworkProvider
import com.example.features.wallet.data.TurnkeyWalletManager

object SolanaConfig {
    const val JAP_SMART_CONTRACT = BlockchainRpcClient.SOLANA_JAP_MINT
    const val NETWORK_URL = "https://api.mainnet-beta.solana.com"

    fun configureWalletConnection(): String? {
        return TurnkeyWalletManager.uiState.value.solanaAddress
    }

    suspend fun processTipTransaction(
        amount: Double,
        recipientSolanaAddress: String? = null
    ): Result<String> {
        val state = TurnkeyWalletManager.uiState.value
        if (!state.isAuthenticated) {
            return Result.failure(IllegalStateException("Sign in to your JapX Wallet on the Wallet tab before tipping."))
        }
        val target = recipientSolanaAddress?.takeIf { it.isNotBlank() }
            ?: state.solanaAddress
            ?: return Result.failure(IllegalStateException("No Solana account found in your JapX Wallet."))
        return MultiNetworkProvider.processTransaction(
            asset = "SOL",
            amount = amount,
            toAddress = target,
            networkOverride = BlockchainNetwork.SOLANA.displayName
        )
    }

    suspend fun processDisbursement(
        asset: String,
        amount: Double,
        toAddress: String,
        network: String = "Solana"
    ): Result<String> {
        return MultiNetworkProvider.processTransaction(
            asset = asset,
            amount = amount,
            toAddress = toAddress,
            networkOverride = network
        )
    }
}
