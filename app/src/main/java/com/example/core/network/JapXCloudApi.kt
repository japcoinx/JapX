package com.example.core.network

import com.squareup.moshi.JsonClass
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

@JsonClass(generateAdapter = false)
data class ApiResponse<T>(
    val success: Boolean = false,
    val data: T? = null,
    val error: String? = null,
    val message: String? = null
)

@JsonClass(generateAdapter = false)
data class HealthResponse(
    val status: String = "UNKNOWN"
)

@JsonClass(generateAdapter = false)
data class CloudAuthRequest(
    val email: String,
    val password: String
)

@JsonClass(generateAdapter = false)
data class CloudRegisterRequest(
    val email: String,
    val password: String,
    val username: String? = null,
    val displayName: String? = null
)

@JsonClass(generateAdapter = false)
data class CloudUserDto(
    val id: String? = null,
    val publicId: String? = null,
    val email: String? = null,
    val username: String? = null,
    val handle: String? = null,
    val displayName: String? = null,
    val avatarUrl: String? = null,
    val solanaAddress: String? = null,
    val ethereumAddress: String? = null,
    val polygonAddress: String? = null,
    val bitcoinAddress: String? = null
)

@JsonClass(generateAdapter = false)
data class CloudAuthResponse(
    val token: String? = null,
    val accessToken: String? = null,
    val jwt: String? = null,
    val user: CloudUserDto? = null,
    val email: String? = null,
    val username: String? = null,
    val handle: String? = null,
    val displayName: String? = null
) {
    fun resolvedToken(): String =
        listOfNotNull(token, accessToken, jwt).firstOrNull { it.isNotBlank() }.orEmpty()
}

@JsonClass(generateAdapter = false)
data class VideoPresignRequest(
    val contentType: String,
    val fileName: String,
    val fileSizeBytes: Long
)

@JsonClass(generateAdapter = false)
data class PresignedUploadResponse(
    val uploadUrl: String = "",
    val contentType: String? = null,
    val playbackUrl: String = "",
    val objectKey: String = "",
    val expiresAt: String? = null
)

@JsonClass(generateAdapter = false)
data class MultipartInitiateRequest(
    val contentType: String,
    val fileName: String,
    val fileSizeBytes: Long
)

@JsonClass(generateAdapter = false)
data class MultipartInitiateResponse(
    val uploadId: String,
    val objectKey: String,
    val playbackUrl: String = "",
    val partSizeBytes: Long = 10L * 1024L * 1024L,
    val contentType: String? = null
)

@JsonClass(generateAdapter = false)
data class MultipartPresignPartsRequest(
    val uploadId: String,
    val objectKey: String,
    val partNumbers: List<Int>
)

@JsonClass(generateAdapter = false)
data class PresignedPartUrl(
    val partNumber: Int,
    val uploadUrl: String
)

@JsonClass(generateAdapter = false)
data class MultipartPresignPartsResponse(
    val parts: List<PresignedPartUrl> = emptyList(),
    val urls: List<PresignedPartUrl> = emptyList()
) {
    fun resolvedParts(): List<PresignedPartUrl> =
        parts.ifEmpty { urls }
}

@JsonClass(generateAdapter = false)
data class CompletedPartDto(
    val partNumber: Int,
    val eTag: String
)

@JsonClass(generateAdapter = false)
data class MultipartCompleteRequest(
    val uploadId: String,
    val objectKey: String,
    val parts: List<CompletedPartDto>
)

@JsonClass(generateAdapter = false)
data class MultipartAbortRequest(
    val uploadId: String,
    val objectKey: String
)

@JsonClass(generateAdapter = false)
data class VideoCreateRequest(
    val title: String,
    val description: String = "",
    val videoUrl: String? = null,
    val durationSeconds: Int? = null,
    val thumbnailUrl: String? = null,
    val studioDraft: Boolean = false,
    val privacy: String = "everyone",
    val mediaKind: String = "VIDEO",
    val photoUrls: List<String>? = null,
    val topic: String? = null
)

@JsonClass(generateAdapter = false)
data class VideoItemDto(
    val publicId: String? = null,
    val id: String? = null,
    val title: String? = null,
    val description: String? = null,
    val videoUrl: String? = null,
    val playbackUrl: String? = null,
    val thumbnailUrl: String? = null,
    val photoUrls: List<String>? = null,
    val mediaKind: String? = null,
    val durationSeconds: Int? = null,
    val status: String? = null,
    val processingStatus: String? = null,
    val privacy: String? = null,
    val topic: String? = null,
    val audioTrack: String? = null,
    val authorName: String? = null,
    val authorHandle: String? = null,
    val authorUsername: String? = null,
    val authorAvatarUrl: String? = null,
    val viewsCount: Int? = null,
    val viewCount: Int? = null,
    val likesCount: Int? = null,
    val commentsCount: Int? = null,
    val sharesCount: Int? = null,
    val bookmarksCount: Int? = null,
    val savesCount: Int? = null,
    val isLiked: Boolean? = null,
    val isBookmarked: Boolean? = null,
    val isFollowing: Boolean? = null,
    val createdAt: String? = null,
    val author: CloudUserDto? = null
) {
    fun resolvedPublicId(): String = publicId?.takeIf { it.isNotBlank() } ?: id.orEmpty()
    fun resolvedVideoUrl(): String = playbackUrl?.takeIf { it.isNotBlank() } ?: videoUrl.orEmpty()
    fun resolvedProcessingState(): String =
        (processingStatus ?: status ?: "READY").uppercase()
    fun resolvedViewsCount(): Int = viewsCount ?: viewCount ?: 0
    fun resolvedSavesCount(): Int = bookmarksCount ?: savesCount ?: 0

    fun resolvedAuthorLabel(): String {
        val raw = listOfNotNull(
            authorHandle,
            author?.handle,
            authorUsername,
            author?.username,
            authorName,
            author?.displayName
        ).firstOrNull { it.isNotBlank() }
        return raw ?: "JapX Creator"
    }
}

@JsonClass(generateAdapter = false)
data class FeedPageResponse(
    val items: List<VideoItemDto> = emptyList(),
    val content: List<VideoItemDto> = emptyList(),
    val videos: List<VideoItemDto> = emptyList(),
    val nextCursor: String? = null,
    val cursor: String? = null,
    val page: Int? = null,
    val size: Int? = null,
    val hasMore: Boolean? = null,
    val totalElements: Long? = null
) {
    fun resolvedItems(): List<VideoItemDto> = when {
        items.isNotEmpty() -> items
        content.isNotEmpty() -> content
        else -> videos
    }

    fun resolvedNextCursor(): String? = nextCursor ?: cursor
}

@JsonClass(generateAdapter = false)
data class EngagementStatsDto(
    val publicId: String? = null,
    val viewsCount: Int? = null,
    val viewCount: Int? = null,
    val likesCount: Int? = null,
    val bookmarksCount: Int? = null,
    val savesCount: Int? = null,
    val sharesCount: Int? = null,
    val commentsCount: Int? = null,
    val isLiked: Boolean? = null,
    val isBookmarked: Boolean? = null
) {
    fun resolvedViewsCount(): Int? = viewsCount ?: viewCount
    fun resolvedSavesCount(): Int? = bookmarksCount ?: savesCount
}

@JsonClass(generateAdapter = false)
data class PulseTopicDto(
    val id: String = "",
    val name: String = "",
    val keywords: List<String> = emptyList(),
    val hashtags: List<String> = emptyList(),
    val growthRatePercent: Double = 0.0,
    val geoRelevance: List<String> = emptyList(),
    val isTrending: Boolean = false,
    val postCount: Int = 0
)

@JsonClass(generateAdapter = false)
data class PulseTopicsResponse(
    val topics: List<PulseTopicDto> = emptyList(),
    val items: List<PulseTopicDto> = emptyList()
) {
    fun resolvedTopics(): List<PulseTopicDto> = topics.ifEmpty { items }
}

@JsonClass(generateAdapter = false)
data class PulseEngagementRequest(
    val publicId: String,
    val watchedMs: Long? = null,
    val durationMs: Long? = null,
    val completionRate: Float? = null,
    val replay: Boolean? = null
)

@JsonClass(generateAdapter = false)
data class CreatorPulseAnalyticsDto(
    val creatorId: String = "",
    val totalViews: Int = 0,
    val totalLikes: Int = 0,
    val totalSaves: Int = 0,
    val totalShares: Int = 0,
    val averageCompletionRate: Float = 0f,
    val pulseScore: Int = 0,
    val viralStage: Int = 1,
    val trendingTopics: List<String> = emptyList(),
    val eligibleRewardsJap: Double = 0.0
)

