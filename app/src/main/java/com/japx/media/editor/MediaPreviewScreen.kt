package com.japx.media.editor

import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.data.LocalClipInfo
import com.example.core.data.VideoStorageHelper
import com.example.ui.components.ShortVideoPlayer
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Emerald600
import com.example.ui.theme.Gold400
import com.example.ui.theme.Gold500
import com.example.ui.theme.Gold600
import com.example.ui.theme.Slate200
import com.example.ui.theme.Slate300
import com.example.ui.theme.Slate400
import com.example.ui.theme.Slate50
import com.example.ui.theme.Slate500
import com.example.ui.theme.Slate700
import com.example.ui.theme.Slate800
import com.example.ui.theme.Slate900
import com.example.ui.theme.Slate950
import com.japx.media.camera.CameraPreview
import com.japx.media.picker.JapXPickerMediaType
import com.japx.media.picker.MediaUriResolver
import com.japx.media.picker.ResolvedMediaInfo
import com.japx.media.picker.rememberJapXFilePicker
import com.japx.media.picker.rememberJapXPhotoPicker
import com.japx.media.publishing.MediaProcessingStatusCard
import com.japx.media.publishing.MediaPublishManager
import com.japx.media.upload.UploadRequest
import com.japx.media.upload.UploadStage
import java.util.Locale

private enum class StudioEditorTool(val label: String, val icon: ImageVector) {
    DETAILS("Details", Icons.Default.Tune),
    TRIM("Trim", Icons.Default.ContentCut),
    COVER("Cover", Icons.Default.Image),
    AUDIO_TEXT("Audio & Text", Icons.Default.GraphicEq)
}

@Composable
fun JapXStudioScreen(
    modifier: Modifier = Modifier,
    initialVideoUri: Uri? = null,
    startInRecorder: Boolean = false,
    onBack: (() -> Unit)? = null,
    onOpenMediaStudioV2: (() -> Unit)? = null,
    onUploadComplete: (() -> Unit)? = null
) {
    MediaPreviewScreen(
        modifier = modifier,
        initialVideoUri = initialVideoUri,
        startInRecorder = startInRecorder,
        onBack = onBack,
        onOpenMediaStudioV2 = onOpenMediaStudioV2,
        onUploadComplete = onUploadComplete
    )
}

