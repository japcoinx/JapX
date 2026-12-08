package com.example.features.feed.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.data.AppDatabase
import com.example.core.data.InteractionManager
import com.example.core.data.InteractionType
import com.example.core.data.MediaAccessHelper
import com.example.core.data.PickGalleryVideoContract
import com.example.core.data.PickGooglePhotosContract
import com.example.core.data.VideoRepository
import com.example.core.data.VideoStorageHelper
import com.example.services.notifications.NotificationService
import com.example.services.story.StoryArchiveService
import com.example.services.video.FeedTab
import com.example.services.video.VideoModel
import com.example.services.video.VideoService
import com.example.services.wallet.WalletService
import com.example.ui.components.ShortVideoPlayer
import com.example.ui.theme.Gold400
import com.example.ui.theme.Gold500
import com.example.ui.theme.Slate100
import com.example.ui.theme.Slate200
import com.example.ui.theme.Slate400
import com.example.ui.theme.Slate50
import com.example.ui.theme.Slate700
import com.example.ui.theme.Slate900
import com.example.ui.theme.Slate950
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Preview(showBackground = true)
@Composable
fun FeedScreen(
    isFeedActive: Boolean = true,
    onMessageCreator: (String) -> Unit = {},
    onNavigateToUserProfile: (String) -> Unit = {},
    onNavigateToLivestream: () -> Unit = {},
    onNavigateToPulse: () -> Unit = {},
    onHashtagClick: (String) -> Unit = {},
    onUploadVideo: () -> Unit = {},
    onRecordVideo: () -> Unit = {},
    onUploadVideoWithUri: (Uri) -> Unit = {}
) {
    val context = LocalContext.current
    val isInspection = LocalInspectionMode.current
    val coroutineScope = rememberCoroutineScope()
    val playbackGate = rememberFeedPlaybackGate()

    val repository = remember(context) {
        if (isInspection) null else VideoRepository(AppDatabase.getDatabase(context).videoDao())
    }
    val dbVideos by (repository?.allVideos?.collectAsState(initial = emptyList())
        ?: remember { mutableStateOf(emptyList()) })

    val videoService = remember { VideoService() }
    val walletService = remember { WalletService() }
    val notificationService = remember { if (isInspection) null else NotificationService(context) }

    var extraVideos by remember(context.packageName) {
        mutableStateOf(videoService.getPreviewVideos(context.packageName))
    }
    var currentPage by remember { mutableIntStateOf(0) }
    var nextCursor by remember { mutableStateOf<String?>(null) }
    var hasMoreCloud by remember { mutableStateOf(true) }
    var isFetchingNextPage by remember { mutableStateOf(false) }
    var isRefreshing by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }
    var isMuted by remember { mutableStateOf(false) }

    var activeTab by remember { mutableStateOf(FeedTab.FOR_YOU) }
    var isSearchExpanded by remember { mutableStateOf(false) }
    val topics = remember { listOf("All", "Crypto", "Tech", "Music", "Gaming", "Art", "Comedy") }
    var selectedTopic by remember { mutableStateOf("All") }
    var searchQuery by remember { mutableStateOf<String?>(null) }

    var hasCloudFeed by remember { mutableStateOf(false) }
    val cloudEngagementMap by com.example.services.video.CloudEngagementSync.engagementMap.collectAsState()

    // Optimistic per-video UI overrides mirrored smoothly to Room & AWS backend
    val likedStateMap = remember { mutableStateMapOf<String, Boolean>() }
    val likesCountMap = remember { mutableStateMapOf<String, Int>() }
    val bookmarkedStateMap = remember { mutableStateMapOf<String, Boolean>() }
    val bookmarksCountMap = remember { mutableStateMapOf<String, Int>() }
    val sharesCountMap = remember { mutableStateMapOf<String, Int>() }
    val followAuthorMap = remember { mutableStateMapOf<String, Boolean>() }

    val followingHandles by com.example.core.data.SocialProfileRepository.followingHandles.collectAsState()

    LaunchedEffect(context) {
        com.example.core.data.SocialProfileRepository.init(context)
    }

    val combinedVideos = remember(dbVideos, extraVideos, hasCloudFeed) {
        if (hasCloudFeed) {
            val localDrafts = dbVideos.filter { it.isUserUploaded && it.publicId == null }
            val seenIds = localDrafts.map { it.id }.toHashSet()
            val seenPublicIds = localDrafts.mapNotNull { it.publicId }.toHashSet()
            val cloudItems = extraVideos.filter { item ->
                item.id !in seenIds && (item.publicId == null || item.publicId !in seenPublicIds)
            }
            val uploadedSynced = dbVideos.filter {
                it.isUserUploaded && it.publicId != null && it.publicId !in cloudItems.mapNotNullTo(HashSet()) { c -> c.publicId }
            }
            localDrafts + uploadedSynced + cloudItems
        } else {
            val seenIds = dbVideos.map { it.id }.toHashSet()
            val seenPublicIds = dbVideos.mapNotNull { it.publicId }.toHashSet()
            dbVideos + extraVideos.filter { item ->
                item.id !in seenIds && (item.publicId == null || item.publicId !in seenPublicIds)
            }
        }
    }

    LaunchedEffect(combinedVideos) {
        if (combinedVideos.isNotEmpty()) {
            com.example.core.data.SocialProfileRepository.seedFromVideos(combinedVideos)
        }
    }

    val topHashtags = remember(combinedVideos) {
        combinedVideos.flatMap { video ->
            Regex("#\\w+").findAll(video.description).map { it.value }.toList()
        }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(5).map { it.key }
    }

    val hiddenVideoIds by InteractionManager.hiddenVideoIds.collectAsState()

    val filteredVideos = remember(
        combinedVideos,
        activeTab,
        searchQuery,
        selectedTopic,
        followAuthorMap.toMap(),
        followingHandles,
        hiddenVideoIds
    ) {
        val visible = combinedVideos.filterNot { it.id in hiddenVideoIds }
        val filtered = visible.filter { video ->
            val handleKey = com.example.core.data.SocialProfileRepository.handleKey(video.authorName)
            val followingNow = (handleKey in followingHandles) ||
                (followAuthorMap[video.authorName] ?: video.isFollowingAuthor)
            val matchesTab = when (activeTab) {
                FeedTab.FOR_YOU -> true
                FeedTab.TRENDING -> true
                FeedTab.FOLLOWING -> followingNow || video.isUserUploaded
                FeedTab.FRIENDS -> video.isVerified || followingNow || video.isUserUploaded
            }
            val classifiedTopic = com.example.core.pulse.JapXTopicsEngine.classifyContent(
                description = video.description,
                explicitTopic = video.topic
            ).primaryTopic
            val matchesTopic = selectedTopic == "All" ||
                video.topic.equals(selectedTopic, ignoreCase = true) ||
                classifiedTopic.name.contains(selectedTopic, ignoreCase = true) ||
                video.description.contains("#$selectedTopic", ignoreCase = true)
            val q = searchQuery
            val matchesQuery = q.isNullOrEmpty() ||
                video.description.contains(q, ignoreCase = true) ||
                video.authorName.contains(q, ignoreCase = true) ||
                video.topic.contains(q, ignoreCase = true) ||
                classifiedTopic.name.contains(q, ignoreCase = true)
            matchesTab && matchesTopic && matchesQuery
        }
        val prefs = InteractionManager.getUserPreferences()
        when (activeTab) {
            FeedTab.FOR_YOU -> com.example.core.data.RecommendationEngine.rankVideos(
                videos = filtered,
                preferences = prefs,
                followedAuthors = followingHandles + followAuthorMap.filterValues { it }.keys,
                hiddenVideoIds = hiddenVideoIds
            )
            FeedTab.TRENDING -> filtered.sortedByDescending { video ->
                val (signals, _) = com.example.core.pulse.JapXPulseEngine.deriveSignals(video, prefs)
                com.example.core.pulse.JapXPulseEngine.calculateJapXPulseScore(signals)
            }
            else -> filtered
        }
    }

    val pagerState = rememberPagerState(pageCount = { filteredVideos.size })
    LaunchedEffect(activeTab, searchQuery, selectedTopic) {
        if (filteredVideos.isNotEmpty()) {
            pagerState.scrollToPage(0)
        }
    }

    val newestUploadedId = combinedVideos.firstOrNull()?.takeIf { it.isUserUploaded }?.id
    LaunchedEffect(newestUploadedId) {
        if (newestUploadedId != null && filteredVideos.isNotEmpty()) {
            activeTab = FeedTab.FOR_YOU
            selectedTopic = "All"
            searchQuery = null
            pagerState.scrollToPage(0)
        }
    }

    var selectedVideoForTip by remember { mutableStateOf<VideoModel?>(null) }
    var selectedVideoForComments by remember { mutableStateOf<VideoModel?>(null) }
    var showUploadSourceSheet by remember { mutableStateOf(false) }

    var stories by remember {
        mutableStateOf(
            listOf(
                StoryModel("add", "Your Story", "", isAddButton = true),
                StoryModel("1", "Alice", "https://images.unsplash.com/photo-1534528741775-53994a69daeb?w=100", false, false, timestamp = System.currentTimeMillis() - 2 * 60 * 60 * 1000L),
                StoryModel("2", "Bob", "https://images.unsplash.com/photo-1506794778202-cad84cf45f1d?w=100", true, false, timestamp = System.currentTimeMillis() - 10 * 60 * 60 * 1000L)
            )
        )
    }
    var showAddStoryDialog by remember { mutableStateOf(false) }
    var selectedStoryForViewing by remember { mutableStateOf<StoryModel?>(null) }

    val hasBlockingOverlay = showUploadSourceSheet ||
        selectedVideoForTip != null ||
        selectedVideoForComments != null ||
        showAddStoryDialog ||
        selectedStoryForViewing != null

    DisposableEffect(hasBlockingOverlay) {
        if (hasBlockingOverlay) {
            playbackGate.pushOverlayPause()
            onDispose { playbackGate.popOverlayPause() }
        } else {
            onDispose { }
        }
    }

    val handlePickedGalleryVideo: (Uri?) -> Unit = { uri ->
        showUploadSourceSheet = false
        if (uri != null) {
            VideoStorageHelper.takePersistableReadPermission(context, uri)
            onUploadVideoWithUri(uri)
        }
    }
    val feedGooglePhotosPicker = rememberLauncherForActivityResult(
        contract = PickGooglePhotosContract("video/*"),
        onResult = handlePickedGalleryVideo
    )
    val feedPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = handlePickedGalleryVideo
    )
    val feedActionPickGallery = rememberLauncherForActivityResult(
        contract = PickGalleryVideoContract(),
        onResult = handlePickedGalleryVideo
    )
    val feedGetContentPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
        onResult = handlePickedGalleryVideo
    )
    val feedDocumentPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = handlePickedGalleryVideo
    )
    val launchFeedGetContent: () -> Unit = {
        showUploadSourceSheet = false
        try {
            feedGetContentPicker.launch("video/*")
        } catch (_: Exception) {
            try {
                feedActionPickGallery.launch(Unit)
            } catch (_: Exception) {
                runCatching { feedDocumentPicker.launch(arrayOf("video/*")) }
            }
        }
    }
    val launchFeedGooglePhotos: () -> Unit = {
        showUploadSourceSheet = false
        try {
            if (MediaAccessHelper.isGooglePhotosInstalled(context)) {
                feedGooglePhotosPicker.launch(Unit)
            } else if (ActivityResultContracts.PickVisualMedia.isPhotoPickerAvailable(context)) {
                feedPhotoPicker.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                )
            } else {
                launchFeedGetContent()
            }
        } catch (_: Exception) {
            try {
                if (ActivityResultContracts.PickVisualMedia.isPhotoPickerAvailable(context)) {
                    feedPhotoPicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                    )
                } else {
                    launchFeedGetContent()
                }
            } catch (_: Exception) {
                launchFeedGetContent()
            }
        }
    }
    val launchFeedActionPickGallery: () -> Unit = {
        showUploadSourceSheet = false
        try {
            feedActionPickGallery.launch(Unit)
        } catch (_: Exception) {
            launchFeedGetContent()
        }
    }
    val launchFeedDocumentPicker: () -> Unit = {
        showUploadSourceSheet = false
        try {
            feedDocumentPicker.launch(arrayOf("video/*"))
        } catch (_: Exception) {
            launchFeedGetContent()
        }
    }
    val launchFeedPhotoPicker: () -> Unit = {
        showUploadSourceSheet = false
        try {
            if (ActivityResultContracts.PickVisualMedia.isPhotoPickerAvailable(context)) {
                feedPhotoPicker.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                )
            } else {
                feedGetContentPicker.launch("video/*")
            }
        } catch (_: Exception) {
            launchFeedGetContent()
        }
    }

    LaunchedEffect(activeTab) {
        runCatching { repository?.ensureSeeded(context.packageName) }
        currentPage = 0
        nextCursor = null
        val cloud = videoService.fetchCloudFeedPage(
            tab = activeTab,
            cursor = null,
            page = 0,
            pageSize = 10,
            packageName = context.packageName
        )
        if (cloud.videos.isNotEmpty()) {
            extraVideos = cloud.videos
            if (cloud.fromCloud) {
                hasCloudFeed = true
                com.example.services.video.CloudEngagementSync.seedFromCloudFeed(cloud.videos)
            }
        }
        nextCursor = cloud.nextCursor
        hasMoreCloud = cloud.hasMore
        isLoading = false
    }

    LaunchedEffect(pagerState.currentPage, filteredVideos.size, isFeedActive) {
        if (filteredVideos.isNotEmpty() && pagerState.currentPage < filteredVideos.size) {
            val currentVideo = filteredVideos[pagerState.currentPage]
            InteractionManager.logInteraction(
                videoId = currentVideo.id,
                type = InteractionType.VIEW,
                authorName = currentVideo.authorName,
                description = currentVideo.description
            )
            if (isFeedActive) {
                coroutineScope.launch {
                    com.example.services.video.CloudEngagementSync.recordView(
                        video = currentVideo,
                        repository = repository
                    )
                }
            }
        }
        if (filteredVideos.isNotEmpty() && pagerState.currentPage >= filteredVideos.size - 2 && !isFetchingNextPage && hasMoreCloud) {
            isFetchingNextPage = true
            coroutineScope.launch {
                val nextPageIndex = currentPage + 1
                val cloud = videoService.fetchCloudFeedPage(
                    tab = activeTab,
                    cursor = nextCursor,
                    page = nextPageIndex,
                    pageSize = 10,
                    packageName = context.packageName
                )
                currentPage = nextPageIndex
                nextCursor = cloud.nextCursor
                hasMoreCloud = cloud.hasMore && cloud.videos.isNotEmpty()
                if (cloud.fromCloud && cloud.videos.isNotEmpty()) {
                    com.example.services.video.CloudEngagementSync.seedFromCloudFeed(cloud.videos)
                }
                val existingIds = extraVideos.mapTo(HashSet()) { it.id }
                val existingPublic = extraVideos.mapNotNullTo(HashSet()) { it.publicId }
                val uniqueNext = cloud.videos.filter {
                    it.id !in existingIds && (it.publicId == null || it.publicId !in existingPublic)
                }
                if (uniqueNext.isNotEmpty()) {
                    extraVideos = extraVideos + uniqueNext
                }
                isFetchingNextPage = false
            }
        }
    }

    val performLike: (VideoModel, Boolean?) -> Unit = { video, forceLike ->
        val synced = com.example.services.video.CloudEngagementSync.resolveFor(video, cloudEngagementMap)
        val currentLiked = likedStateMap[video.id] ?: synced.isLiked
        val currentCount = likesCountMap[video.id] ?: synced.likesCount
        val targetLiked = forceLike ?: !currentLiked
        if (targetLiked != currentLiked) {
            likedStateMap[video.id] = targetLiked
            likesCountMap[video.id] = if (targetLiked) currentCount + 1 else maxOf(0, currentCount - 1)
            coroutineScope.launch {
                val updated = com.example.services.video.CloudEngagementSync.toggleLike(
                    video = video,
                    targetLiked = targetLiked,
                    repository = repository
                )
                likedStateMap[video.id] = updated.isLiked
                likesCountMap[video.id] = updated.likesCount
            }
            if (targetLiked) {
                InteractionManager.logInteraction(video.id, InteractionType.LIKE, video.authorName, video.description)
                notificationService?.notifyVideoLike(video.authorName)
            }
        }
    }

    val performBookmark: (VideoModel) -> Unit = { video ->
        val synced = com.example.services.video.CloudEngagementSync.resolveFor(video, cloudEngagementMap)
        val currentBookmarked = bookmarkedStateMap[video.id] ?: synced.isSaved
        val currentCount = bookmarksCountMap[video.id] ?: synced.savesCount
        val nextBookmarked = !currentBookmarked
        bookmarkedStateMap[video.id] = nextBookmarked
        bookmarksCountMap[video.id] = if (nextBookmarked) currentCount + 1 else maxOf(0, currentCount - 1)
        coroutineScope.launch {
            val updated = com.example.services.video.CloudEngagementSync.toggleSave(
                video = video,
                targetSaved = nextBookmarked,
                repository = repository
            )
            bookmarkedStateMap[video.id] = updated.isSaved
            bookmarksCountMap[video.id] = updated.savesCount
        }
        if (nextBookmarked) {
            InteractionManager.logInteraction(video.id, InteractionType.SAVE, video.authorName, video.description)
        }
        Toast.makeText(
            context,
            if (nextBookmarked) "Saved to bookmarks" else "Removed from bookmarks",
            Toast.LENGTH_SHORT
        ).show()
    }

    val performShare: (VideoModel) -> Unit = { video ->
        val synced = com.example.services.video.CloudEngagementSync.resolveFor(video, cloudEngagementMap)
        val currentShares = sharesCountMap[video.id] ?: synced.sharesCount
        sharesCountMap[video.id] = currentShares + 1
        InteractionManager.logInteraction(video.id, InteractionType.SHARE, video.authorName, video.description)
        coroutineScope.launch {
            val updated = com.example.services.video.CloudEngagementSync.recordShare(
                video = video,
                repository = repository
            )
            sharesCountMap[video.id] = updated.sharesCount

            val videoFile = runCatching {
                val uri = Uri.parse(video.url)
                if (uri.scheme == "file" && uri.path != null) {
                    java.io.File(uri.path!!)
                } else {
                    val cacheFile = java.io.File(context.cacheDir, "shared_${video.id}.mp4")
                    if (!cacheFile.exists()) {
                        val inputStream = context.contentResolver.openInputStream(uri)
                        inputStream?.use { input ->
                            java.io.FileOutputStream(cacheFile).use { output -> input.copyTo(output) }
                        }
                    }
                    cacheFile
                }
            }.getOrNull()

            val creatorHandle = com.example.core.data.SocialProfileRepository.profileState.value.handle
            val finalFile = if (videoFile != null && videoFile.exists()) {
                com.japx.media.signature.JapXVideoSignature.prepareBrandedVideo(context, videoFile, creatorHandle) ?: videoFile
            } else null

            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "video/mp4"
                    if (finalFile != null && finalFile.exists()) {
                        val fileUri = androidx.core.content.FileProvider.getUriForFile(
                            context,
                            "${context.packageName}.fileprovider",
                            finalFile
                        )
                        putExtra(Intent.EXTRA_STREAM, fileUri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    putExtra(
                        Intent.EXTRA_TEXT,
                        "Watch ${video.authorName} on JapX Video Signature™! ${video.description}"
                    )
                }
                runCatching {
                    val chooser = Intent.createChooser(shareIntent, "Share Branded JapX Video")
                    chooser.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    context.startActivity(chooser)
                }.onFailure {
                    Toast.makeText(context, "Unable to share video", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val performFollow: (VideoModel) -> Unit = { video ->
        coroutineScope.launch {
            val nowFollowing = com.example.core.data.SocialProfileRepository.toggleFollow(
                targetHandle = video.authorName,
                displayName = video.authorName.removePrefix("@"),
                avatarUrl = video.authorAvatarUrl,
                bio = "Creator on JapX · ${video.topic}",
                isVerified = video.isVerified,
                videoRepository = repository
            )
            followAuthorMap[video.authorName] = nowFollowing
            Toast.makeText(
                context,
                if (nowFollowing) "Following ${video.authorName}" else "Unfollowed ${video.authorName}",
                Toast.LENGTH_SHORT
            ).show()
            if (nowFollowing) {
                notificationService?.notifyNewFollower(video.authorName)
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = {
                isRefreshing = true
                coroutineScope.launch {
                    repository?.ensureSeeded(context.packageName)
                    currentPage = 0
                    nextCursor = null
                    val cloud = videoService.fetchCloudFeedPage(
                        tab = activeTab,
                        cursor = null,
                        page = 0,
                        pageSize = 10,
                        packageName = context.packageName
                    )
                    if (cloud.videos.isNotEmpty()) {
                        extraVideos = cloud.videos
                        if (cloud.fromCloud) {
                            hasCloudFeed = true
                            com.example.services.video.CloudEngagementSync.seedFromCloudFeed(cloud.videos)
                        }
                    }
                    nextCursor = cloud.nextCursor
                    hasMoreCloud = cloud.hasMore
                    isRefreshing = false
                }
            },
            modifier = Modifier.fillMaxSize()
        ) {
            if (isLoading && filteredVideos.isEmpty()) {
                FeedSkeleton()
            } else if (filteredVideos.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Slate950)
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Videocam,
                        contentDescription = null,
                        tint = Gold400,
                        modifier = Modifier.size(56.dp)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text("No videos in ${activeTab.label}", color = Slate50, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Switch back to For You, reset filters, or upload your own short video!",
                        color = Slate400,
                        fontSize = 14.sp
                    )
                    Spacer(modifier = Modifier.height(20.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedButton(onClick = {
                            activeTab = FeedTab.FOR_YOU
                            searchQuery = null
                            selectedTopic = "All"
                        }) {
                            Text("For You", color = Slate200)
                        }
                        Button(
                            onClick = { showUploadSourceSheet = true },
                            colors = ButtonDefaults.buttonColors(containerColor = Gold500, contentColor = Slate950)
                        ) {
                            Text("Upload Video", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            } else {
                VibelyVerticalFeed(
                    videos = filteredVideos,
                    pagerState = pagerState,
                    isFeedActive = isFeedActive && playbackGate.canPlay,
                    isMuted = isMuted,
                    onToggleMute = { isMuted = !isMuted },
                    repository = repository,
                    cloudEngagementMap = cloudEngagementMap,
                    likedStateMap = likedStateMap,
                    likesCountMap = likesCountMap,
                    bookmarkedStateMap = bookmarkedStateMap,
                    bookmarksCountMap = bookmarksCountMap,
                    sharesCountMap = sharesCountMap,
                    followAuthorMap = followAuthorMap,
                    onLikeVideo = performLike,
                    onOpenComments = { selectedVideoForComments = it },
                    onBookmarkVideo = performBookmark,
                    onShareVideo = performShare,
                    onFollowCreator = performFollow,
                    onHideVideo = { video ->
                        InteractionManager.logInteraction(
                            videoId = video.id,
                            type = InteractionType.HIDE,
                            authorName = video.authorName,
                            description = video.description
                        )
                        Toast.makeText(context, "Post hidden · Feed updated", Toast.LENGTH_SHORT).show()
                    },
                    onTipVideo = { selectedVideoForTip = it },
                    onUploadClick = { showUploadSourceSheet = true },
                    onNavigateToUserProfile = onNavigateToUserProfile,
                    onHashtagClick = {
                        searchQuery = it
                        isSearchExpanded = true
                        onHashtagClick(it)
                    }
                )
            }
        }

        TrendingHashtagsSidebar(
            trendingHashtags = topHashtags,
            onHashtagClick = {
                searchQuery = it
                isSearchExpanded = true
            },
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(bottom = 96.dp)
        )

        // Vibely Top Bar + Optional Expandable Search & Filter Drawer
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent)
                    )
                )
                .statusBarsPadding()
        ) {
            VibelyTopBar(
                activeTab = activeTab,
                onTabChanged = { activeTab = it },
                onSearchTap = { isSearchExpanded = !isSearchExpanded },
                onLiveTap = onNavigateToLivestream,
                onPulseTap = onNavigateToPulse
            )

            AnimatedVisibility(
                visible = isSearchExpanded || !searchQuery.isNullOrEmpty() || selectedTopic != "All",
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = searchQuery ?: "",
                        onValueChange = { searchQuery = if (it.isEmpty()) null else it },
                        placeholder = { Text("Search shorts or @creator", color = Slate400, fontSize = 13.sp) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = Slate900.copy(alpha = 0.85f),
                            unfocusedContainerColor = Slate900.copy(alpha = 0.75f),
                            focusedBorderColor = Gold500,
                            unfocusedBorderColor = Slate700.copy(alpha = 0.6f),
                            focusedTextColor = Slate50,
                            unfocusedTextColor = Slate50
                        ),
                        shape = RoundedCornerShape(24.dp),
                        leadingIcon = {
                            Icon(Icons.Default.Search, contentDescription = "Search", tint = Slate400, modifier = Modifier.size(18.dp))
                        },
                        trailingIcon = {
                            IconButton(onClick = {
                                if (!searchQuery.isNullOrEmpty()) {
                                    searchQuery = null
                                } else {
                                    isSearchExpanded = false
                                }
                            }) {
                                Icon(Icons.Default.Close, contentDescription = "Clear search", tint = Slate400, modifier = Modifier.size(18.dp))
                            }
                        },
                        singleLine = true
                    )

                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(topics) { topic ->
                            val isSelected = selectedTopic == topic
                            FilterChip(
                                selected = isSelected,
                                onClick = { selectedTopic = topic },
                                label = {
                                    Text(
                                        text = topic,
                                        fontSize = 12.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = Slate900.copy(alpha = 0.72f),
                                    labelColor = Slate200,
                                    selectedContainerColor = Gold500,
                                    selectedLabelColor = Slate950
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = isSelected,
                                    borderColor = Slate700.copy(alpha = 0.6f)
                                )
                            )
                        }
                    }

                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp, bottom = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp)
                    ) {
                        items(stories.size) { index ->
                            val story = stories[index]
                            StoryItem(
                                story = story,
                                onClick = {
                                    if (story.isAddButton) {
                                        showAddStoryDialog = true
                                    } else {
                                        selectedStoryForViewing = story
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    if (selectedVideoForTip != null) {
        TipBottomSheet(
            video = selectedVideoForTip!!,
            walletService = walletService,
            onDismiss = { selectedVideoForTip = null }
        )
    }

    if (selectedVideoForComments != null && repository != null) {
        val commentVideo = selectedVideoForComments!!
        val comments by repository.getComments(commentVideo.id).collectAsState(initial = emptyList())
        VideoCommentsBottomSheet(
            video = commentVideo,
            comments = comments,
            onAddComment = { text ->
                coroutineScope.launch {
                    repository.addComment(
                        commentVideo.id,
                        com.example.core.network.JapXCloudSessionStore.currentAuthorLabel(),
                        text
                    )
                    InteractionManager.logInteraction(
                        commentVideo.id,
                        InteractionType.COMMENT,
                        commentVideo.authorName,
                        commentVideo.description
                    )
                }
            },
            onDismiss = { selectedVideoForComments = null }
        )
    }

    if (showAddStoryDialog) {
        AddStoryDialog(
            onDismiss = { showAddStoryDialog = false },
            onAddStory = { isCloseFriends ->
                val newStory = StoryModel(
                    "new_${System.currentTimeMillis()}",
                    "You",
                    "https://images.unsplash.com/photo-1517841905240-472988babdf9?w=100",
                    isCloseFriends,
                    false
                )
                stories = listOf(
                    StoryModel("add", "Your Story", "", isAddButton = true),
                    newStory
                ) + stories.drop(1)

                StoryArchiveService(context).archiveStory(newStory)
                showAddStoryDialog = false
            }
        )
    }

    if (selectedStoryForViewing != null) {
        StoryViewerDialog(
            story = selectedStoryForViewing!!,
            onDismiss = { selectedStoryForViewing = null }
        )
    }

    if (showUploadSourceSheet) {
        UploadSourceBottomSheet(
            onGooglePhotos = launchFeedGooglePhotos,
            onChooseSystemMedia = launchFeedGetContent,
            onSelectGalleryApp = launchFeedActionPickGallery,
            onSelectPhotoPicker = launchFeedPhotoPicker,
            onBrowseDeviceFiles = launchFeedDocumentPicker,
            onRecordHdVideo = {
                showUploadSourceSheet = false
                onRecordVideo()
            },
            onOpenStudio = {
                showUploadSourceSheet = false
                onUploadVideo()
            },
            onDismiss = { showUploadSourceSheet = false }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VibelyVerticalFeed(
    videos: List<VideoModel>,
    pagerState: PagerState,
    isFeedActive: Boolean,
    isMuted: Boolean,
    onToggleMute: () -> Unit,
    repository: VideoRepository?,
    cloudEngagementMap: Map<String, com.example.services.video.PostEngagement>,
    likedStateMap: Map<String, Boolean>,
    likesCountMap: Map<String, Int>,
    bookmarkedStateMap: Map<String, Boolean>,
    bookmarksCountMap: Map<String, Int>,
    sharesCountMap: Map<String, Int>,
    followAuthorMap: Map<String, Boolean>,
    onLikeVideo: (VideoModel, Boolean?) -> Unit,
    onOpenComments: (VideoModel) -> Unit,
    onBookmarkVideo: (VideoModel) -> Unit,
    onShareVideo: (VideoModel) -> Unit,
    onFollowCreator: (VideoModel) -> Unit,
    onHideVideo: (VideoModel) -> Unit,
    onTipVideo: (VideoModel) -> Unit,
    onUploadClick: () -> Unit,
    onNavigateToUserProfile: (String) -> Unit,
    onHashtagClick: (String) -> Unit
) {
    val coroutineScope = rememberCoroutineScope()

    VerticalPager(
        state = pagerState,
        key = { page -> videos[page].id },
        beyondViewportPageCount = 1,
        modifier = Modifier.fillMaxSize()
    ) { page ->
        val video = videos[page]
        val isCurrentPage = pagerState.currentPage == page
        val isPlaying = isFeedActive && isCurrentPage

        var isActivelyPlaying by remember { mutableStateOf(false) }
        var likePosition by remember { mutableStateOf<Offset?>(null) }
        val likeScale = remember { Animatable(0f) }
        val likeAlpha = remember { Animatable(1f) }

        val cloudEngagement = com.example.services.video.CloudEngagementSync.resolveFor(video, cloudEngagementMap)
        val effectiveLiked = likedStateMap[video.id] ?: cloudEngagement.isLiked
        val effectiveLikesCount = if (cloudEngagement.isCloudSynced) {
            cloudEngagement.likesCount
        } else {
            likesCountMap[video.id] ?: cloudEngagement.likesCount
        }
        val effectiveBookmarked = bookmarkedStateMap[video.id] ?: cloudEngagement.isSaved
        val effectiveBookmarksCount = if (cloudEngagement.isCloudSynced) {
            cloudEngagement.savesCount
        } else {
            bookmarksCountMap[video.id] ?: cloudEngagement.savesCount
        }
        val effectiveSharesCount = if (cloudEngagement.isCloudSynced) {
            cloudEngagement.sharesCount
        } else {
            sharesCountMap[video.id] ?: cloudEngagement.sharesCount
        }
        val effectivePost = cloudEngagement.copy(
            likesCount = effectiveLikesCount,
            savesCount = effectiveBookmarksCount,
            sharesCount = effectiveSharesCount,
            isLiked = effectiveLiked,
            isSaved = effectiveBookmarked
        )
        val followingHandles by com.example.core.data.SocialProfileRepository.followingHandles.collectAsState()
        val effectiveFollowing = (com.example.core.data.SocialProfileRepository.handleKey(video.authorName) in followingHandles) ||
            (followAuthorMap[video.authorName] ?: video.isFollowingAuthor)

        LaunchedEffect(video.id, video.publicId, isPlaying) {
            if (isPlaying && !video.publicId.isNullOrBlank()) {
                while (true) {
                    delay(4_000L)
                    com.example.services.video.CloudEngagementSync.pollLiveStats(video, repository)
                }
            }
        }

        LaunchedEffect(likePosition) {
            if (likePosition != null) {
                likeScale.snapTo(0.5f)
                likeAlpha.snapTo(1f)
                launch {
                    likeScale.animateTo(1.45f, animationSpec = spring(dampingRatio = 0.5f, stiffness = 500f))
                }
                launch {
                    delay(380)
                    likeAlpha.animateTo(0f, animationSpec = tween(380))
                    likePosition = null
                }
            }
        }

        val fallbackPosterRes = when (video.topic.lowercase()) {
            "crypto" -> com.example.R.drawable.img_short_crypto
            "art" -> com.example.R.drawable.img_short_art
            else -> com.example.R.drawable.img_short_tech
        }

        Box(modifier = Modifier.fillMaxSize()) {
            ShortVideoPlayer(
                videoUrl = video.url,
                publicId = video.publicId,
                isPlaying = isPlaying,
                keepPlayerAllocated = isCurrentPage,
                thumbnailUrl = video.thumbnailUrl,
                fallbackDrawableRes = fallbackPosterRes,
                sourceWidthPx = video.sourceWidthPx,
                sourceHeightPx = video.sourceHeightPx,
                isMuted = isMuted,
                volume = video.volume,
                trimStartMs = video.trimStartMs,
                trimEndMs = video.trimEndMs,
                textOverlay = video.textOverlay,
                repeatVideo = true,
                showProgressBar = true,
                enableTapToPause = true,
                onPlaybackActiveChanged = { active -> isActivelyPlaying = active },
                onWatchProgress = { watchedMs, durationMs, isReplay ->
                    InteractionManager.logWatchCompletion(
                        videoId = video.id,
                        authorName = video.authorName,
                        description = video.description,
                        watchedMs = watchedMs,
                        durationMs = durationMs,
                        isReplay = isReplay
                    )
                },
                onDoubleTap = { offset ->
                    likePosition = offset
                    onLikeVideo(video, true)
                },
                onVideoEnded = {
                    coroutineScope.launch {
                        val nextPage = pagerState.currentPage + 1
                        if (nextPage < videos.size) {
                            pagerState.animateScrollToPage(nextPage)
                        }
                    }
                },
                modifier = Modifier.fillMaxSize()
            )

            // Bottom gradient scrim ported from Vibely feed_video_slide.dart
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.25f),
                                Color.Black.copy(alpha = 0.80f)
                            )
                        )
                    )
            )

            if (likePosition != null) {
                Icon(
                    imageVector = Icons.Default.Favorite,
                    contentDescription = null,
                    tint = Color(0xFFFE2C55),
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                likePosition!!.x.toInt() - 48.dp.roundToPx(),
                                likePosition!!.y.toInt() - 48.dp.roundToPx()
                            )
                        }
                        .size(96.dp)
                        .graphicsLayer {
                            scaleX = likeScale.value
                            scaleY = likeScale.value
                            alpha = likeAlpha.value
                        }
                )
            }

            VibelyActionRail(
                video = video,
                isLiked = effectiveLiked,
                likesCount = effectiveLikesCount,
                isBookmarked = effectiveBookmarked,
                bookmarksCount = effectiveBookmarksCount,
                sharesCount = effectiveSharesCount,
                isFollowing = effectiveFollowing,
                isMuted = isMuted,
                isPlaybackSpinning = isActivelyPlaying,
                onToggleMute = onToggleMute,
                onFollowTap = { onFollowCreator(video) },
                onProfileTap = { onNavigateToUserProfile(video.authorName) },
                onLikeTap = { onLikeVideo(video, null) },
                onCommentTap = { onOpenComments(video) },
                onBookmarkTap = { onBookmarkVideo(video) },
                onShareTap = { onShareVideo(video) },
                onTipTap = { onTipVideo(video) },
                onUploadTap = onUploadClick,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 10.dp, bottom = 26.dp)
            )

            VibelyVideoInfo(
                video = video,
                post = effectivePost,
                isFollowing = effectiveFollowing,
                onAuthorClick = { onNavigateToUserProfile(video.authorName) },
                onFollowClick = { onFollowCreator(video) },
                onHashtagClick = onHashtagClick,
                onHideClick = { onHideVideo(video) },
                modifier = Modifier.align(Alignment.BottomStart)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UploadSourceBottomSheet(
    onGooglePhotos: () -> Unit,
    onChooseSystemMedia: () -> Unit,
    onSelectGalleryApp: () -> Unit,
    onSelectPhotoPicker: () -> Unit,
    onBrowseDeviceFiles: () -> Unit,
    onRecordHdVideo: () -> Unit,
    onOpenStudio: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Slate900
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Create or Upload Short Video",
                color = Slate50,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Record live footage with device camera, or pick videos from Google Photos & Device Gallery.",
                color = Slate400,
                fontSize = 13.sp
            )

            Button(
                onClick = onRecordHdVideo,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("sheet_record_studio_button"),
                colors = ButtonDefaults.buttonColors(containerColor = Gold500, contentColor = Slate950),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Default.Videocam, contentDescription = null)
                Spacer(modifier = Modifier.width(10.dp))
                Text("Device Camera (Record HD Video)", fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }

            OutlinedButton(
                onClick = onGooglePhotos,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("sheet_google_photos_button"),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, Gold500.copy(alpha = 0.55f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Gold400)
            ) {
                Icon(Icons.Default.PhotoLibrary, contentDescription = null)
                Spacer(modifier = Modifier.width(10.dp))
                Text("Google Photos & Photo Picker", fontWeight = FontWeight.SemiBold)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onSelectGalleryApp,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("sheet_gallery_app_button"),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, Slate700),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Slate100),
                    contentPadding = PaddingValues(horizontal = 8.dp)
                ) {
                    Icon(Icons.Default.FolderOpen, contentDescription = null, tint = Gold400, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Device Gallery", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }

                OutlinedButton(
                    onClick = onChooseSystemMedia,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("sheet_select_gallery_button"),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, Slate700),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Slate100),
                    contentPadding = PaddingValues(horizontal = 8.dp)
                ) {
                    Text("All Media", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                TextButton(onClick = onBrowseDeviceFiles) {
                    Text("Browse Folders", color = Slate400, fontSize = 12.sp)
                }
                TextButton(onClick = onSelectPhotoPicker) {
                    Text("System Photo Picker", color = Slate400, fontSize = 12.sp)
                }
                TextButton(onClick = onOpenStudio) {
                    Text("Upload Studio", color = Gold400, fontSize = 12.sp)
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}
