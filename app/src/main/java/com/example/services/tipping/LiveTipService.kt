package com.example.services.tipping

import com.example.core.network.BlockchainNetwork
import com.example.core.network.RawTransactionBuilder
import com.example.core.network.RecordTipRequest
import com.example.core.network.SolanaMintInfo
import com.example.core.network.SolanaTransferPlan
import com.example.features.wallet.data.WalletAssetRegistry
import com.example.features.wallet.data.WalletTokenConfig
import java.math.BigDecimal
import java.math.BigInteger

data class LiveTipQuote(
    val liveId: String,
    val creatorUserId: String,
    val creatorSolanaAddress: String,
    val viewerSolanaAddress: String,
    val mintInfo: SolanaMintInfo,
    val transferPlan: SolanaTransferPlan,
    val availableJapRaw: BigInteger,
    val availableJapFormatted: String,
    val requestedAmountRaw: BigInteger,
    val requestedAmountFormatted: String,
    val estimatedNetworkFeeSol: BigDecimal,
    val ataCreationRentSol: BigDecimal,
    val totalSolFeeRequired: BigDecimal,
    val hasSufficientSolForFees: Boolean
)

/**
 * Livestream tipping service hard-restricted exclusively to official Solana $JAP
 * (mint: DRioahjnWPTukdnxzrEqSZGSSrAgi3Vgr7C1rc4TSjTz) via the viewer's Turnkey Solana wallet.
 * Rejects Ethereum JAP, Polygon JAP, SOL, USDT, USDC, BTC, or arbitrary mint addresses.
 */
