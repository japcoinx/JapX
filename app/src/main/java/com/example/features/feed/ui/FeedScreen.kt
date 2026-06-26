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
fun FeedScreen() {
    val pagerState = androidx.compose.foundation.pager.rememberPagerState(pageCount = { 5 })
    var isRefreshing by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(true) }
    val coroutineScope = androidx.compose.runtime.rememberCoroutineScope()
    val context = LocalContext.current
    val isInspection = androidx.compose.ui.platform.LocalInspectionMode.current
    val notificationService = remember { if (isInspection) null else com.example.services.notifications.NotificationService(context) }
    val videoService = remember { VideoService() }
    val walletService = remember { com.example.services.wallet.WalletService() }
    var videos by remember { mutableStateOf<List<VideoModel>>(emptyList()) }
    var selectedVideoForTip by remember { mutableStateOf<VideoModel?>(null) }

    LaunchedEffect(Unit) {
        videos = videoService.fetchFeedVideos()
        isLoading = false
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Slate950)
    ) {
        // Top Status Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(Emerald500)
                    .shadow(8.dp, spotColor = Emerald500)
                )
                Text(
                    text = "JAPX SECURED",
                    color = Emerald400,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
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
                        .background(Brush.linearGradient(listOf(Indigo500, Purple400)))
                    )
                    Text("JapID: @vortex_01", color = Slate50, fontSize = 10.sp, fontWeight = FontWeight.Medium)
                }
            }
        }

        // Main Feed Area
        androidx.compose.material3.pulltorefresh.PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = {
                isRefreshing = true
                coroutineScope.launch {
                    kotlinx.coroutines.delay(1500)
                    isRefreshing = false
                }
            },
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 16.dp)
                .clip(RoundedCornerShape(32.dp))
                .background(Slate900)
                .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(32.dp))
        ) {
            if (isLoading) {
                FeedSkeleton()
            } else if (videos.isNotEmpty()) {
                androidx.compose.foundation.pager.VerticalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize()
                ) { page ->
                val video = videos[page % videos.size]
                val videoUrl = video.url
                val isPlaying = pagerState.currentPage == page
                
                val pageOffset = (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
                val alphaFade = 1f - kotlin.math.abs(pageOffset).coerceIn(0f, 1f)
                
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = alphaFade }
            ) {
                // Video Player Component
                LoopingVideoPlayer(
                    videoUrl = videoUrl,
                    isPlaying = isPlaying,
                    modifier = Modifier.fillMaxSize()
                )

                // Simulated Video Background Gradient
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Brush.verticalGradient(
                            colors = listOf(Slate900.copy(alpha = 0.2f), Color.Transparent, Slate950.copy(alpha = 0.9f))
                        ))
                )

                // Interaction Sidebar
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 16.dp, bottom = 96.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        var isLiked by remember { mutableStateOf(false) }
                        IconButton(
                            onClick = {
                                isLiked = !isLiked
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
                            onClick = { },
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
                            onClick = { },
                            modifier = Modifier
                                .size(48.dp)
                                .background(Color.White.copy(alpha = 0.1f), CircleShape)
                                .border(1.dp, Color.White.copy(alpha = 0.2f), CircleShape)
                        ) {
                            Text("↗️", fontSize = 20.sp)
                        }
                        Text("Share", color = Slate300, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        IconButton(
                            onClick = { selectedVideoForTip = video },
                            modifier = Modifier
                                .size(48.dp)
                                .background(Indigo600, CircleShape)
                                .shadow(8.dp, spotColor = Indigo500.copy(alpha = 0.4f))
                        ) {
                            Text("🎁", fontSize = 20.sp)
                        }
                        // Tip button text
                        Text("TIP", color = Indigo400, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp, modifier = Modifier.padding(top = 4.dp))
                    }
                }

                // Video Info Overlay
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 24.dp, bottom = 24.dp, end = 80.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 12.dp)) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(Slate700)
                                .border(2.dp, Indigo500, CircleShape)
                        ) {
                            Box(modifier = Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Purple600, Indigo400))))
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
                                containerColor = if (isFollowing) Slate800 else Indigo500,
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
                    Text(
                        text = video.description,
                        color = Slate200,
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                        maxLines = 2,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        modifier = Modifier.padding(bottom = 16.dp)
                    )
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
        }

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
                    Text("1,240.50 JPC", color = Emerald400, fontSize = 14.sp, fontWeight = FontWeight.Bold)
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
                    .background(Indigo600.copy(alpha = 0.1f), RoundedCornerShape(16.dp))
                    .border(1.dp, Indigo500.copy(alpha = 0.3f), RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Box(modifier = Modifier.size(20.dp).border(2.dp, Indigo400, CircleShape), contentAlignment = Alignment.Center) {
                        Box(modifier = Modifier.width(4.dp).height(8.dp).background(Indigo400, RoundedCornerShape(percent = 50)))
                    }
                    Text("ID", color = Indigo400, fontSize = 8.sp, fontWeight = FontWeight.Bold)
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
}

@OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
fun LoopingVideoPlayer(videoUrl: String, isPlaying: Boolean, modifier: Modifier = Modifier) {
    if (androidx.compose.ui.platform.LocalInspectionMode.current) {
        Box(modifier = modifier.background(Color.DarkGray), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.PlayCircleOutline, contentDescription = "Play", tint = Color.White, modifier = Modifier.size(64.dp))
        }
        return
    }

    val context = LocalContext.current
    val exoPlayer = remember {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_ALL
        }
    }

    LaunchedEffect(videoUrl) {
        exoPlayer.setMediaItem(MediaItem.fromUri(videoUrl))
        exoPlayer.prepare()
    }

    LaunchedEffect(isPlaying) {
        exoPlayer.playWhenReady = isPlaying
    }

    DisposableEffect(exoPlayer) {
        onDispose {
            exoPlayer.release()
        }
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
                    modifier = Modifier.padding(bottom = 8.dp)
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
                                .background(if (isSelected) Indigo600 else Slate800)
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
                        containerColor = if (balance >= selectedAmount) Indigo600 else Slate700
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


