package com.example.features.livestream.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.ImageFormat
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureRequest
import android.hardware.display.DisplayManager
import android.media.MediaCodec
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.util.Size
import android.view.Surface
import android.view.TextureView
import android.view.ViewGroup
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.DisplayOrientedMeteringPointFactory
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionFilter
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.core.data.VideoStorageHelper
import com.example.ui.theme.Gold500
import com.example.ui.theme.Rose500
import com.example.ui.theme.Slate300
import com.example.ui.theme.Slate50
import com.example.ui.theme.Slate900
import com.example.ui.theme.Slate950
import com.japx.media.camera.CameraRecordingManager
import com.japx.media.camera.CameraShootingSettings
import com.japx.media.camera.StudioResolutionPreset
import com.japx.media.camera.StudioSharpnessMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Real CameraX Preview + GPU EGL14/MediaCodec broadcast pipeline for JapX Livestream Studio.
 *
 * Intentionally binds ONLY CameraX [Preview] (never CameraX VideoCapture<Recorder>) and encodes
 * H.264/AAC directly from the OpenGL OES stream into [MediaCodec] + [MediaMuxer].
 * This completely avoids `CapabilitiesByQuality: No supported EncoderProfiles` failures on
 * devices/emulators that omit CamcorderProfile metadata, while keeping live preview crisp.
 */