class LiveTipService(
    private val gateway: TippingGateway = DefaultTippingGateway
) {

    fun validateAllowedAsset(
        asset: WalletTokenConfig,
        requestedMintAddress: String? = asset.contractAddress
    ) {
        require(asset.id == WalletAssetRegistry.SOLANA_JAP.id) {
            "Livestream tipping accepts Solana JAP only (rejected asset: ${asset.id})."
        }
        require(asset.network == BlockchainNetwork.SOLANA && asset.chainId == WalletAssetRegistry.SOLANA_CHAIN_ID) {
            "Livestream tipping is restricted to Solana Mainnet, not ${asset.network.displayName}."
        }
        require(asset.symbol.equals("JAP", ignoreCase = true)) {
            "Livestream tipping accepts JAP only, not ${asset.symbol}."
        }
        val cleanMint = requestedMintAddress?.trim().orEmpty()
        require(cleanMint == WalletAssetRegistry.SOLANA_JAP_MINT) {
            "Unauthorized mint address for livestream tipping: $cleanMint"
        }
    }

    suspend fun loadViewerLiveJapState(): Result<Pair<SolanaMintInfo, BigInteger>> = runCatching {
        val wallet = gateway.currentWalletState()
        check(wallet.isAuthenticated && !wallet.solanaAddress.isNullOrBlank()) {
            "Sign in to your JapX Wallet on the Wallet tab before tipping."
        }
        val mintInfo = gateway.verifySolanaMint(WalletAssetRegistry.SOLANA_JAP_MINT)
        check(mintInfo.isVerified) {
            mintInfo.verificationError ?: "Official Solana JAP mint is unavailable or unverified."
        }
        val liveState = gateway.fetchFreshSpendableBalance(WalletAssetRegistry.SOLANA_JAP).getOrThrow()
        mintInfo to liveState.rawBalance
    }

    suspend fun prepareLiveTip(
        liveId: String,
        creatorUserId: String,
        creatorSolanaAddress: String?,
        amountInput: String,
        selectedAsset: WalletTokenConfig = WalletAssetRegistry.SOLANA_JAP,
        requestedMintAddress: String? = selectedAsset.contractAddress
    ): Result<LiveTipQuote> = runCatching {
        validateAllowedAsset(selectedAsset, requestedMintAddress)
        require(liveId.isNotBlank()) { "Missing livestream identifier." }
        val wallet = gateway.currentWalletState()
        val viewerSolana = wallet.solanaAddress?.takeIf { it.isNotBlank() }
            ?: error("Sign in to your JapX Wallet first to unlock your Solana account.")
        check(wallet.isAuthenticated) { "Sign in to your JapX Wallet first." }

        val resolvedCreatorWallet = creatorSolanaAddress?.trim()?.takeIf { it.isNotEmpty() }
            ?: gateway.resolveCreatorWallets(creatorUserId).solanaAddress?.trim()
        require(!resolvedCreatorWallet.isNullOrBlank() && RawTransactionBuilder.isValidSolanaAddress(resolvedCreatorWallet)) {
            "Creator does not have a verified Solana receiving wallet address."
        }

        val liveBalanceState = gateway.fetchFreshSpendableBalance(WalletAssetRegistry.SOLANA_JAP).getOrThrow()
        val mintInfo = gateway.verifySolanaMint(WalletAssetRegistry.SOLANA_JAP_MINT)
        check(mintInfo.isVerified) {
            mintInfo.verificationError ?: "Solana JAP mint failed on-chain verification."
        }

        val rawAmount = WalletAssetRegistry.parseExactDecimalToRawUnits(amountInput, mintInfo.decimals)
            ?: error("Enter a valid JAP amount (up to ${mintInfo.decimals} decimal places).")
        check(liveBalanceState.rawBalance > BigInteger.ZERO && rawAmount <= liveBalanceState.rawBalance) {
            "Insufficient Solana JAP balance (${WalletAssetRegistry.formatTokenBalance(liveBalanceState.rawBalance, mintInfo.decimals)} JAP available)."
        }

        val plan = gateway.prepareSolanaTokenTransferPlan(
            senderOwner = viewerSolana,
            recipientOwner = resolvedCreatorWallet,
            mintAddress = WalletAssetRegistry.SOLANA_JAP_MINT,
            rawAmount = rawAmount
        )

        val feeSol = WalletAssetRegistry.rawUnitsToDecimal(BigInteger.valueOf(plan.estimatedNetworkFeeLamports), 9)
        val rentSol = WalletAssetRegistry.rawUnitsToDecimal(BigInteger.valueOf(plan.ataCreationRentLamports), 9)
        val totalSol = WalletAssetRegistry.rawUnitsToDecimal(BigInteger.valueOf(plan.totalSolLamportsRequired), 9)
        val hasEnoughSol = plan.senderSolLamports >= plan.totalSolLamportsRequired
        check(hasEnoughSol) {
            "Insufficient SOL for Solana transaction fee${if (plan.needsAtaCreation) " and recipient ATA rent" else ""} (${totalSol.stripTrailingZeros().toPlainString()} SOL required)."
        }

        LiveTipQuote(
            liveId = liveId.trim(),
            creatorUserId = creatorUserId.trim(),
            creatorSolanaAddress = resolvedCreatorWallet,
            viewerSolanaAddress = viewerSolana,
            mintInfo = mintInfo,
            transferPlan = plan,
            availableJapRaw = plan.senderTokenRawBalance,
            availableJapFormatted = WalletAssetRegistry.formatTokenBalance(plan.senderTokenRawBalance, mintInfo.decimals),
            requestedAmountRaw = rawAmount,
            requestedAmountFormatted = WalletAssetRegistry.formatTokenBalance(rawAmount, mintInfo.decimals),
            estimatedNetworkFeeSol = feeSol,
            ataCreationRentSol = rentSol,
            totalSolFeeRequired = totalSol,
            hasSufficientSolForFees = hasEnoughSol
        )
    }

    suspend fun sendLiveTip(
        liveId: String,
        creatorUserId: String,
        creatorSolanaAddress: String?,
        amountInput: String,
        selectedAsset: WalletTokenConfig = WalletAssetRegistry.SOLANA_JAP,
        requestedMintAddress: String? = selectedAsset.contractAddress
    ): Result<TipExecutionResult> = runCatching {
        val quote = prepareLiveTip(
            liveId = liveId,
            creatorUserId = creatorUserId,
            creatorSolanaAddress = creatorSolanaAddress,
            amountInput = amountInput,
            selectedAsset = selectedAsset,
            requestedMintAddress = requestedMintAddress
        ).getOrThrow()

        val confirmed = gateway.sendAssetTransferExact(
            asset = WalletAssetRegistry.SOLANA_JAP,
            toAddress = quote.creatorSolanaAddress,
            rawAmount = quote.requestedAmountRaw
        ).getOrThrow()

        check(
            confirmed.confirmationStatus.equals("confirmed", ignoreCase = true) ||
                confirmed.confirmationStatus.equals("finalized", ignoreCase = true)
        ) {
            "Solana JAP tip was not confirmed on-chain (${confirmed.confirmationStatus})."
        }

        val backendResp = gateway.recordLivestreamTip(
            liveId = quote.liveId,
            request = RecordTipRequest(
                creatorUserId = quote.creatorUserId,
                recipientAddress = quote.creatorSolanaAddress,
                senderAddress = quote.viewerSolanaAddress,
                assetId = WalletAssetRegistry.SOLANA_JAP.id,
                assetSymbol = "JAP",
                network = BlockchainNetwork.SOLANA.displayName,
                mintOrContractAddress = WalletAssetRegistry.SOLANA_JAP_MINT,
                amountRaw = quote.requestedAmountRaw.toString(),
                decimals = quote.mintInfo.decimals,
                transactionSignature = confirmed.signatureOrHash,
                idempotencyKey = "live:${quote.liveId}:${confirmed.signatureOrHash}"
            )
        )

        TipExecutionResult(
            transactionSignature = confirmed.signatureOrHash,
            status = TipExecutionStatus.CONFIRMED,
            network = BlockchainNetwork.SOLANA,
            assetId = WalletAssetRegistry.SOLANA_JAP.id,
            assetSymbol = "JAP",
            mintOrContractAddress = WalletAssetRegistry.SOLANA_JAP_MINT,
            rawAmount = quote.requestedAmountRaw,
            decimals = quote.mintInfo.decimals,
            formattedAmount = quote.requestedAmountFormatted,
            creatorUserId = quote.creatorUserId,
            recipientAddress = quote.creatorSolanaAddress,
            explorerUrl = BlockchainNetwork.SOLANA.explorerUrl(confirmed.signatureOrHash),
            backendRecord = backendResp.getOrNull(),
            backendSyncWarning = backendResp.exceptionOrNull()?.localizedMessage
        )
    }
}
