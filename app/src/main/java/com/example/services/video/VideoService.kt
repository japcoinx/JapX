package com.example.services.video

import com.example.core.data.InteractionManager
import com.example.core.data.RecommendationEngine
import com.example.core.network.FeedPageResponse
import com.example.core.network.JapXCloudApiClient
import com.example.core.network.JapXCloudSessionStore
import com.example.core.network.VideoItemDto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class FeedTab(val label: String) {
    FRIENDS("Friends"),
    FOLLOWING("Following"),
    FOR_YOU("For You")
}

data class VideoModel(
    val id: String,
    val url: String,
    val authorName: String,
    val isVerified: Boolean,
    val description: String,
    val likes: String,
    val comments: String,
    val audioTrack: String,
    val thumbnailUrl: String = "",
    val topic: String = "Crypto",
    val likesCount: Int = 0,
    val isLiked: Boolean = false,
    val commentsCount: Int = 0,
    val bookmarksCount: Int = 0,
    val isBookmarked: Boolean = false,
    val sharesCount: Int = 0,
    val isFollowingAuthor: Boolean = false,
    val authorAvatarUrl: String = "",
    val sourceWidthPx: Int = 0,
    val sourceHeightPx: Int = 0,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = 0L,
    val volume: Float = 1f,
    val textOverlay: String = "",
    val isUserUploaded: Boolean = false,
    val publicId: String? = null,
    val syncStatus: String = "PUBLISHED"
) {
    val prefersContainFit: Boolean
        get() = sourceWidthPx > 0 && sourceHeightPx > 0 && sourceWidthPx >= sourceHeightPx

    val isLocalDraft: Boolean
        get() = syncStatus == "LOCAL_DRAFT"
}

data class CloudFeedResult(
    val videos: List<VideoModel>,
    val nextCursor: String? = null,
    val hasMore: Boolean = false,
    val fromCloud: Boolean = false,
    val errorMessage: String? = null
)