@JsonClass(generateAdapter = false)
data class UserProfileDto(
    val handle: String? = null,
    val displayName: String? = null,
    val bio: String? = null,
    val avatarUrl: String? = null,
    val accountType: String? = null,
    val isVerified: Boolean? = null,
    val links: List<String> = emptyList(),
    val followersCount: Int? = null,
    val followingCount: Int? = null,
    val isFollowing: Boolean? = null,
    val solanaAddress: String? = null,
    val ethereumAddress: String? = null,
    val polygonAddress: String? = null,
    val bitcoinAddress: String? = null
)

@JsonClass(generateAdapter = false)
data class UpdateProfileRequest(
    val displayName: String,
    val bio: String,
    val avatarUrl: String,
    val accountType: String,
    val links: List<String>,
    val solanaAddress: String? = null,
    val ethereumAddress: String? = null,
    val polygonAddress: String? = null,
    val bitcoinAddress: String? = null
)

@JsonClass(generateAdapter = false)
data class CreatorWalletsDto(
    val userId: String? = null,
    val handle: String? = null,
    val solanaAddress: String? = null,
    val ethereumAddress: String? = null,
    val polygonAddress: String? = null,
    val bitcoinAddress: String? = null
)

@JsonClass(generateAdapter = false)
data class BackendWalletAssetDto(
    val id: String = "",
    val name: String = "",
    val symbol: String = "",
    val network: String = "",
    val chainId: Int = 0,
    val standard: String = "",
    val mintOrContractAddress: String? = null,
    val decimals: Int? = null,
    val tokenProgramId: String? = null,
    val verified: Boolean = false,
    val enabled: Boolean = false
)

@JsonClass(generateAdapter = false)
data class BackendWalletBalanceDto(
    val assetId: String = "",
    val symbol: String = "",
    val network: String = "",
    val mintOrContractAddress: String? = null,
    val rawBalance: String = "0",
    val decimals: Int = 0,
    val formattedBalance: String = "0.00",
    val tokenProgramId: String? = null,
    val verified: Boolean = false
)

@JsonClass(generateAdapter = false)
data class BackendSolanaJapBalanceResponse(
    val ownerAddress: String = "",
    val mintAddress: String = "",
    val tokenProgramId: String = "",
    val decimals: Int = 9,
    val rawBalance: String = "0",
    val formattedBalance: String = "0.00",
    val verified: Boolean = false
)

@JsonClass(generateAdapter = false)
data class RecordTipRequest(
    val creatorUserId: String,
    val recipientAddress: String,
    val senderAddress: String,
    val assetId: String,
    val assetSymbol: String,
    val network: String,
    val mintOrContractAddress: String? = null,
    val amountRaw: String,
    val decimals: Int,
    val transactionSignature: String,
    val idempotencyKey: String
)

@JsonClass(generateAdapter = false)
data class TipTransactionDto(
    val id: String = "",
    val senderUserId: String = "",
    val creatorUserId: String = "",
    val contentType: String = "",
    val contentId: String = "",
    val assetSymbol: String = "",
    val network: String = "",
    val mintOrContractAddress: String? = null,
    val amountRaw: String = "0",
    val decimals: Int = 0,
    val transactionSignature: String = "",
    val status: String = "CONFIRMED",
    val createdAt: String = "",
    val confirmedAt: String? = null
)

@JsonClass(generateAdapter = false)
data class TipListResponse(
    val items: List<TipTransactionDto> = emptyList(),
    val totalCount: Int? = null
)

@JsonClass(generateAdapter = false)
data class FollowUserDto(
    val handle: String = "",
    val username: String? = null,
    val displayName: String? = null,
    val avatarUrl: String? = null,
    val bio: String? = null,
    val isVerified: Boolean? = null,
    val isFollowingBack: Boolean? = null,
    val followedAt: Long? = null,
    val followersCount: Int? = null,
    val followingCount: Int? = null,
    val websiteUrl: String? = null
)

@JsonClass(generateAdapter = false)
data class FollowListResponse(
    val items: List<FollowUserDto> = emptyList(),
    val users: List<FollowUserDto> = emptyList(),
    val followers: List<FollowUserDto> = emptyList(),
    val following: List<FollowUserDto> = emptyList(),
    val totalCount: Int? = null
) {
    fun resolvedUsers(): List<FollowUserDto> = when {
        items.isNotEmpty() -> items
        users.isNotEmpty() -> users
        followers.isNotEmpty() -> followers
        else -> following
    }
}

@JsonClass(generateAdapter = false)
data class FollowActionResponse(
    val isFollowing: Boolean = false,
    val followersCount: Int? = null,
    val followingCount: Int? = null
)

interface JapXCloudApi {

    @GET("actuator/health")
    suspend fun health(): Response<HealthResponse>

    @POST("api/auth/login")
    suspend fun login(@Body body: CloudAuthRequest): Response<ApiResponse<CloudAuthResponse>>

    @POST("api/auth/register")
    suspend fun register(@Body body: CloudRegisterRequest): Response<ApiResponse<CloudAuthResponse>>

    @GET("api/auth/me")
    suspend fun me(): Response<ApiResponse<CloudUserDto>>

    @GET("api/feed")
    suspend fun getFeed(
        @Query("cursor") cursor: String? = null,
        @Query("page") page: Int? = null,
        @Query("size") size: Int = 10,
        @Query("sort") sort: String? = null
    ): Response<ApiResponse<FeedPageResponse>>

    @GET("api/feed/for-you")
    suspend fun getForYouFeed(
        @Query("cursor") cursor: String? = null,
        @Query("page") page: Int? = null,
        @Query("size") size: Int = 10
    ): Response<ApiResponse<FeedPageResponse>>

    @GET("api/feed/following")
    suspend fun getFollowingFeed(
        @Query("cursor") cursor: String? = null,
        @Query("page") page: Int? = null,
        @Query("size") size: Int = 10
    ): Response<ApiResponse<FeedPageResponse>>

    // JapX Pulse V1 Backend Endpoints
    @GET("api/v1/feed/for-you")
    suspend fun getPulseForYouFeed(
        @Query("cursor") cursor: String? = null,
        @Query("page") page: Int? = null,
        @Query("size") size: Int = 10,
        @Query("region") region: String? = null
    ): Response<ApiResponse<FeedPageResponse>>

    @GET("api/v1/feed/following")
    suspend fun getPulseFollowingFeed(
        @Query("cursor") cursor: String? = null,
        @Query("page") page: Int? = null,
        @Query("size") size: Int = 10
    ): Response<ApiResponse<FeedPageResponse>>

    @GET("api/v1/feed/trending")
    suspend fun getPulseTrendingFeed(
        @Query("cursor") cursor: String? = null,
        @Query("page") page: Int? = null,
        @Query("size") size: Int = 10,
        @Query("region") region: String? = null
    ): Response<ApiResponse<FeedPageResponse>>

    @GET("api/v1/topics")
    suspend fun getPulseTopics(
        @Query("region") region: String? = null
    ): Response<ApiResponse<PulseTopicsResponse>>

    @GET("api/v1/topics/{id}/posts")
    suspend fun getPulseTopicPosts(
        @Path("id") topicId: String,
        @Query("page") page: Int? = null,
        @Query("size") size: Int = 15,
        @Query("region") region: String? = null
    ): Response<ApiResponse<FeedPageResponse>>

    @POST("api/v1/engagement/view")
    suspend fun postPulseView(@Body body: PulseEngagementRequest): Response<ApiResponse<EngagementStatsDto>>

    @POST("api/v1/engagement/like")
    suspend fun postPulseLike(@Body body: PulseEngagementRequest): Response<ApiResponse<EngagementStatsDto>>

    @POST("api/v1/engagement/save")
    suspend fun postPulseSave(@Body body: PulseEngagementRequest): Response<ApiResponse<EngagementStatsDto>>

    @POST("api/v1/engagement/share")
    suspend fun postPulseShare(@Body body: PulseEngagementRequest): Response<ApiResponse<EngagementStatsDto>>

    @GET("api/v1/creators/{id}/analytics")
    suspend fun getPulseCreatorAnalytics(@Path("id") creatorId: String): Response<ApiResponse<CreatorPulseAnalyticsDto>>

    @POST("api/videos/upload/presign")
    suspend fun presignVideoUpload(@Body body: VideoPresignRequest): Response<ApiResponse<PresignedUploadResponse>>

    @POST("api/videos/upload/presign-thumbnail")
    suspend fun presignThumbnailUpload(@Body body: VideoPresignRequest): Response<ApiResponse<PresignedUploadResponse>>