@OptIn(ExperimentalCamera2Interop::class)
@SuppressLint("MissingPermission")
@Composable
fun LivestreamCameraPreview(
    modifier: Modifier = Modifier,
    isLive: Boolean = false,
    isMuted: Boolean = false,
    showBuiltInControls: Boolean = true,
    onCameraReady: (Boolean) -> Unit = {},
    onRecordingStarted: () -> Unit = {},
    onRecordingFinalized: (Uri?, String?) -> Unit = { _, _ -> }
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()
    val mainExecutor = remember(context) { ContextCompat.getMainExecutor(context) }
    val surfaceExecutor = remember { Executors.newSingleThreadExecutor() }
    val recordingManager = remember { CameraRecordingManager() }

    var hasPermissions by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var permissionDenied by remember { mutableStateOf(false) }
    var cameraError by remember { mutableStateOf<String?>(null) }
    var useFrontCamera by remember { mutableStateOf(true) }
    var torchEnabled by remember { mutableStateOf(false) }
    var hasFlashUnit by remember { mutableStateOf(false) }
    var isTextureReady by remember { mutableStateOf(false) }
    var isCameraBound by remember { mutableStateOf(false) }
    var cameraProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    var boundPreview by remember { mutableStateOf<Preview?>(null) }
    var activeInputSurface by remember { mutableStateOf<Surface?>(null) }
    var activeRecordingFile by remember { mutableStateOf<File?>(null) }
    var isRecordingActive by remember { mutableStateOf(false) }
    var isFinalizingRecording by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val camGranted = result[Manifest.permission.CAMERA] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        val micGranted = result[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        hasPermissions = camGranted && micGranted
        permissionDenied = !hasPermissions
    }

    LaunchedEffect(Unit) {
        if (!hasPermissions) {
            permissionLauncher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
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
                    recordingManager.setPreviewTexture(surface, width, height)
                    isTextureReady = true
                }

                override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
                    recordingManager.resizePreview(width, height)
                    if (!isLive && !isRecordingActive) {
                        val rot = display?.rotation ?: Surface.ROTATION_0
                        boundPreview?.let { preview ->
                            if (preview.targetRotation != rot) preview.targetRotation = rot
                        }
                    }
                }

                override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
                    isTextureReady = false
                    recordingManager.setPreviewTexture(null, 0, 0)
                    return true
                }

                override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit
            }
        }
    }

    DisposableEffect(context) {
        recordingManager.updateSharpness(StudioSharpnessMode.CRISP)
        recordingManager.updateMirrorFrontRecording(false)
        recordingManager.setFirstFrameCallback {
            mainExecutor.execute {
                onCameraReady(true)
            }
        }
        val displayManager = context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
        val displayListener = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) = Unit
            override fun onDisplayRemoved(displayId: Int) = Unit
            override fun onDisplayChanged(displayId: Int) {
                if (!isLive && !isRecordingActive) {
                    val rot = textureView.display?.rotation ?: return
                    boundPreview?.let { preview ->
                        if (preview.targetRotation != rot) preview.targetRotation = rot
                    }
                }
            }
        }
        displayManager?.registerDisplayListener(displayListener, null)
        onDispose {
            displayManager?.unregisterDisplayListener(displayListener)
            runCatching { recordingManager.cancelRecording() }
            runCatching { boundPreview?.setSurfaceProvider(null) }
            runCatching { cameraProvider?.unbindAll() }
            recordingManager.releaseAll()
            runCatching { surfaceExecutor.shutdown() }
        }
    }

    DisposableEffect(hasPermissions, isTextureReady, useFrontCamera, lifecycleOwner) {
        if (!hasPermissions || !isTextureReady) {
            isCameraBound = false
            onCameraReady(false)
            onDispose { }
        } else {
            var active = true
            cameraError = null
            val future = ProcessCameraProvider.getInstance(context)
            future.addListener({
                if (!active) return@addListener
                try {
                    val provider = future.get()
                    cameraProvider = provider

                    val preferredSelector = if (useFrontCamera) {
                        CameraSelector.DEFAULT_FRONT_CAMERA
                    } else {
                        CameraSelector.DEFAULT_BACK_CAMERA
                    }
                    val actualFront: Boolean
                    val selector = when {
                        runCatching { provider.hasCamera(preferredSelector) }.getOrDefault(false) -> {
                            actualFront = useFrontCamera
                            preferredSelector
                        }
                        runCatching { provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) }.getOrDefault(false) -> {
                            actualFront = false
                            CameraSelector.DEFAULT_BACK_CAMERA
                        }
                        else -> {
                            actualFront = true
                            CameraSelector.DEFAULT_FRONT_CAMERA
                        }
                    }

                    val targetInfo = runCatching { provider.getCameraInfo(selector) }.getOrNull()
                    val cameraId = targetInfo?.let {
                        runCatching { Camera2CameraInfo.from(it).cameraId }.getOrNull()
                    }
                    val cameraManager = runCatching {
                        context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
                    }.getOrNull()
                    val chars = if (cameraManager != null && cameraId != null) {
                        runCatching { cameraManager.getCameraCharacteristics(cameraId) }.getOrNull()
                    } else {
                        null
                    }

                    val streamMap = chars?.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
                    val previewSizes = streamMap?.getOutputSizes(SurfaceTexture::class.java)?.filterNotNull().orEmpty()
                    val fallbackSizes = (
                        (streamMap?.getOutputSizes(MediaRecorder::class.java)?.filterNotNull().orEmpty()) +
                            (streamMap?.getOutputSizes(MediaCodec::class.java)?.filterNotNull().orEmpty()) +
                            (streamMap?.getOutputSizes(ImageFormat.YUV_420_888)?.filterNotNull().orEmpty())
                        ).distinct()
                    val primarySizes = previewSizes.ifEmpty { fallbackSizes }

                    val preset = StudioResolutionPreset.HD_720
                    val targetSize = CameraShootingSettings.rankSizesForPreset(primarySizes, preset).firstOrNull()
                        ?: Size(preset.longSide, preset.shortSide)
                    val isWidescreen = CameraShootingSettings.isWidescreenSize(targetSize)
                    val aspectStrategy = if (isWidescreen) {
                        AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY
                    } else {
                        AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY
                    }
                    val resolutionSelector = ResolutionSelector.Builder()
                        .setAspectRatioStrategy(aspectStrategy)
                        .setResolutionStrategy(ResolutionStrategy.HIGHEST_AVAILABLE_STRATEGY)
                        .setResolutionFilter(ResolutionFilter { supported, _ ->
                            CameraShootingSettings.rankSizesForPreset(supported, preset).toMutableList()
                        })
                        .build()

                    val displayRotation = textureView.display?.rotation ?: Surface.ROTATION_0
                    val targetRotation = if (displayRotation == Surface.ROTATION_0 || displayRotation == Surface.ROTATION_180) {
                        Surface.ROTATION_0
                    } else {
                        displayRotation
                    }
                    val previewBuilder = Preview.Builder()
                        .setResolutionSelector(resolutionSelector)
                        .setTargetRotation(targetRotation)

                    val isEmulator = isEmulatorDevice()
                    val stabSupported = !isEmulator && (targetInfo?.let {
                        runCatching { Preview.getPreviewCapabilities(it).isStabilizationSupported }.getOrDefault(false)
                    } ?: false)
                    if (stabSupported) {
                        previewBuilder.setPreviewStabilizationEnabled(true)
                    }

                    runCatching {
                        val extender = Camera2Interop.Extender(previewBuilder)
                        extender.setCaptureRequestOption(
                            CaptureRequest.CONTROL_CAPTURE_INTENT,
                            CaptureRequest.CONTROL_CAPTURE_INTENT_VIDEO_RECORD
                        )
                        val afModes = chars?.get(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES) ?: IntArray(0)
                        when {
                            CameraMetadata.CONTROL_AF_MODE_CONTINUOUS_VIDEO in afModes ->
                                extender.setCaptureRequestOption(
                                    CaptureRequest.CONTROL_AF_MODE,
                                    CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO
                                )
                            CameraMetadata.CONTROL_AF_MODE_AUTO in afModes ->
                                extender.setCaptureRequestOption(
                                    CaptureRequest.CONTROL_AF_MODE,
                                    CaptureRequest.CONTROL_AF_MODE_AUTO
                                )
                        }
                        extender.setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
                        extender.setCaptureRequestOption(CaptureRequest.CONTROL_AWB_MODE, CaptureRequest.CONTROL_AWB_MODE_AUTO)
                        val antibanding = chars?.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_ANTIBANDING_MODES) ?: IntArray(0)
                        if (CameraMetadata.CONTROL_AE_ANTIBANDING_MODE_AUTO in antibanding) {
                            extender.setCaptureRequestOption(
                                CaptureRequest.CONTROL_AE_ANTIBANDING_MODE,
                                CaptureRequest.CONTROL_AE_ANTIBANDING_MODE_AUTO
                            )
                        }
                        val edgeModes = chars?.get(CameraCharacteristics.EDGE_AVAILABLE_EDGE_MODES) ?: IntArray(0)
                        when {
                            CameraMetadata.EDGE_MODE_FAST in edgeModes ->
                                extender.setCaptureRequestOption(CaptureRequest.EDGE_MODE, CaptureRequest.EDGE_MODE_FAST)
                            CameraMetadata.EDGE_MODE_HIGH_QUALITY in edgeModes ->
                                extender.setCaptureRequestOption(CaptureRequest.EDGE_MODE, CaptureRequest.EDGE_MODE_HIGH_QUALITY)
                        }
                        val nrModes = chars?.get(CameraCharacteristics.NOISE_REDUCTION_AVAILABLE_NOISE_REDUCTION_MODES)
                            ?: IntArray(0)
                        when {
                            CameraMetadata.NOISE_REDUCTION_MODE_FAST in nrModes ->
                                extender.setCaptureRequestOption(
                                    CaptureRequest.NOISE_REDUCTION_MODE,
                                    CaptureRequest.NOISE_REDUCTION_MODE_FAST
                                )
                            CameraMetadata.NOISE_REDUCTION_MODE_HIGH_QUALITY in nrModes ->
                                extender.setCaptureRequestOption(
                                    CaptureRequest.NOISE_REDUCTION_MODE,
                                    CaptureRequest.NOISE_REDUCTION_MODE_HIGH_QUALITY
                                )
                        }
                        if (!isEmulator && !stabSupported) {
                            val videoStab = chars?.get(CameraCharacteristics.CONTROL_AVAILABLE_VIDEO_STABILIZATION_MODES)
                                ?: IntArray(0)
                            if (CameraMetadata.CONTROL_VIDEO_STABILIZATION_MODE_ON in videoStab) {
                                extender.setCaptureRequestOption(
                                    CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE,
                                    CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_ON
                                )
                            }
                        }
                        val bestFps = CameraShootingSettings.selectBestVideoFpsRange(
                            chars?.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES)
                        )
                        if (bestFps != null) {
                            extender.setCaptureRequestOption(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, bestFps)
                        }
                    }

                    val initialSensorRot = chars?.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 90
                    val displayDeg = when (targetRotation) {
                        Surface.ROTATION_90 -> 90
                        Surface.ROTATION_180 -> 180
                        Surface.ROTATION_270 -> 270
                        else -> 0
                    }
                    val initialRelativeRot = if (actualFront) {
                        (initialSensorRot + displayDeg) % 360
                    } else {
                        (initialSensorRot - displayDeg + 360) % 360
                    }
                    recordingManager.updateTransformInfo(
                        rotationDegrees = initialRelativeRot,
                        frontMirror = actualFront
                    )

                    val preview = previewBuilder.build()
                    preview.setSurfaceProvider(surfaceExecutor) { request ->
                        val res = request.resolution
                        request.setTransformationInfoListener(surfaceExecutor) { info ->
                            recordingManager.updateTransformInfo(
                                rotationDegrees = info.rotationDegrees,
                                frontMirror = actualFront
                            )
                        }
                        val inputSurface = recordingManager.createCameraInputSurface(res.width, res.height)
                        if (inputSurface != null) {
                            activeInputSurface = inputSurface
                            request.provideSurface(inputSurface, surfaceExecutor) {
                                if (activeInputSurface === inputSurface) {
                                    activeInputSurface = null
                                }
                                recordingManager.releaseCameraStream()
                            }
                        } else {
                            request.willNotProvideSurface()
                        }
                    }

                    provider.unbindAll()
                    val camera = provider.bindToLifecycle(lifecycleOwner, selector, preview)
                    boundPreview = preview
                    boundCamera = camera

                    val boundRes = preview.resolutionInfo?.resolution
                    val shortSide = boundRes?.let { minOf(it.width, it.height) } ?: preset.shortSide
                    val useFit = isEmulator && shortSide < 720
                    recordingManager.updateFraming(useFit)

                    hasFlashUnit = !actualFront && camera.cameraInfo.hasFlashUnit()
                    if (actualFront) torchEnabled = false
                    isCameraBound = true
                    onCameraReady(true)
                } catch (error: Exception) {
                    isCameraBound = false
                    onCameraReady(false)
                    cameraError = error.localizedMessage ?: "Unable to start the camera preview."
                }
            }, mainExecutor)

            onDispose {
                active = false
                isCameraBound = false
                runCatching { boundPreview?.setSurfaceProvider(null) }
                runCatching { cameraProvider?.unbindAll() }
                recordingManager.releaseCameraStream()
                boundPreview = null
                boundCamera = null
                onCameraReady(false)
            }
        }
    }

    LaunchedEffect(torchEnabled, hasFlashUnit, boundCamera) {
        if (hasFlashUnit) {
            runCatching { boundCamera?.cameraControl?.enableTorch(torchEnabled) }
        }
    }

    LaunchedEffect(isMuted) {
        recordingManager.setAudioMuted(isMuted)
    }

    LaunchedEffect(isLive, isCameraBound, hasPermissions) {
        if (isLive && isCameraBound && hasPermissions && !isRecordingActive && !isFinalizingRecording) {
            val file = VideoStorageHelper.createTempCameraVideoFile(context)
            val started = recordingManager.startRecording(
                outputFile = file,
                preset = StudioResolutionPreset.HD_720,
                bitrateOverride = StudioResolutionPreset.HD_720.bitrate,
                recordAudio = true,
                maxDurationMs = 3_600_000L,
                onDurationMs = {},
                onMaxDurationReached = {}
            )
            if (started) {
                activeRecordingFile = file
                isRecordingActive = true
                recordingManager.setAudioMuted(isMuted)
                onRecordingStarted()
            } else {
                runCatching { file.delete() }
                val err = "Unable to initialize hardware video encoder for broadcast."
                cameraError = err
                onRecordingFinalized(null, err)
            }
        } else if (!isLive && isRecordingActive && !isFinalizingRecording) {
            isFinalizingRecording = true
            val file = activeRecordingFile
            activeRecordingFile = null
            coroutineScope.launch {
                val ok = withContext(Dispatchers.IO) {
                    recordingManager.stopRecording()
                }
                isRecordingActive = false
                isFinalizingRecording = false
                if (ok && file != null && file.exists() && file.length() > 0L) {
                    val galleryUri = withContext(Dispatchers.IO) {
                        val creatorHandle = com.example.core.data.SocialProfileRepository.profileState.value.handle
                        val branded = com.japx.media.signature.JapXVideoSignature.prepareBrandedVideo(context, file, creatorHandle) ?: file
                        VideoStorageHelper.saveVideoToDeviceGallery(context, branded)
                    }
                    onRecordingFinalized(galleryUri ?: Uri.fromFile(file), null)
                } else {
                    runCatching { file?.delete() }
                    onRecordingFinalized(null, "Stream capture did not produce a valid replay file.")
                }
            }
        }
    }

    Box(
        modifier = modifier.background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        if (hasPermissions) {
            AndroidView(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(boundCamera) {
                        detectTapGestures { offset ->
                            val cam = boundCamera ?: return@detectTapGestures
                            val disp = textureView.display ?: return@detectTapGestures
                            if (textureView.width <= 0 || textureView.height <= 0) return@detectTapGestures
                            val factory = DisplayOrientedMeteringPointFactory(
                                disp,
                                cam.cameraInfo,
                                textureView.width.toFloat(),
                                textureView.height.toFloat()
                            )
                            val action = FocusMeteringAction.Builder(
                                factory.createPoint(offset.x, offset.y),
                                FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE or FocusMeteringAction.FLAG_AWB
                            )
                                .setAutoCancelDuration(3, TimeUnit.SECONDS)
                                .build()
                            runCatching { cam.cameraControl.startFocusAndMetering(action) }
                        }
                    },
                factory = { textureView }
            )

            if (showBuiltInControls) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (hasFlashUnit) {
                        IconButton(
                            onClick = { torchEnabled = !torchEnabled },
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(Slate950.copy(alpha = 0.65f))
                                .testTag("livestream_torch_button")
                        ) {
                            Icon(
                                imageVector = if (torchEnabled) Icons.Default.FlashOn else Icons.Default.FlashOff,
                                contentDescription = if (torchEnabled) "Disable torch" else "Enable torch",
                                tint = if (torchEnabled) Gold500 else Slate50
                            )
                        }
                    }
                    IconButton(
                        onClick = { if (!isLive && !isRecordingActive) useFrontCamera = !useFrontCamera },
                        enabled = !isLive && !isRecordingActive,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Slate950.copy(alpha = 0.65f))
                            .testTag("livestream_flip_camera_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Cameraswitch,
                            contentDescription = if (useFrontCamera) "Switch to rear camera" else "Switch to front camera",
                            tint = if (isLive || isRecordingActive) Slate300.copy(alpha = 0.4f) else Slate50
                        )
                    }
                }
            }

            if (cameraError != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(16.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Slate900.copy(alpha = 0.9f))
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = cameraError ?: "Camera error",
                        color = Rose500,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Default.VideocamOff,
                    contentDescription = null,
                    tint = Gold500,
                    modifier = Modifier.size(48.dp)
                )
                Spacer(modifier = Modifier.size(12.dp))
                Text(
                    text = if (permissionDenied) {
                        "Camera and microphone permissions are required to preview and go live."
                    } else {
                        "Requesting camera and microphone access…"
                    },
                    color = Color.White,
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center
                )
                if (permissionDenied) {
                    Spacer(modifier = Modifier.size(16.dp))
                    Button(
                        onClick = {
                            permissionDenied = false
                            permissionLauncher.launch(
                                arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
                            )
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Gold500,
                            contentColor = Slate950
                        ),
                        modifier = Modifier.testTag("livestream_grant_permissions_button")
                    ) {
                        Text("Grant permissions", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

private fun isEmulatorDevice(): Boolean {
    val fp = Build.FINGERPRINT.lowercase(Locale.US)
    val hw = Build.HARDWARE.lowercase(Locale.US)
    val model = Build.MODEL.lowercase(Locale.US)
    val product = Build.PRODUCT.lowercase(Locale.US)
    return hw.contains("ranchu") ||
        hw.contains("goldfish") ||
        fp.contains("generic") ||
        fp.contains("emulator") ||
        model.contains("emulator") ||
        model.contains("sdk_gphone") ||
        product.contains("sdk_gphone")
}
