package com.example.features.livestream.network

import com.example.core.network.BlockchainNetwork
import com.example.core.network.BlockchainRpcClient
import com.example.core.network.MultiNetworkProvider
import com.example.features.wallet.data.TurnkeyWalletManager
import com.example.features.wallet.data.WalletAssetRegistry
import com.example.services.tipping.LiveTipService
import java.math.BigDecimal

object SolanaConfig {
    const val JAP_SMART_CONTRACT = BlockchainRpcClient.SOLANA_JAP_MINT
    const val NETWORK_URL = "https://api.mainnet-beta.solana.com"

    fun configureWalletConnection(): String? {
        return TurnkeyWalletManager.uiState.value.solanaAddress
    }

    suspend fun processTipTransaction(
        amount: Double,
        recipientSolanaAddress: String? = null,
        liveId: String = "live_studio_default",
        creatorUserId: String = "host"
    ): Result<String> {
        val state = TurnkeyWalletManager.uiState.value
        if (!state.isAuthenticated) {
            return Result.failure(IllegalStateException("Sign in to your JapX Wallet on the Wallet tab before tipping."))
        }
        val target = recipientSolanaAddress?.takeIf { it.isNotBlank() }
            ?: state.solanaAddress
            ?: return Result.failure(IllegalStateException("No Solana account found in your JapX Wallet."))
        return LiveTipService().sendLiveTip(
            liveId = liveId,
            creatorUserId = creatorUserId,
            creatorSolanaAddress = target,
            amountInput = BigDecimal.valueOf(amount).stripTrailingZeros().toPlainString(),
            selectedAsset = WalletAssetRegistry.SOLANA_JAP,
            requestedMintAddress = WalletAssetRegistry.SOLANA_JAP_MINT
        ).map { it.transactionSignature }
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
