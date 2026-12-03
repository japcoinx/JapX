package com.example.services.video

import com.example.core.data.InteractionManager
import com.example.core.data.RecommendationEngine
import kotlinx.coroutines.delay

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
    val isUserUploaded: Boolean = false
) {
    val prefersContainFit: Boolean
        get() = sourceWidthPx > 0 && sourceHeightPx > 0 && sourceWidthPx >= sourceHeightPx
}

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

    suspend fun fetchFeedVideos(
        page: Int = 1,
        pageSize: Int = 5,
        packageName: String = DEFAULT_PACKAGE_NAME
    ): List<VideoModel> {
        delay(250)
        val baseVideos = getPreviewVideos(packageName).take(pageSize)
        val mapped = baseVideos.map { it.copy(id = "${it.id}_page_$page") }
        val prefs = InteractionManager.getUserPreferences()
        return RecommendationEngine.rankVideos(mapped, prefs)
    }

    companion object {
        const val DEFAULT_PACKAGE_NAME = "com.aistudio.japx.rxtz"

        fun buildVibelyDemoUri(packageName: String = DEFAULT_PACKAGE_NAME): String =
            "android.resource://$packageName/raw/vibely_feed_demo"
    }
}
