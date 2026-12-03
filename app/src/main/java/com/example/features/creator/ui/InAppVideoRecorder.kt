package com.example.features.creator.ui

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.ImageFormat
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureRequest
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.Settings
import android.util.Size
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2CameraControl
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.CaptureRequestOptions
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.Settings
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
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

enum class RecordingQualityPreset(val label: String, val bitrate: Int) {
    FHD_1080("1080p", 12_000_000),
    HD_720("720p", 8_000_000)
}

class HighQualityCaptureVideoContract : ActivityResultContract<Uri, Boolean>() {
    override fun createIntent(context: Context, input: Uri): Intent {
        return Intent(MediaStore.ACTION_VIDEO_CAPTURE).apply {
            putExtra(MediaStore.EXTRA_OUTPUT, input)
            putExtra(MediaStore.EXTRA_VIDEO_QUALITY, 1)
            putExtra(MediaStore.EXTRA_DURATION_LIMIT, 60)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        }
    }

    override fun parseResult(resultCode: Int, intent: Intent?): Boolean {
        return resultCode == Activity.RESULT_OK
    }
}

@SuppressLint("MissingPermission")
@OptIn(ExperimentalCamera2Interop::class)
@Composable
fun InAppVideoRecorder(
    onVideoRecorded: (Uri) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    cameraGeminiViewModel: CameraHardwareGeminiViewModel = viewModel()
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()
    val geminiUiState by cameraGeminiViewModel.uiState.collectAsStateWithLifecycle()

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    var hasAudioPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }
    var permissionRequestedOnce by remember { mutableStateOf(false) }

    val isEmulatorHardware = remember { isVirtualCameraEnvironment() }
    var useFitFraming by remember { mutableStateOf(false) }
    var userManuallyPickedFraming by remember { mutableStateOf(false) }
    var selectedPreset by remember { mutableStateOf(RecordingQualityPreset.FHD_1080) }
    var userManuallyPickedPreset by remember { mutableStateOf(false) }
    var tunedBitrateOverride by remember { mutableIntStateOf(0) }
    var useContinuousVideoAf by remember { mutableStateOf(true) }
    var geminiPlanApplied by remember { mutableStateOf(false) }
    var useFrontCamera by remember { mutableStateOf(false) }
    var isMicEnabled by remember { mutableStateOf(true) }
    var isTorchEnabled by remember { mutableStateOf(false) }
    var hasFlashUnit by remember { mutableStateOf(false) }
    var canSwitchCamera by remember { mutableStateOf(true) }
    var isCameraReady by remember { mutableStateOf(false) }
    var activeResolutionLabel by remember { mutableStateOf("1080p HD") }
    var isStabilizationActive by remember { mutableStateOf(false) }

    var currentZoomRatio by remember { mutableFloatStateOf(1f) }
    var minZoomRatio by remember { mutableFloatStateOf(1f) }
    var maxZoomRatio by remember { mutableFloatStateOf(1f) }
    var focusRingOffset by remember { mutableStateOf<Offset?>(null) }

    var cameraErrorMessage by remember { mutableStateOf<String?>(null) }
    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    var boundPreview by remember { mutableStateOf<Preview?>(null) }
    var boundImageAnalysis by remember { mutableStateOf<ImageAnalysis?>(null) }
    var cameraProviderRef by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    val activeEncoder = remember { AtomicReference<FallbackCameraVideoEncoder?>(null) }
    var activeRecordingFile by remember { mutableStateOf<File?>(null) }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    var isRecording by remember { mutableStateOf(false) }
    var isFinalizing by remember { mutableStateOf(false) }
    var recordedDurationMs by remember { mutableLongStateOf(0L) }
    var pendingSystemCameraUri by remember { mutableStateOf<Uri?>(null) }
    var pendingSystemCameraFile by remember { mutableStateOf<File?>(null) }
    var bindTrigger by remember { mutableIntStateOf(0) }
    var isPreviewAttached by remember { mutableStateOf(false) }

    val maxDurationMs = 60_000L

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        permissionRequestedOnce = true
        hasCameraPermission = result[Manifest.permission.CAMERA] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        hasAudioPermission = result[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    }

    val openAppSettings: () -> Unit = {
        runCatching {
            val intent = Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", context.packageName, null)
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.onFailure {
            Toast.makeText(context, "Unable to open App Settings", Toast.LENGTH_SHORT).show()
        }
    }

    val systemCameraLauncher = rememberLauncherForActivityResult(
        contract = HighQualityCaptureVideoContract()
    ) { success ->
        val file = pendingSystemCameraFile
        val uri = pendingSystemCameraUri
        if (success && file != null && file.exists() && file.length() > 0L) {
            coroutineScope.launch {
                VideoStorageHelper.saveVideoToDeviceGallery(context, file)
            }
            onVideoRecorded(Uri.fromFile(file))
        } else if (success && uri != null) {
            onVideoRecorded(uri)
        } else {
            Toast.makeText(context, "Camera recording cancelled", Toast.LENGTH_SHORT).show()
        }
    }

    val releaseBoundCamera: () -> Unit = {
        runCatching { boundImageAnalysis?.clearAnalyzer() }
        runCatching { boundPreview?.surfaceProvider = null }
        runCatching { cameraProviderRef?.unbindAll() }
        boundImageAnalysis = null
        boundPreview = null
        boundCamera = null
    }

    val launchSystemCameraFallback: () -> Unit = {
        releaseBoundCamera()
        runCatching {
            val (contentUri, file) = VideoStorageHelper.createTempCameraVideoUriAndFile(context)
            pendingSystemCameraUri = contentUri
            pendingSystemCameraFile = file
            systemCameraLauncher.launch(contentUri)
        }.onFailure {
            Toast.makeText(context, "No compatible camera app available", Toast.LENGTH_SHORT).show()
        }
    }

    // Re-check permissions immediately when returning from system dialog or Android App Settings
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasCameraPermission = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.CAMERA
                ) == PackageManager.PERMISSION_GRANTED
                hasAudioPermission = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission || !hasAudioPermission) {
            permissionLauncher.launch(
                arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
            )
        }
    }

    // Run Gemini hardware tuning alongside camera activation on every device
    LaunchedEffect(hasCameraPermission) {
        if (hasCameraPermission) {
            cameraGeminiViewModel.analyzeAndTuneDeviceCamera(context)
        }
    }

    LaunchedEffect(geminiUiState, boundCamera) {
        val success = geminiUiState as? GeminiCameraUiState.Success ?: return@LaunchedEffect
        if (!geminiPlanApplied && !isRecording) {
            geminiPlanApplied = true
            val plan = success.plan
            val targetPreset = if (plan.recommendedPreset == "720p") {
                RecordingQualityPreset.HD_720
            } else {
                RecordingQualityPreset.FHD_1080
            }
            if (!userManuallyPickedPreset && targetPreset != selectedPreset) {
                selectedPreset = targetPreset
            }
            tunedBitrateOverride = plan.targetBitrateMbps * 1_000_000
            val continuousAf = plan.focusMode == "continuous_video"
            useContinuousVideoAf = continuousAf
            // Update Camera2 AF option live without tearing down an active CameraCaptureSession
            boundCamera?.let { cam ->
                runCatching {
                    val options = CaptureRequestOptions.Builder()
                        .setCaptureRequestOption(
                            CaptureRequest.CONTROL_AF_MODE,
                            if (continuousAf) {
                                CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO
                            } else {
                                CaptureRequest.CONTROL_AF_MODE_AUTO
                            }
                        )
                        .build()
                    Camera2CameraControl.from(cam.cameraControl).setCaptureRequestOptions(options)
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            activeEncoder.getAndSet(null)?.cancel()
            releaseBoundCamera()
            runCatching { analysisExecutor.shutdown() }
        }
    }

    val previewView = remember(context, isEmulatorHardware) {
        PreviewView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            scaleType = if (useFitFraming) {
                PreviewView.ScaleType.FIT_CENTER
            } else {
                PreviewView.ScaleType.FILL_CENTER
            }
            // COMPATIBLE TextureView avoids SurfaceView virtual-camera stretch/punch-through quirks on emulators;
            // PERFORMANCE uses zero-copy SurfaceView on physical phones.
            implementationMode = if (isEmulatorHardware) {
                PreviewView.ImplementationMode.COMPATIBLE
            } else {
                PreviewView.ImplementationMode.PERFORMANCE
            }
            addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) {
                    isPreviewAttached = true
                }

                override fun onViewDetachedFromWindow(v: View) {
                    isPreviewAttached = false
                }
            })
        }
    }

    val triggerFocusAt: (Float, Float) -> Unit = { x, y ->
        val cam = boundCamera
        if (cam != null && previewView.width > 0 && previewView.height > 0) {
            val point = previewView.meteringPointFactory.createPoint(x, y)
            val action = FocusMeteringAction.Builder(
                point,
                FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE or FocusMeteringAction.FLAG_AWB
            )
                .setAutoCancelDuration(3, TimeUnit.SECONDS)
                .build()
            runCatching { cam.cameraControl.startFocusAndMetering(action) }
            focusRingOffset = Offset(x, y)
        }
    }

    LaunchedEffect(focusRingOffset) {
        if (focusRingOffset != null) {
            delay(950L)
            focusRingOffset = null
        }
    }

    LaunchedEffect(hasCameraPermission, isPreviewAttached, selectedPreset, useFrontCamera, bindTrigger) {
        if (!hasCameraPermission || !isPreviewAttached || isRecording) return@LaunchedEffect
        cameraErrorMessage = null
        isCameraReady = false
        val hadActiveSession = cameraProviderRef != null || boundCamera != null
        if (hadActiveSession) {
            // Detach repeating surfaces & allow Camera2 session close to complete before opening next lens
            releaseBoundCamera()
            delay(160L)
        }
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        cameraProviderFuture.addListener({
            try {
                val cameraProvider = cameraProviderFuture.get()
                cameraProviderRef = cameraProvider
                val hasBack = runCatching { cameraProvider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) }.getOrDefault(false)
                val hasFront = runCatching { cameraProvider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) }.getOrDefault(false)
                canSwitchCamera = hasBack && hasFront

                val targetSelector = when {
                    useFrontCamera && hasFront -> CameraSelector.DEFAULT_FRONT_CAMERA
                    !useFrontCamera && hasBack -> CameraSelector.DEFAULT_BACK_CAMERA
                    hasBack -> CameraSelector.DEFAULT_BACK_CAMERA
                    hasFront -> CameraSelector.DEFAULT_FRONT_CAMERA
                    else -> {
                        cameraErrorMessage = "No camera hardware detected on this device."
                        return@addListener
                    }
                }

                val targetCameraInfo = runCatching { cameraProvider.getCameraInfo(targetSelector) }.getOrNull()
                val supportsPreviewStab = !isEmulatorHardware && (targetCameraInfo?.let {
                    runCatching { Preview.getPreviewCapabilities(it).isStabilizationSupported }.getOrDefault(false)
                } ?: false)
                val geminiAllowsStab = (geminiUiState as? GeminiCameraUiState.Success)?.plan?.enableStabilization ?: true
                val enablePreviewStab = supportsPreviewStab && geminiAllowsStab

                val cameraManager = runCatching {
                    context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
                }.getOrNull()
                val cameraId = targetCameraInfo?.let { info ->
                    runCatching { Camera2CameraInfo.from(info).cameraId }.getOrNull()
                }
                val chars = if (cameraManager != null && cameraId != null) {
                    runCatching { cameraManager.getCameraCharacteristics(cameraId) }.getOrNull()
                } else {
                    null
                }
                val streamMap = chars?.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
                val previewSizes = streamMap?.getOutputSizes(SurfaceTexture::class.java)?.filterNotNull().orEmpty()
                val yuvSizes = streamMap?.getOutputSizes(ImageFormat.YUV_420_888)?.filterNotNull().orEmpty()

                val desiredShortSide = if (selectedPreset == RecordingQualityPreset.FHD_1080) 1080 else 720
                val desiredLongSide = if (selectedPreset == RecordingQualityPreset.FHD_1080) 1920 else 1280
                val chosenStream = pickBestCommonStreamSize(
                    previewSizes = previewSizes,
                    yuvSizes = yuvSizes,
                    targetLongSide = desiredLongSide,
                    targetShortSide = desiredShortSide
                )
                val targetSize = chosenStream ?: Size(desiredLongSide, desiredShortSide)
                val aspectStrategy = if (isWidescreen16By9(targetSize)) {
                    AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY
                } else {
                    AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY
                }
                val resolutionStrategy = ResolutionStrategy(
                    targetSize,
                    ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER
                )

                val previewResolutionSelector = ResolutionSelector.Builder()
                    .setAspectRatioStrategy(aspectStrategy)
                    .setResolutionStrategy(resolutionStrategy)
                    .build()
                val previewBuilder = Preview.Builder()
                    .setResolutionSelector(previewResolutionSelector)
                if (enablePreviewStab) {
                    previewBuilder.setPreviewStabilizationEnabled(true)
                }

                // Configure Camera2 AF/AE/AWB, crisp edge enhancement, noise reduction, and 30fps target range safely
                runCatching {
                    val extender = Camera2Interop.Extender(previewBuilder)
                    val afModes = chars?.get(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES) ?: IntArray(0)
                    val preferredAf = if (useContinuousVideoAf && CameraMetadata.CONTROL_AF_MODE_CONTINUOUS_VIDEO in afModes) {
                        CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO
                    } else if (CameraMetadata.CONTROL_AF_MODE_AUTO in afModes) {
                        CaptureRequest.CONTROL_AF_MODE_AUTO
                    } else {
                        null
                    }
                    if (preferredAf != null) {
                        extender.setCaptureRequestOption(CaptureRequest.CONTROL_AF_MODE, preferredAf)
                    }
                    extender.setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
                    extender.setCaptureRequestOption(CaptureRequest.CONTROL_AWB_MODE, CaptureRequest.CONTROL_AWB_MODE_AUTO)

                    val edgeModes = chars?.get(CameraCharacteristics.EDGE_AVAILABLE_EDGE_MODES) ?: IntArray(0)
                    if (CameraMetadata.EDGE_MODE_FAST in edgeModes) {
                        extender.setCaptureRequestOption(CaptureRequest.EDGE_MODE, CaptureRequest.EDGE_MODE_FAST)
                    }
                    val nrModes = chars?.get(CameraCharacteristics.NOISE_REDUCTION_AVAILABLE_NOISE_REDUCTION_MODES) ?: IntArray(0)
                    if (CameraMetadata.NOISE_REDUCTION_MODE_FAST in nrModes) {
                        extender.setCaptureRequestOption(
                            CaptureRequest.NOISE_REDUCTION_MODE,
                            CaptureRequest.NOISE_REDUCTION_MODE_FAST
                        )
                    }
                    val fpsRanges = chars?.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES).orEmpty()
                    val bestFps = fpsRanges
                        .filterNotNull()
                        .filter { it.upper >= 24 }
                        .maxByOrNull { (it.upper * 100) + it.lower }
                    if (bestFps != null) {
                        extender.setCaptureRequestOption(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, bestFps)
                    }
                }

                val preview = previewBuilder
                    .build()
                    .also { it.surfaceProvider = previewView.surfaceProvider }

                val analysisResolutionSelector = ResolutionSelector.Builder()
                    .setAspectRatioStrategy(aspectStrategy)
                    .setResolutionStrategy(resolutionStrategy)
                    .build()
                val imageAnalysis = ImageAnalysis.Builder()
                    .setResolutionSelector(analysisResolutionSelector)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_YUV_420_888)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                    .also { analysis ->
                        analysis.setAnalyzer(analysisExecutor) { imageProxy ->
                            val encoder = activeEncoder.get()
                            if (encoder != null) {
                                encoder.onFrame(imageProxy)
                            } else {
                                imageProxy.close()
                            }
                        }
                    }

                cameraProvider.unbindAll()
                val camera = cameraProvider.bindToLifecycle(
                    lifecycleOwner,
                    targetSelector,
                    preview,
                    imageAnalysis
                )

                val previewRes = preview.resolutionInfo?.resolution
                val analysisRes = imageAnalysis.resolutionInfo?.resolution
                // If 1080p YUV + Preview forced Preview down below 720p on dual-stream hardware, step down cleanly to 720p
                val previewShort = previewRes?.let { minOf(it.width, it.height) } ?: 0
                if (selectedPreset == RecordingQualityPreset.FHD_1080 &&
                    !userManuallyPickedPreset &&
                    previewShort in 1 until 720 &&
                    previewSizes.any { minOf(it.width, it.height) >= 720 } &&
                    yuvSizes.any { minOf(it.width, it.height) >= 720 }
                ) {
                    selectedPreset = RecordingQualityPreset.HD_720
                    return@addListener
                }

                boundPreview = preview
                boundImageAnalysis = imageAnalysis

                val displayRes = previewRes ?: analysisRes
                activeResolutionLabel = formatBoundResolutionLabel(displayRes, selectedPreset)

                // Avoid hyper-zooming/cropping low-res or 4:3 virtual emulator streams into giant blocks on 9:20 screens
                if (!userManuallyPickedFraming) {
                    val resShort = displayRes?.let { minOf(it.width, it.height) } ?: desiredShortSide
                    val resIs4By3 = displayRes != null && !isWidescreen16By9(displayRes)
                    useFitFraming = isEmulatorHardware || resShort < 720 || resIs4By3
                }
                previewView.scaleType = if (useFitFraming) {
                    PreviewView.ScaleType.FIT_CENTER
                } else {
                    PreviewView.ScaleType.FILL_CENTER
                }

                isStabilizationActive = enablePreviewStab
                boundCamera = camera
                hasFlashUnit = camera.cameraInfo.hasFlashUnit()
                if (!hasFlashUnit) {
                    isTorchEnabled = false
                }
                camera.cameraControl.enableTorch(isTorchEnabled && hasFlashUnit)

                val zoomState = camera.cameraInfo.zoomState.value
                minZoomRatio = zoomState?.minZoomRatio ?: 1f
                maxZoomRatio = zoomState?.maxZoomRatio ?: 1f
                currentZoomRatio = 1f.coerceIn(minZoomRatio, maxZoomRatio)
                camera.cameraControl.setZoomRatio(currentZoomRatio)

                isCameraReady = true

                // Perform immediate center focus lock so preview is sharp as soon as the lens turns on
                previewView.post {
                    if (previewView.width > 0 && previewView.height > 0) {
                        val centerPoint = previewView.meteringPointFactory.createPoint(
                            previewView.width / 2f,
                            previewView.height / 2f
                        )
                        val afAction = FocusMeteringAction.Builder(
                            centerPoint,
                            FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE or FocusMeteringAction.FLAG_AWB
                        )
                            .setAutoCancelDuration(3, TimeUnit.SECONDS)
                            .build()
                        runCatching { camera.cameraControl.startFocusAndMetering(afAction) }
                    }
                }
            } catch (e: Exception) {
                isCameraReady = false
                cameraErrorMessage = e.localizedMessage ?: "Unable to start camera preview"
            }
        }, ContextCompat.getMainExecutor(context))
    }

    LaunchedEffect(isTorchEnabled, boundCamera) {
        if (hasFlashUnit) {
            runCatching { boundCamera?.cameraControl?.enableTorch(isTorchEnabled) }
        }
    }

    val stopRecording: () -> Unit = {
        val encoder = activeEncoder.getAndSet(null)
        if (encoder != null) {
            isFinalizing = true
            val recordedFile = activeRecordingFile
            activeRecordingFile = null
            coroutineScope.launch {
                val success = withContext(Dispatchers.IO) {
                    encoder.stopAndFinalize()
                }
                isRecording = false
                isFinalizing = false
                if (success && recordedFile != null && recordedFile.exists() && recordedFile.length() > 0L) {
                    VideoStorageHelper.saveVideoToDeviceGallery(context, recordedFile)
                    onVideoRecorded(Uri.fromFile(recordedFile))
                } else {
                    recordedFile?.delete()
                    Toast.makeText(
                        context,
                        "Could not capture frames. Try System Camera App below.",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    val startOrStopRecording: () -> Unit = {
        if (isFinalizing) {
            // Wait for current clip finalization to finish
        } else if (isRecording && activeEncoder.get() != null) {
            stopRecording()
        } else if (!isCameraReady) {
            Toast.makeText(context, "Turning on camera...", Toast.LENGTH_SHORT).show()
            bindTrigger++
        } else {
            val outputFile = VideoStorageHelper.createTempCameraVideoFile(context)
            val effectiveBitrate = if (tunedBitrateOverride > 0) tunedBitrateOverride else selectedPreset.bitrate
            val encoder = FallbackCameraVideoEncoder(
                outputFile = outputFile,
                targetBitrate = effectiveBitrate,
                recordAudio = isMicEnabled && hasAudioPermission,
                maxDurationMs = maxDurationMs,
                onStatusMs = { elapsedMs ->
                    coroutineScope.launch(Dispatchers.Main.immediate) {
                        recordedDurationMs = elapsedMs
                    }
                },
                onMaxDurationReached = {
                    coroutineScope.launch(Dispatchers.Main.immediate) {
                        stopRecording()
                    }
                }
            )
            activeRecordingFile = outputFile
            recordedDurationMs = 0L
            isFinalizing = false
            isRecording = true
            activeEncoder.set(encoder)
        }
    }

    BackHandler {
        if (isFinalizing) {
            // Wait for clip finalization
        } else if (isRecording) {
            startOrStopRecording()
        } else {
            onClose()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        if (!hasCameraPermission) {
            val activity = remember(context) { context.findActivity() }
            val isPermanentlyDenied = permissionRequestedOnce && activity != null &&
                !ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.CAMERA)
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
                    modifier = Modifier.size(64.dp)
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "Allow Camera & Mic Access",
                    color = Slate50,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = if (isPermanentlyDenied) {
                        "Camera access was blocked in system permissions. Open App Settings to allow Camera so JapX & Gemini can activate your lens smoothly."
                    } else {
                        "Allow Camera and Microphone permissions so JapX can turn on your camera hardware with Gemini auto-tuning."
                    },
                    color = Slate400,
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(24.dp))
                Button(
                    onClick = {
                        if (isPermanentlyDenied) {
                            openAppSettings()
                        } else {
                            permissionLauncher.launch(
                                arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
                            )
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Gold500, contentColor = Slate950),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("grant_camera_permission_button")
                ) {
                    Icon(
                        imageVector = if (isPermanentlyDenied) Icons.Default.Settings else Icons.Default.Videocam,
                        contentDescription = null
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isPermanentlyDenied) "Open App Settings" else "Allow Camera Access",
                        fontWeight = FontWeight.Bold
                    )
                }
                if (!isPermanentlyDenied) {
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = openAppSettings,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, Gold500.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Icon(Icons.Default.Settings, contentDescription = null, tint = Gold400, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("App Settings", color = Gold400)
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedButton(
                    onClick = onClose,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, Slate700),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text("Back", color = Slate200)
                }
            }
            return@Box
        }

        if (cameraErrorMessage == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(boundCamera) {
                        detectTapGestures { offset ->
                            triggerFocusAt(offset.x, offset.y)
                        }
                    }
                    .pointerInput(boundCamera, minZoomRatio, maxZoomRatio) {
                        detectTransformGestures { _, _, zoom, _ ->
                            val cam = boundCamera ?: return@detectTransformGestures
                            val updated = (currentZoomRatio * zoom).coerceIn(minZoomRatio, maxZoomRatio)
                            if (updated != currentZoomRatio) {
                                currentZoomRatio = updated
                                runCatching { cam.cameraControl.setZoomRatio(updated) }
                            }
                        }
                    }
            ) {
                AndroidView(
                    factory = {
                        if (previewView.isAttachedToWindow) {
                            isPreviewAttached = true
                        }
                        previewView
                    },
                    update = { view ->
                        if (view.isAttachedToWindow && !isPreviewAttached) {
                            isPreviewAttached = true
                        }
                        val desiredScaleType = if (useFitFraming) {
                            PreviewView.ScaleType.FIT_CENTER
                        } else {
                            PreviewView.ScaleType.FILL_CENTER
                        }
                        if (view.scaleType != desiredScaleType) {
                            view.scaleType = desiredScaleType
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )

                // Animated tap-to-focus indicator reticle
                AnimatedVisibility(
                    visible = focusRingOffset != null,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    focusRingOffset?.let { pos ->
                        val focusRingScale by animateFloatAsState(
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
                                .scale(focusRingScale)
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

                if (!isCameraReady) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color.Black.copy(alpha = 0.65f))
                            .padding(horizontal = 24.dp, vertical = 18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        CircularProgressIndicator(color = Gold400, strokeWidth = 3.dp, modifier = Modifier.size(34.dp))
                        Spacer(modifier = Modifier.height(10.dp))
                        Text("Starting HD camera...", color = Slate50, fontSize = 13.sp, fontWeight = FontWeight.Medium)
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
                    text = cameraErrorMessage.orEmpty(),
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
                    Text("Retry Turning On Camera", fontWeight = FontWeight.Bold)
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
                    Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent))
                )
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            if (isRecording) {
                val progress = (recordedDurationMs.toFloat() / maxDurationMs.toFloat()).coerceIn(0f, 1f)
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp)),
                    color = Color(0xFFEF4444),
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
                    onClick = {
                        if (isRecording) {
                            startOrStopRecording()
                        } else {
                            onClose()
                        }
                    },
                    modifier = Modifier
                        .size(44.dp)
                        .background(Color.Black.copy(alpha = 0.45f), CircleShape)
                        .testTag("recorder_close_button")
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Close camera", tint = Color.White)
                }

                if (isRecording) {
                    val totalSeconds = (recordedDurationMs / 1000L).toInt()
                    val mins = totalSeconds / 60
                    val secs = totalSeconds % 60
                    Row(
                        modifier = Modifier
                            .background(Color(0xFFEF4444).copy(alpha = 0.9f), RoundedCornerShape(20.dp))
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
                        RecordingQualityPreset.entries.forEach { preset ->
                            val selected = selectedPreset == preset
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    userManuallyPickedPreset = true
                                    tunedBitrateOverride = 0
                                    selectedPreset = preset
                                },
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
                        if (!hasAudioPermission) {
                            permissionLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
                        } else if (!isRecording) {
                            isMicEnabled = !isMicEnabled
                        }
                    },
                    modifier = Modifier
                        .size(44.dp)
                        .background(Color.Black.copy(alpha = 0.45f), CircleShape)
                ) {
                    Icon(
                        imageVector = if (isMicEnabled && hasAudioPermission) Icons.Default.Mic else Icons.Default.MicOff,
                        contentDescription = if (isMicEnabled && hasAudioPermission) "Microphone on" else "Microphone off",
                        tint = if (isMicEnabled && hasAudioPermission) Gold400 else Slate400
                    )
                }
            }

            if (isCameraReady && !isRecording) {
                Spacer(modifier = Modifier.height(6.dp))
                val statusParts = buildList {
                    add(activeResolutionLabel)
                    add(if (useContinuousVideoAf) "Continuous AF" else "Auto AF")
                    if (isStabilizationActive) add("Stabilized")
                }
                Row(
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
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
                            .background(Color.Black.copy(alpha = 0.55f))
                            .border(
                                1.dp,
                                if (useFitFraming) Gold400.copy(alpha = 0.5f) else Color.White.copy(alpha = 0.25f),
                                RoundedCornerShape(12.dp)
                            )
                            .clickable {
                                userManuallyPickedFraming = true
                                useFitFraming = !useFitFraming
                            }
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                            .testTag("camera_framing_toggle")
                    ) {
                        Text(
                            text = if (useFitFraming) "Fit View" else "Full Crop",
                            color = if (useFitFraming) Gold400 else Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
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
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = "Gemini camera tuning",
                                tint = Gold400,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Gemini optimizing device camera...",
                                color = Slate200,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                    is GeminiCameraUiState.Success -> {
                        Row(
                            modifier = Modifier
                                .align(Alignment.CenterHorizontally)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color.Black.copy(alpha = 0.52f))
                                .border(1.dp, Gold500.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                                .clickable {
                                    geminiPlanApplied = false
                                    cameraGeminiViewModel.analyzeAndTuneDeviceCamera(context, forceRefresh = true)
                                }
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                                .testTag("gemini_camera_status_pill"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = "Gemini camera profile active",
                                tint = Gold400,
                                modifier = Modifier.size(13.dp)
                            )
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
                    is GeminiCameraUiState.Error -> {
                        Row(
                            modifier = Modifier
                                .align(Alignment.CenterHorizontally)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color.Black.copy(alpha = 0.55f))
                                .clickable {
                                    geminiPlanApplied = false
                                    cameraGeminiViewModel.analyzeAndTuneDeviceCamera(context, forceRefresh = true)
                                }
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                                .testTag("gemini_camera_retry_pill"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Retry Gemini camera tuning",
                                tint = Gold400,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Gemini: ${gState.message}",
                                color = Slate200,
                                fontSize = 11.sp,
                                maxLines = 1
                            )
                        }
                    }
                    GeminiCameraUiState.Idle -> Unit
                }
            }
        }

        // Bottom controls
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f)))
                )
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (!isRecording && isCameraReady && maxZoomRatio >= 1.5f) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf(1f, 2f).filter { it <= maxZoomRatio }.forEach { zoomTarget ->
                        val isActive = kotlin.math.abs(currentZoomRatio - zoomTarget) < 0.25f
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (isActive) Gold500 else Color.Black.copy(alpha = 0.55f))
                                .clickable {
                                    currentZoomRatio = zoomTarget
                                    runCatching { boundCamera?.cameraControl?.setZoomRatio(zoomTarget) }
                                }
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

            if (!isRecording) {
                Text(
                    text = if (isFinalizing) "Saving crisp HD clip..." else "Tap viewfinder to focus • Tap shutter to record",
                    color = Slate200,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
                Spacer(modifier = Modifier.height(14.dp))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { if (hasFlashUnit) isTorchEnabled = !isTorchEnabled },
                    enabled = hasFlashUnit,
                    modifier = Modifier
                        .size(52.dp)
                        .background(Color.Black.copy(alpha = 0.5f), CircleShape)
                ) {
                    Icon(
                        imageVector = if (isTorchEnabled) Icons.Default.FlashOn else Icons.Default.FlashOff,
                        contentDescription = "Toggle flash",
                        tint = if (isTorchEnabled) Gold400 else if (hasFlashUnit) Color.White else Slate700
                    )
                }

                val infiniteTransition = rememberInfiniteTransition(label = "record_pulse")
                val pulseScale by infiniteTransition.animateFloat(
                    initialValue = 1f,
                    targetValue = if (isRecording) 1.08f else 1f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(600),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "pulse"
                )
                val innerColor = Color(0xFFEF4444)

                Box(
                    modifier = Modifier
                        .size(82.dp)
                        .scale(pulseScale)
                        .clip(CircleShape)
                        .border(4.dp, Color.White, CircleShape)
                        .clickable(enabled = !isFinalizing) { startOrStopRecording() }
                        .padding(8.dp)
                        .semantics(mergeDescendants = true) {}
                        .testTag("camera_shutter_button"),
                    contentAlignment = Alignment.Center
                ) {
                    if (isRecording) {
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
                    onClick = { if (!isRecording && canSwitchCamera) useFrontCamera = !useFrontCamera },
                    enabled = !isRecording && canSwitchCamera,
                    modifier = Modifier
                        .size(52.dp)
                        .background(Color.Black.copy(alpha = 0.5f), CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Default.Cameraswitch,
                        contentDescription = "Switch camera",
                        tint = if (!isRecording && canSwitchCamera) Color.White else Slate700
                    )
                }
            }

            if (!isRecording) {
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

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun isVirtualCameraEnvironment(): Boolean {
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

private fun isWidescreen16By9(size: Size): Boolean {
    val longSide = maxOf(size.width, size.height).toFloat()
    val shortSide = minOf(size.width, size.height).coerceAtLeast(1).toFloat()
    return (longSide / shortSide) >= 1.55f
}

private fun pickBestCommonStreamSize(
    previewSizes: List<Size>,
    yuvSizes: List<Size>,
    targetLongSide: Int,
    targetShortSide: Int
): Size? {
    if (previewSizes.isEmpty() && yuvSizes.isEmpty()) return null
    val previewSet = previewSizes.map { maxOf(it.width, it.height) to minOf(it.width, it.height) }.toSet()
    val pool = if (yuvSizes.isNotEmpty() && previewSet.isNotEmpty()) {
        yuvSizes.filter { (maxOf(it.width, it.height) to minOf(it.width, it.height)) in previewSet }
            .ifEmpty { previewSizes }
    } else {
        previewSizes.ifEmpty { yuvSizes }
    }
    val bounded = pool.filter {
        maxOf(it.width, it.height) <= targetLongSide && minOf(it.width, it.height) <= targetShortSide
    }
    val candidates = bounded.ifEmpty { pool }
    return candidates.maxWithOrNull(
        compareBy<Size>(
            { if (minOf(it.width, it.height) >= 720) 1 else 0 },
            { if (isWidescreen16By9(it)) 1 else 0 },
            { it.width * it.height }
        )
    )
}

private fun formatBoundResolutionLabel(size: Size?, preset: RecordingQualityPreset): String {
    if (size == null) return "${preset.label} HD"
    val shortSide = minOf(size.width, size.height)
    val longSide = maxOf(size.width, size.height)
    return when {
        shortSide >= 1080 -> "1080p HD"
        shortSide >= 720 -> "720p HD"
        else -> "${longSide}×${shortSide}"
    }
}
