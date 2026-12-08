package com.example.services.wallet

import com.example.core.network.BlockchainNetwork
import com.example.core.network.RawTransactionBuilder
import com.example.features.wallet.data.AssetBalanceState
import com.example.features.wallet.data.ConfirmedTransferResult
import com.example.features.wallet.data.TurnkeyWalletManager
import com.example.features.wallet.data.WalletAssetRegistry
import com.example.features.wallet.data.WalletTokenConfig
import com.example.services.tipping.PostTipService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.math.BigDecimal
import java.math.BigInteger

class WalletService {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val postTipService: PostTipService = PostTipService()

    val solJapBalance: StateFlow<Double> = TurnkeyWalletManager.uiState
        .map { state ->
            state.assetState(WalletAssetRegistry.SOLANA_JAP.id)?.numericBalance ?: state.solJapBalance
        }
        .stateIn(serviceScope, SharingStarted.Eagerly, 0.0)

    val ethJapBalance: StateFlow<Double> = TurnkeyWalletManager.uiState
        .map { state ->
            state.assetState(WalletAssetRegistry.ETHEREUM_JAP.id)?.numericBalance ?: state.ethJapBalance
        }
        .stateIn(serviceScope, SharingStarted.Eagerly, 0.0)

    // Real spendable JAP balance across enabled chains (never reads USD portfolio balance)
    val balance: StateFlow<Double> = TurnkeyWalletManager.uiState
        .map { state ->
            val solJap = state.assetState(WalletAssetRegistry.SOLANA_JAP.id)?.numericBalance ?: state.solJapBalance
            val ethJap = state.assetState(WalletAssetRegistry.ETHEREUM_JAP.id)?.numericBalance ?: state.ethJapBalance
            solJap + ethJap
        }
        .stateIn(serviceScope, SharingStarted.Eagerly, 0.0)

    fun spendableBalanceForAsset(assetId: String): Double {
        val state = TurnkeyWalletManager.uiState.value
        return when (assetId) {
            WalletAssetRegistry.SOLANA_JAP.id ->
                state.assetState(WalletAssetRegistry.SOLANA_JAP.id)?.numericBalance ?: state.solJapBalance
            WalletAssetRegistry.ETHEREUM_JAP.id ->
                state.assetState(WalletAssetRegistry.ETHEREUM_JAP.id)?.numericBalance ?: state.ethJapBalance
            else -> state.assetState(assetId)?.numericBalance ?: 0.0
        }
    }

    suspend fun fetchFreshJapBalance(
        asset: WalletTokenConfig = WalletAssetRegistry.SOLANA_JAP
    ): Result<AssetBalanceState> = TurnkeyWalletManager.fetchFreshSpendableBalance(asset)

    suspend fun sendJapPaymentExact(
        recipientAddress: String,
        rawAmount: BigInteger,
        asset: WalletTokenConfig = WalletAssetRegistry.SOLANA_JAP
    ): Result<ConfirmedTransferResult> = TurnkeyWalletManager.sendAssetTransferExact(
        asset = asset,
        toAddress = recipientAddress,
        rawAmount = rawAmount,
        waitForConfirmation = true
    )

    suspend fun sendTip(
        creatorAddress: String,
        amount: Double,
        asset: WalletTokenConfig = WalletAssetRegistry.SOLANA_JAP
    ): Boolean {
        val state = TurnkeyWalletManager.uiState.value
        val decimals = state.assetState(asset.id)?.decimals ?: asset.fixedDecimals ?: 6
        val raw = RawTransactionBuilder.decimalToRawUnits(BigDecimal.valueOf(amount), decimals)
        return TurnkeyWalletManager.sendAssetTransferExact(
            asset = asset,
            toAddress = creatorAddress,
            rawAmount = raw,
            waitForConfirmation = true
        ).isSuccess
    }
}
