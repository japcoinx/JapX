package com.example.features.marketplace.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.core.network.CollaboratorSplitDto
import com.example.core.network.CreateMarketplaceListingRequest
import com.example.core.network.CreateMarketplacePurchaseRequest
import com.example.core.network.JapXCloudApiClient
import com.example.core.network.JapXCloudSessionStore
import com.example.core.network.LicenceCertificateDto
import com.example.core.network.MarketplaceAppealRequest
import com.example.core.network.MarketplaceCatalogResponse
import com.example.core.network.MarketplaceCreatorDashboardDto
import com.example.core.network.MarketplaceEventRequest
import com.example.core.network.MarketplaceListingDto
import com.example.core.network.MarketplaceModerationRecordDto
import com.example.core.network.MarketplaceNftDto
import com.example.core.network.MarketplacePresignRequest
import com.example.core.network.MarketplacePresignedUploadDto
import com.example.core.network.MarketplacePurchaseResultDto
import com.example.core.network.MarketplaceReportRequest
import com.example.core.network.MintMarketplaceNftRequest
import com.example.core.network.NftContractConfigDto
import com.example.core.network.RegisterModelLicenceRequest
import com.example.core.network.RegisterMusicLicenceRequest
import com.example.core.network.RegisterVideoLicenceRequest
import com.example.core.network.UpdateMarketplaceListingRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.security.MessageDigest

data class LocalMediaInspectResult(
    val fileName: String,
    val mimeType: String,
    val fileSizeBytes: Long,
    val sha256Hex: String,
    val bytes: ByteArray
)

class MarketplaceRepository {

    private fun ensureCloudConfigured() {
        check(JapXCloudSessionStore.isCloudConfigured()) {
            "JapX Marketplace Cloud API is not configured. Check your connection or sign in."
        }
    }

    suspend fun fetchCatalog(
        assetType: String? = null,
        search: String? = null,
        licenceType: String? = null,
        maxPriceJapRaw: String? = null,
        verifiedOnly: Boolean = false,
        sort: String = "newest"
    ): Result<MarketplaceCatalogResponse> = withContext(Dispatchers.IO) {
        runCatching {
            ensureCloudConfigured()
            val resp = JapXCloudApiClient.api().getMarketplaceListings(
                assetType = assetType,
                search = search?.takeIf { it.isNotBlank() },
                licenceType = licenceType?.takeIf { it != "ALL" },
                maxPriceJapRaw = maxPriceJapRaw,
                verifiedOnly = if (verifiedOnly) "true" else null,
                sort = sort
            )
            JapXCloudApiClient.unwrap(resp, "Load marketplace catalog")
        }
    }

    suspend fun fetchNftContracts(): Result<List<NftContractConfigDto>> = withContext(Dispatchers.IO) {
        runCatching {
            ensureCloudConfigured()
            JapXCloudApiClient.unwrap(
                JapXCloudApiClient.api().getMarketplaceNftContracts(),
                "Load NFT contracts"
            )
        }
    }

    suspend fun fetchCreatorDashboard(): Result<MarketplaceCreatorDashboardDto> = withContext(Dispatchers.IO) {
        runCatching {
            ensureCloudConfigured()
            check(JapXCloudSessionStore.isSignedIn()) {
                "Sign in to your JapX account to view My Marketplace."
            }
            JapXCloudApiClient.unwrap(
                JapXCloudApiClient.api().getMarketplaceCreatorDashboard(),
                "Load creator dashboard"
            )
        }
    }

