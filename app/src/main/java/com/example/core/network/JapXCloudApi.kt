package com.example.core.network

import com.squareup.moshi.JsonClass
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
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
    val avatarUrl: String? = null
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
}
