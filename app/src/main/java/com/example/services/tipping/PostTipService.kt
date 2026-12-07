package com.example.services.tipping

import com.example.core.data.CreatorWalletAddresses
import com.example.core.network.BlockchainNetwork
import com.example.core.network.RecordTipRequest
import com.example.core.network.SolanaTransferPlan
import com.example.features.wallet.data.AssetBalanceState
import com.example.features.wallet.data.AssetSyncStatus
import com.example.features.wallet.data.TokenStandard
import com.example.features.wallet.data.WalletAssetRegistry
import com.example.features.wallet.data.WalletTokenConfig
import java.math.BigDecimal
import java.math.BigInteger

data class EligiblePostTipAsset(
    val asset: WalletTokenConfig,
    val balanceState: AssetBalanceState,
    val decimals: Int,
    val rawBalance: BigInteger,
    val formattedBalance: String,
    val creatorReceivingAddress: String?,
    val isCreatorCompatible: Boolean,
    val incompatibilityReason: String?
)

data class PostTipQuote(
    val postId: String,
    val creatorUserId: String,
    val asset: WalletTokenConfig,
    val decimals: Int,
    val senderAddress: String,
    val recipientAddress: String,
    val availableRaw: BigInteger,
    val availableFormatted: String,
    val requestedAmountRaw: BigInteger,
    val requestedAmountFormatted: String,
    val estimatedFeeDisplay: String,
    val ataCreationNotice: String? = null,
    val solanaTransferPlan: SolanaTransferPlan? = null
)

/**
 * Multi-asset normal post tipping service.
 * Only lists enabled assets in WalletAssetRegistry with live spendable balance > 0,
 * checks creator receiving wallet compatibility for the exact chosen network (no auto-conversion),
 * signs via Turnkey, waits for on-chain confirmation, and persists confirmed tips to backend.
 */
