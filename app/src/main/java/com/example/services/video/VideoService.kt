package com.example.services.video

import kotlinx.coroutines.delay
import com.example.core.data.RecommendationEngine
import com.example.core.data.InteractionManager

data class VideoModel(
    val id: String,
    val url: String,
    val authorName: String,
    val isVerified: Boolean,
    val description: String,
    val likes: String,
    val comments: String,
    val audioTrack: String
)

class VideoService {
    suspend fun fetchFeedVideos(page: Int = 1, pageSize: Int = 5): List<VideoModel> {
        delay(1000) // Simulate network delay
        val baseVideos = listOf(
            VideoModel(
                id = "v1",
                url = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerJoyrides.mp4",
                authorName = "Aris.Crypto",
                isVerified = true,
                description = "New privacy features just dropped on #JapX. Encrypted chats integrated directly with your Japcoinpay wallet! 🚀",
                likes = "24.8k",
                comments = "1402",
                audioTrack = "Original Audio - Aris Studio"
            ),
            VideoModel(
                id = "v2",
                url = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerBlazes.mp4",
                authorName = "Jap.Community",
                isVerified = false,
                description = "Exploring the latest updates in our secure ecosystem. Drop a tip if you found this helpful! 💎 #JapCoin",
                likes = "23.9k",
                comments = "1417",
                audioTrack = "Secure Vibes - Jap Audio"
            ),
            VideoModel(
                id = "v3",
                url = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerEscapes.mp4",
                authorName = "Vortex.Tech",
                isVerified = true,
                description = "Seamlessly switch between your private messages and the global feed. The future of decentralized social is here.",
                likes = "22.0k",
                comments = "1432",
                audioTrack = "Tech Sounds - Vortex"
            ),
            VideoModel(
                id = "v4",
                url = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerMeltdowns.mp4",
                authorName = "Crypto.Ninja",
                isVerified = true,
                description = "Market analysis for today. JAP is showing strong resistance at the 1.20 mark. #CryptoTrading",
                likes = "21.1k",
                comments = "1447",
                audioTrack = "LoFi Beats - Ninja"
            ),
            VideoModel(
                id = "v5",
                url = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/TearsOfSteel.mp4",
                authorName = "Jap.Official",
                isVerified = true,
                description = "Sneak peek of the upcoming Creator Studio. Tools built for the next generation of digital artists. 🎨",
                likes = "20.2k",
                comments = "1462",
                audioTrack = "Cinematic Track - Official"
            )
        )
        // Generate pseudo-infinite pages
        val mapped = baseVideos.map { it.copy(id = "${it.id}_page_$page") }
        val prefs = InteractionManager.getUserPreferences()
        return RecommendationEngine.rankVideos(mapped, prefs)
    }
}
