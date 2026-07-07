package com.example.features.feed.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.Crossfade
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.animation.animateContentSize
import androidx.compose.material.icons.filled.TrendingUp
import coil.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.ui.theme.*
import com.example.ui.components.shimmerEffect
import kotlinx.coroutines.launch

import com.example.services.video.VideoService
import com.example.services.video.VideoModel

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@androidx.compose.ui.tooling.preview.Preview(showBackground = true)
@Composable
fun FeedScreen(
    onMessageCreator: (String) -> Unit = {},
    onNavigateToUserProfile: (String) -> Unit = {},
    onHashtagClick: (String) -> Unit = {}
) {
    var videos by remember { mutableStateOf<List<VideoModel>>(emptyList()) }
    var currentPage by remember { mutableStateOf(1) }
    var isFetchingNextPage by remember { mutableStateOf(false) }
    val topHashtags = remember(videos) {
        videos.flatMap { video ->
            Regex("#\\w+").findAll(video.description).map { it.value }.toList()
        }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(5).map { it.key }
    }
    var searchQuery by remember { mutableStateOf<String?>(null) }
    val filteredVideos = remember(videos, searchQuery) {
        if (searchQuery.isNullOrEmpty()) videos else videos.filter { it.description.contains(searchQuery!!, ignoreCase = true) }
    }
    val pagerState = androidx.compose.foundation.pager.rememberPagerState(pageCount = { filteredVideos.size })
    LaunchedEffect(searchQuery) {
        pagerState.scrollToPage(0)
    }
    var isRefreshing by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(true) }
    val coroutineScope = androidx.compose.runtime.rememberCoroutineScope()
    val context = LocalContext.current
    val isInspection = androidx.compose.ui.platform.LocalInspectionMode.current
    val notificationService = remember { if (isInspection) null else com.example.services.notifications.NotificationService(context) }
    val videoService = remember { VideoService() }
    val walletService = remember { com.example.services.wallet.WalletService() }
    var selectedVideoForTip by remember { mutableStateOf<VideoModel?>(null) }
    
    var stories by remember { mutableStateOf(listOf(
        StoryModel("add", "Your Story", "", isAddButton = true),
        StoryModel("1", "Alice", "https://images.unsplash.com/photo-1534528741775-53994a69daeb?w=100", false, false, timestamp = System.currentTimeMillis() - 2 * 60 * 60 * 1000L),
        StoryModel("2", "Bob", "https://images.unsplash.com/photo-1506794778202-cad84cf45f1d?w=100", true, false, timestamp = System.currentTimeMillis() - 10 * 60 * 60 * 1000L)
    )) }
    var showAddStoryDialog by remember { mutableStateOf(false) }
    var selectedStoryForViewing by remember { mutableStateOf<StoryModel?>(null) }


    LaunchedEffect(pagerState.currentPage) {
        if (filteredVideos.isNotEmpty() && pagerState.currentPage < filteredVideos.size) {
            val currentVideo = filteredVideos[pagerState.currentPage]
            com.example.core.data.InteractionManager.logInteraction(
                videoId = currentVideo.id,
                type = com.example.core.data.InteractionType.VIEW,
                authorName = currentVideo.authorName,
                description = currentVideo.description
            )
        }
        if (filteredVideos.isNotEmpty() && pagerState.currentPage >= filteredVideos.size - 2 && !isFetchingNextPage) {
            isFetchingNextPage = true
            coroutineScope.launch {
                currentPage++
                val newVideos = videoService.fetchFeedVideos(page = currentPage)
                videos = videos + newVideos
                isFetchingNextPage = false
            }
        }
    }

    LaunchedEffect(Unit) {
        videos = videoService.fetchFeedVideos()
        isLoading = false
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // Main Feed Area (Background)
        androidx.compose.material3.pulltorefresh.PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = {
                isRefreshing = true
                coroutineScope.launch {
                    kotlinx.coroutines.delay(1500)
                    isRefreshing = false
                }
            },
            modifier = Modifier.fillMaxSize()
        ) {
            if (isLoading) {
                FeedSkeleton()
            } else if (filteredVideos.isNotEmpty()) {
                TikTokVerticalFeedComponent(
                    videos = filteredVideos,
                    pagerState = pagerState,
                    notificationService = notificationService,
                    onTipVideo = { selectedVideoForTip = it },
                    onMessageCreator = onMessageCreator,
                    onNavigateToUserProfile = onNavigateToUserProfile,
                    onHashtagClick = { searchQuery = it }
                )
            }
        }

        TrendingHashtagsSidebar(
            trendingHashtags = topHashtags,
            onHashtagClick = { searchQuery = it },
            modifier = Modifier.align(Alignment.CenterStart).padding(bottom = 100.dp)
        )

        // Overlaid UI Elements
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            // Search Filter Overlay
            if (searchQuery != null) {
                Row(
                    modifier = Modifier.fillMaxWidth().background(Slate900.copy(alpha = 0.9f)).statusBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Showing results for ${searchQuery}", color = Slate50, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    IconButton(onClick = { searchQuery = null }, modifier = Modifier.size(24.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Clear search", tint = Slate400)
                    }
                }
            }
            // Top Status Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AsyncImage(
                    model = "https://www.image2url.com/r2/default/images/1782652196178-24284c21-de3a-45b3-8564-be4c97c15989.png",
                    contentDescription = "JapX Logo",
                    modifier = Modifier.height(28.dp),
                    contentScale = ContentScale.Fit
                )
            }
            Box(
                modifier = Modifier
                    .background(Slate800.copy(alpha = 0.8f), shape = CircleShape)
                    .border(1.dp, Slate700.copy(alpha = 0.5f), CircleShape)
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(modifier = Modifier
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(Gold500, Purple400)))
                    )
                    Text("JapID: @vortex_01", color = Slate50, fontSize = 10.sp, fontWeight = FontWeight.Medium)
                }
            }
        }

        // Stories Row
        androidx.compose.foundation.lazy.LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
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

        Spacer(modifier = Modifier.weight(1f))

        // Integrated Feature Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .background(Brush.horizontalGradient(listOf(Slate900, Slate800)), RoundedCornerShape(16.dp))
                    .border(1.dp, Slate700.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                    .padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("WALLET BALANCE", color = Slate400, fontSize = 9.sp, letterSpacing = 1.sp)
                    Text("1,240.50 JAP", color = Emerald400, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .background(Emerald500.copy(alpha = 0.1f), RoundedCornerShape(8.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    // Placeholder for a rotated square icon
                }
            }
            Box(
                modifier = Modifier
                    .width(56.dp)
                    .height(64.dp)
                    .background(Gold600.copy(alpha = 0.1f), RoundedCornerShape(16.dp))
                    .border(1.dp, Gold500.copy(alpha = 0.3f), RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Box(modifier = Modifier.size(20.dp).border(2.dp, Gold400, CircleShape), contentAlignment = Alignment.Center) {
                        Box(modifier = Modifier.width(4.dp).height(8.dp).background(Gold400, RoundedCornerShape(percent = 50)))
                    }
                    Text("ID", color = Gold400, fontSize = 8.sp, fontWeight = FontWeight.Bold)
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

    if (showAddStoryDialog) {
        AddStoryDialog(
            onDismiss = { showAddStoryDialog = false },
            onAddStory = { isCloseFriends ->
                val newStory = StoryModel("new_${System.currentTimeMillis()}", "You", "https://images.unsplash.com/photo-1517841905240-472988babdf9?w=100", isCloseFriends, false)
                stories = listOf(
                    StoryModel("add", "Your Story", "", isAddButton = true),
                    newStory
                ) + stories.drop(1)
                
                // Demo purpose: archive it right away to simulate the 24h expiration archiving
                val archiveService = com.example.services.story.StoryArchiveService(context)
                archiveService.archiveStory(newStory)
                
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
}

@OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
fun FeedVideoPlayer(
    videoUrl: String, 
    isPlaying: Boolean, 
    onVideoEnded: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (androidx.compose.ui.platform.LocalInspectionMode.current) {
        Box(modifier = modifier.background(Color.DarkGray), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.PlayCircleOutline, contentDescription = "Play", tint = Color.White, modifier = Modifier.size(64.dp))
        }
        return
    }

    val context = LocalContext.current
    val exoPlayer = remember {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_OFF
        }
    }
    
    val currentOnVideoEnded by androidx.compose.runtime.rememberUpdatedState(onVideoEnded)

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) {
                    currentOnVideoEnded()
                }
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    LaunchedEffect(videoUrl) {
        exoPlayer.setMediaItem(MediaItem.fromUri(videoUrl))
        exoPlayer.prepare()
    }

    LaunchedEffect(isPlaying) {
        exoPlayer.playWhenReady = isPlaying
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            PlayerView(ctx).apply {
                player = exoPlayer
                useController = false
                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
            }
        }
    )
}

@Composable
fun FeedSkeleton() {
    Box(
        modifier = Modifier.fillMaxSize().background(Slate900)
    ) {
        // Overlay Gradients
        Box(modifier = Modifier.fillMaxSize().background(Brush.verticalGradient(
            colors = listOf(Color.Transparent, Slate950.copy(alpha = 0.8f)),
            startY = 0f, endY = 2000f
        )))

        // Interaction Buttons Skeleton
        Column(
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            repeat(3) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .shimmerEffect()
                )
            }
        }

        // Content Info Skeleton
        Column(
            modifier = Modifier.align(Alignment.BottomStart).padding(16.dp).fillMaxWidth(0.7f),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.size(36.dp).clip(CircleShape).shimmerEffect())
                Spacer(modifier = Modifier.width(12.dp))
                Box(modifier = Modifier.height(20.dp).width(120.dp).clip(RoundedCornerShape(4.dp)).shimmerEffect())
            }
            Box(modifier = Modifier.height(16.dp).fillMaxWidth().clip(RoundedCornerShape(4.dp)).shimmerEffect())
            Box(modifier = Modifier.height(16.dp).fillMaxWidth(0.6f).clip(RoundedCornerShape(4.dp)).shimmerEffect())
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TipBottomSheet(
    video: VideoModel,
    walletService: com.example.services.wallet.WalletService,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val balance by walletService.balance.collectAsState()
    var selectedAmount by remember { mutableStateOf(50.0) }
    var isSending by remember { mutableStateOf(false) }
    var isSuccess by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Slate900,
        dragHandle = { BottomSheetDefaults.DragHandle(color = Slate600) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (isSuccess) {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = "Success",
                    tint = Emerald400,
                    modifier = Modifier.size(64.dp)
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text("Tip Sent Successfully!", color = Slate50, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(8.dp))
                Text("You sent $selectedAmount JAP to ${video.authorName}", color = Slate300, fontSize = 14.sp)
                Spacer(modifier = Modifier.height(32.dp))
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Slate800)
                ) {
                    Text("Done")
                }
            } else {
                Text(
                    text = "Send Tip to ${video.authorName}",
                    color = Slate50,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "Current Balance: $balance JAP",
                    color = Slate400,
                    fontSize = 14.sp,
                    modifier = Modifier.padding(bottom = 24.dp)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    listOf(10.0, 50.0, 100.0, 500.0).forEach { amount ->
                        val isSelected = selectedAmount == amount
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isSelected) Gold600 else Slate800)
                                .clickable { selectedAmount = amount }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${amount.toInt()}",
                                color = if (isSelected) Slate50 else Slate300,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(32.dp))
                
                Button(
                    onClick = {
                        if (balance >= selectedAmount) {
                            isSending = true
                            coroutineScope.launch {
                                val success = walletService.sendTip(video.authorName, selectedAmount)
                                isSending = false
                                if (success) {
                                    isSuccess = true
                                }
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (balance >= selectedAmount) Gold600 else Slate700
                    ),
                    shape = RoundedCornerShape(25.dp),
                    enabled = !isSending && balance >= selectedAmount
                ) {
                    Crossfade(targetState = isSending, label = "send_animation") { sending ->
                        if (sending) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                val infiniteTransition = rememberInfiniteTransition(label = "processing")
                                val scale by infiniteTransition.animateFloat(
                                    initialValue = 0.8f,
                                    targetValue = 1.2f,
                                    animationSpec = infiniteRepeatable(
                                        animation = tween(500, easing = FastOutSlowInEasing),
                                        repeatMode = RepeatMode.Reverse
                                    ),
                                    label = "scale"
                                )
                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .scale(scale)
                                        .clip(CircleShape)
                                        .background(Emerald400),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("JAP", color = Slate900, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Text("Processing...", color = Slate50, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            }
                        } else {
                            Text(
                                text = if (balance >= selectedAmount) "Send $selectedAmount JAP" else "Insufficient Balance",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

data class StoryModel(
    val id: String,
    val authorName: String,
    val authorImageUrl: String,
    val isCloseFriends: Boolean = false,
    val isViewed: Boolean = false,
    val isAddButton: Boolean = false,
    val timestamp: Long = System.currentTimeMillis()
)

@Composable
fun StoryItem(story: StoryModel, onClick: () -> Unit) {
    var remainingTime by remember(story.timestamp) { 
        mutableStateOf(maxOf(0L, (story.timestamp + 24 * 60 * 60 * 1000L) - System.currentTimeMillis()))
    }
    
    LaunchedEffect(story.timestamp) {
        while (remainingTime > 0) {
            kotlinx.coroutines.delay(60000)
            remainingTime = maxOf(0L, (story.timestamp + 24 * 60 * 60 * 1000L) - System.currentTimeMillis())
        }
    }
    
    val hours = remainingTime / (1000 * 60 * 60)
    val minutes = (remainingTime % (1000 * 60 * 60)) / (1000 * 60)
    val timeString = if (hours > 0) "${hours}h" else "${minutes}m"

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Box {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(
                        if (story.isAddButton) androidx.compose.ui.graphics.SolidColor(Slate800)
                        else if (story.isCloseFriends && !story.isViewed) androidx.compose.ui.graphics.SolidColor(Emerald500)
                        else if (!story.isViewed) Brush.linearGradient(listOf(Purple400, Gold500))
                        else androidx.compose.ui.graphics.SolidColor(Slate700)
                    )
                    .padding(if (story.isAddButton) 0.dp else 2.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                        .background(Slate950)
                        .padding(if (story.isAddButton) 0.dp else 2.dp)
                ) {
                    if (story.isAddButton) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Slate800),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "Add Story", tint = Slate300, modifier = Modifier.size(32.dp))
                        }
                    } else {
                        coil.compose.AsyncImage(
                            model = story.authorImageUrl,
                            contentDescription = "Story from ${story.authorName}",
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                            modifier = Modifier.fillMaxSize().clip(CircleShape)
                        )
                    }
                }
            }
            
            if (!story.isAddButton && remainingTime > 0) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .offset(y = 8.dp)
                        .background(Slate900, RoundedCornerShape(8.dp))
                        .border(1.dp, Slate700, RoundedCornerShape(8.dp))
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "⏳ $timeString",
                        color = Slate200,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = story.authorName,
            color = Slate300,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddStoryDialog(
    onDismiss: () -> Unit,
    onAddStory: (Boolean) -> Unit
) {
    var isCloseFriends by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Slate900
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("Add Story", color = Slate50, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(16.dp))
            Text("Stories disappear after 24 hours.", color = Slate400, fontSize = 14.sp)
            Spacer(modifier = Modifier.height(32.dp))
            
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                Button(
                    onClick = { isCloseFriends = false },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (!isCloseFriends) Gold600 else Slate800
                    )
                ) {
                    Text("Public", color = Slate50)
                }
                
                Button(
                    onClick = { isCloseFriends = true },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isCloseFriends) Emerald600 else Slate800
                    )
                ) {
                    Text("Close Friends", color = Slate50)
                }
            }
            
            Spacer(modifier = Modifier.height(32.dp))
            
            Button(
                onClick = { onAddStory(isCloseFriends) },
                modifier = Modifier.fillMaxWidth().height(50.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Gold500),
                shape = RoundedCornerShape(25.dp)
            ) {
                Text("Upload Story", fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
fun StoryViewerDialog(
    story: StoryModel,
    onDismiss: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val notificationService = remember { com.example.services.notifications.NotificationService(context) }
    
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = true
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            coil.compose.AsyncImage(
                model = story.authorImageUrl,
                contentDescription = "Story Content",
                modifier = Modifier.fillMaxSize(),
                contentScale = androidx.compose.ui.layout.ContentScale.Fit
            )
            
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .align(Alignment.TopStart),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                }
                Spacer(modifier = Modifier.width(8.dp))
                coil.compose.AsyncImage(
                    model = story.authorImageUrl,
                    contentDescription = null,
                    modifier = Modifier.size(32.dp).clip(CircleShape),
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(story.authorName, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                if (story.isCloseFriends) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(modifier = Modifier.background(Emerald500, RoundedCornerShape(4.dp)).padding(horizontal = 4.dp, vertical = 2.dp)) {
                        Text("Close Friends", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            
            // Emoji Reactions Footer
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .padding(24.dp)
                    .background(Color.Black.copy(alpha = 0.5f), RoundedCornerShape(32.dp))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                val emojis = listOf("❤️", "😂", "😮", "😢", "🔥")
                emojis.forEach { emoji ->
                    Text(
                        text = emoji,
                        fontSize = 28.sp,
                        modifier = Modifier.clickable {
                            notificationService.notifyStoryReaction(story.authorName, emoji)
                            android.widget.Toast.makeText(context, "Reaction sent!", android.widget.Toast.LENGTH_SHORT).show()
                            onDismiss()
                        }
                    )
                }
            }
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun TikTokVerticalFeedComponent(
    videos: List<VideoModel>,
    pagerState: androidx.compose.foundation.pager.PagerState,
    notificationService: com.example.services.notifications.NotificationService?,
    onTipVideo: (VideoModel) -> Unit,
    onMessageCreator: (String) -> Unit = {},
    onNavigateToUserProfile: (String) -> Unit = {},
    onHashtagClick: (String) -> Unit = {}
) {
    val coroutineScope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current
    androidx.compose.foundation.pager.VerticalPager(
        state = pagerState,
        modifier = Modifier.fillMaxSize()
    ) { page ->
        val video = videos[page]
        val videoUrl = video.url
        val isPlaying = pagerState.currentPage == page

        val pageOffset = (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
        val alphaFade = 1f - kotlin.math.abs(pageOffset).coerceIn(0f, 1f)

        var isLiked by remember { mutableStateOf(false) }
        var likePosition by remember { mutableStateOf<androidx.compose.ui.geometry.Offset?>(null) }
        val likeScale = remember { androidx.compose.animation.core.Animatable(0f) }
        val likeAlpha = remember { androidx.compose.animation.core.Animatable(1f) }

        LaunchedEffect(likePosition) {
            if (likePosition != null) {
                likeScale.snapTo(0.5f)
                likeAlpha.snapTo(1f)
                
                launch {
                    likeScale.animateTo(1.5f, animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.5f, stiffness = 500f))
                }
                launch {
                    kotlinx.coroutines.delay(400)
                    likeAlpha.animateTo(0f, animationSpec = androidx.compose.animation.core.tween(400))
                    likePosition = null
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { 
                    alpha = alphaFade
                    val scaleFade = 1f - (kotlin.math.abs(pageOffset) * 0.15f).coerceIn(0f, 1f)
                    scaleX = scaleFade
                    scaleY = scaleFade
                }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onDoubleTap = { offset ->
                            com.example.core.data.InteractionManager.logInteraction(video.id, com.example.core.data.InteractionType.LIKE, video.authorName, video.description)
                            isLiked = true
                            likePosition = offset
                            notificationService?.notifyVideoLike(video.authorName)
                        }
                    )
                }
        ) {
            // Video Player Component
            FeedVideoPlayer(
                videoUrl = videoUrl,
                isPlaying = isPlaying,
                onVideoEnded = {
                    coroutineScope.launch {
                        val nextPage = (pagerState.currentPage + 1)
                        pagerState.animateScrollToPage(nextPage)
                    }
                },
                modifier = Modifier.fillMaxSize()
            )

            // JapX Brand Watermark
            AsyncImage(
                model = "https://www.image2url.com/r2/default/images/1782652196178-24284c21-de3a-45b3-8564-be4c97c15989.png",
                contentDescription = "JapX Brand Logo",
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 16.dp, top = 80.dp)
                    .size(40.dp)
                    .graphicsLayer { alpha = 0.5f },
                contentScale = ContentScale.Fit
            )

            // Simulated Video Background Gradient
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(
                        colors = listOf(Slate900.copy(alpha = 0.2f), Color.Transparent, Slate950.copy(alpha = 0.9f))
                    ))
            )

            if (likePosition != null) {
                Icon(
                    androidx.compose.material.icons.Icons.Default.Favorite,
                    contentDescription = null,
                    tint = Color.Red,
                    modifier = Modifier
                        .offset { androidx.compose.ui.unit.IntOffset(likePosition!!.x.toInt() - 50.dp.roundToPx(), likePosition!!.y.toInt() - 50.dp.roundToPx()) }
                        .size(100.dp)
                        .graphicsLayer {
                            scaleX = likeScale.value
                            scaleY = likeScale.value
                            alpha = likeAlpha.value
                        }
                )
            }

            // Interaction Sidebar
            Column(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 16.dp, bottom = 96.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(
                        onClick = {
                            isLiked = !isLiked
                            if (isLiked) {
                                com.example.core.data.InteractionManager.logInteraction(video.id, com.example.core.data.InteractionType.LIKE, video.authorName, video.description)
                            }
                            if (isLiked) {
                                notificationService?.notifyVideoLike(video.authorName)
                            }
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .background(if (isLiked) Color.Red.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.1f), CircleShape)
                            .border(1.dp, if (isLiked) Color.Red.copy(alpha = 0.5f) else Color.White.copy(alpha = 0.2f), CircleShape)
                    ) {
                        Text("❤️", fontSize = 20.sp)
                    }
                    Text(video.likes, color = Slate300, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(
                        onClick = { 
                            com.example.core.data.InteractionManager.logInteraction(video.id, com.example.core.data.InteractionType.COMMENT, video.authorName, video.description)
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .background(Color.White.copy(alpha = 0.1f), CircleShape)
                            .border(1.dp, Color.White.copy(alpha = 0.2f), CircleShape)
                    ) {
                        Text("💬", fontSize = 20.sp)
                    }
                    Text(video.comments, color = Slate300, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(
                        onClick = { 
                            com.example.core.data.InteractionManager.logInteraction(video.id, com.example.core.data.InteractionType.SHARE, video.authorName, video.description)
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .background(Color.White.copy(alpha = 0.1f), CircleShape)
                            .border(1.dp, Color.White.copy(alpha = 0.2f), CircleShape)
                    ) {
                        Text("🔁", fontSize = 20.sp)
                    }
                    Text("Repost", color = Slate300, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(
                        onClick = { 
                            com.example.core.data.InteractionManager.logInteraction(video.id, com.example.core.data.InteractionType.SHARE, video.authorName, video.description)
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .background(Color(0xFF10B981).copy(alpha = 0.2f), CircleShape)
                            .border(1.dp, Color(0xFF10B981).copy(alpha = 0.5f), CircleShape)
                    ) {
                        Text("💰", fontSize = 20.sp)
                    }
                    Text("Buy Rights", color = Color(0xFF10B981), fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(
                        onClick = { onTipVideo(video) },
                        modifier = Modifier
                            .size(48.dp)
                            .background(Gold600, CircleShape)
                            .shadow(8.dp, spotColor = Gold500.copy(alpha = 0.4f))
                    ) {
                        Text("🎁", fontSize = 20.sp)
                    }
                    // Tip button text
                    Text("TIP", color = Gold400, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp, modifier = Modifier.padding(top = 4.dp))
                }
            }

            // Video Info Overlay
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 24.dp, bottom = 24.dp, end = 80.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 12.dp).clickable { onNavigateToUserProfile(video.authorName) }) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(Slate700)
                            .border(2.dp, Gold500, CircleShape)
                    ) {
                        Box(modifier = Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Purple600, Gold400))))
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(video.authorName, color = Slate50, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    if (video.isVerified) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(modifier = Modifier.background(Color(0xFF3B82F6), RoundedCornerShape(4.dp)).padding(horizontal = 6.dp, vertical = 2.dp)) {
                            Text("VERIFIED", color = Slate50, fontSize = 8.sp, fontWeight = FontWeight.Black)
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))

                    var isFollowing by remember { mutableStateOf(false) }
                    Button(
                        onClick = {
                            isFollowing = !isFollowing
                            if (isFollowing) {
                                notificationService?.notifyNewFollower(video.authorName)
                            }
                        },
                        modifier = Modifier.height(28.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isFollowing) Slate800 else Gold500,
                            contentColor = Slate50
                        ),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(
                            text = if (isFollowing) "Following" else "Follow",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                com.example.ui.components.HashtagText(
                    text = video.description,
                    textColor = Slate200,
                    hashtagColor = Gold400,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    maxLines = 2,
                    onHashtagClick = onHashtagClick,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                
                // Bottom Action Row
                Row(
                    modifier = Modifier.padding(bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { }) {
                        Text("↗️", fontSize = 16.sp)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Share", color = Slate300, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { }) {
                        Text("🔗", fontSize = 16.sp)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Copy Link", color = Slate300, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { }) {
                        Text("⬇️", fontSize = 16.sp)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Download", color = Slate300, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { 
                        android.widget.Toast.makeText(context, "Content reported", android.widget.Toast.LENGTH_SHORT).show()
                    }) {
                        Text("🚩", fontSize = 16.sp)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Report", color = Slate300, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .background(Color.Black.copy(alpha = 0.3f), RoundedCornerShape(percent = 50))
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text("🎵", fontSize = 10.sp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(video.audioTrack, color = Slate400, fontSize = 10.sp, maxLines = 1)
                }
            }
        }
    }
}

@Composable
fun TrendingHashtagsSidebar(
    trendingHashtags: List<String>,
    onHashtagClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    
    Column(
        modifier = modifier
            .width(if (expanded) 150.dp else 48.dp)
            .clip(RoundedCornerShape(topEnd = 16.dp, bottomEnd = 16.dp))
            .background(Slate900.copy(alpha = 0.7f))
            .padding(vertical = 16.dp)
            .animateContentSize()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded }
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.TrendingUp, contentDescription = "Trending", tint = Gold400, modifier = Modifier.size(24.dp))
            if (expanded) {
                Spacer(modifier = Modifier.width(8.dp))
                Text("Trending Now", color = Slate50, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
        
        if (expanded && trendingHashtags.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            trendingHashtags.forEachIndexed { index, hashtag ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onHashtagClick(hashtag) }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("${index + 1}.", color = Slate400, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(hashtag, color = Slate200, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
