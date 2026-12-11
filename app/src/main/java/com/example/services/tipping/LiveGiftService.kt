package com.example.services.tipping

import com.example.core.data.SocialProfileRepository
import com.example.core.network.BlockchainNetwork
import com.example.core.network.ConfirmLiveGiftRequest
import com.example.core.network.ConfirmLiveGiftResponseDto
import com.example.core.network.CreateLiveGiftIntentRequest
import com.example.core.network.JapXCloudApiClient
import com.example.core.network.JapXCloudSessionStore
import com.example.core.network.LiveGiftIntentResponseDto
import com.example.core.network.RawTransactionBuilder
import com.example.core.network.SolanaMintInfo
import com.example.core.network.SolanaTransferPlan
import com.example.features.livestream.gifts.GiftTransactionStatus
import com.example.features.livestream.gifts.LiveGiftCatalogItem
import com.example.features.livestream.gifts.LiveGiftDisplayEvent
import com.example.features.livestream.gifts.LiveGiftStore
import com.example.features.livestream.gifts.LiveGiftTransactionRecord
import com.example.features.wallet.data.WalletAssetRegistry
import com.example.features.wallet.data.WalletTokenConfig
import java.math.BigDecimal
import java.math.BigInteger
import java.util.Locale
import java.util.UUID

const val SELF_GIFT_NOT_ALLOWED_CODE = "SELF_GIFT_NOT_ALLOWED"

class SelfGiftNotAllowedException(
    message: String = "You cannot send a Live Gift to yourself or your own linked wallet."
) : IllegalStateException(
    if (message.contains(SELF_GIFT_NOT_ALLOWED_CODE, ignoreCase = true)) {
        message
    } else {
        "$SELF_GIFT_NOT_ALLOWED_CODE: $message"
    }
)

data class LiveGiftQuote(
    val liveId: String,
    val gift: LiveGiftCatalogItem,
    val quantity: Int,
    val totalPriceJap: Long,
    val creatorUserId: String,
    val creatorDisplayName: String,
    val creatorSolanaAddress: String,
    val senderUserId: String,
    val senderDisplayName: String,
    val senderSolanaAddress: String,
    val mintInfo: SolanaMintInfo,
    val transferPlan: SolanaTransferPlan,
    val availableJapRaw: BigInteger,
    val availableJapFormatted: String,
    val totalJapRaw: BigInteger,
    val estimatedNetworkFeeSol: BigDecimal,
    val ataCreationRentSol: BigDecimal,
    val totalSolFeeRequired: BigDecimal,
    val battleId: String? = null
)

data class LiveGiftExecutionResult(
    val transaction: LiveGiftTransactionRecord,
    val displayEvent: LiveGiftDisplayEvent,
    val explorerUrl: String,
    val backendSyncWarning: String? = null
)

/**
 * Payment & verification orchestrator for JapX Live Gifts.
 * Hard-restricted exclusively to verified Solana $JAP (mint DRioahjnWPTukdnxzrEqSZGSSrAgi3Vgr7C1rc4TSjTz)
 * using the user's non-custodial Turnkey embedded Solana wallet.
 * Never auto-charges; requires explicit user confirmation of LiveGiftQuote before signing.
 * Enforces self-gift prevention across account aliases and linked wallets before signing or settlement.
 */
