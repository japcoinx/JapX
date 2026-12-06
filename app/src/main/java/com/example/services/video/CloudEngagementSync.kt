package com.example.services.video

import com.example.core.data.VideoRepository
import com.example.core.network.EngagementStatsDto
import com.example.core.network.JapXCloudApiClient
import com.example.core.network.JapXCloudSessionStore
import com.example.core.network.PulseEngagementRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.util.Collections

data class PostEngagement(
    val viewsCount: Int = 0,
    val likesCount: Int = 0,
    val savesCount: Int = 0,
    val sharesCount: Int = 0,
    val isLiked: Boolean = false,
    val isSaved: Boolean = false,
    val isCloudSynced: Boolean = false
)

/**
 * Coordinates real-time views, likes, saves, and shares with the AWS backend
 * so users across different devices see the same authoritative engagement counts.
 */
object CloudEngagementSync {

    private val _engagementMap = MutableStateFlow<Map<String, PostEngagement>>(emptyMap())
    val engagementMap: StateFlow<Map<String, PostEngagement>> = _engagementMap.asStateFlow()

    private val recordedViewKeysInSession: MutableSet<String> =
        Collections.synchronizedSet(HashSet())

    fun engagementKey(video: VideoModel): String =
        video.publicId?.takeIf { it.isNotBlank() } ?: video.id

    fun resolveFor(
        video: VideoModel,
        snapshotMap: Map<String, PostEngagement> = _engagementMap.value
    ): PostEngagement {
        val synced = snapshotMap[engagementKey(video)]
        return synced ?: PostEngagement(
            viewsCount = video.viewsCount,
            likesCount = video.likesCount,
            savesCount = video.savesCount,
            sharesCount = video.sharesCount,
            isLiked = video.isLiked,
            isSaved = video.isBookmarked,
            isCloudSynced = video.publicId != null
        )
    }

    fun seedFromCloudFeed(videos: List<VideoModel>) {
        if (videos.isEmpty()) return
        _engagementMap.update { current ->
            val next = current.toMutableMap()
            for (video in videos) {
                val key = engagementKey(video)
                val existing = next[key]
                next[key] = PostEngagement(
                    viewsCount = maxOf(existing?.viewsCount ?: 0, video.viewsCount),
                    likesCount = if (video.publicId != null) video.likesCount else maxOf(existing?.likesCount ?: 0, video.likesCount),
                    savesCount = if (video.publicId != null) video.savesCount else maxOf(existing?.savesCount ?: 0, video.savesCount),
                    sharesCount = if (video.publicId != null) video.sharesCount else maxOf(existing?.sharesCount ?: 0, video.sharesCount),
                    isLiked = existing?.isLiked ?: video.isLiked,
                    isSaved = existing?.isSaved ?: video.isBookmarked,
                    isCloudSynced = video.publicId != null
                )
            }
            next
        }
    }

    suspend fun recordView(
        video: VideoModel,
        repository: VideoRepository?
    ): PostEngagement = withContext(Dispatchers.IO) {
        val key = engagementKey(video)
        val firstViewInSession = recordedViewKeysInSession.add(key)
        val current = resolveFor(video)

        if (firstViewInSession) {
            val optimistic = current.copy(viewsCount = current.viewsCount + 1)
            updateState(key, optimistic)
            repository?.recordView(video.id)
        }

        val publicId = video.publicId?.takeIf { it.isNotBlank() }
        if (publicId != null && JapXCloudSessionStore.isCloudConfigured()) {
            val cloudStats = runCatching {
                val api = JapXCloudApiClient.api()
                if (firstViewInSession) {
                    val v1Resp = runCatching { api.postPulseView(PulseEngagementRequest(publicId = publicId)) }.getOrNull()
                    if (v1Resp != null && v1Resp.isSuccessful) {
                        JapXCloudApiClient.unwrap(v1Resp, "Record pulse view")
                    } else {
                        val postResp = api.recordVideoView(publicId)
                        if (postResp.isSuccessful) {
                            JapXCloudApiClient.unwrap(postResp, "Record video view")
                        } else {
                            val getResp = api.getVideo(publicId)
                            if (getResp.isSuccessful) {
                                JapXCloudApiClient.unwrap(getResp, "Fetch video stats").toEngagementDto()
                            } else {
                                null
                            }
                        }
                    }
                } else {
                    val getResp = api.getVideo(publicId)
                    if (getResp.isSuccessful) {
                        JapXCloudApiClient.unwrap(getResp, "Fetch video stats").toEngagementDto()
                    } else {
                        null
                    }
                }
            }.getOrNull()

            if (cloudStats != null) {
                return@withContext applyServerStats(video, key, cloudStats, repository)
            }
        }
        resolveFor(video)
    }

