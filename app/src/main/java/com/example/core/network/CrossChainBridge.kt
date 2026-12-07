package com.example.core.network

import com.example.features.wallet.data.TurnkeyWalletManager

/**
 * Coordinates same-network token transfers and cross-chain dispatch through the
 * authenticated Turnkey non-custodial wallet. Never fabricates fake bridge receipts.
 */
object CrossChainBridge {
    suspend fun bridgeAsset(
        asset: String,
        amount: Double,
        fromNetwork: String,
        toNetwork: String,
        targetAddress: String
    ): Result<String> {
        val source = MultiNetworkProvider.fromName(fromNetwork)
        val destination = MultiNetworkProvider.fromName(toNetwork)

        if (amount <= 0.0) {
            return Result.failure(IllegalArgumentException("Enter a positive amount."))
        }
        val state = TurnkeyWalletManager.uiState.value
        if (!state.isAuthenticated) {
            return Result.failure(IllegalStateException("Sign in to your JapX Wallet first."))
        }

        val resolvedTarget = targetAddress.trim().ifBlank {
            when (destination) {
                BlockchainNetwork.BITCOIN -> state.bitcoinAddress
                BlockchainNetwork.SOLANA -> state.solanaAddress
                BlockchainNetwork.POLYGON -> state.polygonAddress
                BlockchainNetwork.ETHEREUM -> state.ethereumAddress
            }.orEmpty()
        }

        if (resolvedTarget.isBlank()) {
            return Result.failure(IllegalStateException("No ${destination.displayName} wallet address found."))
        }

        if (source == destination) {
            return TurnkeyWalletManager.sendTransfer(
                network = source,
                asset = asset,
                toAddress = resolvedTarget,
                amount = amount
            )
        }

        return Result.failure(
            IllegalStateException(
                "Cross-chain transfers from ${source.displayName} to ${destination.displayName} are not yet enabled. Same-chain transfers are live."
            )
        )
    }
}