    @POST("api/videos/upload/multipart/initiate")
    suspend fun initiateMultipartUpload(@Body body: MultipartInitiateRequest): Response<ApiResponse<MultipartInitiateResponse>>

    @POST("api/videos/upload/multipart/presign-parts")
    suspend fun presignMultipartParts(@Body body: MultipartPresignPartsRequest): Response<ApiResponse<MultipartPresignPartsResponse>>

    @POST("api/videos/upload/multipart/complete")
    suspend fun completeMultipartUpload(@Body body: MultipartCompleteRequest): Response<ApiResponse<PresignedUploadResponse>>

    @POST("api/videos/upload/multipart/abort")
    suspend fun abortMultipartUpload(@Body body: MultipartAbortRequest): Response<ApiResponse<Unit>>

    @POST("api/videos")
    suspend fun createVideo(@Body body: VideoCreateRequest): Response<ApiResponse<VideoItemDto>>

    @GET("api/videos/{publicId}")
    suspend fun getVideo(@Path("publicId") publicId: String): Response<ApiResponse<VideoItemDto>>

    @POST("api/videos/{publicId}/view")
    suspend fun recordVideoView(@Path("publicId") publicId: String): Response<ApiResponse<EngagementStatsDto>>

    @POST("api/videos/{publicId}/like")
    suspend fun toggleVideoLike(@Path("publicId") publicId: String): Response<ApiResponse<EngagementStatsDto>>

    @POST("api/videos/{publicId}/bookmark")
    suspend fun toggleVideoBookmark(@Path("publicId") publicId: String): Response<ApiResponse<EngagementStatsDto>>

    @POST("api/videos/{publicId}/share")
    suspend fun recordVideoShare(@Path("publicId") publicId: String): Response<ApiResponse<EngagementStatsDto>>

    // Real-time User Profile, Links & Follow Graph Endpoints
    @GET("api/v1/profile/me")
    suspend fun getMyProfile(): Response<ApiResponse<UserProfileDto>>

    @PUT("api/v1/profile/me")
    suspend fun updateMyProfile(@Body body: UpdateProfileRequest): Response<ApiResponse<UserProfileDto>>

    @GET("api/v1/profile/followers")
    suspend fun getMyFollowers(): Response<ApiResponse<FollowListResponse>>

    @GET("api/v1/profile/following")
    suspend fun getMyFollowing(): Response<ApiResponse<FollowListResponse>>

    @GET("api/v1/users/{handle}")
    suspend fun getUserProfile(@Path("handle") handle: String): Response<ApiResponse<UserProfileDto>>

    @POST("api/v1/users/{handle}/follow")
    suspend fun followUser(@Path("handle") handle: String): Response<ApiResponse<FollowActionResponse>>

    @DELETE("api/v1/users/{handle}/follow")
    suspend fun unfollowUser(@Path("handle") handle: String): Response<ApiResponse<FollowActionResponse>>

    @GET("api/v1/users/{handle}/followers")
    suspend fun getUserFollowers(@Path("handle") handle: String): Response<ApiResponse<FollowListResponse>>

    @GET("api/v1/users/{handle}/following")
    suspend fun getUserFollowing(@Path("handle") handle: String): Response<ApiResponse<FollowListResponse>>

    // Multichain Wallet & Dual Tipping Endpoints (NestJS Wallet & Tipping Service)
    @GET("wallet/assets")
    suspend fun getWalletAssets(): Response<ApiResponse<List<BackendWalletAssetDto>>>

    @GET("wallet/balances")
    suspend fun getWalletBalances(
        @Query("solanaAddress") solanaAddress: String? = null,
        @Query("ethereumAddress") ethereumAddress: String? = null,
        @Query("polygonAddress") polygonAddress: String? = null,
        @Query("bitcoinAddress") bitcoinAddress: String? = null
    ): Response<ApiResponse<List<BackendWalletBalanceDto>>>

    @GET("wallet/solana/jap/balance")
    suspend fun getSolanaJapBalance(
        @Query("address") solanaAddress: String
    ): Response<ApiResponse<BackendSolanaJapBalanceResponse>>

    @GET("users/{userId}/wallets")
    suspend fun getCreatorWallets(@Path("userId") userId: String): Response<ApiResponse<CreatorWalletsDto>>

    @POST("livestreams/{liveId}/tips")
    suspend fun recordLivestreamTip(
        @Path("liveId") liveId: String,
        @Body body: RecordTipRequest
    ): Response<ApiResponse<TipTransactionDto>>

    @GET("livestreams/{liveId}/tips")
    suspend fun getLivestreamTips(@Path("liveId") liveId: String): Response<ApiResponse<TipListResponse>>

    @POST("posts/{postId}/tips")
    suspend fun recordPostTip(
        @Path("postId") postId: String,
        @Body body: RecordTipRequest
    ): Response<ApiResponse<TipTransactionDto>>

    @GET("posts/{postId}/tips")
    suspend fun getPostTips(@Path("postId") postId: String): Response<ApiResponse<TipListResponse>>

    @GET("users/{userId}/tips/received")
    suspend fun getUserReceivedTips(@Path("userId") userId: String): Response<ApiResponse<TipListResponse>>

    // JapX Marketplace V2 Endpoints (Creator Economy, Real NFTs & Digital Rights)
    @GET("marketplace/categories")
    suspend fun getMarketplaceCategories(): Response<ApiResponse<List<MarketplaceCategoryDto>>>

    @GET("marketplace/collections")
    suspend fun getMarketplaceCollections(
        @Query("creatorUserId") creatorUserId: String? = null
    ): Response<ApiResponse<List<MarketplaceCollectionDto>>>

    @POST("marketplace/collections")
    suspend fun createMarketplaceCollection(
        @Body body: CreateMarketplaceCollectionRequest
    ): Response<ApiResponse<MarketplaceCollectionDto>>

    @GET("marketplace/listings")
    suspend fun getMarketplaceListings(
        @Query("assetType") assetType: String? = null,
        @Query("category") category: String? = null,
        @Query("search") search: String? = null,
        @Query("licenceType") licenceType: String? = null,
        @Query("minPriceJapRaw") minPriceJapRaw: String? = null,
        @Query("maxPriceJapRaw") maxPriceJapRaw: String? = null,
        @Query("verifiedOnly") verifiedOnly: String? = null,
        @Query("sort") sort: String? = null,
        @Query("creatorUserId") creatorUserId: String? = null
    ): Response<ApiResponse<MarketplaceCatalogResponse>>

    @GET("marketplace/listings/{id}")
    suspend fun getMarketplaceListing(
        @Path("id") listingId: String
    ): Response<ApiResponse<MarketplaceListingDto>>

    @POST("marketplace/listings")
    suspend fun createMarketplaceListing(
        @Body body: CreateMarketplaceListingRequest
    ): Response<ApiResponse<MarketplaceListingDto>>

    @PATCH("marketplace/listings/{id}")
    suspend fun updateMarketplaceListing(
        @Path("id") listingId: String,
        @Body body: UpdateMarketplaceListingRequest
    ): Response<ApiResponse<MarketplaceListingDto>>

    @DELETE("marketplace/listings/{id}")
    suspend fun deleteMarketplaceListing(
        @Path("id") listingId: String
    ): Response<ApiResponse<MarketplaceDeleteResultDto>>

    @POST("marketplace/listings/{id}/events")
    suspend fun trackMarketplaceListingEvent(
        @Path("id") listingId: String,
        @Body body: MarketplaceEventRequest
    ): Response<ApiResponse<MarketplaceEventCountsDto>>

    @POST("marketplace/uploads/presign")
    suspend fun presignMarketplaceUpload(
        @Body body: MarketplacePresignRequest
    ): Response<ApiResponse<MarketplacePresignedUploadDto>>

    @POST("marketplace/music/licences")
    suspend fun registerMarketplaceMusicLicence(
        @Body body: RegisterMusicLicenceRequest
    ): Response<ApiResponse<MusicRightsDto>>

    @POST("marketplace/models/licences")
    suspend fun registerMarketplaceModelLicence(
        @Body body: RegisterModelLicenceRequest
    ): Response<ApiResponse<ModelLicenceRegisteredResponse>>

    @POST("marketplace/videos/licences")
    suspend fun registerMarketplaceVideoLicence(
        @Body body: RegisterVideoLicenceRequest
    ): Response<ApiResponse<VideoRightsDto>>

    @GET("marketplace/nfts/contracts")
    suspend fun getMarketplaceNftContracts(): Response<ApiResponse<List<NftContractConfigDto>>>

