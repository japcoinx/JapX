package com.example.core.network

import android.util.Log
import com.example.features.wallet.data.TurnkeyWalletManager

enum class BlockchainNetwork(
    val displayName: String,
    val mainnetLabel: String,
    val chainId: Int,
    val rpcUrl: String,
    val nativeSymbol: String
) {
    BITCOIN("Bitcoin", "Bitcoin Mainnet", 0, "https://blockstream.info/api", "BTC"),
    SOLANA("Solana", "Solana Mainnet", 101, "https://api.mainnet-beta.solana.com", "SOL"),
    POLYGON("Polygon", "Polygon Mainnet", 137, "https://polygon-bor-rpc.publicnode.com", "POL"),
    ETHEREUM("Ethereum", "Ethereum Mainnet", 1, "https://ethereum-rpc.publicnode.com", "ETH");

    fun explorerUrl(txHash: String): String = when (this) {
        BITCOIN -> "https://mempool.space/tx/$txHash"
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

    fun fromName(networkName: String): BlockchainNetwork = when (networkName.trim().lowercase()) {
        "bitcoin", "bitcoin mainnet", "btc" -> BlockchainNetwork.BITCOIN
        "polygon", "polygon mainnet", "matic", "pol" -> BlockchainNetwork.POLYGON
        "ethereum", "ethereum mainnet", "eth" -> BlockchainNetwork.ETHEREUM
        else -> BlockchainNetwork.SOLANA
    }

    fun getCurrentNetwork(): BlockchainNetwork = currentNetwork

    /**
     * Builds, non-custodially signs via Turnkey SDK, and broadcasts a live transaction
     * to the target network's JSON-RPC / Esplora node. Never fabricates a mock tx hash.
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
