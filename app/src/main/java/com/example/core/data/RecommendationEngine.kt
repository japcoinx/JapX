package com.example.core.data

import com.example.services.video.VideoModel

object RecommendationEngine {
    
    fun rankVideos(videos: List<VideoModel>, preferences: Map<String, Float>): List<VideoModel> {
        if (preferences.isEmpty()) return videos.shuffled() // Randomize if no history
        
        return videos.sortedByDescending { video ->
            calculateScore(video, preferences)
        }
    }
    
    private fun calculateScore(video: VideoModel, preferences: Map<String, Float>): Float {
        var score = 0f
        
        // Base score for recency/randomness could be added here
        
        // Check author preference
        val authorKey = "author:${video.authorName}"
        score += preferences.getOrDefault(authorKey, 0f)
        
        // Check keywords
        val words = video.description.lowercase().split(Regex("\\W+")).filter { it.length > 3 }
        words.forEach { word ->
            score += preferences.getOrDefault("kw:$word", 0f)
        }
        
        return score
    }
}
