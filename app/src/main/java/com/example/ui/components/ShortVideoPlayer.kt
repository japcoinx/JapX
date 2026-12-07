package com.example.ui.components

import android.graphics.Bitmap
import android.view.View
import android.view.ViewGroup
import androidx.annotation.DrawableRes
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.example.core.network.JapXCloudApiClient
import com.example.core.network.JapXCloudSessionStore
import com.example.core.network.JapXPlaybackUrlResolver
import com.example.services.video.VideoService
import com.example.ui.theme.Gold400
import com.example.ui.theme.Gold500
import com.example.ui.theme.Slate50
import com.example.ui.theme.Slate900
import com.example.ui.theme.Slate950
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.roundToInt

private val VibelyAccentPink = Color(0xFFFE2C55)

@OptIn(UnstableApi::class)
@Composable
fun ShortVideoPlayer(
    videoUrl: String,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    publicId: String? = null,
    keepPlayerAllocated: Boolean = isPlaying,
    thumbnailUrl: String = "",
    posterBitmap: Bitmap? = null,
    @DrawableRes fallbackDrawableRes: Int? = null,
    sourceWidthPx: Int = 0,
    sourceHeightPx: Int = 0,
    isMuted: Boolean = false,
    volume: Float = 1f,
    trimStartMs: Long = 0L,
    trimEndMs: Long = 0L,
    textOverlay: String = "",
    repeatVideo: Boolean = true,
    resizeMode: Int = AspectRatioFrameLayout.RESIZE_MODE_ZOOM,
    useTextureView: Boolean = true,
    showProgressBar: Boolean = true,
    enableTapToPause: Boolean = true,
    onPlaybackActiveChanged: ((Boolean) -> Unit)? = null,
    onWatchProgress: ((watchedMs: Long, durationMs: Long, isReplay: Boolean) -> Unit)? = null,
    onDoubleTap: ((Offset) -> Unit)? = null,
    onVideoEnded: (() -> Unit)? = null
) {
    val prefersInitialContain = sourceWidthPx > 0 && sourceHeightPx > 0 && sourceWidthPx >= sourceHeightPx

    if (LocalInspectionMode.current) {
        Box(
            modifier = modifier.background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            VideoPosterLayer(
                posterBitmap = posterBitmap,
                fallbackDrawableRes = fallbackDrawableRes,
                thumbnailUrl = thumbnailUrl,
                preferContain = prefersInitialContain
            )
            Box(
                modifier = Modifier
                    .size(68.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.45f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.PlayCircleOutline,
                    contentDescription = "Video preview",
                    tint = Gold400,
                    modifier = Modifier.size(44.dp)
                )
            }
            VideoTextSticker(textOverlay = textOverlay, modifier = Modifier.align(Alignment.Center))
        }
        return
    }

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnVideoEnded by rememberUpdatedState(onVideoEnded)
    val currentRepeatVideo by rememberUpdatedState(repeatVideo)
    val currentIsPlaying by rememberUpdatedState(isPlaying)
    val currentOnPlaybackActiveChanged by rememberUpdatedState(onPlaybackActiveChanged)
    val currentOnWatchProgress by rememberUpdatedState(onWatchProgress)

    val currentPublicId by rememberUpdatedState(publicId)
    val initialResolvedUrl = remember(videoUrl) { JapXPlaybackUrlResolver.resolve(videoUrl) }

    var activeUrl by remember { mutableStateOf(initialResolvedUrl) }
    var triedSignedUrlRefresh by remember { mutableStateOf(false) }
    var triedVibelyFallback by remember { mutableStateOf(false) }
    var urlRefreshAttempt by remember { mutableIntStateOf(0) }
    var isUserPaused by remember { mutableStateOf(false) }
    var isBuffering by remember { mutableStateOf(false) }
    var hasError by remember { mutableStateOf(false) }
    var isFirstFrameRendered by remember { mutableStateOf(false) }
    var isLandscapeVideo by remember(sourceWidthPx, sourceHeightPx) {
        mutableStateOf(prefersInitialContain)
    }

    LaunchedEffect(videoUrl, publicId) {
        activeUrl = JapXPlaybackUrlResolver.resolve(videoUrl)
        triedSignedUrlRefresh = false
        triedVibelyFallback = false
        urlRefreshAttempt = 0
        isUserPaused = false
        hasError = false
        isFirstFrameRendered = false
        isLandscapeVideo = prefersInitialContain
    }

    LaunchedEffect(urlRefreshAttempt) {
        if (urlRefreshAttempt <= 0) return@LaunchedEffect
        val targetPublicId = currentPublicId?.takeIf { it.isNotBlank() }
        val demoUri = VideoService.buildVibelyDemoUri(context.packageName)
        if (targetPublicId != null && JapXCloudSessionStore.isCloudConfigured()) {
            val freshUrl = withContext(Dispatchers.IO) {
                runCatching {
                    val response = JapXCloudApiClient.api().getVideo(targetPublicId)
                    if (response.isSuccessful) {
                        val dto = JapXCloudApiClient.unwrap(response, "Refresh video playback URL")
                        JapXPlaybackUrlResolver.resolve(dto.resolvedVideoUrl())
                    } else {
                        ""
                    }
                }.getOrDefault("")
            }
            if (freshUrl.isNotBlank() && freshUrl != activeUrl) {
                activeUrl = freshUrl
                return@LaunchedEffect
            }
        }
        if (!triedVibelyFallback && activeUrl != demoUri) {
            triedVibelyFallback = true
            activeUrl = demoUri
        } else {
            isBuffering = false
            hasError = true
        }
    }

    // Notify parent (e.g. spinning Vibely music disc) when playback actually spins
    val effectivelyPlaying = keepPlayerAllocated && isPlaying && !isUserPaused && !hasError
    LaunchedEffect(effectivelyPlaying) {
        currentOnPlaybackActiveChanged?.invoke(effectivelyPlaying)
    }

    // Vibely off-screen codec protection: only allocate ExoPlayer when the slide is active/allocated,
    // releasing MediaCodec hardware decoders immediately when swiped off screen.
    if (!keepPlayerAllocated) {
        Box(
            modifier = modifier.background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            VideoPosterLayer(
                posterBitmap = posterBitmap,
                fallbackDrawableRes = fallbackDrawableRes,
                thumbnailUrl = thumbnailUrl,
                preferContain = isLandscapeVideo
            )
            VideoTextSticker(textOverlay = textOverlay, modifier = Modifier.align(Alignment.Center))
        }
        return
    }

    val exoPlayer = remember(context) {
        val dataSourceFactory = JapXPlaybackUrlResolver.createDataSourceFactory(context)
        val trackSelector = DefaultTrackSelector(context).apply {
            parameters = buildUponParameters()
                .setForceHighestSupportedBitrate(true)
                .setMaxVideoBitrate(Int.MAX_VALUE)
                .build()
        }
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(3_000, 15_000, 400, 800)
            .build()
        val audioAttrs = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        val renderersFactory = DefaultRenderersFactory(context)
            .setEnableDecoderFallback(true)

        ExoPlayer.Builder(context, renderersFactory)
            .setTrackSelector(trackSelector)
            .setLoadControl(loadControl)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .build()
            .apply {
                setAudioAttributes(audioAttrs, true)
            }
    }

    LaunchedEffect(repeatVideo) {
        exoPlayer.repeatMode = if (repeatVideo) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
    }

    LaunchedEffect(isMuted, volume) {
        exoPlayer.volume = if (isMuted) 0f else volume.coerceIn(0f, 1f)
    }

    LaunchedEffect(activeUrl, trimStartMs, trimEndMs) {
        if (trimStartMs > 0L || trimEndMs > 0L) {
            delay(120L)
        }
        hasError = false
        isBuffering = true
        isFirstFrameRendered = false
        val uri = activeUrl.toUri()
        val mediaItemBuilder = MediaItem.Builder().setUri(uri)
        if (trimEndMs > trimStartMs && trimStartMs >= 0L) {
            mediaItemBuilder.setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(trimStartMs)
                    .setEndPositionMs(trimEndMs)
                    .build()
            )
        }
        exoPlayer.setMediaItem(mediaItemBuilder.build())
        exoPlayer.prepare()
    }

    LaunchedEffect(isPlaying, isUserPaused, hasError) {
        exoPlayer.playWhenReady = isPlaying && !isUserPaused && !hasError
    }

    DisposableEffect(exoPlayer, lifecycleOwner) {
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                isFirstFrameRendered = true
                isBuffering = false
            }

            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int
            ) {
                if (reason == Player.DISCONTINUITY_REASON_AUTO_TRANSITION) {
                    val dur = exoPlayer.duration
                    if (dur > 0L) {
                        currentOnWatchProgress?.invoke(dur, dur, true)
                    }
                }
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    isLandscapeVideo = videoSize.width >= videoSize.height
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_READY) {
                    hasError = false
                } else if (playbackState == Player.STATE_ENDED && !currentRepeatVideo) {
                    val dur = exoPlayer.duration
                    if (dur > 0L) {
                        currentOnWatchProgress?.invoke(dur, dur, false)
                    }
                    currentOnVideoEnded?.invoke()
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                val demoUri = VideoService.buildVibelyDemoUri(context.packageName)
                val httpStatus = JapXPlaybackUrlResolver.extractHttpResponseCode(error)
                if (
                    (httpStatus == 401 || httpStatus == 403) &&
                    !triedSignedUrlRefresh &&
                    !currentPublicId.isNullOrBlank() &&
                    activeUrl.startsWith("http", ignoreCase = true) &&
                    JapXCloudSessionStore.isCloudConfigured()
                ) {
                    triedSignedUrlRefresh = true
                    isBuffering = true
                    urlRefreshAttempt += 1
                } else if (
                    !triedVibelyFallback &&
                    activeUrl != demoUri &&
                    (activeUrl.startsWith("http", ignoreCase = true) || activeUrl.isBlank())
                ) {
                    triedVibelyFallback = true
                    activeUrl = demoUri
                } else {
                    isBuffering = false
                    hasError = true
                }
            }
        }
        exoPlayer.addListener(listener)

        val lifecycleObserver = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> exoPlayer.playWhenReady = false
                Lifecycle.Event.ON_RESUME -> {
                    exoPlayer.playWhenReady = currentIsPlaying && !isUserPaused && !hasError
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)

        onDispose {
            val pos = exoPlayer.currentPosition
            val dur = exoPlayer.duration
            if (dur > 0L && pos > 0L) {
                currentOnWatchProgress?.invoke(pos, dur, false)
            }
            lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
            exoPlayer.removeListener(listener)
            runCatching { exoPlayer.stop() }
            runCatching { exoPlayer.clearVideoSurface() }
            exoPlayer.release()
        }
    }

    Box(
        modifier = modifier
            .background(Color.Black)
            .let { base ->
                if (enableTapToPause || onDoubleTap != null) {
                    base.pointerInput(videoUrl, enableTapToPause) {
                        detectTapGestures(
                            onTap = {
                                if (enableTapToPause && !hasError) {
                                    isUserPaused = !isUserPaused
                                }
                            },
                            onDoubleTap = { offset ->
                                onDoubleTap?.invoke(offset)
                            }
                        )
                    }
                } else {
                    base
                }
            }
    ) {
        val effectiveResizeMode = if (isLandscapeVideo) {
            AspectRatioFrameLayout.RESIZE_MODE_FIT
        } else {
            resizeMode
        }

        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                val pv = if (useTextureView) {
                    android.view.LayoutInflater.from(ctx)
                        .inflate(com.example.R.layout.player_view_texture, null, false) as PlayerView
                } else {
                    PlayerView(ctx)
                }
                pv.apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    useController = false
                    setShutterBackgroundColor(android.graphics.Color.BLACK)
                    setKeepContentOnPlayerReset(true)
                    this.resizeMode = effectiveResizeMode
                    player = exoPlayer
                    visibility = if (!hasError) View.VISIBLE else View.GONE
                }
            },
            update = { playerView ->
                if (playerView.player !== exoPlayer) {
                    playerView.player = exoPlayer
                }
                if (playerView.resizeMode != effectiveResizeMode) {
                    playerView.resizeMode = effectiveResizeMode
                }
                val desiredVisibility = if (!hasError) View.VISIBLE else View.GONE
                if (playerView.visibility != desiredVisibility) {
                    playerView.visibility = desiredVisibility
                }
            },
            onRelease = { playerView ->
                playerView.player = null
            }
        )

        if (!isFirstFrameRendered || hasError) {
            VideoPosterLayer(
                posterBitmap = posterBitmap,
                fallbackDrawableRes = fallbackDrawableRes,
                thumbnailUrl = thumbnailUrl,
                preferContain = isLandscapeVideo
            )
        }

        VideoTextSticker(textOverlay = textOverlay, modifier = Modifier.align(Alignment.Center))

        if (isBuffering && !hasError && isPlaying && !isUserPaused) {
            CircularProgressIndicator(
                color = VibelyAccentPink,
                strokeWidth = 3.dp,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(38.dp)
            )
        }

        AnimatedVisibility(
            visible = isUserPaused && !hasError,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.4f))
                    .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                    .clickable { isUserPaused = false },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = "Resume video",
                    tint = Color.White,
                    modifier = Modifier.size(42.dp)
                )
            }
        }

        if (hasError) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Slate950.copy(alpha = 0.85f))
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = "Retry video",
                    tint = Gold400,
                    modifier = Modifier.size(36.dp)
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Unable to play video",
                    color = Slate50,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = {
                        hasError = false
                        isBuffering = true
                        triedSignedUrlRefresh = false
                        triedVibelyFallback = false
                        urlRefreshAttempt = 0
                        activeUrl = JapXPlaybackUrlResolver.resolve(videoUrl)
                        exoPlayer.prepare()
                        exoPlayer.playWhenReady = true
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Gold500, contentColor = Slate950)
                ) {
                    Text("Retry", fontWeight = FontWeight.Bold)
                }
            }
        }

        if (showProgressBar && !hasError) {
            VibelyScrubProgressBar(
                exoPlayer = exoPlayer,
                isActive = isPlaying && !isUserPaused,
                modifier = Modifier.align(Alignment.BottomStart)
            )
        }
    }
}