    suspend fun pollLiveStats(
        video: VideoModel,
        repository: VideoRepository?
    ): PostEngagement? = withContext(Dispatchers.IO) {
        val publicId = video.publicId?.takeIf { it.isNotBlank() } ?: return@withContext null
        if (!JapXCloudSessionStore.isCloudConfigured()) return@withContext null

        val dto = runCatching {
            val resp = JapXCloudApiClient.api().getVideo(publicId)
            if (resp.isSuccessful) {
                JapXCloudApiClient.unwrap(resp, "Poll video stats").toEngagementDto()
            } else {
                null
            }
        }.getOrNull() ?: return@withContext null

        applyServerStats(video, engagementKey(video), dto, repository)
    }

    suspend fun toggleLike(
        video: VideoModel,
        targetLiked: Boolean,
        repository: VideoRepository?
    ): PostEngagement = withContext(Dispatchers.IO) {
        val key = engagementKey(video)
        val current = resolveFor(video)
        val optimisticCount = if (targetLiked) current.likesCount + 1 else maxOf(0, current.likesCount - 1)
        updateState(
            key,
            current.copy(isLiked = targetLiked, likesCount = optimisticCount)
        )
        repository?.toggleLike(video.id)

        val publicId = video.publicId?.takeIf { it.isNotBlank() }
        if (publicId != null && JapXCloudSessionStore.isCloudConfigured()) {
            val serverStats = runCatching {
                val api = JapXCloudApiClient.api()
                val v1Resp = runCatching { api.postPulseLike(PulseEngagementRequest(publicId = publicId)) }.getOrNull()
                if (v1Resp != null && v1Resp.isSuccessful) {
                    JapXCloudApiClient.unwrap(v1Resp, "Toggle pulse like")
                } else {
                    val resp = api.toggleVideoLike(publicId)
                    if (resp.isSuccessful) {
                        JapXCloudApiClient.unwrap(resp, "Toggle video like")
                    } else {
                        null
                    }
                }
            }.getOrNull()
            if (serverStats != null) {
                return@withContext applyServerStats(video, key, serverStats, repository)
            }
        }
        resolveFor(video)
    }

    suspend fun toggleSave(
        video: VideoModel,
        targetSaved: Boolean,
        repository: VideoRepository?
    ): PostEngagement = withContext(Dispatchers.IO) {
        val key = engagementKey(video)
        val current = resolveFor(video)
        val optimisticCount = if (targetSaved) current.savesCount + 1 else maxOf(0, current.savesCount - 1)
        updateState(
            key,
            current.copy(isSaved = targetSaved, savesCount = optimisticCount)
        )
        repository?.toggleBookmark(video.id)

        val publicId = video.publicId?.takeIf { it.isNotBlank() }
        if (publicId != null && JapXCloudSessionStore.isCloudConfigured()) {
            val serverStats = runCatching {
                val api = JapXCloudApiClient.api()
                val v1Resp = runCatching { api.postPulseSave(PulseEngagementRequest(publicId = publicId)) }.getOrNull()
                if (v1Resp != null && v1Resp.isSuccessful) {
                    JapXCloudApiClient.unwrap(v1Resp, "Toggle pulse save")
                } else {
                    val resp = api.toggleVideoBookmark(publicId)
                    if (resp.isSuccessful) {
                        JapXCloudApiClient.unwrap(resp, "Toggle video save")
                    } else {
                        null
                    }
                }
            }.getOrNull()
            if (serverStats != null) {
                return@withContext applyServerStats(video, key, serverStats, repository)
            }
        }
        resolveFor(video)
    }