    @POST("marketplace/nfts/mint")
    suspend fun mintOrVerifyMarketplaceNft(
        @Body body: MintMarketplaceNftRequest
    ): Response<ApiResponse<MarketplaceNftDto>>

    @GET("marketplace/nfts/{tokenId}")
    suspend fun getMarketplaceNftDetails(
        @Path("tokenId") tokenId: String
    ): Response<ApiResponse<MarketplaceNftDto>>

    @POST("marketplace/purchases")
    suspend fun purchaseMarketplaceListing(
        @Body body: CreateMarketplacePurchaseRequest
    ): Response<ApiResponse<MarketplacePurchaseResultDto>>

    @GET("marketplace/purchases/{purchaseId}")
    suspend fun getMarketplacePurchase(
        @Path("purchaseId") purchaseId: String
    ): Response<ApiResponse<MarketplacePurchaseLookupDto>>

    @GET("marketplace/purchases/{purchaseId}/certificate")
    suspend fun getMarketplacePurchaseCertificate(
        @Path("purchaseId") purchaseId: String
    ): Response<ApiResponse<LicenceCertificateDto>>

    @POST("marketplace/moderation/report")
    suspend fun reportMarketplaceListing(
        @Body body: MarketplaceReportRequest
    ): Response<ApiResponse<MarketplaceModerationRecordDto>>

    @GET("marketplace/moderation/status/{listingId}")
    suspend fun getMarketplaceModerationStatus(
        @Path("listingId") listingId: String
    ): Response<ApiResponse<MarketplaceModerationStatusDto>>

    @POST("marketplace/moderation/appeal")
    suspend fun submitMarketplaceAppeal(
        @Body body: MarketplaceAppealRequest
    ): Response<ApiResponse<MarketplaceModerationRecordDto>>

    @GET("marketplace/creator/dashboard")
    suspend fun getMarketplaceCreatorDashboard(): Response<ApiResponse<MarketplaceCreatorDashboardDto>>

    // DAO Governance & Ecosystem Cause Voting Endpoints
    @GET("dao/causes")
    suspend fun getDaoCauses(
        @Query("category") category: String? = null
    ): Response<ApiResponse<DaoCausesResponseDto>>

    @POST("dao/causes/{causeId}/vote")
    suspend fun castDaoVote(
        @Path("causeId") causeId: String,
        @Body body: CastDaoVoteRequest
    ): Response<ApiResponse<DaoVoteReceiptDto>>

    @GET("dao/votes/me")
    suspend fun getMyDaoVotes(): Response<ApiResponse<DaoMyVotesResponseDto>>

    // JapX Live Gifts Endpoints (Solana $JAP Animated Creator Rewards)
    @GET("gifts/catalog")
    suspend fun getLiveGiftCatalog(
        @Query("includeDisabled") includeDisabled: String? = null
    ): Response<ApiResponse<LiveGiftCatalogResponseDto>>

    @PATCH("gifts/catalog/{giftId}")
    suspend fun updateLiveGiftCatalogItem(
        @Path("giftId") giftId: String,
        @Body body: UpdateLiveGiftCatalogRequest
    ): Response<ApiResponse<LiveGiftCatalogItemDto>>

    @PATCH("gifts/settings")
    suspend fun updateLiveGiftSettings(
        @Body body: UpdateLiveGiftSettingsRequest
    ): Response<ApiResponse<LiveGiftSettingsDto>>

    @POST("livestreams/{liveId}/gifts/intent")
    suspend fun createLiveGiftIntent(
        @Path("liveId") liveId: String,
        @Body body: CreateLiveGiftIntentRequest
    ): Response<ApiResponse<LiveGiftIntentResponseDto>>

    @POST("livestreams/{liveId}/gifts/confirm")
    suspend fun confirmLiveGift(
        @Path("liveId") liveId: String,
        @Body body: ConfirmLiveGiftRequest
    ): Response<ApiResponse<ConfirmLiveGiftResponseDto>>

    @GET("livestreams/{liveId}/gifts")
    suspend fun getLivestreamGifts(
        @Path("liveId") liveId: String,
        @Query("creatorUserId") creatorUserId: String? = null
    ): Response<ApiResponse<LivestreamGiftsSummaryDto>>

    @POST("livestreams/{liveId}/gifts/goals")
    suspend fun createLiveGiftGoal(
        @Path("liveId") liveId: String,
        @Body body: CreateLiveGiftGoalRequest
    ): Response<ApiResponse<LiveGiftGoalDto>>

    @POST("livestreams/{liveId}/battles")
    suspend fun createLiveCreatorBattle(
        @Path("liveId") liveId: String,
        @Body body: CreateLiveCreatorBattleRequest
    ): Response<ApiResponse<LiveCreatorBattleDto>>

    @GET("creators/{creatorId}/gifts/dashboard")
    suspend fun getCreatorGiftDashboard(
        @Path("creatorId") creatorId: String
    ): Response<ApiResponse<CreatorGiftDashboardDto>>

    @GET("livestreams/{liveId}/gifts/replay")
    suspend fun getLiveGiftReplayHighlights(
        @Path("liveId") liveId: String,
        @Query("allowReplay") allowReplay: String? = "true"
    ): Response<ApiResponse<LiveGiftReplayResponseDto>>

    @POST("gifts/wallets/link")
    suspend fun linkMyGiftWallet(
        @Body body: LinkGiftWalletRequest
    ): Response<ApiResponse<LinkedWalletDto>>

    @GET("gifts/wallets/me")
    suspend fun getMyLinkedGiftWallets(): Response<ApiResponse<LinkedWalletsResponseDto>>

    // Four-Creator Live Battle & WebRTC SFU Endpoints
    @POST("battles/rooms")
    suspend fun createCreatorBattleRoom(
        @Body body: CreateCreatorBattleRoomRequest
    ): Response<ApiResponse<CreateBattleRoomResponseDto>>

    @GET("battles/invitations/me")
    suspend fun getMyBattleInvitations(): Response<ApiResponse<BattleInvitationsListDto>>

    @GET("battles/history")
    suspend fun getBattleHistory(
        @Query("userId") userId: String? = null,
        @Query("liveId") liveId: String? = null,
        @Query("limit") limit: Int? = 20
    ): Response<ApiResponse<BattleHistoryListDto>>

    @GET("livestreams/{liveId}/battle-room")
    suspend fun getActiveBattleRoomForLive(
        @Path("liveId") liveId: String
    ): Response<ApiResponse<BattleRoomEnvelopeDto>>

    @GET("battles/{battleId}")
    suspend fun getBattleRoom(
        @Path("battleId") battleId: String
    ): Response<ApiResponse<BattleRoomEnvelopeDto>>

    @POST("battles/{battleId}/invitations/respond")
    suspend fun respondToBattleInvitation(
        @Path("battleId") battleId: String,
        @Body body: RespondBattleInvitationRequest
    ): Response<ApiResponse<BattleRoomEnvelopeDto>>

    @POST("battles/{battleId}/join")
    suspend fun joinBattleRoom(
        @Path("battleId") battleId: String,
        @Body body: JoinBattleRoomRequest = JoinBattleRoomRequest()
    ): Response<ApiResponse<JoinBattleRoomResponseDto>>

    @POST("battles/{battleId}/reconnect")
    suspend fun reconnectBattleRoom(
        @Path("battleId") battleId: String,
        @Body body: JoinBattleRoomRequest = JoinBattleRoomRequest()
    ): Response<ApiResponse<JoinBattleRoomResponseDto>>

    @POST("battles/{battleId}/leave")
    suspend fun leaveBattleRoom(
        @Path("battleId") battleId: String,
        @Body body: LeaveBattleRoomRequest = LeaveBattleRoomRequest()
    ): Response<ApiResponse<BattleRoomEnvelopeDto>>

    @POST("battles/{battleId}/start")
    suspend fun startBattleRoom(
        @Path("battleId") battleId: String,
        @Body body: StartBattleRoomRequest = StartBattleRoomRequest()
    ): Response<ApiResponse<BattleRoomEnvelopeDto>>

    @POST("battles/{battleId}/end")
    suspend fun endBattleRoom(
        @Path("battleId") battleId: String
    ): Response<ApiResponse<BattleRoomEnvelopeDto>>

    @POST("battles/{battleId}/cancel")
    suspend fun cancelBattleRoom(
        @Path("battleId") battleId: String
    ): Response<ApiResponse<BattleRoomEnvelopeDto>>