@Composable
private fun VideoPosterLayer(
    posterBitmap: Bitmap?,
    @DrawableRes fallbackDrawableRes: Int?,
    thumbnailUrl: String,
    preferContain: Boolean
) {
    val scale = if (preferContain) ContentScale.Fit else ContentScale.Crop
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(listOf(Slate900, Color.Black, Slate950))
            )
    ) {
        if (fallbackDrawableRes != null) {
            Image(
                painter = painterResource(id = fallbackDrawableRes),
                contentDescription = null,
                contentScale = scale,
                modifier = Modifier.fillMaxSize()
            )
        }
        if (posterBitmap != null) {
            Image(
                bitmap = posterBitmap.asImageBitmap(),
                contentDescription = null,
                contentScale = scale,
                modifier = Modifier.fillMaxSize()
            )
        } else if (thumbnailUrl.isNotEmpty()) {
            AsyncImage(
                model = thumbnailUrl,
                contentDescription = null,
                contentScale = scale,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun VideoTextSticker(
    textOverlay: String,
    modifier: Modifier = Modifier
) {
    if (textOverlay.isNotBlank()) {
        Box(
            modifier = modifier
                .padding(horizontal = 24.dp)
                .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Text(
                text = textOverlay,
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

/**
 * Ported from Vibely's `FeedProgressBar.jsx`:
 * Interactive scrubbable track (#FE2C55) with knob & `mm:ss / mm:ss` preview pill while dragging.
 */
@Composable
private fun VibelyScrubProgressBar(
    exoPlayer: ExoPlayer,
    isActive: Boolean,
    modifier: Modifier = Modifier
) {
    var playbackProgress by remember { mutableFloatStateOf(0f) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }
    var trackWidthPx by remember { mutableIntStateOf(1) }

    LaunchedEffect(exoPlayer, isActive, isScrubbing) {
        while (!isScrubbing) {
            val dur = exoPlayer.duration
            val pos = exoPlayer.currentPosition
            if (dur > 0L) {
                durationMs = dur
                playbackProgress = (pos.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
            }
            if (!isActive) break
            delay(120L)
        }
    }

    val displayedFraction = if (isScrubbing) scrubFraction else playbackProgress
    val trackHeight by animateDpAsState(
        targetValue = if (isScrubbing) 5.dp else 3.dp,
        label = "progress_track_height"
    )
    val density = LocalDensity.current

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AnimatedVisibility(
            visible = isScrubbing && durationMs > 0L,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            val previewMs = (scrubFraction * durationMs).toLong().coerceIn(0L, durationMs)
            Box(
                modifier = Modifier
                    .padding(bottom = 14.dp)
                    .background(Color.Black.copy(alpha = 0.65f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Text(
                    text = "${formatPlaybackTime(previewMs)} / ${formatPlaybackTime(durationMs)}",
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(26.dp)
                .padding(bottom = 4.dp)
                .onSizeChanged { trackWidthPx = it.width.coerceAtLeast(1) }
                .pointerInput(exoPlayer) {
                    detectTapGestures { offset ->
                        val dur = exoPlayer.duration
                        if (dur > 0L) {
                            val fraction = (offset.x / trackWidthPx.toFloat()).coerceIn(0f, 1f)
                            playbackProgress = fraction
                            exoPlayer.seekTo((fraction * dur).toLong())
                        }
                    }
                }
                .pointerInput(exoPlayer) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            val dur = exoPlayer.duration
                            if (dur > 0L) {
                                durationMs = dur
                                isScrubbing = true
                                scrubFraction = (offset.x / trackWidthPx.toFloat()).coerceIn(0f, 1f)
                            }
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            scrubFraction = (change.position.x / trackWidthPx.toFloat()).coerceIn(0f, 1f)
                        },
                        onDragEnd = {
                            if (durationMs > 0L) {
                                val targetMs = (scrubFraction * durationMs).toLong().coerceIn(0L, durationMs)
                                playbackProgress = scrubFraction
                                exoPlayer.seekTo(targetMs)
                            }
                            isScrubbing = false
                        },
                        onDragCancel = {
                            isScrubbing = false
                        }
                    )
                },
            contentAlignment = Alignment.BottomStart
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(trackHeight)
                    .background(Color.White.copy(alpha = 0.35f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(displayedFraction.coerceIn(0f, 1f))
                        .height(trackHeight)
                        .background(VibelyAccentPink)
                )
            }

            if (isScrubbing) {
                val knobSizePx = with(density) { 14.dp.toPx() }
                val knobX = (displayedFraction * trackWidthPx - knobSizePx / 2f)
                    .coerceIn(0f, (trackWidthPx - knobSizePx).coerceAtLeast(0f))
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .offset { IntOffset(knobX.roundToInt(), with(density) { 4.dp.roundToPx() }) }
                        .size(14.dp)
                        .shadow(4.dp, CircleShape)
                        .clip(CircleShape)
                        .background(Color.White)
                )
            }
        }
    }
}

private fun formatPlaybackTime(ms: Long): String {
    val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return String.format(Locale.US, "%d:%02d", minutes, seconds)
}