class PostTipService(
    private val gateway: TippingGateway = DefaultTippingGateway
) {

    suspend fun loadEligibleAssetsForPost(
        creatorUserId: String,
        creatorWalletsOverride: CreatorWalletAddresses? = null
    ): Result<List<EligiblePostTipAsset>> = runCatching {
        val wallet = gateway.currentWalletState()
        check(wallet.isAuthenticated) {
            "Sign in to your JapX Wallet on the Wallet tab before tipping."
        }
        gateway.refreshBalances()
        val liveWallet = gateway.currentWalletState()
        val creatorWallets = creatorWalletsOverride
            ?: gateway.resolveCreatorWallets(creatorUserId)

        WalletAssetRegistry.allAssets.mapNotNull { asset ->
            if (!asset.isEnabled) return@mapNotNull null
            val state = liveWallet.assetState(asset.id) ?: return@mapNotNull null
            if (state.status != AssetSyncStatus.LOADED || state.isCachedFallback) return@mapNotNull null
            if (asset.id == WalletAssetRegistry.SOLANA_JAP.id && !state.isMintVerified) {
                return@mapNotNull null
            }
            if (state.rawBalance <= BigInteger.ZERO) return@mapNotNull null

            val decimals = state.decimals ?: asset.fixedDecimals ?: return@mapNotNull null
            val formatted = WalletAssetRegistry.formatTokenBalance(state.rawBalance, decimals)
            val creatorAddr = creatorWallets.addressFor(asset.network)
            val isValidAddr = DefaultTippingGateway.isValidAddressForNetwork(asset.network, creatorAddr)
            val reason = if (isValidAddr) {
                null
            } else {
                "Creator does not have a compatible ${asset.network.displayName} receiving address."
            }

            EligiblePostTipAsset(
                asset = asset,
                balanceState = state,
                decimals = decimals,
                rawBalance = state.rawBalance,
                formattedBalance = formatted,
                creatorReceivingAddress = creatorAddr?.takeIf { isValidAddr },
                isCreatorCompatible = isValidAddr,
                incompatibilityReason = reason
            )
        }
    }

    suspend fun preparePostTip(
        postId: String,
        creatorUserId: String,
        asset: WalletTokenConfig,
        amountInput: String,
        creatorWalletsOverride: CreatorWalletAddresses? = null
    ): Result<PostTipQuote> = runCatching {
        require(postId.isNotBlank()) { "Missing post identifier." }
        require(asset.isEnabled) {
            asset.statusNote ?: "${asset.symbol} is disabled on ${asset.network.displayName}."
        }
        val wallet = gateway.currentWalletState()
        check(wallet.isAuthenticated) {
            "Sign in to your JapX Wallet first."
        }
        val senderAddress = wallet.addressFor(asset.network)
            ?: error("Missing ${asset.network.displayName} account in your JapX Wallet.")

        val liveBalance = gateway.fetchFreshSpendableBalance(asset).getOrThrow()
        val decimals = liveBalance.decimals ?: asset.fixedDecimals
            ?: error("Unable to resolve decimals for ${asset.displayNetworkTitle}.")
        check(liveBalance.rawBalance > BigInteger.ZERO) {
            "Zero spendable balance for ${asset.displayNetworkTitle}."
        }

        val creatorWallets = creatorWalletsOverride
            ?: gateway.resolveCreatorWallets(creatorUserId)
        val recipientAddress = creatorWallets.addressFor(asset.network)
        require(!recipientAddress.isNullOrBlank() && DefaultTippingGateway.isValidAddressForNetwork(asset.network, recipientAddress)) {
            "Creator does not have a compatible ${asset.network.displayName} receiving address."
        }

        val rawAmount = WalletAssetRegistry.parseExactDecimalToRawUnits(amountInput, decimals)
            ?: error("Enter a valid ${asset.symbol} amount (up to $decimals decimals).")
        check(rawAmount <= liveBalance.rawBalance) {
            "Insufficient ${asset.displayNetworkTitle} balance (${WalletAssetRegistry.formatTokenBalance(liveBalance.rawBalance, decimals)} ${asset.symbol} available)."
        }

        var feeDisplay = when (asset.network) {
            BlockchainNetwork.BITCOIN -> "Dynamic Bitcoin miner fee (sat/vB)"
            BlockchainNetwork.ETHEREUM -> "Standard Ethereum EIP-1559 gas fee (ETH)"
            BlockchainNetwork.POLYGON -> "Standard Polygon EIP-1559 gas fee (POL)"
            BlockchainNetwork.SOLANA -> "~0.000005 SOL network fee"
        }
        var ataNotice: String? = null
        var solPlan: SolanaTransferPlan? = null

        if (asset.network == BlockchainNetwork.SOLANA && asset.standard != TokenStandard.NATIVE) {
            val mint = asset.contractAddress
                ?: error("Missing SPL mint for ${asset.displayNetworkTitle}.")
            val plan = gateway.prepareSolanaTokenTransferPlan(
                senderOwner = senderAddress,
                recipientOwner = recipientAddress,
                mintAddress = mint,
                rawAmount = rawAmount
            )
            check(plan.senderSolLamports >= plan.totalSolLamportsRequired) {
                val reqSol = WalletAssetRegistry.rawUnitsToDecimal(BigInteger.valueOf(plan.totalSolLamportsRequired), 9)
                    .stripTrailingZeros().toPlainString()
                "Insufficient SOL for Solana fee${if (plan.needsAtaCreation) " and recipient ATA rent" else ""} ($reqSol SOL required)."
            }
            val totalSol = WalletAssetRegistry.rawUnitsToDecimal(BigInteger.valueOf(plan.totalSolLamportsRequired), 9)
                .stripTrailingZeros().toPlainString()
            feeDisplay = "$totalSol SOL"
            if (plan.needsAtaCreation) {
                val rentSol = WalletAssetRegistry.rawUnitsToDecimal(BigInteger.valueOf(plan.ataCreationRentLamports), 9)
                    .stripTrailingZeros().toPlainString()
                ataNotice = "Includes ~$rentSol SOL refundable rent to create recipient's ${asset.symbol} token account (ATA)."
            }
            solPlan = plan
        }

        PostTipQuote(
            postId = postId.trim(),
            creatorUserId = creatorUserId.trim(),
            asset = asset,
            decimals = decimals,
            senderAddress = senderAddress,
            recipientAddress = recipientAddress,
            availableRaw = liveBalance.rawBalance,
            availableFormatted = WalletAssetRegistry.formatTokenBalance(liveBalance.rawBalance, decimals),
            requestedAmountRaw = rawAmount,
            requestedAmountFormatted = WalletAssetRegistry.formatTokenBalance(rawAmount, decimals),
            estimatedFeeDisplay = feeDisplay,
            ataCreationNotice = ataNotice,
            solanaTransferPlan = solPlan
        )
    }

    suspend fun sendPostTip(
        postId: String,
        creatorUserId: String,
        asset: WalletTokenConfig,
        amountInput: String,
        creatorWalletsOverride: CreatorWalletAddresses? = null
    ): Result<TipExecutionResult> = runCatching {
        val quote = preparePostTip(
            postId = postId,
            creatorUserId = creatorUserId,
            asset = asset,
            amountInput = amountInput,
            creatorWalletsOverride = creatorWalletsOverride
        ).getOrThrow()

        val confirmed = gateway.sendAssetTransferExact(
            asset = quote.asset,
            toAddress = quote.recipientAddress,
            rawAmount = quote.requestedAmountRaw
        ).getOrThrow()

        val backendResp = gateway.recordPostTip(
            postId = quote.postId,
            request = RecordTipRequest(
                creatorUserId = quote.creatorUserId,
                recipientAddress = quote.recipientAddress,
                senderAddress = quote.senderAddress,
                assetId = quote.asset.id,
                assetSymbol = quote.asset.symbol,
                network = quote.asset.network.displayName,
                mintOrContractAddress = quote.asset.contractAddress,
                amountRaw = quote.requestedAmountRaw.toString(),
                decimals = quote.decimals,
                transactionSignature = confirmed.signatureOrHash,
                idempotencyKey = "post:${quote.postId}:${confirmed.signatureOrHash}"
            )
        )

        TipExecutionResult(
            transactionSignature = confirmed.signatureOrHash,
            status = TipExecutionStatus.CONFIRMED,
            network = quote.asset.network,
            assetId = quote.asset.id,
            assetSymbol = quote.asset.symbol,
            mintOrContractAddress = quote.asset.contractAddress,
            rawAmount = quote.requestedAmountRaw,
            decimals = quote.decimals,
            formattedAmount = quote.requestedAmountFormatted,
            creatorUserId = quote.creatorUserId,
            recipientAddress = quote.recipientAddress,
            explorerUrl = quote.asset.network.explorerUrl(confirmed.signatureOrHash),
            backendRecord = backendResp.getOrNull(),
            backendSyncWarning = backendResp.exceptionOrNull()?.localizedMessage
        )
    }
}