    @POST("battles/{battleId}/media/session")
    suspend fun issueBattleMediaSession(
        @Path("battleId") battleId: String
    ): Response<ApiResponse<BattleSfuSessionEnvelopeDto>>

    @POST("battles/{battleId}/media/signal")
    suspend fun relayBattleSignal(
        @Path("battleId") battleId: String,
        @Body body: RelayBattleSignalRequest
    ): Response<ApiResponse<BattleSfuSignalEnvelopeDto>>

    @PATCH("battles/{battleId}/media/state")
    suspend fun updateBattleMediaState(
        @Path("battleId") battleId: String,
        @Body body: UpdateBattleMediaStateRequest
    ): Response<ApiResponse<BattleRoomEnvelopeDto>>
}

@JsonClass(generateAdapter = false)
data class MarketplaceCategoryDto(
    val id: String = "",
    val slug: String = "",
    val displayName: String = "",
    val assetType: String = "NFT_ART",
    val description: String = "",
    val sortOrder: Int = 0
)

@JsonClass(generateAdapter = false)
data class MarketplaceCollectionDto(
    val id: String = "",
    val creatorUserId: String = "",
    val name: String = "",
    val slug: String = "",
    val description: String = "",
    val coverImageUrl: String? = null,
    val assetType: String = "NFT_ART",
    val network: String? = null,
    val contractAddress: String? = null,
    val isVerified: Boolean = false,
    val createdAt: String = ""
)

@JsonClass(generateAdapter = false)
data class CreateMarketplaceCollectionRequest(
    val name: String,
    val description: String = "",
    val coverImageUrl: String? = null,
    val assetType: String,
    val network: String? = null,
    val contractAddress: String? = null
)

@JsonClass(generateAdapter = false)
data class CollaboratorSplitDto(
    val name: String = "",
    val userId: String? = null,
    val walletAddress: String? = null,
    val role: String = "Contributor",
    val shareBps: Int = 0
)

@JsonClass(generateAdapter = false)
data class MusicRightsDto(
    val id: String = "",
    val listingId: String = "",
    val rightsCategory: String = "",
    val artistName: String = "",
    val trackTitle: String = "",
    val albumTitle: String? = null,
    val isrcCode: String? = null,
    val bpm: Int? = null,
    val durationSeconds: Int = 0,
    val masterSplitBps: Int = 0,
    val publishingSplitBps: Int = 0,
    val collaborators: List<CollaboratorSplitDto> = emptyList(),
    val territory: String = "Worldwide",
    val durationTerm: String = "Perpetual",
    val commercialUseAllowed: Boolean = true,
    val stemsIncluded: Boolean = false,
    val copyrightAssignmentIncluded: Boolean = false,
    val authorityDeclaration: String = "",
    val protectedPreviewUrl: String = ""
)

@JsonClass(generateAdapter = false)
data class PhotoRightsDto(
    val id: String = "",
    val listingId: String = "",
    val licenceCategory: String = "",
    val photographerName: String = "",
    val photographerCopyrightRetained: Boolean = true,
    val modelName: String = "",
    val modelReleaseId: String = "",
    val contentStyle: String = "EDITORIAL",
    val usageScope: String = "",
    val territory: String = "Worldwide",
    val durationTerm: String = "12 Months",
    val isExclusive: Boolean = false,
    val exclusiveLockedUntil: String? = null
)

@JsonClass(generateAdapter = false)
data class VideoRightsDto(
    val id: String = "",
    val listingId: String = "",
    val licenceCategory: String = "",
    val resolution: String = "",
    val frameRate: Int = 30,
    val durationSeconds: Int = 0,
    val aspectRatio: String = "16:9",
    val audioIncluded: Boolean = true,
    val territory: String = "Worldwide",
    val durationTerm: String = "Perpetual",
    val protectedPreviewUrl: String = ""
)

@JsonClass(generateAdapter = false)
data class NftAttributeDto(
    val trait_type: String = "",
    val value: String = ""
)

@JsonClass(generateAdapter = false)
data class MarketplaceNftDto(
    val id: String = "",
    val listingId: String = "",
    val creatorUserId: String = "",
    val network: String = "",
    val tokenStandard: String = "",
    val contractAddress: String = "",
    val tokenId: String? = null,
    val mintStatus: String = "PREPARED",
    val mintTxHash: String? = null,
    val ownerWalletAddress: String? = null,
    val metadataUri: String = "",
    val contentHash: String = "",
    val licenceReference: String = "",
    val verifiedBlockNumber: Long? = null,
    val mintedAt: String? = null
)

@JsonClass(generateAdapter = false)
data class MarketplaceListingDto(
    val id: String = "",
    val creatorUserId: String = "",
    val creatorHandle: String = "",
    val collectionId: String? = null,
    val categoryId: String? = null,
    val assetType: String = "NFT_ART",
    val title: String = "",
    val description: String = "",
    val previewImageUrl: String = "",
    val protectedPreviewUrl: String? = null,
    val primaryMediaId: String? = null,
    val licenceType: String = "COMMERCIAL_LICENCE",
    val licenceDisplayLabel: String = "Commercial Licence",
    val rightsSummary: String = "",
    val priceJapRaw: String = "0",
    val priceJapFormatted: String = "0",
    val priceJapDecimals: Int = 6,
    val paymentAssetId: String = "sol_jap",
    val network: String = "Solana",
    val sellerWalletAddress: String = "",
    val royaltyBps: Int = 500,
    val supplyTotal: Int = 1,
    val supplyRemaining: Int = 1,
    val isForSale: Boolean = true,
    val isExclusive: Boolean = false,
    val hasActivePurchases: Boolean = false,
    val verificationStatus: String = "UNVERIFIED",
    val isVerifiedSeller: Boolean = false,
    val moderationStatus: String = "APPROVED",
    val listingStatus: String = "PUBLISHED",
    val copyrightNotice: String = "",
    val tags: List<String> = emptyList(),
    val viewsCount: Long = 0,
    val previewPlaysCount: Long = 0,
    val purchasesCount: Long = 0,
    val nft: MarketplaceNftDto? = null,
    val musicRights: MusicRightsDto? = null,
    val photoRights: PhotoRightsDto? = null,
    val videoRights: VideoRightsDto? = null,
    val createdAt: String = "",
    val updatedAt: String = ""
)

@JsonClass(generateAdapter = false)
data class MarketplaceTrendingCreatorDto(
    val creatorUserId: String = "",
    val creatorHandle: String = "",
    val isVerifiedSeller: Boolean = false,
    val listingsCount: Int = 0,
    val salesCount: Long = 0
)

@JsonClass(generateAdapter = false)
data class MarketplaceVerifiedSellerDto(
    val creatorUserId: String = "",
    val creatorHandle: String = "",
    val isVerifiedSeller: Boolean = false,
    val verificationStatus: String = "UNVERIFIED"
)

@JsonClass(generateAdapter = false)
data class MarketplacePaymentConfigDto(
    val defaultAssetId: String = "sol_jap",
    val solanaJapMint: String = ""
)

@JsonClass(generateAdapter = false)
data class MarketplaceCatalogResponse(
    val items: List<MarketplaceListingDto> = emptyList(),
    val trendingCreators: List<MarketplaceTrendingCreatorDto> = emptyList(),
    val featuredCollections: List<MarketplaceCollectionDto> = emptyList(),
    val featuredVerifiedSellers: List<MarketplaceVerifiedSellerDto> = emptyList(),
    val totalCount: Int = 0,
    val paymentConfig: MarketplacePaymentConfigDto? = null
)

@JsonClass(generateAdapter = false)
data class CreateMarketplaceListingRequest(
    val assetType: String,
    val title: String,
    val description: String,
    val previewImageUrl: String,
    val protectedPreviewUrl: String? = null,
    val primaryMediaId: String? = null,
    val collectionId: String? = null,
    val categoryId: String? = null,
    val licenceType: String,
    val priceJapRaw: String,
    val priceJapDecimals: Int = 6,
    val paymentAssetId: String = "sol_jap",
    val network: String = "Solana",
    val sellerWalletAddress: String,
    val royaltyBps: Int = 500,
    val supplyTotal: Int = 1,
    val isExclusive: Boolean = false,
    val copyrightNotice: String? = null,
    val tags: List<String> = emptyList(),
    val publishImmediately: Boolean = true
)

@JsonClass(generateAdapter = false)
data class UpdateMarketplaceListingRequest(
    val title: String? = null,
    val description: String? = null,
    val priceJapRaw: String? = null,
    val isForSale: Boolean? = null,
    val licenceType: String? = null,
    val listingStatus: String? = null
)

