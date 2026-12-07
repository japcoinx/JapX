package com.example.services.tipping

import com.example.core.data.CreatorWalletAddresses
import com.example.core.data.SocialProfileRepository
import com.example.core.network.BlockchainNetwork
import com.example.core.network.BlockchainRpcClient
import com.example.core.network.JapXCloudApiClient
import com.example.core.network.JapXCloudSessionStore
import com.example.core.network.RawTransactionBuilder
import com.example.core.network.RecordTipRequest
import com.example.core.network.SolanaMintInfo
import com.example.core.network.SolanaTransferPlan
import com.example.core.network.TipTransactionDto
import com.example.features.wallet.data.AssetBalanceState
import com.example.features.wallet.data.ConfirmedTransferResult
import com.example.features.wallet.data.TurnkeyWalletManager
import com.example.features.wallet.data.WalletAssetRegistry
import com.example.features.wallet.data.WalletTokenConfig
import com.example.features.wallet.data.WalletUiState
import java.math.BigInteger

enum class TipExecutionStatus {
    PENDING,
    SIGNING,
    CONFIRMING,
    CONFIRMED,
    FAILED
}

data class TipExecutionResult(
    val transactionSignature: String,
    val status: TipExecutionStatus,
    val network: BlockchainNetwork,
    val assetId: String,
    val assetSymbol: String,
    val mintOrContractAddress: String?,
    val rawAmount: BigInteger,
    val decimals: Int,
    val formattedAmount: String,
    val creatorUserId: String,
    val recipientAddress: String,
    val explorerUrl: String,
    val backendRecord: TipTransactionDto? = null,
    val backendSyncWarning: String? = null
)

interface TippingGateway {
    fun currentWalletState(): WalletUiState
    suspend fun refreshBalances()
    suspend fun fetchFreshSpendableBalance(asset: WalletTokenConfig): Result<AssetBalanceState>
    suspend fun verifySolanaMint(mintAddress: String): SolanaMintInfo
    suspend fun prepareSolanaTokenTransferPlan(
        senderOwner: String,
        recipientOwner: String,
        mintAddress: String,
        rawAmount: BigInteger? = null
    ): SolanaTransferPlan
    suspend fun resolveCreatorWallets(
        creatorUserIdOrHandle: String,
        fallbackSolanaAddress: String? = null
    ): CreatorWalletAddresses
    suspend fun sendAssetTransferExact(
        asset: WalletTokenConfig,
        toAddress: String,
        rawAmount: BigInteger
    ): Result<ConfirmedTransferResult>
    suspend fun recordLivestreamTip(liveId: String, request: RecordTipRequest): Result<TipTransactionDto>
    suspend fun recordPostTip(postId: String, request: RecordTipRequest): Result<TipTransactionDto>
}

object DefaultTippingGateway : TippingGateway {

    override fun currentWalletState(): WalletUiState = TurnkeyWalletManager.uiState.value

    override suspend fun refreshBalances() {
        TurnkeyWalletManager.refreshBalancesAndHistory()
    }

    override suspend fun fetchFreshSpendableBalance(asset: WalletTokenConfig): Result<AssetBalanceState> =
        TurnkeyWalletManager.fetchFreshSpendableBalance(asset)

    override suspend fun verifySolanaMint(mintAddress: String): SolanaMintInfo =
        BlockchainRpcClient.verifySolanaMint(mintAddress)

    override suspend fun prepareSolanaTokenTransferPlan(
        senderOwner: String,
        recipientOwner: String,
        mintAddress: String,
        rawAmount: BigInteger?
    ): SolanaTransferPlan = BlockchainRpcClient.prepareSolanaTokenTransferPlan(
        senderOwner = senderOwner,
        recipientOwner = recipientOwner,
        mintAddress = mintAddress,
        rawAmount = rawAmount
    )

    override suspend fun resolveCreatorWallets(
        creatorUserIdOrHandle: String,
        fallbackSolanaAddress: String?
    ): CreatorWalletAddresses = SocialProfileRepository.resolveCreatorWallets(
        userIdOrHandle = creatorUserIdOrHandle,
        fallbackSolanaAddress = fallbackSolanaAddress
    )

    override suspend fun sendAssetTransferExact(
        asset: WalletTokenConfig,
        toAddress: String,
        rawAmount: BigInteger
    ): Result<ConfirmedTransferResult> {
        return if (asset.id == WalletAssetRegistry.SOLANA_JAP.id) {
            TurnkeyWalletManager.sendSolanaTokenTransferExact(
                toAddress = toAddress,
                mintAddress = WalletAssetRegistry.SOLANA_JAP_MINT,
                rawAmount = rawAmount,
                waitForConfirmation = true
            )
        } else {
            TurnkeyWalletManager.sendAssetTransferExact(
                asset = asset,
                toAddress = toAddress,
                rawAmount = rawAmount,
                waitForConfirmation = true
            )
        }
    }

    override suspend fun recordLivestreamTip(
        liveId: String,
        request: RecordTipRequest
    ): Result<TipTransactionDto> = runCatching {
        check(JapXCloudSessionStore.isCloudConfigured() && JapXCloudSessionStore.isSignedIn()) {
            "Cloud session not active; tip confirmed on-chain."
        }
        val resp = JapXCloudApiClient.api().recordLivestreamTip(liveId, request)
        JapXCloudApiClient.unwrap(resp, "Record livestream tip")
    }

    override suspend fun recordPostTip(
        postId: String,
        request: RecordTipRequest
    ): Result<TipTransactionDto> = runCatching {
        check(JapXCloudSessionStore.isCloudConfigured() && JapXCloudSessionStore.isSignedIn()) {
            "Cloud session not active; tip confirmed on-chain."
        }
        val resp = JapXCloudApiClient.api().recordPostTip(postId, request)
        JapXCloudApiClient.unwrap(resp, "Record post tip")
    }

    fun isValidAddressForNetwork(network: BlockchainNetwork, address: String?): Boolean {
        val trimmed = address?.trim().orEmpty()
        if (trimmed.isEmpty()) return false
        return when (network) {
            BlockchainNetwork.BITCOIN -> RawTransactionBuilder.isValidBitcoinAddress(trimmed)
            BlockchainNetwork.SOLANA -> RawTransactionBuilder.isValidSolanaAddress(trimmed)
            BlockchainNetwork.ETHEREUM,
            BlockchainNetwork.POLYGON -> RawTransactionBuilder.isValidEvmAddress(trimmed)
        }
    }
}
