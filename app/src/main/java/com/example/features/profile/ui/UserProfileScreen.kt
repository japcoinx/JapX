package com.example.features.profile.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.example.services.video.VideoModel
import com.example.services.video.VideoService
import com.example.features.japid.ui.JapIdProfile
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun UserProfileScreen(userId: String, onBack: () -> Unit = {}, onMessageClick: (String) -> Unit = {}) {
    var japIdProfile by remember { mutableStateOf<JapIdProfile?>(null) }
    var videos by remember { mutableStateOf<List<VideoModel>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    
    val videoService = remember { VideoService() }

    LaunchedEffect(userId) {
        isLoading = true
        // Simulate fetching Jap ID profile
        delay(1000)
        japIdProfile = JapIdProfile(
            avatarUrl = "https://images.unsplash.com/photo-1534528741775-53994a69daeb?w=500&q=80",
            username = "japcoinx.jap",
            isVerified = true,
            verificationType = "Verified Creator",
            reputationScore = 950
        )
        // Fetch videos
        videos = videoService.fetchFeedVideos(page = 1)
        isLoading = false
    }

    UserProfileComponent(
        userId = userId,
        japIdProfile = japIdProfile,
        bio = "Digital creator & AI enthusiast \nBuilding the future of short-form video",
        websiteUrl = "https://japcoinx.com",
        followers = "12.4K",
        following = "890",
        posts = videos.size.toString(),
        videos = videos,
        isLoading = isLoading,
        modifier = Modifier.fillMaxSize(),
        onBack = onBack,
        onMessageClick = { onMessageClick(userId) }
    )
}