@Composable
fun MediaPreviewScreen(
    modifier: Modifier = Modifier,
    initialVideoUri: Uri? = null,
    startInRecorder: Boolean = false,
    onBack: (() -> Unit)? = null,
    onOpenMediaStudioV2: (() -> Unit)? = null,
    onUploadComplete: (() -> Unit)? = null
) {
    val context = LocalContext.current

    var showCameraRecorder by remember(startInRecorder, initialVideoUri) {
        mutableStateOf(startInRecorder && initialVideoUri == null)
    }
    var selectedVideoUri by remember(initialVideoUri) { mutableStateOf<Uri?>(initialVideoUri) }
    var resolvedInfo by remember { mutableStateOf<ResolvedMediaInfo?>(null) }
    var isExtractingMedia by remember { mutableStateOf(false) }
    var timelineFrames by remember { mutableStateOf<List<Bitmap>>(emptyList()) }
    var savedClips by remember { mutableStateOf<List<LocalClipInfo>>(emptyList()) }

    var activeTool by remember { mutableStateOf(StudioEditorTool.DETAILS) }
    var trimRange by remember { mutableStateOf(0f..100f) }
    var audioVolume by remember { mutableFloatStateOf(100f) }
    var isPreviewMuted by remember { mutableStateOf(false) }
    var textOverlay by remember { mutableStateOf("") }
    var selectedCoverBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var customCoverUri by remember { mutableStateOf<Uri?>(null) }
    var caption by remember { mutableStateOf("") }
    var selectedTopic by remember { mutableStateOf("Crypto") }
    var audioTrack by remember { mutableStateOf("Original Sound - @japcoinx") }
    var rightsAccepted by remember { mutableStateOf(true) }
    var currentTaskId by remember { mutableStateOf<String?>(null) }

    val topics = remember { listOf("Crypto", "Tech", "Music", "Gaming", "Comedy", "Art", "Lifestyle") }
    val quickHashtags = remember { listOf("#JapX", "#Short", "#Crypto", "#Creator", "#Web3") }
    val quickStickers = remember { listOf("JAPX STUDIO", "LIVE ALPHA 🔥", "NEW DROP ✨") }

    val cloudSession by com.example.core.network.JapXCloudSessionStore.sessionFlow.collectAsStateWithLifecycle()

    val activeTaskStatus by remember(currentTaskId) {
        if (currentTaskId != null) {
            MediaPublishManager.observeStatus(currentTaskId!!)
        } else {
            MediaPublishManager.activeStatus
        }
    }.collectAsStateWithLifecycle(initialValue = null)

    val onVideoSelected: (Uri) -> Unit = { uri ->
        selectedVideoUri = uri
        showCameraRecorder = false
        currentTaskId = null
        MediaPublishManager.resetActiveState()
        trimRange = 0f..100f
        customCoverUri = null
        selectedCoverBitmap = null
        timelineFrames = emptyList()
    }

    val photoPicker = rememberJapXPhotoPicker(
        mediaType = JapXPickerMediaType.VIDEO_ONLY,
        onMediaPicked = onVideoSelected
    )
    val filePicker = rememberJapXFilePicker(
        primaryMime = "video/*",
        allowedMimeTypes = arrayOf("video/*"),
        onFilePicked = onVideoSelected
    )

    LaunchedEffect(selectedVideoUri, showCameraRecorder) {
        if (selectedVideoUri == null && !showCameraRecorder) {
            savedClips = MediaUriResolver.listRecentClips(context)
        }
    }

    LaunchedEffect(selectedVideoUri) {
        val uri = selectedVideoUri
        if (uri != null) {
            isExtractingMedia = true
            val info = MediaUriResolver.resolve(context, uri)
            resolvedInfo = info
            selectedCoverBitmap = info.previewBitmap
            isExtractingMedia = false
            if (info.validationError != null) {
                Toast.makeText(context, info.validationError, Toast.LENGTH_LONG).show()
            } else {
                timelineFrames = JapXVideoTrimmer.extractTimelineFrames(context, uri, count = 8)
            }
        } else {
            resolvedInfo = null
            timelineFrames = emptyList()
            selectedCoverBitmap = null
            isExtractingMedia = false
        }
    }

    LaunchedEffect(activeTaskStatus?.stage) {
        when (activeTaskStatus?.stage) {
            UploadStage.PUBLISHED -> {
                Toast.makeText(context, "Published to JapX Feed!", Toast.LENGTH_SHORT).show()
            }
            UploadStage.FAILED -> {
                Toast.makeText(
                    context,
                    activeTaskStatus?.errorMessage ?: "Publish failed",
                    Toast.LENGTH_LONG
                ).show()
            }
            else -> Unit
        }
    }

    if (showCameraRecorder) {
        CameraPreview(
            onVideoRecorded = onVideoSelected,
            onClose = {
                showCameraRecorder = false
                if (startInRecorder && selectedVideoUri == null && onBack != null) {
                    onBack()
                }
            },
            modifier = modifier
        )
        return
    }

    val durationMs = resolvedInfo?.durationMs ?: 0L
    val isFullTrim = trimRange.start <= 0.5f && trimRange.endInclusive >= 99.5f
    val trimStartMs = if (!isFullTrim && durationMs > 0L) {
        ((trimRange.start / 100f) * durationMs).toLong()
    } else 0L
    val trimEndMs = if (!isFullTrim && durationMs > 0L) {
        ((trimRange.endInclusive / 100f) * durationMs).toLong()
    } else 0L

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Slate950)
            .statusBarsPadding()
            .imePadding()
    ) {
        // Header bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (onBack != null) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("upload_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = Slate50
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Column {
                    Text(
                        text = "JapX Studio",
                        color = Slate50,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = if (selectedVideoUri == null) "Record • Import • Edit" else "HD Editor & Publisher",
                        color = Gold400,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            if (selectedVideoUri != null) {
                OutlinedButton(
                    onClick = { showCameraRecorder = true },
                    border = BorderStroke(1.dp, Gold500.copy(alpha = 0.5f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Gold400),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Default.Videocam, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Retake", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            } else if (onOpenMediaStudioV2 != null) {
                OutlinedButton(
                    onClick = onOpenMediaStudioV2,
                    border = BorderStroke(1.dp, Gold500.copy(alpha = 0.5f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Gold400),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("open_media_studio_v2_button")
                ) {
                    Text("Media Studio V2", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (selectedVideoUri == null) {
                StudioPickerHub(
                    savedClips = savedClips,
                    activeTaskStatus = activeTaskStatus,
                    onRecordClick = { showCameraRecorder = true },
                    onGooglePhotosClick = photoPicker.launchGooglePhotos,
                    onDeviceGalleryClick = photoPicker.launchDeviceGallery,
                    onAllMediaClick = filePicker.launchSystemMedia,
                    onBrowseFoldersClick = filePicker.launchFolderBrowser,
                    onSystemPhotoPickerClick = photoPicker.launchSystemPhotoPicker,
                    onClipSelected = onVideoSelected,
                    onCancelTask = { taskId -> MediaPublishManager.cancel(taskId) },
                    onRetryTask = { taskId -> MediaPublishManager.retry(context, taskId) }
                )
            } else {
                // Live 9:16 video preview canvas
                Box(
                    modifier = Modifier
                        .height(320.dp)
                        .aspectRatio(9f / 16f)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Slate900)
                        .border(1.dp, Slate700, RoundedCornerShape(18.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    ShortVideoPlayer(
                        videoUrl = selectedVideoUri.toString(),
                        isPlaying = true,
                        posterBitmap = selectedCoverBitmap,
                        sourceWidthPx = resolvedInfo?.widthPx ?: 0,
                        sourceHeightPx = resolvedInfo?.heightPx ?: 0,
                        isMuted = isPreviewMuted,
                        volume = (audioVolume / 100f).coerceIn(0f, 1f),
                        trimStartMs = trimStartMs,
                        trimEndMs = trimEndMs,
                        textOverlay = textOverlay,
                        repeatVideo = true,
                        useTextureView = true,
                        showProgressBar = true,
                        modifier = Modifier.fillMaxSize()
                    )

                    if (isExtractingMedia) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .background(Color.Black.copy(alpha = 0.65f), RoundedCornerShape(12.dp))
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text("Analyzing media...", color = Gold400, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    Row(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        IconButton(
                            onClick = photoPicker.launchSystemPhotoPicker,
                            modifier = Modifier
                                .size(36.dp)
                                .background(Color.Black.copy(alpha = 0.6f), CircleShape)
                        ) {
                            Icon(Icons.Default.SwapHoriz, contentDescription = "Swap clip", tint = Gold400, modifier = Modifier.size(18.dp))
                        }
                        IconButton(
                            onClick = { isPreviewMuted = !isPreviewMuted },
                            modifier = Modifier
                                .size(36.dp)
                                .background(Color.Black.copy(alpha = 0.6f), CircleShape)
                        ) {
                            Icon(
                                imageVector = if (isPreviewMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = if (isPreviewMuted) "Unmute" else "Mute",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = {
                                selectedVideoUri = null
                                resolvedInfo = null
                                timelineFrames = emptyList()
                                currentTaskId = null
                            },
                            modifier = Modifier
                                .size(36.dp)
                                .background(Color.Black.copy(alpha = 0.6f), CircleShape)
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Clear media", tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                    }

                    resolvedInfo?.let { info ->
                        val badge = buildList {
                            if (info.qualityLabel.isNotEmpty()) add(info.qualityLabel)
                            if (info.durationMs > 0L) add(String.format(Locale.US, "%.1fs", info.durationMs / 1000f))
                            val size = VideoStorageHelper.formatFileSize(info.fileSizeBytes)
                            if (size.isNotEmpty()) add(size)
                        }.joinToString(" • ")

                        if (badge.isNotEmpty()) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(start = 10.dp, bottom = 12.dp)
                                    .background(Color.Black.copy(alpha = 0.72f), RoundedCornerShape(8.dp))
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(badge, color = Slate50, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }

                if (resolvedInfo?.validationError != null) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = resolvedInfo?.validationError.orEmpty(),
                        color = Color(0xFFFCA5A5),
                        fontSize = 12.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF7F1D1D).copy(alpha = 0.6f))
                            .padding(12.dp)
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Studio Tool Tabs
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(StudioEditorTool.entries) { tool ->
                        val selected = activeTool == tool
                        Surface(
                            color = if (selected) Gold500 else Slate900,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, if (selected) Gold400 else Slate800),
                            modifier = Modifier
                                .clickable { activeTool = tool }
                                .testTag("studio_tool_${tool.name.lowercase(Locale.US)}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = tool.icon,
                                    contentDescription = null,
                                    tint = if (selected) Slate950 else Gold400,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = tool.label,
                                    color = if (selected) Slate950 else Slate200,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                when (activeTool) {
                    StudioEditorTool.TRIM -> {
                        VideoTrimmer(
                            durationMs = durationMs,
                            trimRange = trimRange,
                            onTrimRangeChange = { trimRange = it },
                            timelineFrames = timelineFrames,
                            trimStartMs = trimStartMs,
                            trimEndMs = trimEndMs
                        )
                    }
                    StudioEditorTool.COVER -> {
                        CoverImageSelector(
                            videoUri = selectedVideoUri!!,
                            durationMs = durationMs,
                            selectedFrameBitmap = selectedCoverBitmap,
                            customCoverUri = customCoverUri,
                            onFrameBitmapSelected = { selectedCoverBitmap = it },
                            onCustomCoverUriSelected = { customCoverUri = it }
                        )
                    }
                    StudioEditorTool.AUDIO_TEXT -> {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = Slate900),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text("Audio Volume (${audioVolume.toInt()}%)", color = Slate50, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                Slider(
                                    value = audioVolume,
                                    onValueChange = { audioVolume = it },
                                    valueRange = 0f..100f,
                                    colors = SliderDefaults.colors(
                                        thumbColor = Gold400,
                                        activeTrackColor = Gold500,
                                        inactiveTrackColor = Slate800
                                    )
                                )

                                Spacer(modifier = Modifier.height(6.dp))
                                Text("Audio Track Label", color = Slate300, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                Spacer(modifier = Modifier.height(6.dp))
                                OutlinedTextField(
                                    value = audioTrack,
                                    onValueChange = { audioTrack = it },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedContainerColor = Slate950,
                                        unfocusedContainerColor = Slate950,
                                        focusedBorderColor = Gold500,
                                        unfocusedBorderColor = Slate800,
                                        focusedTextColor = Slate50,
                                        unfocusedTextColor = Slate50
                                    ),
                                    shape = RoundedCornerShape(12.dp)
                                )

                                Spacer(modifier = Modifier.height(10.dp))
                                Text("Video Text Sticker", color = Slate300, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                Spacer(modifier = Modifier.height(6.dp))
                                OutlinedTextField(
                                    value = textOverlay,
                                    onValueChange = { textOverlay = it },
                                    placeholder = { Text("Overlay text on video", color = Slate500) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedContainerColor = Slate950,
                                        unfocusedContainerColor = Slate950,
                                        focusedBorderColor = Gold500,
                                        unfocusedBorderColor = Slate800,
                                        focusedTextColor = Slate50,
                                        unfocusedTextColor = Slate50
                                    ),
                                    shape = RoundedCornerShape(12.dp)
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(quickStickers) { sticker ->
                                        FilterChip(
                                            selected = textOverlay == sticker,
                                            onClick = { textOverlay = if (textOverlay == sticker) "" else sticker },
                                            label = { Text(sticker, fontSize = 11.sp) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                containerColor = Slate800,
                                                labelColor = Slate300,
                                                selectedContainerColor = Gold500,
                                                selectedLabelColor = Slate950
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }
                    StudioEditorTool.DETAILS -> {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = Slate900),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text("Caption & Hashtags", color = Slate50, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                Spacer(modifier = Modifier.height(8.dp))
                                OutlinedTextField(
                                    value = caption,
                                    onValueChange = { caption = it },
                                    placeholder = { Text("Describe your JapX short... #JapX", color = Slate500) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("caption_input"),
                                    minLines = 2,
                                    maxLines = 4,
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedContainerColor = Slate950,
                                        unfocusedContainerColor = Slate950,
                                        focusedBorderColor = Gold500,
                                        unfocusedBorderColor = Slate800,
                                        focusedTextColor = Slate50,
                                        unfocusedTextColor = Slate50
                                    ),
                                    shape = RoundedCornerShape(12.dp)
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(quickHashtags) { tag ->
                                        FilterChip(
                                            selected = caption.contains(tag, ignoreCase = true),
                                            onClick = {
                                                if (!caption.contains(tag, ignoreCase = true)) {
                                                    caption = if (caption.isBlank()) tag else "$caption $tag"
                                                }
                                            },
                                            label = { Text(tag, fontSize = 12.sp) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                containerColor = Slate800,
                                                labelColor = Slate300,
                                                selectedContainerColor = Gold600.copy(alpha = 0.25f),
                                                selectedLabelColor = Gold400
                                            )
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                Text("Category", color = Slate50, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                Spacer(modifier = Modifier.height(6.dp))
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(topics) { topic ->
                                        val selected = topic == selectedTopic
                                        FilterChip(
                                            selected = selected,
                                            onClick = { selectedTopic = topic },
                                            label = { Text(topic, fontSize = 12.sp, fontWeight = FontWeight.Medium) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                containerColor = Slate800,
                                                labelColor = Slate300,
                                                selectedContainerColor = Gold500,
                                                selectedLabelColor = Slate950
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                activeTaskStatus?.let { status ->
                    MediaProcessingStatusCard(
                        status = status,
                        onCancel = { MediaPublishManager.cancel(status.taskId) },
                        onRetry = { MediaPublishManager.retry(context, status.taskId) }
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { rightsAccepted = !rightsAccepted }
                        .padding(vertical = 6.dp)
                ) {
                    Checkbox(
                        checked = rightsAccepted,
                        onCheckedChange = { rightsAccepted = it },
                        colors = CheckboxDefaults.colors(checkedColor = Gold500, uncheckedColor = Slate500)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("I confirm rights for video & audio content", color = Slate300, fontSize = 13.sp)
                }

                Spacer(modifier = Modifier.height(8.dp))

                if (activeTaskStatus?.stage == UploadStage.PUBLISHED) {
                    val isDraftOnly = activeTaskStatus?.publishedVideo?.isLocalDraft == true
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = if (isDraftOnly) Gold600.copy(alpha = 0.16f) else Emerald600.copy(alpha = 0.16f)
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = if (isDraftOnly) Gold400 else Emerald400
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (isDraftOnly) {
                                        "Saved Offline Draft (Sign in via Media Studio to sync)"
                                    } else {
                                        "Video is live on JapX Cloud & Feed!"
                                    },
                                    color = Slate50,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        selectedVideoUri = null
                                        caption = ""
                                        textOverlay = ""
                                        currentTaskId = null
                                        MediaPublishManager.resetActiveState()
                                    },
                                    modifier = Modifier.weight(1f).height(48.dp),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text("New Video", color = Slate200)
                                }
                                if (onUploadComplete != null) {
                                    Button(
                                        onClick = onUploadComplete,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("watch_uploaded_video_button"),
                                        colors = ButtonDefaults.buttonColors(containerColor = Gold500, contentColor = Slate950),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Watch Now", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                } else {
                    val isBusy = activeTaskStatus?.stage?.isActive == true
                    Button(
                        onClick = {
                            val uri = selectedVideoUri ?: return@Button
                            val request = UploadRequest(
                                sourceUri = uri,
                                caption = caption.ifBlank { "New short video on #JapX #$selectedTopic" },
                                topic = selectedTopic,
                                audioTrack = audioTrack,
                                authorName = cloudSession?.authorLabel ?: "Offline Creator",
                                trimStartMs = trimStartMs,
                                trimEndMs = trimEndMs,
                                durationMs = durationMs,
                                volume = (audioVolume / 100f).coerceIn(0f, 1f),
                                textOverlay = textOverlay,
                                customCoverUri = customCoverUri,
                                customCoverBitmap = selectedCoverBitmap,
                                widthPx = resolvedInfo?.widthPx ?: 0,
                                heightPx = resolvedInfo?.heightPx ?: 0
                            )
                            val error = MediaPublishManager.validateBeforePublish(
                                request = request,
                                copyrightAccepted = rightsAccepted,
                                mediaValidationError = resolvedInfo?.validationError
                            )
                            if (error != null) {
                                Toast.makeText(context, error, Toast.LENGTH_LONG).show()
                            } else {
                                currentTaskId = MediaPublishManager.publish(context, request)
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("publish_video_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = Gold500, contentColor = Slate950),
                        shape = RoundedCornerShape(14.dp),
                        enabled = !isBusy && rightsAccepted && resolvedInfo?.validationError == null && !isExtractingMedia
                    ) {
                        Text(
                            text = if (isBusy) "Publishing to JapX..." else "Publish to JapX Feed",
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        )
                    }
                }
                Spacer(modifier = Modifier.height(28.dp))
            }
        }
    }
}

@Composable
private fun StudioPickerHub(
    savedClips: List<LocalClipInfo>,
    activeTaskStatus: com.japx.media.publishing.MediaProcessingStatus?,
    onRecordClick: () -> Unit,
    onGooglePhotosClick: () -> Unit,
    onDeviceGalleryClick: () -> Unit,
    onAllMediaClick: () -> Unit,
    onBrowseFoldersClick: () -> Unit,
    onSystemPhotoPickerClick: () -> Unit,
    onClipSelected: (Uri) -> Unit,
    onCancelTask: (String) -> Unit,
    onRetryTask: (String) -> Unit
) {
    Spacer(modifier = Modifier.height(8.dp))
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(
                Brush.verticalGradient(
                    listOf(Slate900, Color(0xFF141824))
                )
            )
            .border(1.dp, Gold500.copy(alpha = 0.5f), RoundedCornerShape(20.dp))
            .clickable(onClick = onRecordClick)
            .padding(vertical = 26.dp, horizontal = 22.dp)
            .testTag("record_video_button"),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(68.dp)
                    .clip(CircleShape)
                    .background(Gold500.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Videocam,
                    contentDescription = "Record HD video with JapX Studio camera",
                    modifier = Modifier.size(34.dp),
                    tint = Gold400
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "Record with JapX Studio",
                color = Slate50,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "GPU Color Pipeline • Live Filters • 1080p HD",
                color = Slate400,
                fontSize = 13.sp
            )
        }
    }

    Spacer(modifier = Modifier.height(14.dp))

    Button(
        onClick = onGooglePhotosClick,
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
            .testTag("pick_google_photos_button"),
        colors = ButtonDefaults.buttonColors(containerColor = Gold500, contentColor = Slate950),
        shape = RoundedCornerShape(14.dp)
    ) {
        Icon(Icons.Default.PhotoLibrary, contentDescription = null)
        Spacer(modifier = Modifier.width(8.dp))
        Text("Google Photos & Photo Picker", fontWeight = FontWeight.Bold, fontSize = 15.sp)
    }

    Spacer(modifier = Modifier.height(10.dp))

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        OutlinedButton(
            onClick = onDeviceGalleryClick,
            modifier = Modifier
                .weight(1f)
                .height(50.dp)
                .testTag("choose_gallery_files_button"),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, Gold500.copy(alpha = 0.5f)),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = Gold400),
            contentPadding = PaddingValues(horizontal = 10.dp)
        ) {
            Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Device Gallery", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
        }

        OutlinedButton(
            onClick = onAllMediaClick,
            modifier = Modifier
                .weight(1f)
                .height(50.dp)
                .testTag("pick_video_button"),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, Slate700),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = Slate200),
            contentPadding = PaddingValues(horizontal = 10.dp)
        ) {
            Text("All Device Media", fontWeight = FontWeight.Medium, fontSize = 13.sp)
        }
    }

    Spacer(modifier = Modifier.height(4.dp))

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        TextButton(
            onClick = onBrowseFoldersClick,
            modifier = Modifier.testTag("browse_device_videos_button")
        ) {
            Text("Browse Folders", color = Slate400, fontSize = 12.sp)
        }
        TextButton(onClick = onSystemPhotoPickerClick) {
            Text("System Photo Picker", color = Slate400, fontSize = 12.sp)
        }
    }

    if (activeTaskStatus != null && activeTaskStatus.stage != UploadStage.IDLE) {
        Spacer(modifier = Modifier.height(8.dp))
        MediaProcessingStatusCard(
            status = activeTaskStatus,
            onCancel = { onCancelTask(activeTaskStatus.taskId) },
            onRetry = { onRetryTask(activeTaskStatus.taskId) }
        )
    }

    if (savedClips.isNotEmpty()) {
        Spacer(modifier = Modifier.height(14.dp))
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "Recent Studio Clips (${savedClips.size})",
                color = Slate50,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(savedClips) { clip ->
                    Card(
                        onClick = { onClipSelected(clip.uri) },
                        colors = CardDefaults.cardColors(containerColor = Slate900),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, Slate700),
                        modifier = Modifier.width(152.dp)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null, tint = Gold400, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(clip.title, color = Slate50, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = VideoStorageHelper.formatFileSize(clip.sizeBytes).ifEmpty { "Ready" },
                                color = Slate400,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }
        }
    }
    Spacer(modifier = Modifier.height(24.dp))
}
