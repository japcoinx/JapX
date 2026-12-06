package com.example.services.video

import com.example.core.data.InteractionManager
import com.example.core.data.RecommendationEngine
import com.example.core.network.CreatorPulseAnalyticsDto
import com.example.core.network.FeedPageResponse
import com.example.core.network.JapXCloudApiClient
import com.example.core.network.JapXCloudSessionStore
import com.example.core.network.JapXPlaybackUrlResolver
import com.example.core.network.VideoItemDto
import com.example.core.pulse.JapXPulseEngine
import com.example.core.pulse.JapXTopicsEngine
import com.example.core.pulse.PulseTopic
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class FeedTab(val label: String) {
    FRIENDS("Friends"),
    FOLLOWING("Following"),
    FOR_YOU("For You"),
    TRENDING("Trending")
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
    val viewsCount: Int = 0,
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
    val savesCount: Int
        get() = bookmarksCount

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
                viewsCount = 184200,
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
                viewsCount = 142900,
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
                viewsCount = 119400,
                isFollowingAuthor = true,
                authorAvatarUrl = "https://images.unsplash.com/photo-1517841905240-472988babdf9?w=200&q=80"
            ),
            VideoModel(
                id = "vibely_v4",
                url = rawDemoUri,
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
                viewsCount = 96800,
                isFollowingAuthor = false,
                authorAvatarUrl = "https://images.unsplash.com/photo-1507003211169-0a1dd7228f2d?w=200&q=80"
            ),
            VideoModel(
                id = "vibely_v5",
                url = "https://flutter.github.io/assets-for-api-docs/assets/videos/butterfly.mp4",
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
                viewsCount = 165300,
                isFollowingAuthor = true,
                authorAvatarUrl = "https://images.unsplash.com/photo-1539571696357-5a69c17a67c6?w=200&q=80"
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
                FeedTab.FOR_YOU -> {
                    runCatching {
                        api.getPulseForYouFeed(cursor = cursor, page = page, size = pageSize)
                    }.getOrNull()?.takeIf { it.isSuccessful }
                        ?: api.getForYouFeed(cursor = cursor, page = page, size = pageSize)
                }
                FeedTab.FOLLOWING -> if (JapXCloudSessionStore.isSignedIn()) {
                    runCatching {
                        api.getPulseFollowingFeed(cursor = cursor, page = page, size = pageSize)
                    }.getOrNull()?.takeIf { it.isSuccessful }
                        ?: api.getFollowingFeed(cursor = cursor, page = page, size = pageSize)
                } else {
                    api.getFeed(cursor = cursor, page = page, size = pageSize)
                }
                FeedTab.TRENDING -> {
                    runCatching {
                        api.getPulseTrendingFeed(cursor = cursor, page = page, size = pageSize)
                    }.getOrNull()?.takeIf { it.isSuccessful }
                        ?: api.getFeed(cursor = cursor, page = page, size = pageSize, sort = "trending")
                }
                FeedTab.FRIENDS -> api.getFeed(cursor = cursor, page = page, size = pageSize)
            }
            val pageData: FeedPageResponse = JapXCloudApiClient.unwrap(response, "Fetch cloud feed")
            val mapped = pageData.resolvedItems()
                .mapNotNull { it.toVideoModelOrNull() }
                .distinctBy { it.publicId ?: it.id }

            val prefs = InteractionManager.getUserPreferences()
            val ranked = when (tab) {
                FeedTab.FOR_YOU -> RecommendationEngine.rankVideos(mapped, prefs)
                FeedTab.TRENDING -> mapped.sortedByDescending { video ->
                    val (signals, _) = JapXPulseEngine.deriveSignals(video, prefs)
                    JapXPulseEngine.calculateJapXPulseScore(signals)
                }
                else -> mapped
            }
            CloudFeedResult(
                videos = ranked,
                nextCursor = pageData.resolvedNextCursor(),
                hasMore = pageData.hasMore ?: (pageData.resolvedNextCursor() != null),
                fromCloud = true
            )
        }.getOrElse { error ->
            val fallback = if (page <= 1 && cursor == null) {
                val base = getPreviewVideos(packageName).take(pageSize)
                when (tab) {
                    FeedTab.TRENDING -> base.sortedByDescending { video ->
                        val prefs = InteractionManager.getUserPreferences()
                        val (signals, _) = JapXPulseEngine.deriveSignals(video, prefs)
                        JapXPulseEngine.calculateJapXPulseScore(signals)
                    }
                    else -> RecommendationEngine.rankVideos(
                        base,
                        InteractionManager.getUserPreferences()
                    )
                }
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

    suspend fun fetchPulseTopics(
        region: String = "Global",
        apiBaseUrl: String = JapXCloudSessionStore.currentBaseUrl()
    ): List<PulseTopic> = withContext(Dispatchers.IO) {
        val prefs = InteractionManager.getUserPreferences()
        val cloudTopics = if (JapXCloudSessionStore.isValidApiBaseUrl(apiBaseUrl)) {
            runCatching {
                val resp = JapXCloudApiClient.api(apiBaseUrl).getPulseTopics(region = region)
                if (resp.isSuccessful) {
                    JapXCloudApiClient.unwrap(resp, "Fetch Pulse topics").resolvedTopics()
                } else {
                    emptyList()
                }
            }.getOrDefault(emptyList())
        } else {
            emptyList()
        }

        val local = JapXTopicsEngine.topicsWithViewerScores(prefs, regionFilter = region)
        if (cloudTopics.isEmpty()) return@withContext local

        cloudTopics.map { dto ->
            val existing = JapXTopicsEngine.findByIdOrName(dto.id.ifBlank { dto.name })
            PulseTopic(
                id = dto.id.ifBlank { existing?.id ?: dto.name.lowercase() },
                name = dto.name.ifBlank { existing?.name ?: dto.id },
                keywords = dto.keywords.ifEmpty { existing?.keywords.orEmpty() },
                hashtags = dto.hashtags.ifEmpty { existing?.hashtags.orEmpty() },
                growthRatePercent = if (dto.growthRatePercent > 0) dto.growthRatePercent else existing?.growthRatePercent ?: 25.0,
                geoRelevance = dto.geoRelevance.ifEmpty { existing?.geoRelevance ?: listOf(region) },
                viewerInterestScore = existing?.viewerInterestScore ?: 0f,
                isTrending = dto.isTrending || existing?.isTrending == true,
                postCount = if (dto.postCount > 0) dto.postCount else existing?.postCount ?: 0
            )
        }
    }

    suspend fun fetchTopicPosts(
        topicId: String,
        region: String = "Global",
        packageName: String = DEFAULT_PACKAGE_NAME,
        apiBaseUrl: String = JapXCloudSessionStore.currentBaseUrl()
    ): List<VideoModel> = withContext(Dispatchers.IO) {
        val cloud = if (JapXCloudSessionStore.isValidApiBaseUrl(apiBaseUrl)) {
            runCatching {
                val resp = JapXCloudApiClient.api(apiBaseUrl).getPulseTopicPosts(topicId = topicId, region = region)
                if (resp.isSuccessful) {
                    JapXCloudApiClient.unwrap(resp, "Fetch topic posts").resolvedItems().mapNotNull { it.toVideoModelOrNull() }
                } else {
                    emptyList()
                }
            }.getOrDefault(emptyList())
        } else {
            emptyList()
        }
        if (cloud.isNotEmpty()) return@withContext cloud

        val topic = JapXTopicsEngine.findByIdOrName(topicId)
        getPreviewVideos(packageName).filter { video ->
            val classified = JapXTopicsEngine.classifyContent(description = video.description, explicitTopic = video.topic)
            topic == null || classified.primaryTopic.id == topic.id || classified.secondaryTopics.any { it.id == topic.id }
        }
    }

    suspend fun fetchCreatorAnalytics(
        creatorId: String,
        videos: List<VideoModel>,
        apiBaseUrl: String = JapXCloudSessionStore.currentBaseUrl()
    ): CreatorPulseAnalyticsDto = withContext(Dispatchers.IO) {
        if (JapXCloudSessionStore.isValidApiBaseUrl(apiBaseUrl) && creatorId.isNotBlank()) {
            val remote = runCatching {
                val resp = JapXCloudApiClient.api(apiBaseUrl).getPulseCreatorAnalytics(creatorId)
                if (resp.isSuccessful) {
                    JapXCloudApiClient.unwrap(resp, "Fetch creator analytics")
                } else {
                    null
                }
            }.getOrNull()
            if (remote != null) return@withContext remote
        }

        val prefs = InteractionManager.getUserPreferences()
        val ranked = RecommendationEngine.rankWithPulse(videos, prefs)
        val topScore = ranked.maxOfOrNull { it.normalizedScorePercent } ?: 68
        val topStage = ranked.maxOfOrNull { it.viralStage.stageNumber } ?: 2
        val totalViews = videos.sumOf { it.viewsCount }
        val totalLikes = videos.sumOf { it.likesCount }
        val totalSaves = videos.sumOf { it.savesCount }
        val totalShares = videos.sumOf { it.sharesCount }
        val avgCompletion = ranked.map { it.signals.completionRate }.average().toFloat().takeIf { !it.isNaN() } ?: 0.58f
        val eligibleRewards = ((totalSaves * 0.08 + totalShares * 0.12) * avgCompletion).coerceAtLeast(0.0)

        CreatorPulseAnalyticsDto(
            creatorId = creatorId.ifBlank { "japx_creator" },
            totalViews = totalViews,
            totalLikes = totalLikes,
            totalSaves = totalSaves,
            totalShares = totalShares,
            averageCompletionRate = avgCompletion,
            pulseScore = topScore,
            viralStage = topStage,
            trendingTopics = ranked.map { it.topic.name }.distinct().take(3),
            eligibleRewardsJap = eligibleRewards
        )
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
            val rawMediaUrl = resolvedVideoUrl().ifBlank { photoUrls?.firstOrNull().orEmpty() }
            val mediaUrl = JapXPlaybackUrlResolver.resolve(rawMediaUrl)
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
                bookmarksCount = resolvedSavesCount(),
                isBookmarked = isBookmarked ?: false,
                sharesCount = sharesCount ?: 0,
                viewsCount = resolvedViewsCount(),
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
