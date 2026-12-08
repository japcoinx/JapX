package com.example.features.marketplace.ui

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.network.CollaboratorSplitDto
import com.example.core.network.CreateMarketplaceListingRequest
import com.example.core.network.CreateMarketplacePurchaseRequest
import com.example.core.network.JapXCloudSessionStore
import com.example.core.network.MarketplaceListingDto
import com.example.core.network.MintMarketplaceNftRequest
import com.example.core.network.RawTransactionBuilder
import com.example.core.network.RegisterModelLicenceRequest
import com.example.core.network.RegisterMusicLicenceRequest
import com.example.core.network.RegisterVideoLicenceRequest
import com.example.features.marketplace.data.LocalMediaInspectResult
import com.example.features.marketplace.data.MarketplaceRepository
import com.example.features.marketplace.model.DashboardSubTab
import com.example.features.marketplace.model.MarketplaceSortOption
import com.example.features.marketplace.model.MarketplaceTopTab
import com.example.features.marketplace.model.MarketplaceUiState
import com.example.features.wallet.data.TurnkeyWalletManager
import com.example.features.wallet.data.WalletAssetRegistry
import com.example.services.wallet.WalletService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.util.UUID

data class MarketplaceUploadForm(
    val assetType: String = "NFT_ART",
    val title: String = "",
    val description: String = "",
    val priceJap: String = "",
    val royaltyPercent: String = "5",
    val supplyTotal: String = "1",
    val licenceType: String = "DIGITAL_COLLECTIBLE",
    val tagsCsv: String = "",
    // Music fields
    val artistName: String = "",
    val trackTitle: String = "",
    val albumTitle: String = "",
    val durationSeconds: String = "180",
    val masterSplitPercent: String = "100",
    val publishingSplitPercent: String = "100",
    val authorityDeclaration: String = "",
    val stemsIncluded: Boolean = false,
    // Model & Cover fields
    val photographerName: String = "",
    val modelLegalName: String = "",
    val modelStageName: String = "",
    val modelAgeVerified: Boolean = false,
    val consentSigned: Boolean = false,
    val signedDate: String = "2026-01-15",
    val contentStyle: String = "EDITORIAL",
    val usageScope: String = "Editorial & Commercial Campaign",
    // Video fields
    val resolution: String = "3840x2160 (4K)",
    val frameRate: String = "60",
    // NFT mint options
    val requestNftRegistration: Boolean = false,
    val nftNetwork: String = "Polygon",
    val nftStandard: String = "ERC-721",
    val nftTxHash: String = "",
    val nftTokenId: String = ""
)

