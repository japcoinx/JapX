package com.japx.media.camera

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.SurfaceTexture
import android.hardware.display.DisplayManager
import android.net.Uri
import android.provider.MediaStore
import android.view.Surface
import android.view.TextureView
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.ai.CameraHardwareGeminiViewModel
import com.example.core.ai.GeminiCameraUiState
import com.example.core.data.VideoStorageHelper
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Gold400
import com.example.ui.theme.Gold500
import com.example.ui.theme.Slate200
import com.example.ui.theme.Slate400
import com.example.ui.theme.Slate50
import com.example.ui.theme.Slate700
import com.example.ui.theme.Slate950
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

class JapXSystemVideoCaptureContract : ActivityResultContract<Uri, Boolean>() {
    override fun createIntent(context: Context, input: Uri): Intent {
        return Intent(MediaStore.ACTION_VIDEO_CAPTURE).apply {
            putExtra(MediaStore.EXTRA_OUTPUT, input)
            putExtra(MediaStore.EXTRA_VIDEO_QUALITY, 1)
            putExtra(MediaStore.EXTRA_DURATION_LIMIT, 60)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        }
    }

    override fun parseResult(resultCode: Int, intent: Intent?): Boolean = resultCode == Activity.RESULT_OK
}

@Composable
fun CameraPreview(
    onVideoRecorded: (Uri) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    cameraController: JapXCameraController = viewModel(),
    cameraGeminiViewModel: CameraHardwareGeminiViewModel = viewModel()
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()

    val permState = CameraPermissionManager.rememberPermissionState(autoRequestOnLaunch = true)
    val camState by cameraController.uiState.collectAsStateWithLifecycle()
    val geminiUiState by cameraGeminiViewModel.uiState.collectAsStateWithLifecycle()

    var focusRingOffset by remember { mutableStateOf<Offset?>(null) }
    var bindTrigger by remember { mutableIntStateOf(0) }
    var isTextureReady by remember { mutableStateOf(false) }
    var showExposureControls by remember { mutableStateOf(false) }

    var pendingSystemUri by remember { mutableStateOf<Uri?>(null) }
    var pendingSystemFile by remember { mutableStateOf<File?>(null) }

    val systemCameraLauncher = rememberLauncherForActivityResult(
        contract = JapXSystemVideoCaptureContract()
    ) { success ->
        val file = pendingSystemFile
        val uri = pendingSystemUri
        if (success && file != null && file.exists() && file.length() > 0L) {
            coroutineScope.launch {
                val creatorHandle = com.example.core.data.SocialProfileRepository.profileState.value.handle
                val branded = com.japx.media.signature.JapXVideoSignature.prepareBrandedVideo(context, file, creatorHandle) ?: file
                VideoStorageHelper.saveVideoToDeviceGallery(context, branded)
            }
            onVideoRecorded(Uri.fromFile(file))
        } else if (success && uri != null) {
            onVideoRecorded(uri)
        } else {
            Toast.makeText(context, "System camera capture cancelled", Toast.LENGTH_SHORT).show()
        }
    }

    val launchSystemCameraFallback: () -> Unit = {
        cameraController.releaseCameraOnly()
        runCatching {
            val (contentUri, file) = VideoStorageHelper.createTempCameraVideoUriAndFile(context)
            pendingSystemUri = contentUri
            pendingSystemFile = file
            systemCameraLauncher.launch(contentUri)
        }.onFailure {
            Toast.makeText(context, "No compatible system camera app found", Toast.LENGTH_SHORT).show()
        }
    }

    val textureView = remember(context) {
        TextureView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
                    cameraController.recordingManager.setPreviewTexture(surface, width, height)
                    isTextureReady = true
                }

                override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
                    cameraController.recordingManager.resizePreview(width, height)
                    val rot = display?.rotation ?: Surface.ROTATION_0
                    cameraController.updateDisplayRotation(rot)
                }

                override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
                    isTextureReady = false
                    cameraController.recordingManager.setPreviewTexture(null, 0, 0)
                    return true
                }

                override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit
            }
        }
    }

    LaunchedEffect(permState.hasCameraPermission) {
        if (permState.hasCameraPermission) {
            cameraGeminiViewModel.analyzeAndTuneDeviceCamera(context)
        }
    }

    LaunchedEffect(geminiUiState) {
        val success = geminiUiState as? GeminiCameraUiState.Success ?: return@LaunchedEffect
        cameraController.applyGeminiTuning(success.plan)
    }

    LaunchedEffect(
        permState.hasCameraPermission,
        isTextureReady,
        camState.preset,
        camState.useFrontCamera,
        camState.selectedCameraId,
        bindTrigger
    ) {
        if (!permState.hasCameraPermission || !isTextureReady || camState.isRecording) return@LaunchedEffect
        cameraController.bindCamera(context, lifecycleOwner, textureView)
    }

    LaunchedEffect(camState.recordingDurationMs, camState.isRecording) {
        if (camState.isRecording && camState.recordingDurationMs >= camState.maxDurationMs) {
            cameraController.stopRecording(
                context = context,
                onSuccess = onVideoRecorded,
                onFailure = { msg -> Toast.makeText(context, msg, Toast.LENGTH_LONG).show() }
            )
        }
    }

    LaunchedEffect(focusRingOffset) {
        if (focusRingOffset != null) {
            delay(950L)
            focusRingOffset = null
        }
    }

    DisposableEffect(context) {
        val displayManager = context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
        val displayListener = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) = Unit
            override fun onDisplayRemoved(displayId: Int) = Unit
            override fun onDisplayChanged(displayId: Int) {
                val rot = textureView.display?.rotation ?: return
                cameraController.updateDisplayRotation(rot)
            }
        }
        displayManager?.registerDisplayListener(displayListener, null)
        onDispose {
            displayManager?.unregisterDisplayListener(displayListener)
            cameraController.releaseCameraOnly()
        }
    }

    val handleShutterClick: () -> Unit = {
        when {
            camState.isFinalizing -> Unit
            camState.isRecording -> {
                cameraController.stopRecording(
                    context = context,
                    onSuccess = onVideoRecorded,
                    onFailure = { msg -> Toast.makeText(context, msg, Toast.LENGTH_LONG).show() }
                )
            }
            !camState.isReady -> {
                Toast.makeText(context, "Activating JapX Studio camera...", Toast.LENGTH_SHORT).show()
                bindTrigger++
            }
            else -> {
                val started = cameraController.startRecording(context, permState.hasAudioPermission)
                if (!started) {
                    Toast.makeText(context, "Unable to start hardware encoder. Try System Camera.", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    BackHandler {
        when {
            camState.isFinalizing -> Unit
            camState.isRecording -> handleShutterClick()
            else -> onClose()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        if (!permState.hasCameraPermission) {
            CameraPermissionGate(
                permissionState = permState,
                onClose = onClose
            )
            return@Box
        }

        if (camState.errorMessage == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures { offset ->
                            cameraController.focusAt(textureView, offset.x, offset.y)
                            focusRingOffset = offset
                        }
                    }
                    .pointerInput(camState.minZoomRatio, camState.maxZoomRatio) {
                        detectTransformGestures { _, _, zoom, _ ->
                            cameraController.zoomBy(zoom)
                        }
                    }
            ) {
                AndroidView(
                    factory = { textureView },
                    modifier = Modifier.fillMaxSize()
                )

                AnimatedVisibility(
                    visible = focusRingOffset != null,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    focusRingOffset?.let { pos ->
                        val ringScale by animateFloatAsState(
                            targetValue = 1f,
                            animationSpec = tween(200),
                            label = "focus_ring"
                        )
                        Box(
                            modifier = Modifier
                                .offset {
                                    IntOffset(
                                        pos.x.toInt() - 32.dp.roundToPx(),
                                        pos.y.toInt() - 32.dp.roundToPx()
                                    )
                                }
                                .size(64.dp)
                                .scale(ringScale)
                                .border(2.dp, Gold400, CircleShape)
                                .padding(18.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.CenterFocusStrong,
                                contentDescription = "Focusing",
                                tint = Gold400,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                if (!camState.isReady) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color.Black.copy(alpha = 0.68f))
                            .padding(horizontal = 24.dp, vertical = 18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        CircularProgressIndicator(color = Gold400, strokeWidth = 3.dp, modifier = Modifier.size(34.dp))
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Initializing JapX Studio Camera...",
                            color = Slate50,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        } else {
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
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = "Camera Preview Unavailable",
                    color = Slate50,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = camState.errorMessage.orEmpty(),
                    color = Slate400,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(20.dp))
                Button(
                    onClick = { bindTrigger++ },
                    colors = ButtonDefaults.buttonColors(containerColor = Gold500, contentColor = Slate950),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(52.dp)
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Retry Studio Camera", fontWeight = FontWeight.Bold)
                }
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = launchSystemCameraFallback,
                    border = BorderStroke(1.dp, Gold500.copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(50.dp)
                ) {
                    Text("Open Device Camera App", color = Gold400, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Top controls bar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.78f), Color.Transparent))
                )
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            if (camState.isRecording) {
                val progress = (camState.recordingDurationMs.toFloat() / camState.maxDurationMs.toFloat()).coerceIn(0f, 1f)
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp)),
                    color = Color(0xFFFE2C55),
                    trackColor = Color.White.copy(alpha = 0.25f)
                )
                Spacer(modifier = Modifier.height(10.dp))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = { if (camState.isRecording) handleShutterClick() else onClose() },
                    modifier = Modifier
                        .size(44.dp)
                        .background(Color.Black.copy(alpha = 0.45f), CircleShape)
                        .testTag("recorder_close_button")
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Close studio camera", tint = Color.White)
                }

                if (camState.isRecording) {
                    val totalSeconds = (camState.recordingDurationMs / 1000L).toInt()
                    val mins = totalSeconds / 60
                    val secs = totalSeconds % 60
                    Row(
                        modifier = Modifier
                            .background(Color(0xFFFE2C55).copy(alpha = 0.92f), RoundedCornerShape(20.dp))
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(Color.White)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = String.format(Locale.US, "%02d:%02d / 01:00", mins, secs),
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StudioResolutionPreset.entries.forEach { preset ->
                            val selected = camState.preset == preset
                            FilterChip(
                                selected = selected,
                                onClick = { cameraController.selectPreset(preset) },
                                label = {
                                    Text(
                                        text = preset.label,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = Color.Black.copy(alpha = 0.45f),
                                    labelColor = Color.White,
                                    selectedContainerColor = Gold500,
                                    selectedLabelColor = Slate950
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = selected,
                                    borderColor = Color.White.copy(alpha = 0.25f)
                                )
                            )
                        }
                    }
                }

                IconButton(
                    onClick = {
                        if (!permState.hasAudioPermission) {
                            permState.requestAudioOnly()
                        } else {
                            cameraController.toggleMic()
                        }
                    },
                    modifier = Modifier
                        .size(44.dp)
                        .background(Color.Black.copy(alpha = 0.45f), CircleShape)
                ) {
                    Icon(
                        imageVector = if (camState.isMicEnabled && permState.hasAudioPermission) Icons.Default.Mic else Icons.Default.MicOff,
                        contentDescription = "Toggle mic",
                        tint = if (camState.isMicEnabled && permState.hasAudioPermission) Gold400 else Slate400
                    )
                }
            }

            if (camState.isReady && !camState.isRecording) {
                Spacer(modifier = Modifier.height(6.dp))
                val statusParts = buildList {
                    add(camState.activeResolutionLabel)
                    add(if (camState.useContinuousAf) "Continuous AF" else "Auto AF")
                    if (camState.isStabilizationActive) add("Stabilized")
                }
                Row(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .background(Color.Black.copy(alpha = 0.52f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = statusParts.joinToString(" • "),
                            color = Emerald400,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.Black.copy(alpha = 0.58f))
                            .border(
                                1.dp,
                                if (camState.sharpnessMode != StudioSharpnessMode.STANDARD) Gold400.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.25f),
                                RoundedCornerShape(12.dp)
                            )
                            .clickable { cameraController.cycleSharpness() }
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                            .testTag("camera_sharpness_toggle")
                    ) {
                        Text(
                            text = camState.sharpnessMode.label,
                            color = if (camState.sharpnessMode != StudioSharpnessMode.STANDARD) Gold400 else Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.Black.copy(alpha = 0.58f))
                            .border(
                                1.dp,
                                if (camState.useFitFraming) Gold400.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.25f),
                                RoundedCornerShape(12.dp)
                            )
                            .clickable { cameraController.toggleFraming() }
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                            .testTag("camera_framing_toggle")
                    ) {
                        Text(
                            text = if (camState.useFitFraming) "Fit View" else "Full Crop",
                            color = if (camState.useFitFraming) Gold400 else Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    if (camState.useFrontCamera) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color.Black.copy(alpha = 0.58f))
                                .border(
                                    1.dp,
                                    if (camState.mirrorFrontRecording) Gold400.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.25f),
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable { cameraController.toggleMirrorFrontRecording() }
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                                .testTag("camera_mirror_toggle")
                        ) {
                            Text(
                                text = if (camState.mirrorFrontRecording) "Mirror Save" else "Normal Save",
                                color = if (camState.mirrorFrontRecording) Gold400 else Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    if (camState.exposureMaxIndex > camState.exposureMinIndex) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color.Black.copy(alpha = 0.58f))
                                .border(
                                    1.dp,
                                    if (showExposureControls || camState.exposureIndex != 0) Gold400.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.25f),
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable { showExposureControls = !showExposureControls }
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                                .testTag("camera_exposure_toggle")
                        ) {
                            val evLabel = if (camState.exposureIndex == 0) "EV 0" else if (camState.exposureIndex > 0) "EV +${camState.exposureIndex}" else "EV ${camState.exposureIndex}"
                            Text(
                                text = evLabel,
                                color = if (showExposureControls || camState.exposureIndex != 0) Gold400 else Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                if (showExposureControls && camState.exposureMaxIndex > camState.exposureMinIndex) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.Black.copy(alpha = 0.65f))
                            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(14.dp))
                            .padding(horizontal = 12.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Exposure ${if (camState.exposureIndex > 0) "+${camState.exposureIndex}" else "${camState.exposureIndex}"}",
                            color = Gold400,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.width(86.dp)
                        )
                        Slider(
                            value = camState.exposureIndex.toFloat(),
                            onValueChange = { cameraController.setExposureIndex(kotlin.math.round(it).toInt()) },
                            valueRange = camState.exposureMinIndex.toFloat()..camState.exposureMaxIndex.toFloat(),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("camera_exposure_slider"),
                            colors = SliderDefaults.colors(
                                thumbColor = Gold400,
                                activeTrackColor = Gold500,
                                inactiveTrackColor = Color.White.copy(alpha = 0.25f)
                            )
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                when (val gState = geminiUiState) {
                    is GeminiCameraUiState.Loading -> {
                        Row(
                            modifier = Modifier
                                .align(Alignment.CenterHorizontally)
                                .background(Color.Black.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = Gold400, modifier = Modifier.size(13.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Gemini tuning GPU studio camera...", color = Slate200, fontSize = 11.sp)
                        }
                    }
                    is GeminiCameraUiState.Success -> {
                        Row(
                            modifier = Modifier
                                .align(Alignment.CenterHorizontally)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color.Black.copy(alpha = 0.52f))
                                .border(1.dp, Gold500.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                                .clickable { cameraGeminiViewModel.analyzeAndTuneDeviceCamera(context, forceRefresh = true) }
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                                .testTag("gemini_camera_status_pill"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = Gold400, modifier = Modifier.size(13.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Gemini: ${gState.plan.hardwareSummary}",
                                color = Gold400,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    }
                    else -> Unit
                }

                if (camState.activeSensorInfoLabel.isNotBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .background(Color.Black.copy(alpha = 0.56f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = camState.activeSensorInfoLabel,
                            color = Slate200,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                }

                if (camState.availableSensors.size > 1) {
                    Spacer(modifier = Modifier.height(6.dp))
                    LazyRow(
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(camState.availableSensors, key = { it.cameraId }) { sensor ->
                            val isSelected = camState.selectedCameraId == sensor.cameraId
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isSelected) Gold500 else Color.Black.copy(alpha = 0.58f))
                                    .border(
                                        1.dp,
                                        if (isSelected) Gold400 else Color.White.copy(alpha = 0.25f),
                                        RoundedCornerShape(10.dp)
                                    )
                                    .clickable { cameraController.selectSensor(sensor.cameraId) }
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                                    .testTag("sensor_chip_${sensor.cameraId}")
                            ) {
                                Text(
                                    text = sensor.shortChipLabel,
                                    color = if (isSelected) Slate950 else Color.White,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                if (camState.isEmulatorVirtualScene) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.Black.copy(alpha = 0.72f))
                            .border(1.dp, Gold400.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                            .clickable {
                                if (!camState.useFrontCamera && camState.canSwitchCamera) {
                                    cameraController.switchLens()
                                }
                            }
                            .padding(horizontal = 12.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = if (!camState.useFrontCamera && camState.canSwitchCamera) {
                                "Cloud emulator camera (green/brown VirtualScene) • Tap for Front sensor or export APK for physical lens"
                            } else {
                                "Cloud emulator virtual sensor active • Export APK for physical phone camera"
                            },
                            color = Gold400,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }

        // Bottom controls bar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.88f)))
                )
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (camState.isReady) {
                if (!camState.isRecording && camState.activeFilter != StudioFilterPreset.NATURAL) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.Black.copy(alpha = 0.58f))
                            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(14.dp))
                            .padding(horizontal = 12.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${camState.activeFilter.label} ${(camState.filterIntensity * 100).toInt()}%",
                            color = Gold400,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.width(106.dp)
                        )
                        Slider(
                            value = camState.filterIntensity,
                            onValueChange = { cameraController.setFilterIntensity(it) },
                            valueRange = 0f..1f,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("filter_intensity_slider"),
                            colors = SliderDefaults.colors(
                                thumbColor = Gold400,
                                activeTrackColor = Gold500,
                                inactiveTrackColor = Color.White.copy(alpha = 0.25f)
                            )
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(horizontal = 4.dp),
                    modifier = Modifier.testTag("studio_filter_carousel")
                ) {
                    items(StudioFilterPreset.entries) { filter ->
                        val isSelected = camState.activeFilter == filter
                        val swatchColor = when (filter) {
                            StudioFilterPreset.NATURAL -> Color(0xFFE2E8F0)
                            StudioFilterPreset.GRAYSCALE -> Color(0xFF94A3B8)
                            StudioFilterPreset.SEPIA -> Color(0xFFB48454)
                            StudioFilterPreset.HIGH_CONTRAST -> Color(0xFFFFFFFF)
                            StudioFilterPreset.VIVID -> Color(0xFF38BDF8)
                            StudioFilterPreset.GOLD -> Gold400
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (isSelected) Gold500 else Color.Black.copy(alpha = 0.58f))
                                .border(
                                    1.dp,
                                    if (isSelected) Gold400 else Color.White.copy(alpha = 0.22f),
                                    RoundedCornerShape(16.dp)
                                )
                                .clickable { cameraController.selectFilter(filter) }
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                                .testTag("filter_chip_${filter.name.lowercase(Locale.US)}")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(if (isSelected) Slate950 else swatchColor)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = filter.label,
                                color = if (isSelected) Slate950 else Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }

            if (!camState.isRecording && camState.isReady && camState.maxZoomRatio >= 1.5f) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf(1f, 2f).filter { it <= camState.maxZoomRatio }.forEach { zoomTarget ->
                        val isActive = kotlin.math.abs(camState.zoomRatio - zoomTarget) < 0.25f
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (isActive) Gold500 else Color.Black.copy(alpha = 0.55f))
                                .clickable { cameraController.setZoomRatio(zoomTarget) }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "${zoomTarget.toInt()}x",
                                color = if (isActive) Slate950 else Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }

            if (!camState.isRecording) {
                Text(
                    text = if (camState.isFinalizing) "Saving HD GPU recording..." else "Tap viewfinder to focus • Tap shutter to record",
                    color = Slate200,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
                Spacer(modifier = Modifier.height(12.dp))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { cameraController.toggleTorch() },
                    enabled = camState.hasFlashUnit,
                    modifier = Modifier
                        .size(52.dp)
                        .background(Color.Black.copy(alpha = 0.5f), CircleShape)
                ) {
                    Icon(
                        imageVector = if (camState.isTorchEnabled) Icons.Default.FlashOn else Icons.Default.FlashOff,
                        contentDescription = "Toggle flash",
                        tint = if (camState.isTorchEnabled) Gold400 else if (camState.hasFlashUnit) Color.White else Slate700
                    )
                }

                val infiniteTransition = rememberInfiniteTransition(label = "studio_record_pulse")
                val pulseScale by infiniteTransition.animateFloat(
                    initialValue = 1f,
                    targetValue = if (camState.isRecording) 1.08f else 1f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(600),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "pulse"
                )
                val innerColor = Color(0xFFFE2C55)

                Box(
                    modifier = Modifier
                        .size(82.dp)
                        .scale(pulseScale)
                        .clip(CircleShape)
                        .border(4.dp, Color.White, CircleShape)
                        .clickable(enabled = !camState.isFinalizing) { handleShutterClick() }
                        .padding(8.dp)
                        .semantics(mergeDescendants = true) {}
                        .testTag("camera_shutter_button"),
                    contentAlignment = Alignment.Center
                ) {
                    if (camState.isRecording) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(innerColor),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Stop,
                                contentDescription = "Stop recording",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                                .background(innerColor)
                        )
                    }
                }

                IconButton(
                    onClick = { cameraController.switchLens() },
                    enabled = !camState.isRecording && camState.canSwitchCamera,
                    modifier = Modifier
                        .size(52.dp)
                        .background(Color.Black.copy(alpha = 0.5f), CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Default.Cameraswitch,
                        contentDescription = "Switch camera",
                        tint = if (!camState.isRecording && camState.canSwitchCamera) Color.White else Slate700
                    )
                }
            }

            if (!camState.isRecording) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Open System Camera App",
                    color = Gold400,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clickable { launchSystemCameraFallback() }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }
    }
}