class LiveGiftService(
    private val gateway: TippingGateway = DefaultTippingGateway,
    private val authenticatedAliasesProvider: () -> Set<String> = { defaultAuthenticatedAliases() },
    private val boundWalletsProvider: () -> Set<String> = { defaultBoundWallets(gateway) },
    private val isCloudActiveProvider: () -> Boolean = {
        JapXCloudSessionStore.isCloudConfigured() && JapXCloudSessionStore.isSignedIn()
    },
    private val cloudIntentCreator: suspend (String, CreateLiveGiftIntentRequest) -> LiveGiftIntentResponseDto =
        { liveId, body ->
            val resp = JapXCloudApiClient.api().createLiveGiftIntent(liveId = liveId, body = body)
            JapXCloudApiClient.unwrap(resp, "Create live gift intent")
        },
    private val cloudGiftConfirmer: suspend (String, ConfirmLiveGiftRequest) -> ConfirmLiveGiftResponseDto =
        { liveId, body ->
            val resp = JapXCloudApiClient.api().confirmLiveGift(liveId = liveId, body = body)
            JapXCloudApiClient.unwrap(resp, "Confirm live gift")
        }
) {

    fun enforceSolanaJapOnly(
        asset: WalletTokenConfig,
        requestedMintAddress: String? = asset.contractAddress
    ) {
        require(asset.id == WalletAssetRegistry.SOLANA_JAP.id) {
            "Livestream gifts accept Solana \$JAP only (rejected: ${asset.id})."
        }
        require(asset.network == BlockchainNetwork.SOLANA && asset.chainId == WalletAssetRegistry.SOLANA_CHAIN_ID) {
            "Livestream gifts require Solana Mainnet, not ${asset.network.displayName}."
        }
        require(asset.symbol.equals("JAP", ignoreCase = true)) {
            "Livestream gifts accept JAP only, not ${asset.symbol}."
        }
        val cleanMint = requestedMintAddress?.trim().orEmpty()
        require(cleanMint == WalletAssetRegistry.SOLANA_JAP_MINT) {
            "Unauthorized mint address for livestream gifts: $cleanMint"
        }
    }

    fun isSelfGiftTarget(
        creatorUserId: String,
        creatorSolanaAddress: String?,
        senderUserId: String = "",
        senderSolanaAddress: String? = gateway.currentWalletState().solanaAddress
    ): Boolean {
        val creatorAliases = expandIdentityAliases(creatorUserId)
        val senderAliases = expandIdentityAliases(senderUserId) + authenticatedAliasesProvider()
        if (creatorAliases.any { it in senderAliases }) {
            return true
        }
        val cleanCreatorWallet = creatorSolanaAddress?.trim().orEmpty()
        if (cleanCreatorWallet.isNotEmpty()) {
            val cleanSenderWallet = senderSolanaAddress?.trim().orEmpty()
            if (cleanSenderWallet == cleanCreatorWallet) {
                return true
            }
            if (cleanCreatorWallet in boundWalletsProvider()) {
                return true
            }
        }
        return false
    }

    fun validateNotSelfGift(
        creatorUserId: String,
        creatorSolanaAddress: String?,
        senderUserId: String,
        senderSolanaAddress: String?
    ) {
        val creatorAliases = expandIdentityAliases(creatorUserId)
        val senderAliases = expandIdentityAliases(senderUserId) + authenticatedAliasesProvider()
        if (creatorAliases.any { it in senderAliases }) {
            throw SelfGiftNotAllowedException(
                "You cannot send a Live Gift to your own JapX creator account."
            )
        }
        val cleanCreatorWallet = creatorSolanaAddress?.trim().orEmpty()
        val cleanSenderWallet = senderSolanaAddress?.trim().orEmpty()
        if (cleanCreatorWallet.isNotEmpty() && cleanSenderWallet == cleanCreatorWallet) {
            throw SelfGiftNotAllowedException(
                "You cannot send a Live Gift when your sending Solana wallet matches the recipient creator wallet."
            )
        }
        if (cleanCreatorWallet.isNotEmpty() && cleanCreatorWallet in boundWalletsProvider()) {
            throw SelfGiftNotAllowedException(
                "You cannot send a Live Gift to a Solana wallet linked to your own JapX account or JAP ID."
            )
        }
    }

    suspend fun prepareGiftPurchase(
        liveId: String,
        gift: LiveGiftCatalogItem,
        quantity: Int,
        creatorUserId: String,
        creatorDisplayName: String,
        creatorSolanaAddress: String?,
        senderUserId: String,
        senderDisplayName: String,
        selectedAsset: WalletTokenConfig = WalletAssetRegistry.SOLANA_JAP,
        requestedMintAddress: String? = selectedAsset.contractAddress,
        battleId: String? = null
    ): Result<LiveGiftQuote> = runCatching {
        enforceSolanaJapOnly(selectedAsset, requestedMintAddress)
        require(liveId.isNotBlank()) { "Missing livestream identifier." }
        require(gift.enabled) { "${gift.name} is currently disabled." }
        require(quantity in 1..100) { "Gift quantity must be between 1 and 100." }

        val wallet = gateway.currentWalletState()
        check(wallet.isAuthenticated) { "Sign in to your JapX Wallet on the Wallet tab before gifting." }
        val senderSolana = wallet.solanaAddress?.takeIf { it.isNotBlank() }
            ?: error("No Solana account found in your JapX Wallet.")

        val resolvedCreatorWallet = creatorSolanaAddress?.trim()?.takeIf { it.isNotEmpty() }
            ?: gateway.resolveCreatorWallets(creatorUserId).solanaAddress?.trim()
        require(!resolvedCreatorWallet.isNullOrBlank() && RawTransactionBuilder.isValidSolanaAddress(resolvedCreatorWallet)) {
            "Creator does not have a verified Solana receiving wallet address."
        }

        // Enforce self-gift prevention BEFORE quote approval or Turnkey signing
        validateNotSelfGift(
            creatorUserId = creatorUserId,
            creatorSolanaAddress = resolvedCreatorWallet,
            senderUserId = senderUserId,
            senderSolanaAddress = senderSolana
        )

        val liveBalance = gateway.fetchFreshSpendableBalance(WalletAssetRegistry.SOLANA_JAP).getOrThrow()
        val mintInfo = gateway.verifySolanaMint(WalletAssetRegistry.SOLANA_JAP_MINT)
        check(mintInfo.isVerified) {
            mintInfo.verificationError ?: "Official Solana \$JAP mint failed on-chain verification."
        }

        // Convert whole JAP gift price * quantity into exact smallest token units using verified mint decimals
        val totalJapRaw = gift.rawCostUnits(quantity = quantity, verifiedDecimals = mintInfo.decimals)
        val totalPriceJap = gift.priceJap * quantity.toLong()
        val formattedAvailable = WalletAssetRegistry.formatTokenBalance(liveBalance.rawBalance, mintInfo.decimals)

        check(liveBalance.rawBalance >= totalJapRaw && liveBalance.rawBalance > BigInteger.ZERO) {
            "Insufficient Solana \$JAP balance: need %,d JAP, you have %s JAP."
                .format(totalPriceJap, formattedAvailable)
        }

        val plan = gateway.prepareSolanaTokenTransferPlan(
            senderOwner = senderSolana,
            recipientOwner = resolvedCreatorWallet,
            mintAddress = WalletAssetRegistry.SOLANA_JAP_MINT,
            rawAmount = totalJapRaw
        )

        val feeSol = WalletAssetRegistry.rawUnitsToDecimal(BigInteger.valueOf(plan.estimatedNetworkFeeLamports), 9)
        val rentSol = WalletAssetRegistry.rawUnitsToDecimal(BigInteger.valueOf(plan.ataCreationRentLamports), 9)
        val totalSol = WalletAssetRegistry.rawUnitsToDecimal(BigInteger.valueOf(plan.totalSolLamportsRequired), 9)
        check(plan.senderSolLamports >= plan.totalSolLamportsRequired) {
            "Insufficient SOL for Solana transaction fee${if (plan.needsAtaCreation) " and creator ATA rent" else ""} (${totalSol.stripTrailingZeros().toPlainString()} SOL required)."
        }

        LiveGiftQuote(
            liveId = liveId.trim(),
            gift = gift,
            quantity = quantity,
            totalPriceJap = totalPriceJap,
            creatorUserId = creatorUserId.trim(),
            creatorDisplayName = creatorDisplayName.trim().ifBlank { creatorUserId.trim() },
            creatorSolanaAddress = resolvedCreatorWallet,
            senderUserId = senderUserId.trim(),
            senderDisplayName = senderDisplayName.trim().ifBlank { senderUserId.trim() },
            senderSolanaAddress = senderSolana,
            mintInfo = mintInfo,
            transferPlan = plan,
            availableJapRaw = plan.senderTokenRawBalance,
            availableJapFormatted = formattedAvailable,
            totalJapRaw = totalJapRaw,
            estimatedNetworkFeeSol = feeSol,
            ataCreationRentSol = rentSol,
            totalSolFeeRequired = totalSol,
            battleId = battleId
        )
    }

    suspend fun confirmAndSendGift(
        quote: LiveGiftQuote,
        userConfirmedExplicitly: Boolean
    ): Result<LiveGiftExecutionResult> = runCatching {
        require(userConfirmedExplicitly) {
            "Explicit user confirmation is required before signing a Solana \$JAP gift transfer."
        }
        enforceSolanaJapOnly(WalletAssetRegistry.SOLANA_JAP, quote.mintInfo.mintAddress)
        validateNotSelfGift(
            creatorUserId = quote.creatorUserId,
            creatorSolanaAddress = quote.creatorSolanaAddress,
            senderUserId = quote.senderUserId,
            senderSolanaAddress = quote.senderSolanaAddress
        )

        val idempotencyKey = "gift:${quote.liveId}:${quote.gift.giftId}:${UUID.randomUUID()}"
        var pendingIntentId: String? = null

        // Step 1: Register PENDING intent on backend when cloud session is active.
        // Authoritative backend 4xx/SELF_GIFT_NOT_ALLOWED rejections MUST abort BEFORE Turnkey wallet signing!
        if (isCloudActiveProvider()) {
            val intentResult = runCatching {
                cloudIntentCreator(
                    quote.liveId,
                    CreateLiveGiftIntentRequest(
                        giftId = quote.gift.giftId,
                        quantity = quote.quantity,
                        creatorUserId = quote.creatorUserId,
                        creatorDisplayName = quote.creatorDisplayName,
                        senderDisplayName = quote.senderDisplayName,
                        senderSolanaAddress = quote.senderSolanaAddress,
                        recipientSolanaAddress = quote.creatorSolanaAddress,
                        assetId = WalletAssetRegistry.SOLANA_JAP.id,
                        assetSymbol = "JAP",
                        network = BlockchainNetwork.SOLANA.displayName,
                        mintOrContractAddress = WalletAssetRegistry.SOLANA_JAP_MINT,
                        idempotencyKey = idempotencyKey,
                        battleId = quote.battleId
                    )
                )
            }
            intentResult.onSuccess { unwrapped ->
                pendingIntentId = unwrapped.intent.id
            }.onFailure { err ->
                if (isSelfGiftRejection(err)) {
                    throw SelfGiftNotAllowedException(extractReadableRejection(err))
                }
                if (isAuthoritativeBackendRejection(err)) {
                    throw IllegalStateException(extractReadableRejection(err), err)
                }
            }
        }

        // Step 2: Sign & broadcast Solana SPL/Token-2022 transfer via Turnkey embedded non-custodial wallet
        val confirmed = gateway.sendAssetTransferExact(
            asset = WalletAssetRegistry.SOLANA_JAP,
            toAddress = quote.creatorSolanaAddress,
            rawAmount = quote.totalJapRaw
        ).getOrThrow()

        check(
            confirmed.confirmationStatus.equals("confirmed", ignoreCase = true) ||
                confirmed.confirmationStatus.equals("finalized", ignoreCase = true)
        ) {
            "Solana \$JAP gift transfer was not confirmed on-chain (${confirmed.confirmationStatus})."
        }

        // Step 3: Verify & finalize on backend ledger (never trusts frontend claim alone)
        var backendWarning: String? = null
        var confirmedTxId = pendingIntentId ?: "gift_${UUID.randomUUID()}"
        var platformFeeBps = LiveGiftStore.settings.value.platformFeeBps
        var platformFeeRaw = "0"
        var creatorNetRaw = quote.totalJapRaw.toString()

        if (isCloudActiveProvider()) {
            val confirmResult = runCatching {
                cloudGiftConfirmer(
                    quote.liveId,
                    ConfirmLiveGiftRequest(
                        intentId = pendingIntentId,
                        giftId = quote.gift.giftId,
                        quantity = quote.quantity,
                        creatorUserId = quote.creatorUserId,
                        creatorDisplayName = quote.creatorDisplayName,
                        senderDisplayName = quote.senderDisplayName,
                        senderSolanaAddress = quote.senderSolanaAddress,
                        recipientSolanaAddress = quote.creatorSolanaAddress,
                        assetId = WalletAssetRegistry.SOLANA_JAP.id,
                        assetSymbol = "JAP",
                        network = BlockchainNetwork.SOLANA.displayName,
                        mintOrContractAddress = WalletAssetRegistry.SOLANA_JAP_MINT,
                        expectedAmountRaw = quote.totalJapRaw.toString(),
                        expectedDecimals = quote.mintInfo.decimals,
                        transactionSignature = confirmed.signatureOrHash,
                        idempotencyKey = idempotencyKey,
                        battleId = quote.battleId
                    )
                )
            }
            confirmResult.onSuccess { dto ->
                confirmedTxId = dto.transaction.id.ifBlank { confirmedTxId }
                platformFeeBps = dto.transaction.platformFeeBps
                platformFeeRaw = dto.transaction.platformFeeRaw
                creatorNetRaw = dto.transaction.creatorNetRaw
            }.onFailure { err ->
                if (isSelfGiftRejection(err)) {
                    throw SelfGiftNotAllowedException(extractReadableRejection(err))
                }
                backendWarning = err.localizedMessage
            }
        }

        val txRecord = LiveGiftTransactionRecord(
            id = confirmedTxId,
            liveId = quote.liveId,
            senderUserId = quote.senderUserId,
            senderDisplayName = quote.senderDisplayName,
            creatorUserId = quote.creatorUserId,
            creatorDisplayName = quote.creatorDisplayName,
            senderSolanaAddress = quote.senderSolanaAddress,
            recipientSolanaAddress = quote.creatorSolanaAddress,
            giftId = quote.gift.giftId,
            giftName = quote.gift.name,
            quantity = quote.quantity,
            unitPriceJap = quote.gift.priceJap,
            totalPriceJap = quote.totalPriceJap,
            totalJapRaw = quote.totalJapRaw.toString(),
            decimals = quote.mintInfo.decimals,
            platformFeeBps = platformFeeBps,
            platformFeeRaw = platformFeeRaw,
            creatorNetRaw = creatorNetRaw,
            mintOrContractAddress = WalletAssetRegistry.SOLANA_JAP_MINT,
            transactionSignature = confirmed.signatureOrHash,
            idempotencyKey = idempotencyKey,
            status = GiftTransactionStatus.CONFIRMED,
            battleId = quote.battleId,
            replayHighlight = quote.totalPriceJap >= 1000L,
            confirmedAtEpochMs = System.currentTimeMillis()
        )

        val displayEvent = LiveGiftStore.recordConfirmedGift(txRecord, quote.gift)

        LiveGiftExecutionResult(
            transaction = txRecord,
            displayEvent = displayEvent,
            explorerUrl = BlockchainNetwork.SOLANA.explorerUrl(confirmed.signatureOrHash),
            backendSyncWarning = backendWarning
        )
    }

    companion object {
        private fun normalizeAlias(raw: String?): String =
            raw?.trim()?.removePrefix("@")?.lowercase(Locale.US).orEmpty()

        private fun expandIdentityAliases(raw: String?): Set<String> {
            val clean = normalizeAlias(raw)
            if (clean.isEmpty()) return emptySet()
            val out = mutableSetOf(clean)
            if (clean.contains("@")) {
                val localPart = clean.substringBefore("@").trim()
                if (localPart.isNotEmpty()) out.add(localPart)
            }
            return out
        }

        private fun defaultAuthenticatedAliases(): Set<String> {
            val session = JapXCloudSessionStore.sessionFlow.value ?: return emptySet()
            val out = mutableSetOf<String>()
            out.addAll(expandIdentityAliases(session.userId))
            out.addAll(expandIdentityAliases(session.email))
            out.addAll(expandIdentityAliases(session.handle))
            if (SocialProfileRepository.profileState.value.isJapIdConnected) {
                out.addAll(expandIdentityAliases(SocialProfileRepository.profileState.value.japIdDomain))
            }
            return out
        }

        private fun defaultBoundWallets(gateway: TippingGateway): Set<String> {
            val profile = SocialProfileRepository.profileState.value
            return listOfNotNull(
                gateway.currentWalletState().solanaAddress,
                profile.japIdBoundWallet
            ).map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        }

        internal fun isSelfGiftRejection(err: Throwable): Boolean {
            if (err is SelfGiftNotAllowedException) return true
            val msg = err.message.orEmpty()
            return msg.contains(SELF_GIFT_NOT_ALLOWED_CODE, ignoreCase = true) ||
                msg.contains("self-gift", ignoreCase = true) ||
                msg.contains("cannot send live gifts to yourself", ignoreCase = true) ||
                msg.contains("cannot gift yourself", ignoreCase = true)
        }

        internal fun isAuthoritativeBackendRejection(err: Throwable): Boolean {
            val msg = err.message.orEmpty()
            return msg.contains("(400)") ||
                msg.contains("(401)") ||
                msg.contains("(403)") ||
                msg.contains("(409)") ||
                msg.contains("rejected:", ignoreCase = true)
        }

        internal fun extractReadableRejection(err: Throwable): String {
            val raw = err.message.orEmpty().trim()
            if (raw.isEmpty()) return "$SELF_GIFT_NOT_ALLOWED_CODE: Live Gift rejected."
            val messageMatch = Regex("\"message\"\\s*:\\s*\"([^\"]+)\"").find(raw)?.groupValues?.getOrNull(1)
            val cleaned = messageMatch ?: raw
            return if (isSelfGiftRejection(err) && !cleaned.contains(SELF_GIFT_NOT_ALLOWED_CODE, ignoreCase = true)) {
                "$SELF_GIFT_NOT_ALLOWED_CODE: $cleaned"
            } else {
                cleaned
            }
        }
    }
}
