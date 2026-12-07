package com.example.features.profile.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.example.core.data.AppDatabase
import com.example.core.data.ResolvedCreatorProfile
import com.example.core.data.SocialProfileRepository
import com.example.core.data.VideoRepository
import com.example.core.data.formatCompactCount
import com.example.features.japid.ui.JapIdProfile
import com.example.services.video.VideoModel
import com.example.services.video.VideoService

@Composable
fun UserProfileScreen(
    userId: String,
    onBack: () -> Unit = {},
    onMessageClick: (String) -> Unit = {},
    onNavigateToUserProfile: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val videoRepository = remember(context) {
        VideoRepository(AppDatabase.getDatabase(context).videoDao())
    }
    val allVideos by videoRepository.allVideos.collectAsState(initial = emptyList())
    val followingHandles by SocialProfileRepository.followingHandles.collectAsState()
    val knownCreators by SocialProfileRepository.knownCreators.collectAsState()

    var resolved by remember(userId) { mutableStateOf<ResolvedCreatorProfile?>(null) }
    var cloudVideos by remember(userId) { mutableStateOf<List<VideoModel>>(emptyList()) }
    var isLoading by remember(userId) { mutableStateOf(true) }
    val videoService = remember { VideoService() }

    LaunchedEffect(context) {
        SocialProfileRepository.init(context)
        videoRepository.ensureSeeded(context.packageName)
    }

    LaunchedEffect(userId, allVideos) {
        if (allVideos.isNotEmpty()) {
            SocialProfileRepository.seedFromVideos(allVideos)
        }
        val fetched = if (cloudVideos.isEmpty()) {
            runCatching { videoService.fetchFeedVideos(page = 1, packageName = context.packageName) }
                .getOrDefault(emptyList())
        } else {
            cloudVideos
        }
        cloudVideos = fetched
        val combined = (allVideos + fetched).distinctBy { it.id }
        resolved = SocialProfileRepository.resolveCreatorProfile(userId, combined)
        isLoading = false
    }

    val targetKey = SocialProfileRepository.handleKey(userId)
    val creatorVideos = remember(allVideos, cloudVideos, targetKey) {
        val combined = (allVideos + cloudVideos).distinctBy { it.id }
        combined.filter { SocialProfileRepository.handleKey(it.authorName) == targetKey }
            .ifEmpty { combined.take(4) }
    }
    val isFollowing = targetKey in followingHandles
    val liveCreator = knownCreators[targetKey]
    val displayFollowersCount = maxOf(
        liveCreator?.followersCount ?: resolved?.followersCount ?: 0,
        if (isFollowing) 1 else 0
    )

    val japIdProfile = resolved?.let { profile ->
        JapIdProfile(
            avatarUrl = profile.avatarUrl,
            username = profile.handle,
            isVerified = profile.isVerified,
            verificationType = if (profile.isVerified) "Verified Creator" else "Creator",
            reputationScore = 950
        )
    }

    UserProfileComponent(
        userId = userId,
        displayName = resolved?.displayName ?: userId.removePrefix("@"),
        japIdProfile = japIdProfile,
        bio = resolved?.bio ?: "Digital creator on JapX",
        websiteLinks = resolved?.links.orEmpty(),
        followers = formatCompactCount(displayFollowersCount),
        following = formatCompactCount(resolved?.followingCount ?: 84),
        posts = creatorVideos.size.toString(),
        videos = creatorVideos,
        isLoading = isLoading,
        videoRepository = videoRepository,
        modifier = Modifier.fillMaxSize(),
        onBack = onBack,
        onMessageClick = { onMessageClick(userId) },
        onSelectUser = onNavigateToUserProfile
    )
}
