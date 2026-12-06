package com.example.core.data

import com.example.core.pulse.JapXPulseEngine
import com.example.core.pulse.PulseRankedItem
import com.example.services.video.VideoModel

/**
 * Delegates feed ranking to JapX Pulse V1 (hybrid 40/20/15/15/10 allocation,
 * multi-signal quality scoring, strong new-creator boost, and negative feedback filtering).
 */
object RecommendationEngine {

    fun rankVideos(
        videos: List<VideoModel>,
        preferences: Map<String, Float>,
        followedAuthors: Set<String> = emptySet(),
        hiddenVideoIds: Set<String> = InteractionManager.hiddenVideoIds.value,
        regionFilter: String = "Global"
    ): List<VideoModel> {
        if (videos.isEmpty()) return emptyList()
        return rankWithPulse(
            videos = videos,
            preferences = preferences,
            followedAuthors = followedAuthors,
            hiddenVideoIds = hiddenVideoIds,
            regionFilter = regionFilter
        ).map { it.video }
    }

    fun rankWithPulse(
        videos: List<VideoModel>,
        preferences: Map<String, Float>,
        followedAuthors: Set<String> = emptySet(),
        hiddenVideoIds: Set<String> = InteractionManager.hiddenVideoIds.value,
        regionFilter: String = "Global"
    ): List<PulseRankedItem> {
        return JapXPulseEngine.buildHybridPulseFeed(
            videos = videos,
            preferences = preferences,
            followedAuthors = followedAuthors,
            hiddenVideoIds = hiddenVideoIds,
            regionFilter = regionFilter,
            interactionCount = InteractionManager.interactions.value.size
        )
    }
}