@JsonClass(generateAdapter = false)
data class MarketplaceDeleteResultDto(
    val listingId: String = "",
    val status: String = ""
)

@JsonClass(generateAdapter = false)
data class MarketplaceEventRequest(
    val eventType: String
)

@JsonClass(generateAdapter = false)
data class MarketplaceEventCountsDto(
    val viewsCount: Long = 0,
    val previewPlaysCount: Long = 0
)

@JsonClass(generateAdapter = false)
data class MarketplacePresignRequest(
    val fileName: String,
    val mimeType: String,
    val fileSizeBytes: Long,
    val mediaRole: String,
    val listingId: String? = null,
    val contentSha256: String? = null
)

@JsonClass(generateAdapter = false)
data class MarketplacePresignedUploadDto(
    val mediaId: String = "",
    val uploadUrl: String = "",
    val objectKey: String = "",
    val publicPreviewUrl: String? = null,
    val lockedObjectKey: String? = null,
    val contentSha256: String = "",
    val expiresInSeconds: Int = 900
)

@JsonClass(generateAdapter = false)
data class RegisterMusicLicenceRequest(
    val listingId: String,
    val rightsCategory: String,
    val artistName: String,
    val trackTitle: String,
    val albumTitle: String? = null,
    val isrcCode: String? = null,
    val bpm: Int? = null,
    val durationSeconds: Int,
    val masterSplitBps: Int,
    val publishingSplitBps: Int,
    val collaborators: List<CollaboratorSplitDto> = emptyList(),
    val territory: String = "Worldwide",
    val durationTerm: String = "Perpetual",
    val commercialUseAllowed: Boolean = true,
    val stemsIncluded: Boolean = false,
    val copyrightAssignmentIncluded: Boolean = false,
    val authorityDeclaration: String,
    val protectedPreviewUrl: String,
    val lockedMasterKey: String
)

@JsonClass(generateAdapter = false)
data class RegisterModelLicenceRequest(
    val listingId: String,
    val licenceCategory: String,
    val photographerName: String,
    val photographerCopyrightRetained: Boolean = true,
    val modelLegalName: String,
    val modelStageName: String? = null,
    val modelAgeVerified: Boolean,
    val consentSigned: Boolean,
    val releaseDocumentUrl: String,
    val releaseDocumentSha256: String,
    val signedDate: String,
    val contentStyle: String = "EDITORIAL",
    val usageScope: String,
    val territory: String = "Worldwide",
    val durationTerm: String = "12 Months",
    val isExclusive: Boolean = false
)

@JsonClass(generateAdapter = false)
data class ModelReleaseDto(
    val id: String = "",
    val verificationStatus: String = "PENDING",
    val modelAgeVerified: Boolean = false,
    val consentSigned: Boolean = false
)

@JsonClass(generateAdapter = false)
data class ModelLicenceRegisteredResponse(
    val photoRights: PhotoRightsDto? = null,
    val modelRelease: ModelReleaseDto? = null
)

@JsonClass(generateAdapter = false)
data class RegisterVideoLicenceRequest(
    val listingId: String,
    val licenceCategory: String,
    val resolution: String,
    val frameRate: Int,
    val durationSeconds: Int,
    val aspectRatio: String = "16:9",
    val audioIncluded: Boolean = true,
    val territory: String = "Worldwide",
    val durationTerm: String = "Perpetual",
    val protectedPreviewUrl: String,
    val lockedMasterKey: String
)

@JsonClass(generateAdapter = false)
data class NftContractConfigDto(
    val network: String = "",
    val tokenStandard: String = "",
    val contractAddress: String = "",
    val configured: Boolean = false
)

@JsonClass(generateAdapter = false)
data class MintMarketplaceNftRequest(
    val listingId: String,
    val network: String,
    val tokenStandard: String,
    val contractAddress: String? = null,
    val ownerWalletAddress: String,
    val mintTxHash: String? = null,
    val tokenId: String? = null,
    val metadataUri: String? = null,
    val collectionName: String? = null,
    val attributes: List<NftAttributeDto> = emptyList(),
    val contentHash: String,
    val licenceReference: String? = null
)

@JsonClass(generateAdapter = false)
data class CreateMarketplacePurchaseRequest(
    val listingId: String,
    val buyerWalletAddress: String,
    val assetId: String,
    val amountRaw: String,
    val decimals: Int,
    val transactionSignature: String,
    val idempotencyKey: String,
    val licenceAccepted: Boolean
)

@JsonClass(generateAdapter = false)
data class MarketplacePurchaseDto(
    val id: String = "",
    val listingId: String = "",
    val listingTitle: String = "",
    val assetType: String = "",
    val buyerUserId: String = "",
    val sellerUserId: String = "",
    val buyerWalletAddress: String = "",
    val sellerWalletAddress: String = "",
    val assetId: String = "sol_jap",
    val network: String = "Solana",
    val totalPaidRaw: String = "0",
    val totalPaidFormatted: String = "0",
    val platformFeeRaw: String = "0",
    val platformFeeFormatted: String = "0",
    val royaltyAmountRaw: String = "0",
    val royaltyAmountFormatted: String = "0",
    val sellerPayoutRaw: String = "0",
    val sellerPayoutFormatted: String = "0",
    val decimals: Int = 6,
    val transactionSignature: String = "",
    val idempotencyKey: String = "",
    val settlementState: String = "COMPLETED",
    val licenceAccepted: Boolean = true,
    val escrowStatus: String = "RELEASED",
    val createdAt: String = "",
    val completedAt: String? = null
)

@JsonClass(generateAdapter = false)
data class LicenceCertificateDto(
    val id: String = "",
    val purchaseId: String = "",
    val listingId: String = "",
    val buyerUserId: String = "",
    val sellerUserId: String = "",
    val licenceType: String = "",
    val licenceDisplayLabel: String = "",
    val certificateCode: String = "",
    val territory: String = "",
    val durationTerm: String = "",
    val isExclusive: Boolean = false,
    val copyrightTransferred: Boolean = false,
    val rightsSummary: String = "",
    val assetTitle: String = "",
    val transactionSignature: String = "",
    val unlockedDownloadKey: String? = null,
    val issuedAt: String = ""
)

@JsonClass(generateAdapter = false)
data class MarketplacePurchaseResultDto(
    val purchase: MarketplacePurchaseDto,
    val certificate: LicenceCertificateDto,
    val created: Boolean = true
)

@JsonClass(generateAdapter = false)
data class MarketplacePurchaseLookupDto(
    val purchase: MarketplacePurchaseDto,
    val certificate: LicenceCertificateDto? = null
)

@JsonClass(generateAdapter = false)
data class MarketplaceReportRequest(
    val listingId: String,
    val reasonCode: String,
    val details: String
)

@JsonClass(generateAdapter = false)
data class MarketplaceAppealRequest(
    val listingId: String,
    val explanation: String,
    val evidenceUrl: String? = null
)

@JsonClass(generateAdapter = false)
data class MarketplaceModerationRecordDto(
    val id: String = "",
    val listingId: String = "",
    val source: String = "",
    val reasonCode: String = "",
    val details: String = "",
    val decision: String = "",
    val reviewerNotes: String? = null,
    val createdAt: String = ""
)

@JsonClass(generateAdapter = false)
data class MarketplaceModerationStatusDto(
    val listingId: String = "",
    val moderationStatus: String = "",
    val listingStatus: String = "",
    val history: List<MarketplaceModerationRecordDto> = emptyList()
)

@JsonClass(generateAdapter = false)
data class MarketplaceDashboardSummaryDto(
    val totalListings: Int = 0,
    val publishedListings: Int = 0,
    val pendingReviewListings: Int = 0,
    val totalViews: Long = 0,
    val totalPreviews: Long = 0,
    val totalSalesCount: Int = 0,
    val conversionRatePercent: Double = 0.0,
    val grossVolumeFormatted: String = "0",
    val platformFeesFormatted: String = "0",
    val netEarningsFormatted: String = "0",
    val royaltyEarningsFormatted: String = "0"
)

@JsonClass(generateAdapter = false)
data class MarketplaceCollectionPurchaseItemDto(
    val purchase: MarketplacePurchaseDto,
    val certificate: LicenceCertificateDto? = null,
    val listing: MarketplaceListingDto? = null
)

@JsonClass(generateAdapter = false)
data class MarketplaceCreatorDashboardDto(
    val userId: String = "",
    val summary: MarketplaceDashboardSummaryDto = MarketplaceDashboardSummaryDto(),
    val myListings: List<MarketplaceListingDto> = emptyList(),
    val mySales: List<MarketplacePurchaseDto> = emptyList(),
    val myCollection: List<MarketplaceCollectionPurchaseItemDto> = emptyList()
)

