package com.example.services.wallet

import com.example.core.network.BlockchainNetwork
import com.example.core.network.RawTransactionBuilder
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

class WalletService {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val postTipService: PostTipService = PostTipService()

    val balance: StateFlow<Double> = TurnkeyWalletManager.uiState
        .map { it.totalUsdBalance }
        .stateIn(serviceScope, SharingStarted.Eagerly, 0.0)

    suspend fun sendTip(
        creatorAddress: String,
        amount: Double,
        asset: WalletTokenConfig = WalletAssetRegistry.SOLANA_JAP
    ): Boolean {
        val state = TurnkeyWalletManager.uiState.value
        val decimals = state.assetState(asset.id)?.decimals ?: asset.fixedDecimals ?: 9
        val raw = RawTransactionBuilder.decimalToRawUnits(BigDecimal.valueOf(amount), decimals)
        return TurnkeyWalletManager.sendAssetTransferExact(
            asset = asset,
            toAddress = creatorAddress,
            rawAmount = raw,
            waitForConfirmation = true
        ).isSuccess
    }
}