class VideoService {
    fun getPreviewVideos(packageName: String = DEFAULT_PACKAGE_NAME): List<VideoModel> {
        val rawDemoUri = buildVibelyDemoUri(packageName)
        return listOf(
            VideoModel(
                id = "vibely_v1",
                url = rawDemoUri,
                authorName = "Aris.Crypto",
                isVerified = true,
                description = "Vibely HD engine live on #JapX. Encrypted chats integrated directly with your Japcoinpay wallet! #Crypto",
                likes = "24.8k",
                comments = "1402",
                audioTrack = "Original Audio - Aris Studio",
                thumbnailUrl = "https://images.unsplash.com/photo-1611162617474-5b21e879e113?w=500&q=80",
                topic = "Crypto",
                likesCount = 24800,
                commentsCount = 1402,
                bookmarksCount = 3120,
                sharesCount = 890,
                isFollowingAuthor = true,
                authorAvatarUrl = "https://images.unsplash.com/photo-1534528741775-53994a69daeb?w=200&q=80"
            ),
            VideoModel(
                id = "vibely_v2",
                url = "https://flutter.github.io/assets-for-api-docs/assets/videos/butterfly.mp4",
                authorName = "Jap.Community",
                isVerified = true,
                description = "Exploring the latest updates in our secure ecosystem. Drop a tip if you found this helpful! #JapCoin #Tech",
                likes = "23.9k",
                comments = "1417",
                audioTrack = "Secure Vibes - Jap Audio",
                thumbnailUrl = "https://images.unsplash.com/photo-1616469829941-c7200edec809?w=500&q=80",
                topic = "Tech",
                likesCount = 23900,
                commentsCount = 1417,
                bookmarksCount = 1940,
                sharesCount = 615,
                isFollowingAuthor = false,
                authorAvatarUrl = "https://images.unsplash.com/photo-1506794778202-cad84cf45f1d?w=200&q=80"
            ),
            VideoModel(
                id = "vibely_v3",
                url = "https://flutter.github.io/assets-for-api-docs/assets/videos/bee.mp4",
                authorName = "Vortex.Tech",
                isVerified = true,
                description = "Seamlessly switch between your private messages and the global feed. The future of decentralized social is here. #Tech",
                likes = "22.0k",
                comments = "1432",
                audioTrack = "Tech Sounds - Vortex",
                thumbnailUrl = "https://images.unsplash.com/photo-1516280440502-124b61b58a14?w=500&q=80",
                topic = "Tech",
                likesCount = 22000,
                commentsCount = 1432,
                bookmarksCount = 2750,
                sharesCount = 740,
                isFollowingAuthor = true,
                authorAvatarUrl = "https://images.unsplash.com/photo-1517841905240-472988babdf9?w=200&q=80"
            ),
            VideoModel(
                id = "vibely_v4",
                url = "https://www.w3schools.com/html/mov_bbb.mp4",
                authorName = "Crypto.Ninja",
                isVerified = true,
                description = "Market analysis for today. JAP is showing strong momentum on Web3 creator rails. #CryptoTrading #Crypto",
                likes = "21.1k",
                comments = "1447",
                audioTrack = "LoFi Beats - Ninja",
                thumbnailUrl = "https://images.unsplash.com/photo-1542204165-65bf26472b9b?w=500&q=80",
                topic = "Crypto",
                likesCount = 21100,
                commentsCount = 1447,
                bookmarksCount = 1520,
                sharesCount = 430,
                isFollowingAuthor = false,
                authorAvatarUrl = "https://images.unsplash.com/photo-1507003211169-0a1dd7228f2d?w=200&q=80",
                sourceWidthPx = 640,
                sourceHeightPx = 360
            ),
            VideoModel(
                id = "vibely_v5",
                url = "https://media.w3.org/2010/05/sintel/trailer.mp4",
                authorName = "Jap.Official",
                isVerified = true,
                description = "Sneak peek of the Creator Studio short-video tools built for digital artists on JapX. #Creator #Art",
                likes = "20.2k",
                comments = "1462",
                audioTrack = "Cinematic Track - Official",
                thumbnailUrl = "https://images.unsplash.com/photo-1550745165-9bc0b252726f?w=500&q=80",
                topic = "Art",
                likesCount = 20200,
                commentsCount = 1462,
                bookmarksCount = 4180,
                sharesCount = 1120,
                isFollowingAuthor = true,
                authorAvatarUrl = "https://images.unsplash.com/photo-1539571696357-5a69c17a67c6?w=200&q=80",
                sourceWidthPx = 854,
                sourceHeightPx = 480
            )
        )
    }

    suspend fun fetchCloudFeedPage(
        tab: FeedTab = FeedTab.FOR_YOU,
        cursor: String? = null,
        page: Int = 0,
        pageSize: Int = 10,
        apiBaseUrl: String = JapXCloudSessionStore.currentBaseUrl(),
        packageName: String = DEFAULT_PACKAGE_NAME
    ): CloudFeedResult = withContext(Dispatchers.IO) {
        if (!JapXCloudSessionStore.isValidApiBaseUrl(apiBaseUrl)) {
            val fallback = getPreviewVideos(packageName).take(pageSize)
            return@withContext CloudFeedResult(videos = fallback, fromCloud = false)
        }
        runCatching {
            val api = JapXCloudApiClient.api(apiBaseUrl)
            val response = when (tab) {
                FeedTab.FOR_YOU -> api.getForYouFeed(cursor = cursor, page = page, size = pageSize)
                FeedTab.FOLLOWING -> if (JapXCloudSessionStore.isSignedIn()) {
                    api.getFollowingFeed(cursor = cursor, page = page, size = pageSize)
                } else {
                    api.getFeed(cursor = cursor, page = page, size = pageSize)
                }
                FeedTab.FRIENDS -> api.getFeed(cursor = cursor, page = page, size = pageSize)
            }
            val pageData: FeedPageResponse = JapXCloudApiClient.unwrap(response, "Fetch cloud feed")
            val mapped = pageData.resolvedItems()
                .mapNotNull { it.toVideoModelOrNull() }
                .distinctBy { it.publicId ?: it.id }

            val prefs = InteractionManager.getUserPreferences()
            val ranked = if (tab == FeedTab.FOR_YOU) {
                RecommendationEngine.rankVideos(mapped, prefs)
            } else {
                mapped
            }
            CloudFeedResult(
                videos = ranked,
                nextCursor = pageData.resolvedNextCursor(),
                hasMore = pageData.hasMore ?: (pageData.resolvedNextCursor() != null),
                fromCloud = true
            )
        }.getOrElse { error ->
            val fallback = if (page <= 1 && cursor == null) {
                RecommendationEngine.rankVideos(
                    getPreviewVideos(packageName).take(pageSize),
                    InteractionManager.getUserPreferences()
                )
            } else {
                emptyList()
            }
            CloudFeedResult(
                videos = fallback,
                fromCloud = false,
                errorMessage = error.message
            )
        }
    }