@JsonClass(generateAdapter = false)
data class DaoTreasuryConfigDto(
    val solanaTreasuryAddress: String = "",
    val ethereumTreasuryAddress: String = "",
    val solanaJapMint: String = "",
    val ethereumJapContract: String = ""
)

@JsonClass(generateAdapter = false)
data class DaoCauseDto(
    val id: String = "",
    val proposalCode: String = "",
    val title: String = "",
    val summary: String = "",
    val category: String = "Creator Economy",
    val proposerJapId: String = "",
    val proposerDisplay: String = "",
    val impactHighlights: List<String> = emptyList(),
    val votingFeeJap: String = "1",
    val votesFor: Int = 0,
    val votesAgainst: Int = 0,
    val quorumVotes: Int = 100,
    val totalFeeCollectedRaw: String = "0",
    val feeDecimals: Int = 9,
    val status: String = "ACTIVE",
    val deadlineLabel: String = "",
    val closesAtEpochMs: Long = 0L
)

@JsonClass(generateAdapter = false)
data class DaoCausesResponseDto(
    val items: List<DaoCauseDto> = emptyList(),
    val treasuryConfig: DaoTreasuryConfigDto? = null
)

@JsonClass(generateAdapter = false)
data class CastDaoVoteRequest(
    val choice: String,
    val japIdDomain: String,
    val voterWalletAddress: String,
    val assetId: String,
    val network: String,
    val feeAmountRaw: String,
    val feeDecimals: Int,
    val transactionSignature: String,
    val ballotMessage: String,
    val ballotSignatureProof: String,
    val idempotencyKey: String
)

@JsonClass(generateAdapter = false)
data class DaoVoteReceiptDto(
    val id: String = "",
    val causeId: String = "",
    val causeTitle: String = "",
    val proposalCode: String = "",
    val choice: String = "FOR",
    val voterJapId: String = "",
    val voterWalletAddress: String = "",
    val assetId: String = "sol_jap",
    val network: String = "Solana",
    val feeAmountJap: String = "1",
    val feeAmountRaw: String = "0",
    val feeDecimals: Int = 9,
    val transactionSignature: String = "",
    val ballotSignatureProof: String = "",
    val idempotencyKey: String = "",
    val createdAtEpochMs: Long = 0L
)

@JsonClass(generateAdapter = false)
data class DaoMyVotesResponseDto(
    val items: List<DaoVoteReceiptDto> = emptyList()
)

@JsonClass(generateAdapter = false)
data class LiveGiftCatalogItemDto(
    val giftId: String = "",
    val name: String = "",
    val category: String = "Starter",
    val rarity: String = "Common",
    val priceJap: Long = 10L,
    val isFixedPrice: Boolean = false,
    val referenceIconUrl: String = "",
    val animationAssetKey: String = "",
    val soundAssetKey: String = "",
    val durationMs: Long = 1000L,
    val celebrationType: String = "NONE",
    val enabled: Boolean = true,
    val sortOrder: Int = 0
)

@JsonClass(generateAdapter = false)
data class LiveGiftSettingsDto(
    val platformFeeBps: Int = 0,
    val commissionApproved: Boolean = false,
    val updatedByAdmin: String? = null,
    val updatedAt: String = ""
)

@JsonClass(generateAdapter = false)
data class LiveGiftCatalogResponseDto(
    val items: List<LiveGiftCatalogItemDto> = emptyList(),
    val settings: LiveGiftSettingsDto? = null
)

@JsonClass(generateAdapter = false)
data class UpdateLiveGiftCatalogRequest(
    val priceJap: Long? = null,
    val enabled: Boolean? = null,
    val sortOrder: Int? = null,
    val durationMs: Long? = null
)

@JsonClass(generateAdapter = false)
data class UpdateLiveGiftSettingsRequest(
    val platformFeeBps: Int,
    val commissionApproved: Boolean
)

@JsonClass(generateAdapter = false)
data class CreateLiveGiftIntentRequest(
    val giftId: String,
    val quantity: Int,
    val creatorUserId: String,
    val creatorDisplayName: String,
    val senderDisplayName: String,
    val senderSolanaAddress: String,
    val recipientSolanaAddress: String,
    val assetId: String = "sol_jap",
    val assetSymbol: String = "JAP",
    val network: String = "Solana",
    val mintOrContractAddress: String,
    val idempotencyKey: String,
    val battleId: String? = null
)

@JsonClass(generateAdapter = false)
data class ConfirmLiveGiftRequest(
    val intentId: String? = null,
    val giftId: String,
    val quantity: Int,
    val creatorUserId: String,
    val creatorDisplayName: String,
    val senderDisplayName: String,
    val senderSolanaAddress: String,
    val recipientSolanaAddress: String,
    val assetId: String = "sol_jap",
    val assetSymbol: String = "JAP",
    val network: String = "Solana",
    val mintOrContractAddress: String,
    val expectedAmountRaw: String,
    val expectedDecimals: Int,
    val transactionSignature: String,
    val idempotencyKey: String,
    val battleId: String? = null
)

@JsonClass(generateAdapter = false)
data class LiveGiftTransactionDto(
    val id: String = "",
    val liveId: String = "",
    val senderUserId: String = "",
    val senderDisplayName: String = "",
    val creatorUserId: String = "",
    val creatorDisplayName: String = "",
    val giftId: String = "",
    val giftName: String = "",
    val quantity: Int = 1,
    val unitPriceJap: Long = 0L,
    val totalPriceJap: Long = 0L,
    val totalJapRaw: String = "0",
    val decimals: Int = 6,
    val platformFeeBps: Int = 0,
    val platformFeeRaw: String = "0",
    val creatorNetRaw: String = "0",
    val transactionSignature: String? = null,
    val idempotencyKey: String = "",
    val status: String = "CONFIRMED",
    val createdAt: String = "",
    val confirmedAt: String? = null
)

@JsonClass(generateAdapter = false)
data class LiveGiftIntentResponseDto(
    val intent: LiveGiftTransactionDto = LiveGiftTransactionDto(),
    val created: Boolean = true
)

@JsonClass(generateAdapter = false)
data class VerifiedRealtimeGiftEventDto(
    val eventId: String = "",
    val liveId: String = "",
    val transactionId: String = "",
    val giftId: String = "",
    val giftName: String = "",
    val quantity: Int = 1,
    val totalPriceJap: Long = 0L,
    val senderUserId: String = "",
    val senderDisplayName: String = "",
    val creatorUserId: String = "",
    val creatorDisplayName: String = "",
    val celebrationType: String = "NONE",
    val durationMs: Long = 1000L,
    val elephantClubAwarded: Boolean = false,
    val transactionSignature: String = "",
    val serverTimestamp: String = "",
    val serverSignature: String = ""
)

@JsonClass(generateAdapter = false)
data class ConfirmLiveGiftResponseDto(
    val transaction: LiveGiftTransactionDto = LiveGiftTransactionDto(),
    val created: Boolean = true,
    val realtimeEvent: VerifiedRealtimeGiftEventDto? = null
)

@JsonClass(generateAdapter = false)
data class LiveGiftGoalDto(
    val id: String = "",
    val liveId: String = "",
    val creatorUserId: String = "",
    val title: String = "",
    val goalType: String = "JAP_TOTAL",
    val targetGiftId: String? = null,
    val targetAmount: Long = 100L,
    val currentAmount: Long = 0L,
    val status: String = "ACTIVE"
)

@JsonClass(generateAdapter = false)
data class CreateLiveGiftGoalRequest(
    val title: String,
    val goalType: String,
    val targetGiftId: String? = null,
    val targetAmount: Long
)

@JsonClass(generateAdapter = false)
data class LiveCreatorBattleDto(
    val id: String = "",
    val liveId: String = "",
    val leftCreatorId: String = "",
    val leftCreatorName: String = "",
    val rightCreatorId: String = "",
    val rightCreatorName: String = "",
    val leftScoreJap: Long = 0L,
    val rightScoreJap: Long = 0L,
    val startsAt: String = "",
    val endsAt: String = "",
    val status: String = "ACTIVE"
)

@JsonClass(generateAdapter = false)
data class CreateLiveCreatorBattleRequest(
    val leftCreatorId: String,
    val leftCreatorName: String,
    val rightCreatorId: String,
    val rightCreatorName: String,
    val durationSeconds: Int = 180
)

