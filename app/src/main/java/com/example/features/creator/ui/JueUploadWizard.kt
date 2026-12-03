package com.example.features.creator.ui

import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SwapHoriz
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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.data.VideoStorageHelper
import com.example.services.backend.SocialMediaEngine
import com.example.services.backend.UploadStatus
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
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun JueUploadWizard(
    modifier: Modifier = Modifier,
    initialVideoUri: Uri? = null,
    startInRecorder: Boolean = false,
    onBack: (() -> Unit)? = null,
    onUploadComplete: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var showInAppRecorder by remember(startInRecorder, initialVideoUri) {
        mutableStateOf(startInRecorder && initialVideoUri == null)
    }
    var selectedVideoUri by remember(initialVideoUri) { mutableStateOf<Uri?>(initialVideoUri) }
    var isExtractingMetadata by remember { mutableStateOf(false) }
    var videoDurationMs by remember { mutableLongStateOf(0L) }
    var videoFileSizeBytes by remember { mutableLongStateOf(0L) }
    var videoWidthPx by remember { mutableStateOf(0) }
    var videoHeightPx by remember { mutableStateOf(0) }
    var videoQualityLabel by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var savedClips by remember { mutableStateOf<List<com.example.core.data.LocalClipInfo>>(emptyList()) }
    var trimRange by remember { mutableStateOf(0f..100f) }
    var audioVolume by remember { mutableFloatStateOf(100f) }
    var isPreviewMuted by remember { mutableStateOf(false) }
    var textOverlay by remember { mutableStateOf("") }
    var caption by remember { mutableStateOf("") }
    var selectedTopic by remember { mutableStateOf("Crypto") }
    var audioTrack by remember { mutableStateOf("Original Sound - @japcoinx") }
    var musicCopyrightAccepted by remember { mutableStateOf(true) }
    var uploadJobId by remember { mutableStateOf<String?>(null) }

    val topics = remember { listOf("Crypto", "Tech", "Music", "Gaming", "Comedy", "Art", "Lifestyle") }
    val quickHashtags = remember { listOf("#JapX", "#Short", "#Crypto", "#Creator", "#Web3") }

    val engine = remember { SocialMediaEngine() }
    val jobs by engine.uploadJobs.collectAsState()
    val currentJob = jobs.find { it.jobId == uploadJobId }

    LaunchedEffect(selectedVideoUri, showInAppRecorder) {
        if (selectedVideoUri == null && !showInAppRecorder) {
            savedClips = VideoStorageHelper.listSavedLocalClips(context)
        }
    }

    val onVideoPicked: (Uri?) -> Unit = { uri ->
        if (uri != null) {
            VideoStorageHelper.takePersistableReadPermission(context, uri)
            selectedVideoUri = uri
            showInAppRecorder = false
            uploadJobId = null
            trimRange = 0f..100f
        }
    }

    val googlePhotosLauncher = rememberLauncherForActivityResult(
        contract = com.example.core.data.PickGooglePhotosContract("video/*"),
        onResult = onVideoPicked
    )

    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = onVideoPicked
    )

    val actionPickGalleryLauncher = rememberLauncherForActivityResult(
        contract = com.example.core.data.PickGalleryVideoContract(),
        onResult = onVideoPicked
    )

    val getContentVideoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
        onResult = onVideoPicked
    )

    val documentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = onVideoPicked
    )

    val launchGetContentPicker: () -> Unit = {
        try {
            getContentVideoLauncher.launch("video/*")
        } catch (_: Exception) {
            try {
                actionPickGalleryLauncher.launch(Unit)
            } catch (_: Exception) {
                runCatching { documentPickerLauncher.launch(arrayOf("video/*")) }
                    .onFailure { Toast.makeText(context, "Unable to open device video picker", Toast.LENGTH_SHORT).show() }
            }
        }
    }

    val launchGooglePhotosPicker: () -> Unit = {
        try {
            if (com.example.core.data.MediaAccessHelper.isGooglePhotosInstalled(context)) {
                googlePhotosLauncher.launch(Unit)
            } else if (ActivityResultContracts.PickVisualMedia.isPhotoPickerAvailable(context)) {
                videoPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                )
            } else {
                launchGetContentPicker()
            }
        } catch (_: Exception) {
            try {
                if (ActivityResultContracts.PickVisualMedia.isPhotoPickerAvailable(context)) {
                    videoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                    )
                } else {
                    launchGetContentPicker()
                }
            } catch (_: Exception) {
                launchGetContentPicker()
            }
        }
    }

    val launchGalleryAppPicker: () -> Unit = {
        try {
            actionPickGalleryLauncher.launch(Unit)
        } catch (_: Exception) {
            launchGetContentPicker()
        }
    }

    val launchDocumentPicker: () -> Unit = {
        try {
            documentPickerLauncher.launch(arrayOf("video/*"))
        } catch (_: Exception) {
            launchGetContentPicker()
        }
    }

    val launchGalleryPicker: () -> Unit = {
        try {
            if (ActivityResultContracts.PickVisualMedia.isPhotoPickerAvailable(context)) {
                videoPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                )
            } else {
                launchGetContentPicker()
            }
        } catch (_: Exception) {
            launchGetContentPicker()
        }
    }

    LaunchedEffect(selectedVideoUri) {
        val uri = selectedVideoUri
        if (uri != null) {
            isExtractingMetadata = true
            validationError = null
            val meta = VideoStorageHelper.extractVideoMetadata(context, uri)
            val mimeType = runCatching { context.contentResolver.getType(uri) }.getOrNull()
            val error = VideoStorageHelper.validateVideoSelection(
                meta = meta,
                mimeType = mimeType,
                fileName = uri.lastPathSegment
            )
            isExtractingMetadata = false
            validationError = error
            if (error != null) {
                Toast.makeText(context, error, Toast.LENGTH_LONG).show()
            }
            videoDurationMs = meta.durationMs
            videoFileSizeBytes = meta.fileSizeBytes
            videoWidthPx = meta.width
            videoHeightPx = meta.height
            videoQualityLabel = meta.qualityLabel
            previewBitmap = meta.previewBitmap
        } else {
            isExtractingMetadata = false
            validationError = null
            videoDurationMs = 0L
            videoFileSizeBytes = 0L
            videoWidthPx = 0
            videoHeightPx = 0
            videoQualityLabel = ""
            previewBitmap = null
        }
    }

    LaunchedEffect(currentJob?.status) {
        if (currentJob?.status == UploadStatus.COMPLETED) {
            Toast.makeText(context, "Short video published to JapX!", Toast.LENGTH_SHORT).show()
        } else if (currentJob?.status == UploadStatus.FAILED) {
            Toast.makeText(context, currentJob.errorMessage ?: "Upload failed", Toast.LENGTH_LONG).show()
        }
    }

    if (showInAppRecorder) {
        InAppVideoRecorder(
            onVideoRecorded = { recordedUri ->
                selectedVideoUri = recordedUri
                showInAppRecorder = false
                uploadJobId = null
                trimRange = 0f..100f
            },
            onClose = {
                showInAppRecorder = false
                if (startInRecorder && selectedVideoUri == null && onBack != null) {
                    onBack()
                }
            },
            modifier = modifier
        )
        return
    }

    val isFullRange = trimRange.start <= 0.5f && trimRange.endInclusive >= 99.5f
    val trimStartMs = if (!isFullRange && videoDurationMs > 0L) ((trimRange.start / 100f) * videoDurationMs).toLong() else 0L
    val trimEndMs = if (!isFullRange && videoDurationMs > 0L) ((trimRange.endInclusive / 100f) * videoDurationMs).toLong() else 0L

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Slate950)
            .statusBarsPadding()
            .imePadding()
    ) {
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
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(
                    text = "Upload Short Video",
                    color = Slate50,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold
                )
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
                Spacer(modifier = Modifier.height(12.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(Slate900)
                        .border(1.dp, Gold500.copy(alpha = 0.45f), RoundedCornerShape(20.dp))
                        .clickable { showInAppRecorder = true }
                        .padding(vertical = 28.dp, horizontal = 24.dp)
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
                                contentDescription = "Record HD video with camera",
                                modifier = Modifier.size(34.dp),
                                tint = Gold400
                            )
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "Record HD Short Video",
                            color = Slate50,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "1080p Full HD • Front & Back Camera • Crisp Audio",
                            color = Slate400,
                            fontSize = 13.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Button(
                    onClick = launchGooglePhotosPicker,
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
                        onClick = launchGalleryAppPicker,
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("choose_gallery_files_button"),
                        shape = RoundedCornerShape(14.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Gold500.copy(alpha = 0.5f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Gold400),
                        contentPadding = PaddingValues(horizontal = 10.dp)
                    ) {
                        Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Device Gallery", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    }

                    OutlinedButton(
                        onClick = launchGetContentPicker,
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("pick_video_button"),
                        shape = RoundedCornerShape(14.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Slate700),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Slate200),
                        contentPadding = PaddingValues(horizontal = 10.dp)
                    ) {
                        Text("All Device Media", fontWeight = FontWeight.Medium, fontSize = 13.sp)
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    androidx.compose.material3.TextButton(
                        onClick = launchDocumentPicker,
                        modifier = Modifier.testTag("browse_device_videos_button")
                    ) {
                        Text("Browse Folders", color = Slate400, fontSize = 12.sp)
                    }
                    androidx.compose.material3.TextButton(onClick = launchGalleryPicker) {
                        Text("System Photo Picker", color = Slate400, fontSize = 12.sp)
                    }
                }

                if (savedClips.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "Recent Clips & Recordings (${savedClips.size})",
                            color = Slate50,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(savedClips) { clip ->
                                Card(
                                    onClick = { onVideoPicked(clip.uri) },
                                    colors = CardDefaults.cardColors(containerColor = Slate900),
                                    shape = RoundedCornerShape(12.dp),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, Slate700),
                                    modifier = Modifier.width(148.dp)
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = Icons.Default.PlayArrow,
                                                contentDescription = null,
                                                tint = Gold400,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = clip.title,
                                                color = Slate50,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1
                                            )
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
            } else {
                VideoEditorComponent(
                    selectedVideoUri = selectedVideoUri,
                    previewBitmap = previewBitmap,
                    isLoadingPreview = isExtractingMetadata,
                    durationMs = videoDurationMs,
                    widthPx = videoWidthPx,
                    heightPx = videoHeightPx,
                    qualityLabel = videoQualityLabel,
                    fileSizeLabel = VideoStorageHelper.formatFileSize(videoFileSizeBytes),
                    isMuted = isPreviewMuted,
                    onToggleMute = { isPreviewMuted = !isPreviewMuted },
                    onChangeVideo = launchGetContentPicker,
                    onRemove = {
                        selectedVideoUri = null
                        previewBitmap = null
                        videoWidthPx = 0
                        videoHeightPx = 0
                        videoQualityLabel = ""
                        validationError = null
                        uploadJobId = null
                    },
                    trimRange = trimRange,
                    onTrimRangeChange = { trimRange = it },
                    trimStartMs = trimStartMs,
                    trimEndMs = trimEndMs,
                    audioVolume = audioVolume,
                    onAudioVolumeChange = { audioVolume = it },
                    textOverlay = textOverlay,
                    onTextOverlayChange = { textOverlay = it }
                )

                if (validationError != null) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF7F1D1D).copy(alpha = 0.65f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = validationError!!,
                            color = Color(0xFFFCA5A5),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Caption & Hashtags (TikTok-Clone style)
                Card(
                    colors = CardDefaults.cardColors(containerColor = Slate900),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Caption", color = Slate50, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = caption,
                            onValueChange = { caption = it },
                            placeholder = { Text("Describe your short video... #JapX", color = Slate500) },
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
                        Spacer(modifier = Modifier.height(10.dp))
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

                        Spacer(modifier = Modifier.height(14.dp))
                        Text("Category", color = Slate50, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(8.dp))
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

                        Spacer(modifier = Modifier.height(14.dp))
                        Text("Audio Track", color = Slate50, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(8.dp))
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
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                if (currentJob != null) {
                    val animatedProgress by animateFloatAsState(
                        targetValue = (currentJob.progress / 100f).coerceIn(0f, 1f),
                        label = "upload_progress"
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Slate900)
                            .padding(16.dp)
                    ) {
                        val statusLabel = currentJob.statusDetail.ifBlank {
                            when (currentJob.status) {
                                UploadStatus.UPLOADING -> "Saving gallery video..."
                                UploadStatus.PROCESSING -> "Generating thumbnail & publishing..."
                                UploadStatus.COMPLETED -> "Published!"
                                UploadStatus.FAILED -> "Upload failed"
                                UploadStatus.IDLE -> "Ready"
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(statusLabel, color = Slate50, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Text("${currentJob.progress.toInt()}%", color = Gold400, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { animatedProgress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            color = if (currentJob.status == UploadStatus.COMPLETED) Emerald400 else Gold500,
                            trackColor = Slate800
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { musicCopyrightAccepted = !musicCopyrightAccepted }
                        .padding(vertical = 8.dp)
                ) {
                    Checkbox(
                        checked = musicCopyrightAccepted,
                        onCheckedChange = { musicCopyrightAccepted = it },
                        colors = CheckboxDefaults.colors(checkedColor = Gold500, uncheckedColor = Slate500)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("I confirm rights for video & audio content", color = Slate300, fontSize = 13.sp)
                }

                Spacer(modifier = Modifier.height(8.dp))

                if (currentJob?.status == UploadStatus.COMPLETED) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Emerald600.copy(alpha = 0.15f)),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Emerald400)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Video is live in your Feed & Profile!", color = Slate50, fontWeight = FontWeight.Bold)
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        selectedVideoUri = null
                                        caption = ""
                                        textOverlay = ""
                                        uploadJobId = null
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
                    val isBusy = currentJob?.status == UploadStatus.UPLOADING || currentJob?.status == UploadStatus.PROCESSING
                    Button(
                        onClick = {
                            val uri = selectedVideoUri ?: return@Button
                            coroutineScope.launch {
                                uploadJobId = engine.uploadShortVideo(
                                    context = context,
                                    sourceUri = uri,
                                    caption = caption.ifBlank { "New short video on #JapX #$selectedTopic" },
                                    topic = selectedTopic,
                                    audioTrack = audioTrack,
                                    authorName = "@japcoinx",
                                    trimStartMs = trimStartMs,
                                    trimEndMs = trimEndMs,
                                    volume = (audioVolume / 100f).coerceIn(0f, 1f),
                                    textOverlay = textOverlay
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("publish_video_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = Gold500, contentColor = Slate950),
                        shape = RoundedCornerShape(14.dp),
                        enabled = !isBusy && musicCopyrightAccepted && validationError == null && !isExtractingMetadata
                    ) {
                        Text(
                            text = if (isBusy) "Publishing..." else "Post Short Video",
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        )
                    }
                }
                Spacer(modifier = Modifier.height(32.dp))
            }
        }
    }
}

@Composable
fun VideoEditorComponent(
    selectedVideoUri: Uri?,
    previewBitmap: Bitmap?,
    isLoadingPreview: Boolean = false,
    durationMs: Long,
    widthPx: Int = 0,
    heightPx: Int = 0,
    qualityLabel: String = "",
    fileSizeLabel: String,
    isMuted: Boolean,
    onToggleMute: () -> Unit,
    onChangeVideo: () -> Unit,
    onRemove: () -> Unit,
    trimRange: ClosedFloatingPointRange<Float>,
    onTrimRangeChange: (ClosedFloatingPointRange<Float>) -> Unit,
    trimStartMs: Long,
    trimEndMs: Long,
    audioVolume: Float,
    onAudioVolumeChange: (Float) -> Unit,
    textOverlay: String,
    onTextOverlayChange: (String) -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .height(340.dp)
                .aspectRatio(9f / 16f)
                .clip(RoundedCornerShape(18.dp))
                .background(Slate900)
                .border(1.dp, Slate700, RoundedCornerShape(18.dp)),
            contentAlignment = Alignment.Center
        ) {
            if (selectedVideoUri != null) {
                ShortVideoPlayer(
                    videoUrl = selectedVideoUri.toString(),
                    isPlaying = true,
                    posterBitmap = previewBitmap,
                    sourceWidthPx = widthPx,
                    sourceHeightPx = heightPx,
                    isMuted = isMuted,
                    volume = (audioVolume / 100f).coerceIn(0f, 1f),
                    trimStartMs = trimStartMs,
                    trimEndMs = trimEndMs,
                    textOverlay = textOverlay,
                    repeatVideo = true,
                    useTextureView = true,
                    showProgressBar = true,
                    modifier = Modifier.fillMaxSize()
                )
            }

            if (isLoadingPreview) {
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .background(Color.Black.copy(alpha = 0.65f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "Loading HD preview...",
                        color = Gold400,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(
                    onClick = onChangeVideo,
                    modifier = Modifier
                        .size(36.dp)
                        .background(Color.Black.copy(alpha = 0.6f), CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Default.SwapHoriz,
                        contentDescription = "Choose another video from gallery",
                        tint = Gold400,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = onToggleMute,
                    modifier = Modifier
                        .size(36.dp)
                        .background(Color.Black.copy(alpha = 0.6f), CircleShape)
                ) {
                    Icon(
                        imageVector = if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = if (isMuted) "Unmute preview" else "Mute preview",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = onRemove,
                    modifier = Modifier
                        .size(36.dp)
                        .background(Color.Black.copy(alpha = 0.6f), CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Remove video",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            if (qualityLabel.isNotEmpty() || durationMs > 0L || fileSizeLabel.isNotEmpty()) {
                val durationSec = durationMs / 1000f
                val badgeParts = buildList {
                    if (qualityLabel.isNotEmpty()) add(qualityLabel)
                    if (durationMs > 0L) add(String.format(Locale.US, "%.1fs", durationSec))
                    if (fileSizeLabel.isNotEmpty()) add(fileSizeLabel)
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 10.dp, bottom = 12.dp)
                        .background(Color.Black.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = badgeParts.joinToString(" • "),
                        color = Slate50,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Card(
            colors = CardDefaults.cardColors(containerColor = Slate900),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("Video Editor", color = Slate50, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(12.dp))

                val trimLabel = if (durationMs > 0L) {
                    val startSec = trimStartMs / 1000f
                    val endSec = trimEndMs / 1000f
                    String.format(Locale.US, "Trim Clip (%.1fs - %.1fs)", startSec, endSec)
                } else {
                    "Trim Clip (${trimRange.start.toInt()}% - ${trimRange.endInclusive.toInt()}%)"
                }
                Text(trimLabel, color = Slate300, fontSize = 13.sp)
                RangeSlider(
                    value = trimRange,
                    onValueChange = { newRange ->
                        if (newRange.endInclusive - newRange.start >= 5f) {
                            onTrimRangeChange(newRange)
                        }
                    },
                    valueRange = 0f..100f,
                    colors = SliderDefaults.colors(
                        thumbColor = Gold400,
                        activeTrackColor = Gold500,
                        inactiveTrackColor = Slate800
                    )
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text("Audio Volume (${audioVolume.toInt()}%)", color = Slate300, fontSize = 13.sp)
                Slider(
                    value = audioVolume,
                    onValueChange = onAudioVolumeChange,
                    valueRange = 0f..100f,
                    colors = SliderDefaults.colors(
                        thumbColor = Gold400,
                        activeTrackColor = Gold500,
                        inactiveTrackColor = Slate800
                    )
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text("Video Text Overlay", color = Slate300, fontSize = 13.sp)
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = textOverlay,
                    onValueChange = onTextOverlayChange,
                    placeholder = { Text("Add sticker/text on video", color = Slate500) },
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
            }
        }
    }
}