    suspend fun fetchFeedVideos(
        page: Int = 1,
        pageSize: Int = 5,
        packageName: String = DEFAULT_PACKAGE_NAME
    ): List<VideoModel> {
        val cloud = fetchCloudFeedPage(
            tab = FeedTab.FOR_YOU,
            page = (page - 1).coerceAtLeast(0),
            pageSize = pageSize,
            packageName = packageName
        )
        return cloud.videos
    }

    companion object {
        const val DEFAULT_PACKAGE_NAME = "com.aistudio.japx.rxtz"

        fun buildVibelyDemoUri(packageName: String = DEFAULT_PACKAGE_NAME): String =
            "android.resource://$packageName/raw/vibely_feed_demo"

        fun VideoItemDto.toVideoModelOrNull(): VideoModel? {
            val resolvedId = resolvedPublicId()
            val mediaUrl = resolvedVideoUrl().ifBlank { photoUrls?.firstOrNull().orEmpty() }
            if (resolvedId.isBlank() || mediaUrl.isBlank()) return null

            val likes = likesCount ?: 0
            val commentsVal = commentsCount ?: 0
            val authorLabel = resolvedAuthorLabel()
            val textBody = listOfNotNull(
                title?.takeIf { it.isNotBlank() },
                description?.takeIf { it.isNotBlank() && it != title }
            ).joinToString(" • ")

            return VideoModel(
                id = "cloud_$resolvedId",
                publicId = resolvedId,
                url = mediaUrl,
                authorName = authorLabel,
                isVerified = true,
                description = textBody.ifBlank { "Shared on JapX Cloud" },
                likes = formatCompactCount(likes),
                comments = commentsVal.toString(),
                audioTrack = audioTrack?.takeIf { it.isNotBlank() } ?: "Original Sound - $authorLabel",
                thumbnailUrl = thumbnailUrl.orEmpty(),
                topic = topic?.takeIf { it.isNotBlank() } ?: "Crypto",
                likesCount = likes,
                isLiked = isLiked ?: false,
                commentsCount = commentsVal,
                bookmarksCount = bookmarksCount ?: 0,
                isBookmarked = isBookmarked ?: false,
                sharesCount = sharesCount ?: 0,
                isFollowingAuthor = isFollowing ?: false,
                authorAvatarUrl = authorAvatarUrl ?: author?.avatarUrl.orEmpty(),
                isUserUploaded = false,
                syncStatus = resolvedProcessingState()
            )
        }

        private fun formatCompactCount(count: Int): String = when {
            count >= 1_000_000 -> String.format(java.util.Locale.US, "%.1fM", count / 1_000_000f)
            count >= 1_000 -> String.format(java.util.Locale.US, "%.1fk", count / 1_000f)
            else -> count.toString()
        }
    }
}