    suspend fun recordShare(
        video: VideoModel,
        repository: VideoRepository?
    ): PostEngagement = withContext(Dispatchers.IO) {
        val key = engagementKey(video)
        val current = resolveFor(video)
        updateState(
            key,
            current.copy(sharesCount = current.sharesCount + 1)
        )
        repository?.recordShare(video.id)

        val publicId = video.publicId?.takeIf { it.isNotBlank() }
        if (publicId != null && JapXCloudSessionStore.isCloudConfigured()) {
            val serverStats = runCatching {
                val api = JapXCloudApiClient.api()
                val v1Resp = runCatching { api.postPulseShare(PulseEngagementRequest(publicId = publicId)) }.getOrNull()
                if (v1Resp != null && v1Resp.isSuccessful) {
                    JapXCloudApiClient.unwrap(v1Resp, "Record pulse share")
                } else {
                    val resp = api.recordVideoShare(publicId)
                    if (resp.isSuccessful) {
                        JapXCloudApiClient.unwrap(resp, "Record video share")
                    } else {
                        null
                    }
                }
            }.getOrNull()
            if (serverStats != null) {
                return@withContext applyServerStats(video, key, serverStats, repository)
            }
        }
        resolveFor(video)
    }

    fun applyServerStatsForTest(
        video: VideoModel,
        stats: EngagementStatsDto
    ): PostEngagement {
        val key = engagementKey(video)
        val base = resolveFor(video)
        val merged = mergeStats(base, stats, isCloud = true)
        updateState(key, merged)
        return merged
    }

    fun resetForTest() {
        _engagementMap.value = emptyMap()
        recordedViewKeysInSession.clear()
    }

    private suspend fun applyServerStats(
        video: VideoModel,
        key: String,
        stats: EngagementStatsDto,
        repository: VideoRepository?
    ): PostEngagement {
        val base = resolveFor(video)
        val merged = mergeStats(base, stats, isCloud = true)
        updateState(key, merged)
        repository?.applyCloudEngagement(
            videoId = video.id,
            viewsCount = merged.viewsCount,
            likesCount = merged.likesCount,
            bookmarksCount = merged.savesCount,
            sharesCount = merged.sharesCount
        )
        return merged
    }

    private fun mergeStats(
        base: PostEngagement,
        stats: EngagementStatsDto,
        isCloud: Boolean
    ): PostEngagement = PostEngagement(
        viewsCount = stats.resolvedViewsCount() ?: base.viewsCount,
        likesCount = stats.likesCount ?: base.likesCount,
        savesCount = stats.resolvedSavesCount() ?: base.savesCount,
        sharesCount = stats.sharesCount ?: base.sharesCount,
        isLiked = stats.isLiked ?: base.isLiked,
        isSaved = stats.isBookmarked ?: base.isSaved,
        isCloudSynced = isCloud
    )

    private fun updateState(key: String, updated: PostEngagement) {
        _engagementMap.update { current ->
            current.toMutableMap().apply { put(key, updated) }
        }
    }

    private fun com.example.core.network.VideoItemDto.toEngagementDto(): EngagementStatsDto =
        EngagementStatsDto(
            publicId = resolvedPublicId(),
            viewsCount = resolvedViewsCount(),
            likesCount = likesCount,
            bookmarksCount = resolvedSavesCount(),
            sharesCount = sharesCount,
            commentsCount = commentsCount,
            isLiked = isLiked,
            isBookmarked = isBookmarked
        )
}