@JsonClass(generateAdapter = false)
data class SupporterLeaderboardEntryDto(
    val senderUserId: String = "",
    val senderDisplayName: String = "",
    val totalJap: Long = 0L,
    val giftCount: Int = 0,
    val rank: String = "New Supporter",
    val isTopSupporter: Boolean = false
)

@JsonClass(generateAdapter = false)
data class ElephantClubBadgeDto(
    val creatorUserId: String = "",
    val awardedBySenderId: String = "",
    val awardedBySenderName: String = "",
    val giftTransactionId: String = "",
    val awardedAt: String = "",
    val expiresAt: String = ""
)

@JsonClass(generateAdapter = false)
data class LivestreamGiftsSummaryDto(
    val liveId: String = "",
    val totalJap: Long = 0L,
    val totalGiftsCount: Int = 0,
    val gifts: List<LiveGiftTransactionDto> = emptyList(),
    val leaderboard: List<SupporterLeaderboardEntryDto> = emptyList(),
    val goals: List<LiveGiftGoalDto> = emptyList(),
    val activeBattle: LiveCreatorBattleDto? = null,
    val activeBattleRoom: CreatorBattleRoomDto? = null,
    val elephantClubBadge: ElephantClubBadgeDto? = null
)

@JsonClass(generateAdapter = false)
data class GiftMilestoneDto(
    val id: String = "",
    val title: String = "",
    val thresholdJap: Long = 0L,
    val achieved: Boolean = false
)

@JsonClass(generateAdapter = false)
data class CreatorGiftDashboardDto(
    val creatorUserId: String = "",
    val totalConfirmedGifts: Int = 0,
    val totalGrossJap: Long = 0L,
    val totalGrossRaw: String = "0",
    val totalCreatorNetRaw: String = "0",
    val totalPlatformFeeRaw: String = "0",
    val commissionSettings: LiveGiftSettingsDto? = null,
    val elephantClubBadge: ElephantClubBadgeDto? = null,
    val topSupporters: List<SupporterLeaderboardEntryDto> = emptyList(),
    val milestones: List<GiftMilestoneDto> = emptyList(),
    val recentConfirmedGifts: List<LiveGiftTransactionDto> = emptyList()
)

@JsonClass(generateAdapter = false)
data class LiveGiftReplayResponseDto(
    val liveId: String = "",
    val items: List<LiveGiftTransactionDto> = emptyList()
)

@JsonClass(generateAdapter = false)
data class LinkGiftWalletRequest(
    val solanaAddress: String,
    val walletRole: String = "LINKED"
)

@JsonClass(generateAdapter = false)
data class LinkedWalletDto(
    val userId: String = "",
    val solanaAddress: String = "",
    val walletRole: String = "LINKED",
    val verified: Boolean = true,
    val createdAt: String = ""
)

@JsonClass(generateAdapter = false)
data class LinkedWalletsResponseDto(
    val userId: String = "",
    val wallets: List<LinkedWalletDto> = emptyList()
)

@JsonClass(generateAdapter = false)
data class BattleInviteInputDto(
    val userId: String,
    val displayName: String,
    val handle: String? = null,
    val team: String? = null
)

@JsonClass(generateAdapter = false)
data class CreateCreatorBattleRoomRequest(
    val liveId: String,
    val mode: String = "FFA",
    val durationSeconds: Int = 180,
    val invitedCreators: List<BattleInviteInputDto> = emptyList()
)

@JsonClass(generateAdapter = false)
data class CreatorBattleParticipantDto(
    val id: String = "",
    val battleId: String = "",
    val userId: String = "",
    val displayName: String = "",
    val handle: String? = null,
    val liveId: String? = null,
    val role: String = "CHALLENGER",
    val team: String? = null,
    val slotIndex: Int = 0,
    val status: String = "INVITED",
    val connectionState: String = "DISCONNECTED",
    val audioMuted: Boolean = false,
    val videoEnabled: Boolean = true,
    val scoreJap: Long = 0L,
    val invitedAt: String = "",
    val acceptedAt: String? = null,
    val joinedAt: String? = null,
    val leftAt: String? = null
)

@JsonClass(generateAdapter = false)
data class CreatorBattleRoomDto(
    val id: String = "",
    val liveId: String = "",
    val hostUserId: String = "",
    val hostDisplayName: String = "",
    val mode: String = "FFA",
    val status: String = "LOBBY",
    val durationSeconds: Int = 180,
    val winnerUserId: String? = null,
    val winnerTeam: String? = null,
    val isTie: Boolean = false,
    val startsAt: String? = null,
    val endsAt: String? = null,
    val endedAt: String? = null,
    val createdAt: String = "",
    val updatedAt: String = "",
    val participants: List<CreatorBattleParticipantDto> = emptyList(),
    val teamAlphaScoreJap: Long = 0L,
    val teamBetaScoreJap: Long = 0L,
    val hostLiveId: String? = null,
    val title: String? = null,
    val winningTeam: String? = null
)

@JsonClass(generateAdapter = false)
data class BattleIceServerDto(
    val urls: List<String> = emptyList(),
    val username: String? = null,
    val credential: String? = null
)

@JsonClass(generateAdapter = false)
data class BattleMediaSessionDto(
    val provider: String = "built_in_webrtc_sfu",
    val battleId: String = "",
    val roomId: String = "",
    val userId: String = "",
    val slotIndex: Int = 0,
    val sfuEndpointUrl: String = "",
    val participantToken: String = "",
    val reconnectToken: String = "",
    val iceServers: List<BattleIceServerDto> = emptyList(),
    val maxParticipants: Int = 4,
    val expiresAt: String = "",
    val participantUserId: String? = null,
    val issuedAt: String? = null
)

@JsonClass(generateAdapter = false)
data class BattleInvitationDto(
    val battleId: String = "",
    val liveId: String = "",
    val hostUserId: String = "",
    val hostDisplayName: String = "",
    val mode: String = "FFA",
    val durationSeconds: Int = 180,
    val roomStatus: String = "LOBBY",
    val participantStatus: String = "INVITED",
    val slotIndex: Int = 1,
    val team: String? = null,
    val invitedAt: String = "",
    val hostLiveId: String? = null,
    val title: String? = null
)

@JsonClass(generateAdapter = false)
data class CreateBattleRoomResponseDto(
    val room: CreatorBattleRoomDto = CreatorBattleRoomDto(),
    val invitations: List<CreatorBattleParticipantDto> = emptyList()
)

@JsonClass(generateAdapter = false)
data class BattleRoomEnvelopeDto(
    val room: CreatorBattleRoomDto? = null
)

@JsonClass(generateAdapter = false)
data class JoinBattleRoomRequest(
    val liveId: String? = null
)

@JsonClass(generateAdapter = false)
data class JoinBattleRoomResponseDto(
    val room: CreatorBattleRoomDto = CreatorBattleRoomDto(),
    val mediaSession: BattleMediaSessionDto = BattleMediaSessionDto()
)

@JsonClass(generateAdapter = false)
data class RespondBattleInvitationRequest(
    val accept: Boolean
)

@JsonClass(generateAdapter = false)
data class LeaveBattleRoomRequest(
    val disconnected: Boolean = false
)

@JsonClass(generateAdapter = false)
data class StartBattleRoomRequest(
    val durationSeconds: Int? = null
)

@JsonClass(generateAdapter = false)
data class BattleInvitationsListDto(
    val items: List<BattleInvitationDto> = emptyList()
)

@JsonClass(generateAdapter = false)
data class BattleHistoryListDto(
    val items: List<CreatorBattleRoomDto> = emptyList()
)

@JsonClass(generateAdapter = false)
data class BattleSfuSessionEnvelopeDto(
    val session: BattleMediaSessionDto = BattleMediaSessionDto()
)

@JsonClass(generateAdapter = false)
data class RelayBattleSignalRequest(
    val toUserId: String? = null,
    val signalType: String,
    val payload: Map<String, Any?> = emptyMap()
)

@JsonClass(generateAdapter = false)
data class BattleSfuSignalDto(
    val signalId: String = "",
    val battleId: String = "",
    val fromUserId: String = "",
    val toUserId: String? = null,
    val signalType: String = "",
    val payload: Map<String, Any?> = emptyMap(),
    val sentAt: String = "",
    val id: String? = null,
    val createdAt: String? = null
)

@JsonClass(generateAdapter = false)
data class BattleSfuSignalEnvelopeDto(
    val signal: BattleSfuSignalDto = BattleSfuSignalDto()
)

@JsonClass(generateAdapter = false)
data class UpdateBattleMediaStateRequest(
    val audioMuted: Boolean? = null,
    val videoEnabled: Boolean? = null,
    val connectionState: String? = null
)