    suspend fun inspectAndHashMedia(context: Context, uri: Uri): Result<LocalMediaInspectResult> =
        withContext(Dispatchers.IO) {
            runCatching {
                val cr = context.contentResolver
                val mime = cr.getType(uri) ?: "application/octet-stream"
                var fileName = "japx_asset_${System.currentTimeMillis()}"
                cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (nameIdx >= 0) {
                            fileName = cursor.getString(nameIdx) ?: fileName
                        }
                    }
                }
                val bytes = cr.openInputStream(uri)?.use { it.readBytes() }
                    ?: error("Unable to read selected file.")
                require(bytes.isNotEmpty()) { "Selected file is empty." }
                val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
                val sha256 = digest.joinToString("") { "%02x".format(it) }
                LocalMediaInspectResult(
                    fileName = fileName,
                    mimeType = mime,
                    fileSizeBytes = bytes.size.toLong(),
                    sha256Hex = sha256,
                    bytes = bytes
                )
            }
        }

    suspend fun uploadMediaViaPresign(
        media: LocalMediaInspectResult,
        mediaRole: String
    ): Result<MarketplacePresignedUploadDto> = withContext(Dispatchers.IO) {
        runCatching {
            ensureCloudConfigured()
            check(JapXCloudSessionStore.isSignedIn()) { "Sign in required to upload marketplace assets." }
            val presign = JapXCloudApiClient.unwrap(
                JapXCloudApiClient.api().presignMarketplaceUpload(
                    MarketplacePresignRequest(
                        fileName = media.fileName,
                        mimeType = media.mimeType,
                        fileSizeBytes = media.fileSizeBytes,
                        mediaRole = mediaRole,
                        contentSha256 = media.sha256Hex
                    )
                ),
                "Presign media upload"
            )
            val request = Request.Builder()
                .url(presign.uploadUrl)
                .put(media.bytes.toRequestBody(media.mimeType.toMediaTypeOrNull()))
                .header("Content-Type", media.mimeType)
                .build()
            JapXCloudApiClient.directStorageClient.newCall(request).execute().use { s3Resp ->
                check(s3Resp.isSuccessful) {
                    "Storage upload failed (HTTP ${s3Resp.code})."
                }
            }
            presign
        }
    }

    suspend fun createListing(request: CreateMarketplaceListingRequest): Result<MarketplaceListingDto> =
        withContext(Dispatchers.IO) {
            runCatching {
                ensureCloudConfigured()
                check(JapXCloudSessionStore.isSignedIn()) { "Sign in required to create a listing." }
                JapXCloudApiClient.unwrap(
                    JapXCloudApiClient.api().createMarketplaceListing(request),
                    "Create marketplace listing"
                )
            }
        }

    suspend fun attachMusicRights(request: RegisterMusicLicenceRequest) = withContext(Dispatchers.IO) {
        runCatching {
            ensureCloudConfigured()
            JapXCloudApiClient.unwrap(
                JapXCloudApiClient.api().registerMarketplaceMusicLicence(request),
                "Attach music rights"
            )
        }
    }

    suspend fun attachModelRights(request: RegisterModelLicenceRequest) = withContext(Dispatchers.IO) {
        runCatching {
            ensureCloudConfigured()
            JapXCloudApiClient.unwrap(
                JapXCloudApiClient.api().registerMarketplaceModelLicence(request),
                "Attach model & cover rights"
            )
        }
    }

    suspend fun attachVideoRights(request: RegisterVideoLicenceRequest) = withContext(Dispatchers.IO) {
        runCatching {
            ensureCloudConfigured()
            JapXCloudApiClient.unwrap(
                JapXCloudApiClient.api().registerMarketplaceVideoLicence(request),
                "Attach video rights"
            )
        }
    }

    suspend fun verifyOrPrepareNftMint(request: MintMarketplaceNftRequest): Result<MarketplaceNftDto> =
        withContext(Dispatchers.IO) {
            runCatching {
                ensureCloudConfigured()
                JapXCloudApiClient.unwrap(
                    JapXCloudApiClient.api().mintOrVerifyMarketplaceNft(request),
                    "Verify NFT mint"
                )
            }
        }

    suspend fun settlePurchase(
        request: CreateMarketplacePurchaseRequest
    ): Result<MarketplacePurchaseResultDto> = withContext(Dispatchers.IO) {
        runCatching {
            ensureCloudConfigured()
            check(JapXCloudSessionStore.isSignedIn()) { "Sign in required to complete marketplace purchase." }
            JapXCloudApiClient.unwrap(
                JapXCloudApiClient.api().purchaseMarketplaceListing(request),
                "Complete marketplace settlement"
            )
        }
    }

    suspend fun fetchCertificate(purchaseId: String): Result<LicenceCertificateDto> =
        withContext(Dispatchers.IO) {
            runCatching {
                ensureCloudConfigured()
                JapXCloudApiClient.unwrap(
                    JapXCloudApiClient.api().getMarketplacePurchaseCertificate(purchaseId),
                    "Load licence certificate"
                )
            }
        }

    suspend fun toggleForSale(listingId: String, isForSale: Boolean): Result<MarketplaceListingDto> =
        withContext(Dispatchers.IO) {
            runCatching {
                ensureCloudConfigured()
                JapXCloudApiClient.unwrap(
                    JapXCloudApiClient.api().updateMarketplaceListing(
                        listingId,
                        UpdateMarketplaceListingRequest(
                            isForSale = isForSale,
                            listingStatus = if (isForSale) "PUBLISHED" else "PAUSED"
                        )
                    ),
                    "Update listing availability"
                )
            }
        }

    suspend fun removeListing(listingId: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            ensureCloudConfigured()
            JapXCloudApiClient.unwrap(
                JapXCloudApiClient.api().deleteMarketplaceListing(listingId),
                "Remove listing"
            )
            Unit
        }
    }

    suspend fun reportListing(
        listingId: String,
        reasonCode: String,
        details: String
    ): Result<MarketplaceModerationRecordDto> = withContext(Dispatchers.IO) {
        runCatching {
            ensureCloudConfigured()
            check(JapXCloudSessionStore.isSignedIn()) { "Sign in required to submit a report." }
            JapXCloudApiClient.unwrap(
                JapXCloudApiClient.api().reportMarketplaceListing(
                    MarketplaceReportRequest(listingId, reasonCode, details)
                ),
                "Report listing"
            )
        }
    }

    suspend fun submitAppeal(listingId: String, explanation: String): Result<MarketplaceModerationRecordDto> =
        withContext(Dispatchers.IO) {
            runCatching {
                ensureCloudConfigured()
                JapXCloudApiClient.unwrap(
                    JapXCloudApiClient.api().submitMarketplaceAppeal(
                        MarketplaceAppealRequest(listingId, explanation)
                    ),
                    "Submit moderation appeal"
                )
            }
        }

    suspend fun trackViewOrPreview(listingId: String, eventType: String) = withContext(Dispatchers.IO) {
        runCatching {
            if (!JapXCloudSessionStore.isCloudConfigured()) return@runCatching
            JapXCloudApiClient.api().trackMarketplaceListingEvent(listingId, MarketplaceEventRequest(eventType))
        }
    }
}
