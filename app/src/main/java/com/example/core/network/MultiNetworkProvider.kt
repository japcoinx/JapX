package com.example.core.network

import android.util.Log
import com.example.features.wallet.data.TurnkeyWalletManager

enum class BlockchainNetwork(
    val displayName: String,
    val chainId: Int,
    val rpcUrl: String,
    val nativeSymbol: String
) {
    SOLANA("Solana", 101, "https://api.mainnet-beta.solana.com", "SOL"),
    POLYGON("Polygon", 137, "https://polygon-bor-rpc.publicnode.com", "POL"),
    ETHEREUM("Ethereum", 1, "https://ethereum-rpc.publicnode.com", "ETH");

    fun explorerUrl(txHash: String): String = when (this) {
        SOLANA -> "https://solscan.io/tx/$txHash"
        POLYGON -> "https://polygonscan.com/tx/$txHash"
        ETHEREUM -> "https://etherscan.io/tx/$txHash"
    }
}

object MultiNetworkProvider {

    private var currentNetwork: BlockchainNetwork = BlockchainNetwork.SOLANA

    fun switchNetwork(networkName: String) {
        currentNetwork = fromName(networkName)
        Log.d("MultiNetwork", "Switched network to ${currentNetwork.displayName}")
    }

    fun fromName(networkName: String): BlockchainNetwork = when (networkName.lowercase()) {
        "polygon" -> BlockchainNetwork.POLYGON
        "ethereum" -> BlockchainNetwork.ETHEREUM
        else -> BlockchainNetwork.SOLANA
    }

    fun getCurrentNetwork(): BlockchainNetwork = currentNetwork

    /**
     * Builds, non-custodially signs via Turnkey SDK, and broadcasts a live transaction
     * to the target network's JSON-RPC node. Never fabricates a mock tx hash.
     */
    suspend fun processTransaction(
        asset: String,
        amount: Double,
        toAddress: String,
        networkOverride: String? = null
    ): Result<String> {
        val network = networkOverride?.let(::fromName) ?: currentNetwork
        return TurnkeyWalletManager.sendTransfer(
            network = network,
            asset = asset,
            toAddress = toAddress,
            amount = amount
        )
    }
}