class MarketplaceViewModel(
    private val repository: MarketplaceRepository = MarketplaceRepository(),
    private val walletService: WalletService = WalletService()
) : ViewModel() {

    private val _uiState = MutableStateFlow(MarketplaceUiState())
    val uiState: StateFlow<MarketplaceUiState> = _uiState.asStateFlow()

    init {
        observeWalletState()
        refreshCatalog()
        loadNftContracts()
    }

    private fun observeWalletState() {
        viewModelScope.launch {
            TurnkeyWalletManager.uiState.collectLatest { wallet ->
                val solJap = wallet.assetState(WalletAssetRegistry.SOLANA_JAP.id)?.numericBalance
                    ?: wallet.solJapBalance
                val ethJap = wallet.assetState(WalletAssetRegistry.ETHEREUM_JAP.id)?.numericBalance
                    ?: wallet.ethJapBalance
                _uiState.update {
                    it.copy(
                        isWalletAuthenticated = wallet.isAuthenticated,
                        spendableSolJap = solJap,
                        spendableEthJap = ethJap,
                        spendableTotalJap = solJap + ethJap
                    )
                }
            }
        }
    }

    fun selectTab(tab: MarketplaceTopTab) {
        _uiState.update { it.copy(activeTab = tab, errorMessage = null, statusMessage = null) }
        if (tab == MarketplaceTopTab.MY_MARKETPLACE) {
            refreshDashboard()
        } else {
            refreshCatalog()
        }
    }

    fun selectDashboardTab(tab: DashboardSubTab) {
        _uiState.update { it.copy(activeDashboardTab = tab) }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        refreshCatalog()
    }

    fun updateLicenceFilter(licence: String) {
        _uiState.update { it.copy(selectedLicenceFilter = licence) }
        refreshCatalog()
    }

    fun updateMaxPrice(maxPrice: Float) {
        _uiState.update { it.copy(maxPriceJap = maxPrice) }
        refreshCatalog()
    }

    fun toggleVerifiedOnly() {
        _uiState.update { it.copy(verifiedOnly = !it.verifiedOnly) }
        refreshCatalog()
    }

    fun updateSortOption(option: MarketplaceSortOption) {
        _uiState.update { it.copy(sortOption = option) }
        refreshCatalog()
    }

    fun openDetail(listing: MarketplaceListingDto) {
        _uiState.update { it.copy(selectedListingForDetail = listing) }
        viewModelScope.launch {
            repository.trackViewOrPreview(listing.id, "VIEW")
        }
    }

    fun closeDetail() {
        _uiState.update { it.copy(selectedListingForDetail = null) }
    }

    fun openCheckout(listing: MarketplaceListingDto) {
        _uiState.update {
            it.copy(
                selectedListingForDetail = null,
                selectedListingForCheckout = listing,
                latestCertificate = null,
                errorMessage = null
            )
        }
        viewModelScope.launch {
            val asset = if (listing.paymentAssetId == WalletAssetRegistry.ETHEREUM_JAP.id) {
                WalletAssetRegistry.ETHEREUM_JAP
            } else {
                WalletAssetRegistry.SOLANA_JAP
            }
            walletService.fetchFreshJapBalance(asset)
        }
    }

    fun closeCheckout() {
        _uiState.update { it.copy(selectedListingForCheckout = null, latestCertificate = null) }
    }

    fun openUploadSheet() {
        _uiState.update { it.copy(isUploadSheetOpen = true, errorMessage = null) }
    }

    fun closeUploadSheet() {
        _uiState.update { it.copy(isUploadSheetOpen = false) }
    }

    fun clearMessages() {
        _uiState.update { it.copy(statusMessage = null, errorMessage = null) }
    }

    fun refreshCatalog() {
        val snap = _uiState.value
        val maxRaw = if (snap.maxPriceJap < 10_000f) {
            RawTransactionBuilder.decimalToRawUnits(BigDecimal.valueOf(snap.maxPriceJap.toDouble()), 6).toString()
        } else {
            null
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            repository.fetchCatalog(
                assetType = snap.activeTab.assetTypeFilter,
                search = snap.searchQuery,
                licenceType = snap.selectedLicenceFilter,
                maxPriceJapRaw = maxRaw,
                verifiedOnly = snap.verifiedOnly,
                sort = snap.sortOption.apiValue
            ).onSuccess { res ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        listings = res.items,
                        trendingCreators = res.trendingCreators,
                        featuredCollections = res.featuredCollections,
                        featuredVerifiedSellers = res.featuredVerifiedSellers
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = err.localizedMessage ?: "Unable to load live marketplace listings."
                    )
                }
            }
        }
    }

    fun refreshDashboard() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            repository.fetchCreatorDashboard()
                .onSuccess { dash ->
                    _uiState.update { it.copy(isLoading = false, dashboard = dash) }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = err.localizedMessage ?: "Unable to load My Marketplace."
                        )
                    }
                }
        }
    }

    private fun loadNftContracts() {
        viewModelScope.launch {
            repository.fetchNftContracts().onSuccess { contracts ->
                _uiState.update { it.copy(configuredNftContracts = contracts) }
            }
        }
    }

    fun trackPreviewPlay(listingId: String) {
        viewModelScope.launch {
            repository.trackViewOrPreview(listingId, "PREVIEW_PLAY")
        }
    }

    fun submitPurchase(listing: MarketplaceListingDto, licenceAccepted: Boolean) {
        if (!licenceAccepted) {
            _uiState.update { it.copy(errorMessage = "Please accept the licence terms before purchasing.") }
            return
        }
        val walletState = TurnkeyWalletManager.uiState.value
        if (!walletState.isAuthenticated) {
            _uiState.update { it.copy(errorMessage = "Sign in to your JapX Wallet first.") }
            return
        }

        val assetConfig = if (listing.paymentAssetId == WalletAssetRegistry.ETHEREUM_JAP.id) {
            WalletAssetRegistry.ETHEREUM_JAP
        } else {
            WalletAssetRegistry.SOLANA_JAP
        }

        val buyerAddress = walletState.addressFor(assetConfig.network)
        if (buyerAddress.isNullOrBlank()) {
            _uiState.update { it.copy(errorMessage = "Missing ${assetConfig.network.displayName} wallet address.") }
            return
        }
        val requiredRaw = listing.priceJapRaw.toBigIntegerOrNull()
        if (requiredRaw == null || requiredRaw <= java.math.BigInteger.ZERO) {
            _uiState.update { it.copy(errorMessage = "Invalid listing settlement amount.") }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, errorMessage = null) }
            val freshBalance = walletService.fetchFreshJapBalance(assetConfig).getOrElse { err ->
                _uiState.update {
                    it.copy(isSubmitting = false, errorMessage = err.localizedMessage ?: "Balance verification failed.")
                }
                return@launch
            }
            if (freshBalance.rawBalance < requiredRaw) {
                _uiState.update {
                    it.copy(
                        isSubmitting = false,
                        errorMessage = "Insufficient ${assetConfig.displayNetworkTitle} balance. Please fund your JapX Wallet."
                    )
                }
                return@launch
            }

            val transfer = walletService.sendJapPaymentExact(
                recipientAddress = listing.sellerWalletAddress,
                rawAmount = requiredRaw,
                asset = assetConfig
            ).getOrElse { err ->
                _uiState.update {
                    it.copy(
                        isSubmitting = false,
                        errorMessage = err.localizedMessage ?: "On-chain payment signing failed."
                    )
                }
                return@launch
            }

            val idempotencyKey = "mkt_${listing.id}_${UUID.randomUUID()}"
            repository.settlePurchase(
                CreateMarketplacePurchaseRequest(
                    listingId = listing.id,
                    buyerWalletAddress = buyerAddress,
                    assetId = assetConfig.id,
                    amountRaw = transfer.rawAmount.toString(),
                    decimals = transfer.decimals,
                    transactionSignature = transfer.signatureOrHash,
                    idempotencyKey = idempotencyKey,
                    licenceAccepted = true
                )
            ).onSuccess { settlement ->
                _uiState.update {
                    it.copy(
                        isSubmitting = false,
                        latestCertificate = settlement.certificate,
                        statusMessage = "Settled! Licence ${settlement.certificate.certificateCode} issued."
                    )
                }
                refreshCatalog()
                if (JapXCloudSessionStore.isSignedIn()) {
                    refreshDashboard()
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isSubmitting = false,
                        errorMessage = err.localizedMessage ?: "Settlement verification failed."
                    )
                }
            }
        }
    }

    fun submitListingUpload(
        context: Context,
        form: MarketplaceUploadForm,
        previewUri: Uri?,
        masterUri: Uri?,
        releaseDocUri: Uri?
    ) {
        val wallet = TurnkeyWalletManager.uiState.value
        val sellerWallet = wallet.solanaAddress
        if (sellerWallet.isNullOrBlank()) {
            _uiState.update { it.copy(errorMessage = "Connect or initialize your JapX Solana wallet before listing.") }
            return
        }
        if (previewUri == null) {
            _uiState.update { it.copy(errorMessage = "Please select a cover/preview media file.") }
            return
        }
        val priceDecimal = form.priceJap.toBigDecimalOrNull()
        if (priceDecimal == null || priceDecimal <= BigDecimal.ZERO) {
            _uiState.update { it.copy(errorMessage = "Enter a valid positive JAP price.") }
            return
        }
        if (form.assetType == "MODEL_PHOTO" && (!form.modelAgeVerified || !form.consentSigned || releaseDocUri == null)) {
            _uiState.update {
                it.copy(errorMessage = "Model & Cover Rights require 18+ age verification, consent confirmation, and a model release document.")
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, errorMessage = null) }

            val previewInspected: LocalMediaInspectResult = repository.inspectAndHashMedia(context, previewUri).getOrElse { err ->
                _uiState.update { it.copy(isSubmitting = false, errorMessage = err.localizedMessage ?: "Failed to read preview file.") }
                return@launch
            }
            val previewUpload = repository.uploadMediaViaPresign(previewInspected, "PREVIEW").getOrElse { err ->
                _uiState.update { it.copy(isSubmitting = false, errorMessage = err.localizedMessage ?: "Preview upload failed.") }
                return@launch
            }
            val previewUrl = previewUpload.publicPreviewUrl.orEmpty()

            var lockedMasterKey: String? = null
            if (masterUri != null) {
                val masterInspected = repository.inspectAndHashMedia(context, masterUri).getOrElse { err ->
                    _uiState.update { it.copy(isSubmitting = false, errorMessage = err.localizedMessage ?: "Failed to read master file.") }
                    return@launch
                }
                val masterUpload = repository.uploadMediaViaPresign(masterInspected, "MASTER_LOCKED").getOrElse { err ->
                    _uiState.update { it.copy(isSubmitting = false, errorMessage = err.localizedMessage ?: "Master upload failed.") }
                    return@launch
                }
                lockedMasterKey = masterUpload.lockedObjectKey
            }

            var releaseDocKey = ""
            var releaseDocSha = ""
            if (releaseDocUri != null) {
                val relInspected = repository.inspectAndHashMedia(context, releaseDocUri).getOrElse { err ->
                    _uiState.update { it.copy(isSubmitting = false, errorMessage = err.localizedMessage ?: "Failed to read release document.") }
                    return@launch
                }
                val relUpload = repository.uploadMediaViaPresign(relInspected, "RELEASE_DOC").getOrElse { err ->
                    _uiState.update { it.copy(isSubmitting = false, errorMessage = err.localizedMessage ?: "Release document upload failed.") }
                    return@launch
                }
                releaseDocKey = relUpload.lockedObjectKey ?: relUpload.objectKey
                releaseDocSha = relUpload.contentSha256
            }

            val priceRaw = RawTransactionBuilder.decimalToRawUnits(priceDecimal, 6).toString()
            val royaltyBps = ((form.royaltyPercent.toIntOrNull() ?: 5).coerceIn(0, 50)) * 100
            val supply = (form.supplyTotal.toIntOrNull() ?: 1).coerceIn(1, 10_000)

            val created = repository.createListing(
                CreateMarketplaceListingRequest(
                    assetType = form.assetType,
                    title = form.title.trim(),
                    description = form.description.trim(),
                    previewImageUrl = previewUrl,
                    protectedPreviewUrl = previewUrl,
                    primaryMediaId = previewUpload.mediaId,
                    licenceType = form.licenceType,
                    priceJapRaw = priceRaw,
                    sellerWalletAddress = sellerWallet,
                    royaltyBps = royaltyBps,
                    supplyTotal = supply,
                    tags = form.tagsCsv.split(",").map { it.trim() }.filter { it.isNotBlank() }
                )
            ).getOrElse { err ->
                _uiState.update { it.copy(isSubmitting = false, errorMessage = err.localizedMessage ?: "Listing creation failed.") }
                return@launch
            }

            when (form.assetType) {
                "MUSIC" -> {
                    repository.attachMusicRights(
                        RegisterMusicLicenceRequest(
                            listingId = created.id,
                            rightsCategory = form.licenceType,
                            artistName = form.artistName.ifBlank { created.creatorHandle },
                            trackTitle = form.trackTitle.ifBlank { created.title },
                            albumTitle = form.albumTitle.takeIf { it.isNotBlank() },
                            durationSeconds = form.durationSeconds.toIntOrNull() ?: 180,
                            masterSplitBps = (form.masterSplitPercent.toIntOrNull() ?: 100) * 100,
                            publishingSplitBps = (form.publishingSplitPercent.toIntOrNull() ?: 100) * 100,
                            collaborators = listOf(
                                CollaboratorSplitDto(
                                    name = form.artistName.ifBlank { created.creatorHandle },
                                    walletAddress = sellerWallet,
                                    role = "Primary Rights Holder",
                                    shareBps = 10_000
                                )
                            ),
                            stemsIncluded = form.stemsIncluded,
                            authorityDeclaration = form.authorityDeclaration.ifBlank {
                                "Creator declares full rights authority for ${created.title}."
                            },
                            protectedPreviewUrl = previewUrl,
                            lockedMasterKey = lockedMasterKey ?: previewUpload.objectKey
                        )
                    )
                }
                "MODEL_PHOTO" -> {
                    repository.attachModelRights(
                        RegisterModelLicenceRequest(
                            listingId = created.id,
                            licenceCategory = form.licenceType,
                            photographerName = form.photographerName.ifBlank { created.creatorHandle },
                            modelLegalName = form.modelLegalName,
                            modelStageName = form.modelStageName.takeIf { it.isNotBlank() },
                            modelAgeVerified = form.modelAgeVerified,
                            consentSigned = form.consentSigned,
                            releaseDocumentUrl = releaseDocKey,
                            releaseDocumentSha256 = releaseDocSha,
                            signedDate = form.signedDate,
                            contentStyle = form.contentStyle,
                            usageScope = form.usageScope
                        )
                    )
                }
                "VIDEO" -> {
                    repository.attachVideoRights(
                        RegisterVideoLicenceRequest(
                            listingId = created.id,
                            licenceCategory = form.licenceType,
                            resolution = form.resolution,
                            frameRate = form.frameRate.toIntOrNull() ?: 60,
                            durationSeconds = form.durationSeconds.toIntOrNull() ?: 60,
                            protectedPreviewUrl = previewUrl,
                            lockedMasterKey = lockedMasterKey ?: previewUpload.objectKey
                        )
                    )
                }
                "NFT_ART" -> {
                    if (form.requestNftRegistration) {
                        val evmOwner = wallet.polygonAddress ?: wallet.ethereumAddress ?: sellerWallet
                        repository.verifyOrPrepareNftMint(
                            MintMarketplaceNftRequest(
                                listingId = created.id,
                                network = form.nftNetwork,
                                tokenStandard = form.nftStandard,
                                ownerWalletAddress = evmOwner,
                                mintTxHash = form.nftTxHash.takeIf { it.isNotBlank() },
                                tokenId = form.nftTokenId.takeIf { it.isNotBlank() },
                                contentHash = previewInspected.sha256Hex
                            )
                        )
                    }
                }
            }

            _uiState.update {
                it.copy(
                    isSubmitting = false,
                    isUploadSheetOpen = false,
                    statusMessage = if (created.moderationStatus == "APPROVED") {
                        "Listed on JapX Marketplace: ${created.title}"
                    } else {
                        "Submitted for safety review: ${created.title}"
                    }
                )
            }
            refreshCatalog()
        }
    }

    fun toggleListingForSale(listingId: String, currentlyForSale: Boolean) {
        viewModelScope.launch {
            repository.toggleForSale(listingId, !currentlyForSale)
                .onSuccess {
                    _uiState.update { it.copy(statusMessage = "Listing availability updated.") }
                    refreshDashboard()
                    refreshCatalog()
                }
                .onFailure { err ->
                    _uiState.update { it.copy(errorMessage = err.localizedMessage) }
                }
        }
    }

    fun removeListing(listingId: String) {
        viewModelScope.launch {
            repository.removeListing(listingId)
                .onSuccess {
                    _uiState.update { it.copy(statusMessage = "Listing removed cleanly.") }
                    refreshDashboard()
                    refreshCatalog()
                }
                .onFailure { err ->
                    _uiState.update { it.copy(errorMessage = err.localizedMessage) }
                }
        }
    }

    fun reportListing(listingId: String, reasonCode: String, details: String) {
        viewModelScope.launch {
            repository.reportListing(listingId, reasonCode, details)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            selectedListingForDetail = null,
                            statusMessage = "Report received by JapX Trust & Safety."
                        )
                    }
                    refreshCatalog()
                }
                .onFailure { err ->
                    _uiState.update { it.copy(errorMessage = err.localizedMessage) }
                }
        }
    }

    fun viewPurchaseCertificate(purchaseId: String) {
        viewModelScope.launch {
            repository.fetchCertificate(purchaseId)
                .onSuccess { cert ->
                    _uiState.update { it.copy(latestCertificate = cert) }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(errorMessage = err.localizedMessage) }
                }
        }
    }

    fun dismissCertificate() {
        _uiState.update { it.copy(latestCertificate = null) }
    }
}
