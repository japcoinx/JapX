package com.japx.media.camera

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.ImageFormat
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureRequest
import android.media.MediaCodec
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.util.Size
import android.view.Surface
import android.view.TextureView
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2CameraControl
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.CaptureRequestOptions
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
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.ai.CameraTuningPlan
import com.example.core.data.VideoStorageHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

data class CameraSensorDescriptor(
    val cameraId: String,
    val lensFacing: Int,
    val facingLabel: String,
    val hardwareLevelLabel: String,
    val pixelArrayLabel: String,
    val opticsLabel: String,
    val isExternal: Boolean
) {
    val shortChipLabel: String
        get() = "$facingLabel #$cameraId"
}

data class JapXCameraUiState(
    val isReady: Boolean = false,
    val isRecording: Boolean = false,
    val isFinalizing: Boolean = false,
    val recordingDurationMs: Long = 0L,
    val maxDurationMs: Long = 60_000L,
    val preset: StudioResolutionPreset = StudioResolutionPreset.FHD_1080,
    val activeFilter: StudioFilterPreset = StudioFilterPreset.NATURAL,
    val filterIntensity: Float = 1.0f,
    val sharpnessMode: StudioSharpnessMode = StudioSharpnessMode.CRISP,
    val useFrontCamera: Boolean = false,
    val selectedCameraId: String? = null,
    val availableSensors: List<CameraSensorDescriptor> = emptyList(),
    val activeSensorInfoLabel: String = "",
    val useFitFraming: Boolean = false,
    val isMicEnabled: Boolean = true,
    val isTorchEnabled: Boolean = false,
    val hasFlashUnit: Boolean = false,
    val canSwitchCamera: Boolean = true,
    val useContinuousAf: Boolean = true,
    val isStabilizationActive: Boolean = false,
    val activeResolutionLabel: String = "1080p HD",
    val zoomRatio: Float = 1f,
    val minZoomRatio: Float = 1f,
    val maxZoomRatio: Float = 1f,
    val exposureIndex: Int = 0,
    val exposureMinIndex: Int = 0,
    val exposureMaxIndex: Int = 0,
    val mirrorFrontRecording: Boolean = false,
    val errorMessage: String? = null,
    val isEmulatorVirtualScene: Boolean = false,
    val tunedBitrateMbps: Int = 0
)

@OptIn(ExperimentalCamera2Interop::class)
class JapXCameraController : ViewModel() {

    private val _uiState = MutableStateFlow(
        JapXCameraUiState(isEmulatorVirtualScene = isEmulatorEnvironment())
    )
    val uiState: StateFlow<JapXCameraUiState> = _uiState.asStateFlow()

    val recordingManager = CameraRecordingManager()

    private val surfaceExecutor = Executors.newSingleThreadExecutor()
    private var cameraProviderRef: ProcessCameraProvider? = null
    private var boundCamera: Camera? = null
    private var boundPreview: Preview? = null
    private var activeRecordingFile: File? = null
    private var userPickedPreset = false
    private var userPickedFraming = false
    private var geminiApplied = false
    private var activeSurfaceProvided: Surface? = null

    init {
        recordingManager.setFirstFrameCallback {
            _uiState.update { it.copy(isReady = true) }
        }
    }

    fun applyGeminiTuning(plan: CameraTuningPlan) {
        if (geminiApplied || _uiState.value.isRecording) return
        geminiApplied = true
        val targetPreset = if (plan.recommendedPreset == "720p") {
            StudioResolutionPreset.HD_720
        } else {
            StudioResolutionPreset.FHD_1080
        }
        val continuousAf = plan.focusMode == "continuous_video"
        _uiState.update { state ->
            state.copy(
                // Do not disrupt an already-active camera session with a mid-preview rebind
                preset = if (!userPickedPreset && !state.isReady) targetPreset else state.preset,
                tunedBitrateMbps = plan.targetBitrateMbps,
                useContinuousAf = continuousAf
            )
        }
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

    fun selectPreset(preset: StudioResolutionPreset) {
        if (_uiState.value.isRecording) return
        userPickedPreset = true
        _uiState.update { it.copy(preset = preset, tunedBitrateMbps = 0) }
    }

    fun selectFilter(filter: StudioFilterPreset) {
        val currentIntensity = _uiState.value.filterIntensity
        recordingManager.updateFilter(filter, currentIntensity)
        _uiState.update { it.copy(activeFilter = filter) }
    }

    fun setFilterIntensity(intensity: Float) {
        val clamped = intensity.coerceIn(0f, 1f)
        recordingManager.updateFilterIntensity(clamped)
        _uiState.update { it.copy(filterIntensity = clamped) }
    }

    fun cycleSharpness() {
        val entries = StudioSharpnessMode.entries
        val next = entries[(_uiState.value.sharpnessMode.ordinal + 1) % entries.size]
        recordingManager.updateSharpness(next)
        _uiState.update { it.copy(sharpnessMode = next) }
    }

    fun toggleFraming() {
        userPickedFraming = true
        val nextFit = !_uiState.value.useFitFraming
        recordingManager.updateFraming(nextFit)
        _uiState.update { it.copy(useFitFraming = nextFit) }
    }

    fun switchLens() {
        val state = _uiState.value
        if (state.isRecording || !state.canSwitchCamera) return
        val sensors = state.availableSensors
        if (sensors.size > 1 && state.selectedCameraId != null) {
            val currentIdx = sensors.indexOfFirst { it.cameraId == state.selectedCameraId }
            val nextSensor = sensors[(currentIdx + 1).coerceAtLeast(0) % sensors.size]
            _uiState.update {
                it.copy(
                    selectedCameraId = nextSensor.cameraId,
                    useFrontCamera = nextSensor.lensFacing == CameraMetadata.LENS_FACING_FRONT,
                    isTorchEnabled = false
                )
            }
        } else {
            _uiState.update {
                it.copy(
                    selectedCameraId = null,
                    useFrontCamera = !it.useFrontCamera,
                    isTorchEnabled = false
                )
            }
        }
    }

    fun selectSensor(cameraId: String) {
        val state = _uiState.value
        if (state.isRecording || state.selectedCameraId == cameraId) return
        val match = state.availableSensors.firstOrNull { it.cameraId == cameraId } ?: return
        _uiState.update {
            it.copy(
                selectedCameraId = match.cameraId,
                useFrontCamera = match.lensFacing == CameraMetadata.LENS_FACING_FRONT,
                isTorchEnabled = false
            )
        }
    }

    fun toggleMic() {
        if (_uiState.value.isRecording) return
        _uiState.update { it.copy(isMicEnabled = !it.isMicEnabled) }
    }

    fun toggleTorch() {
        val state = _uiState.value
        if (!state.hasFlashUnit) return
        val next = !state.isTorchEnabled
        runCatching { boundCamera?.cameraControl?.enableTorch(next) }
        _uiState.update { it.copy(isTorchEnabled = next) }
    }

    fun setZoomRatio(ratio: Float) {
        val state = _uiState.value
        val clamped = ratio.coerceIn(state.minZoomRatio, state.maxZoomRatio)
        if (clamped != state.zoomRatio) {
            runCatching { boundCamera?.cameraControl?.setZoomRatio(clamped) }
            _uiState.update { it.copy(zoomRatio = clamped) }
        }
    }

    fun zoomBy(scaleFactor: Float) {
        val state = _uiState.value
        val next = (state.zoomRatio * scaleFactor).coerceIn(state.minZoomRatio, state.maxZoomRatio)
        if (next != state.zoomRatio) {
            runCatching { boundCamera?.cameraControl?.setZoomRatio(next) }
            _uiState.update { it.copy(zoomRatio = next) }
        }
    }

    fun setExposureIndex(index: Int) {
        val state = _uiState.value
        val clamped = index.coerceIn(state.exposureMinIndex, state.exposureMaxIndex)
        if (clamped != state.exposureIndex) {
            runCatching { boundCamera?.cameraControl?.setExposureCompensationIndex(clamped) }
            _uiState.update { it.copy(exposureIndex = clamped) }
        }
    }

    fun toggleMirrorFrontRecording() {
        if (_uiState.value.isRecording) return
        val next = !_uiState.value.mirrorFrontRecording
        recordingManager.updateMirrorFrontRecording(next)
        _uiState.update { it.copy(mirrorFrontRecording = next) }
    }

    fun updateDisplayRotation(rotation: Int) {
        val state = _uiState.value
        if (state.isRecording || state.isFinalizing) return
        boundPreview?.let { preview ->
            if (preview.targetRotation != rotation) {
                preview.targetRotation = rotation
            }
        }
    }

    fun focusAt(textureView: TextureView, x: Float, y: Float) {
        val cam = boundCamera ?: return
        val display = textureView.display ?: return
        if (textureView.width <= 0 || textureView.height <= 0) return
        val factory = DisplayOrientedMeteringPointFactory(
            display,
            cam.cameraInfo,
            textureView.width.toFloat(),
            textureView.height.toFloat()
        )
        val point = factory.createPoint(x, y)
        val action = FocusMeteringAction.Builder(
            point,
            FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE or FocusMeteringAction.FLAG_AWB
        )
            .setAutoCancelDuration(3, TimeUnit.SECONDS)
            .build()
        runCatching { cam.cameraControl.startFocusAndMetering(action) }
    }

    @SuppressLint("MissingPermission")
    suspend fun bindCamera(
        context: Context,
        lifecycleOwner: LifecycleOwner,
        textureView: TextureView
    ) {
        val hadActiveSession = cameraProviderRef != null || boundCamera != null
        _uiState.update { it.copy(isReady = false, errorMessage = null) }
        if (hadActiveSession) {
            releaseCameraOnly()
            delay(160L)
        }

        val currentState = _uiState.value
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        cameraProviderFuture.addListener({
            try {
                val cameraProvider = cameraProviderFuture.get()
                cameraProviderRef = cameraProvider
                val cameraManager = runCatching {
                    context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
                }.getOrNull()

                val sensors = discoverSensors(cameraProvider, cameraManager)
                val hasBack = sensors.any { it.lensFacing == CameraMetadata.LENS_FACING_BACK } ||
                    runCatching { cameraProvider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) }.getOrDefault(false)
                val hasFront = sensors.any { it.lensFacing == CameraMetadata.LENS_FACING_FRONT } ||
                    runCatching { cameraProvider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) }.getOrDefault(false)

                val chosenSensor = currentState.selectedCameraId?.let { targetId ->
                    sensors.firstOrNull { it.cameraId == targetId }
                } ?: when {
                    currentState.useFrontCamera ->
                        sensors.firstOrNull { it.lensFacing == CameraMetadata.LENS_FACING_FRONT }
                            ?: sensors.firstOrNull()
                    else ->
                        sensors.firstOrNull { it.isExternal }
                            ?: sensors.firstOrNull { it.lensFacing == CameraMetadata.LENS_FACING_BACK }
                            ?: sensors.firstOrNull()
                }

                val useFront = chosenSensor?.lensFacing == CameraMetadata.LENS_FACING_FRONT ||
                    (chosenSensor == null && currentState.useFrontCamera && hasFront)

                val selector = when {
                    chosenSensor != null -> CameraSelector.Builder()
                        .addCameraFilter { infos ->
                            val filtered = infos.filter { info ->
                                runCatching { Camera2CameraInfo.from(info).cameraId == chosenSensor.cameraId }
                                    .getOrDefault(false)
                            }
                            filtered.ifEmpty { infos }
                        }
                        .build()
                    useFront && hasFront -> CameraSelector.DEFAULT_FRONT_CAMERA
                    hasBack -> CameraSelector.DEFAULT_BACK_CAMERA
                    hasFront -> CameraSelector.DEFAULT_FRONT_CAMERA
                    else -> {
                        _uiState.update {
                            it.copy(errorMessage = "No camera hardware detected on this device.")
                        }
                        return@addListener
                    }
                }

                val targetCameraInfo = runCatching { cameraProvider.getCameraInfo(selector) }.getOrNull()
                val isEmulator = currentState.isEmulatorVirtualScene
                val supportsStab = !isEmulator && (targetCameraInfo?.let {
                    runCatching { Preview.getPreviewCapabilities(it).isStabilizationSupported }.getOrDefault(false)
                } ?: false)

                val cameraId = chosenSensor?.cameraId ?: targetCameraInfo?.let { info ->
                    runCatching { Camera2CameraInfo.from(info).cameraId }.getOrNull()
                }
                val chars = if (cameraManager != null && cameraId != null) {
                    runCatching { cameraManager.getCameraCharacteristics(cameraId) }.getOrNull()
                } else {
                    null
                }
                val streamMap = chars?.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
                val previewSizes = streamMap?.getOutputSizes(SurfaceTexture::class.java)?.filterNotNull().orEmpty()
                val mediaSizes = streamMap?.getOutputSizes(MediaRecorder::class.java)?.filterNotNull().orEmpty()
                val codecSizes = streamMap?.getOutputSizes(MediaCodec::class.java)?.filterNotNull().orEmpty()
                val yuvSizes = streamMap?.getOutputSizes(ImageFormat.YUV_420_888)?.filterNotNull().orEmpty()
                val primarySizes = previewSizes.ifEmpty { (mediaSizes + codecSizes + yuvSizes).distinct() }
                val targetSize = pickSharpPreviewSize(
                    previewSizes = primarySizes,
                    preset = currentState.preset
                ) ?: Size(currentState.preset.longSide, currentState.preset.shortSide)

                val aspectStrategy = if (isWidescreenRatio(targetSize)) {
                    AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY
                } else {
                    AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY
                }
                val resolutionFilter = ResolutionFilter { supportedSizes, _ ->
                    rankSizesForPreset(supportedSizes, currentState.preset).toMutableList()
                }
                val previewSelector = ResolutionSelector.Builder()
                    .setAspectRatioStrategy(aspectStrategy)
                    .setResolutionStrategy(ResolutionStrategy.HIGHEST_AVAILABLE_STRATEGY)
                    .setResolutionFilter(resolutionFilter)
                    .build()

                val displayRotation = textureView.display?.rotation ?: Surface.ROTATION_0
                val targetRotation = if (displayRotation == Surface.ROTATION_0 || displayRotation == Surface.ROTATION_180) {
                    Surface.ROTATION_0
                } else {
                    displayRotation
                }
                val previewBuilder = Preview.Builder()
                    .setResolutionSelector(previewSelector)
                    .setTargetRotation(targetRotation)
                if (supportsStab) {
                    previewBuilder.setPreviewStabilizationEnabled(true)
                }

                var selectedFpsUpper = 30
                runCatching {
                    val extender = Camera2Interop.Extender(previewBuilder)
                    extender.setCaptureRequestOption(
                        CaptureRequest.CONTROL_CAPTURE_INTENT,
                        CaptureRequest.CONTROL_CAPTURE_INTENT_VIDEO_RECORD
                    )
                    val afModes = chars?.get(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES) ?: IntArray(0)
                    val preferredAf = if (currentState.useContinuousAf &&
                        CameraMetadata.CONTROL_AF_MODE_CONTINUOUS_VIDEO in afModes
                    ) {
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

                    val antibandingModes = chars?.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_ANTIBANDING_MODES) ?: IntArray(0)
                    if (CameraMetadata.CONTROL_AE_ANTIBANDING_MODE_AUTO in antibandingModes) {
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

                    // Prefer FAST denoising so 30fps video shooting stays clean without stalling frame cadence
                    val nrModes = chars?.get(CameraCharacteristics.NOISE_REDUCTION_AVAILABLE_NOISE_REDUCTION_MODES) ?: IntArray(0)
                    when {
                        CameraMetadata.NOISE_REDUCTION_MODE_FAST in nrModes ->
                            extender.setCaptureRequestOption(CaptureRequest.NOISE_REDUCTION_MODE, CaptureRequest.NOISE_REDUCTION_MODE_FAST)
                        CameraMetadata.NOISE_REDUCTION_MODE_HIGH_QUALITY in nrModes ->
                            extender.setCaptureRequestOption(CaptureRequest.NOISE_REDUCTION_MODE, CaptureRequest.NOISE_REDUCTION_MODE_HIGH_QUALITY)
                        CameraMetadata.NOISE_REDUCTION_MODE_MINIMAL in nrModes ->
                            extender.setCaptureRequestOption(CaptureRequest.NOISE_REDUCTION_MODE, CaptureRequest.NOISE_REDUCTION_MODE_MINIMAL)
                    }

                    val shadingModes = chars?.get(CameraCharacteristics.SHADING_AVAILABLE_MODES) ?: IntArray(0)
                    if (CameraMetadata.SHADING_MODE_FAST in shadingModes) {
                        extender.setCaptureRequestOption(CaptureRequest.SHADING_MODE, CaptureRequest.SHADING_MODE_FAST)
                    } else if (CameraMetadata.SHADING_MODE_HIGH_QUALITY in shadingModes) {
                        extender.setCaptureRequestOption(CaptureRequest.SHADING_MODE, CaptureRequest.SHADING_MODE_HIGH_QUALITY)
                    }

                    val tonemapModes = chars?.get(CameraCharacteristics.TONEMAP_AVAILABLE_TONE_MAP_MODES) ?: IntArray(0)
                    if (CameraMetadata.TONEMAP_MODE_FAST in tonemapModes) {
                        extender.setCaptureRequestOption(CaptureRequest.TONEMAP_MODE, CaptureRequest.TONEMAP_MODE_FAST)
                    } else if (CameraMetadata.TONEMAP_MODE_HIGH_QUALITY in tonemapModes) {
                        extender.setCaptureRequestOption(CaptureRequest.TONEMAP_MODE, CaptureRequest.TONEMAP_MODE_HIGH_QUALITY)
                    }

                    val aberrationModes = chars?.get(CameraCharacteristics.COLOR_CORRECTION_AVAILABLE_ABERRATION_MODES) ?: IntArray(0)
                    if (CameraMetadata.COLOR_CORRECTION_ABERRATION_MODE_FAST in aberrationModes) {
                        extender.setCaptureRequestOption(
                            CaptureRequest.COLOR_CORRECTION_ABERRATION_MODE,
                            CaptureRequest.COLOR_CORRECTION_ABERRATION_MODE_FAST
                        )
                    } else if (CameraMetadata.COLOR_CORRECTION_ABERRATION_MODE_HIGH_QUALITY in aberrationModes) {
                        extender.setCaptureRequestOption(
                            CaptureRequest.COLOR_CORRECTION_ABERRATION_MODE,
                            CaptureRequest.COLOR_CORRECTION_ABERRATION_MODE_HIGH_QUALITY
                        )
                    }

                    // Do not overwrite PreviewStabilization with legacy ON mode when preview stabilization is already active
                    if (!isEmulator && !supportsStab) {
                        val videoStabModes = chars?.get(CameraCharacteristics.CONTROL_AVAILABLE_VIDEO_STABILIZATION_MODES) ?: IntArray(0)
                        if (CameraMetadata.CONTROL_VIDEO_STABILIZATION_MODE_ON in videoStabModes) {
                            extender.setCaptureRequestOption(
                                CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE,
                                CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_ON
                            )
                        }
                    }

                    val fpsRanges = chars?.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES)
                    val bestFps = CameraShootingSettings.selectBestVideoFpsRange(fpsRanges)
                    if (bestFps != null) {
                        selectedFpsUpper = bestFps.upper
                        extender.setCaptureRequestOption(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, bestFps)
                    }
                }

                val initialSensorRot = chars?.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 90
                val fallbackRot = when (targetRotation) {
                    Surface.ROTATION_90 -> 90
                    Surface.ROTATION_180 -> 180
                    Surface.ROTATION_270 -> 270
                    else -> 0
                }
                val initialRelativeRot = if (useFront) {
                    (initialSensorRot + fallbackRot) % 360
                } else {
                    (initialSensorRot - fallbackRot + 360) % 360
                }
                recordingManager.updateTransformInfo(
                    rotationDegrees = initialRelativeRot,
                    frontMirror = useFront
                )
                recordingManager.updateMirrorFrontRecording(currentState.mirrorFrontRecording)

                val preview = previewBuilder.build()
                preview.setSurfaceProvider(surfaceExecutor) { request ->
                    val res = request.resolution
                    request.setTransformationInfoListener(surfaceExecutor) { info ->
                        recordingManager.updateTransformInfo(
                            rotationDegrees = info.rotationDegrees,
                            frontMirror = useFront
                        )
                    }
                    val inputSurf = recordingManager.createCameraInputSurface(res.width, res.height)
                    if (inputSurf != null) {
                        activeSurfaceProvided = inputSurf
                        request.provideSurface(inputSurf, surfaceExecutor) {
                            if (activeSurfaceProvided === inputSurf) {
                                activeSurfaceProvided = null
                            }
                            recordingManager.releaseCameraStream()
                        }
                    } else {
                        request.willNotProvideSurface()
                    }
                }

                cameraProvider.unbindAll()
                val camera = cameraProvider.bindToLifecycle(lifecycleOwner, selector, preview)

                boundPreview = preview
                boundCamera = camera
                val boundRes = preview.resolutionInfo?.resolution
                val resLabel = formatResolutionLabel(boundRes, currentState.preset, selectedFpsUpper)
                val autoFit = if (!userPickedFraming) {
                    val shortSide = boundRes?.let { minOf(it.width, it.height) } ?: currentState.preset.shortSide
                    isEmulator && shortSide < 720
                } else {
                    currentState.useFitFraming
                }
                recordingManager.updateFraming(autoFit)
                recordingManager.updateFilter(currentState.activeFilter)
                recordingManager.updateSharpness(currentState.sharpnessMode)

                val hasFlash = camera.cameraInfo.hasFlashUnit()
                camera.cameraControl.enableTorch(currentState.isTorchEnabled && hasFlash)

                val zoomState = camera.cameraInfo.zoomState.value
                val minZ = zoomState?.minZoomRatio ?: 1f
                val maxZ = zoomState?.maxZoomRatio ?: 1f
                val clampedZoom = 1f.coerceIn(minZ, maxZ)
                camera.cameraControl.setZoomRatio(clampedZoom)

                val expState = camera.cameraInfo.exposureState
                val expRange = expState.exposureCompensationRange
                val expMin = if (expState.isExposureCompensationSupported) expRange.lower else 0
                val expMax = if (expState.isExposureCompensationSupported) expRange.upper else 0
                val expIdx = if (expState.isExposureCompensationSupported) {
                    currentState.exposureIndex.coerceIn(expMin, expMax)
                } else 0
                if (expState.isExposureCompensationSupported && expIdx != 0) {
                    runCatching { camera.cameraControl.setExposureCompensationIndex(expIdx) }
                }

                val activeSensorSummary = buildString {
                    val activeDesc = chosenSensor ?: sensors.firstOrNull { it.cameraId == cameraId }
                    if (activeDesc != null) {
                        append("Sensor #${activeDesc.cameraId} (${activeDesc.facingLabel})")
                        if (activeDesc.hardwareLevelLabel.isNotBlank()) append(" • ${activeDesc.hardwareLevelLabel}")
                        if (activeDesc.pixelArrayLabel.isNotBlank()) append(" • ${activeDesc.pixelArrayLabel}")
                        if (activeDesc.opticsLabel.isNotBlank()) append(" • ${activeDesc.opticsLabel}")
                    } else if (cameraId != null) {
                        append("Camera2 Sensor #$cameraId")
                    }
                }

                _uiState.update { state ->
                    state.copy(
                        canSwitchCamera = sensors.size > 1 || (hasBack && hasFront),
                        useFrontCamera = useFront,
                        selectedCameraId = cameraId,
                        availableSensors = sensors,
                        activeSensorInfoLabel = activeSensorSummary,
                        activeResolutionLabel = resLabel,
                        useFitFraming = autoFit,
                        isStabilizationActive = supportsStab,
                        hasFlashUnit = hasFlash,
                        isTorchEnabled = if (hasFlash) state.isTorchEnabled else false,
                        minZoomRatio = minZ,
                        maxZoomRatio = maxZ,
                        zoomRatio = clampedZoom,
                        exposureIndex = expIdx,
                        exposureMinIndex = expMin,
                        exposureMaxIndex = expMax,
                        isReady = true
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isReady = false,
                        errorMessage = e.localizedMessage ?: "Unable to start JapX Studio camera"
                    )
                }
            }
        }, ContextCompat.getMainExecutor(context))
    }

    fun startRecording(context: Context, hasAudioPermission: Boolean): Boolean {
        val state = _uiState.value
        if (!state.isReady || state.isRecording || state.isFinalizing) return false
        val file = VideoStorageHelper.createTempCameraVideoFile(context)
        val bitrate = if (state.tunedBitrateMbps > 0) state.tunedBitrateMbps * 1_000_000 else state.preset.bitrate
        val started = recordingManager.startRecording(
            outputFile = file,
            preset = state.preset,
            bitrateOverride = bitrate,
            recordAudio = state.isMicEnabled && hasAudioPermission,
            maxDurationMs = state.maxDurationMs,
            onDurationMs = { ms ->
                _uiState.update { it.copy(recordingDurationMs = ms) }
            },
            onMaxDurationReached = {
                viewModelScope.launch(Dispatchers.Main.immediate) {
                    // Caller triggers stop via state observer or UI handler
                }
            }
        )
        if (started) {
            activeRecordingFile = file
            _uiState.update { it.copy(isRecording = true, recordingDurationMs = 0L, isFinalizing = false) }
        } else {
            runCatching { file.delete() }
        }
        return started
    }

    fun stopRecording(
        context: Context,
        onSuccess: (Uri) -> Unit,
        onFailure: (String) -> Unit
    ) {
        if (!_uiState.value.isRecording || _uiState.value.isFinalizing) return
        val file = activeRecordingFile
        activeRecordingFile = null
        _uiState.update { it.copy(isFinalizing = true) }

        viewModelScope.launch {
            val finalized = withContext(Dispatchers.IO) {
                recordingManager.stopRecording()
            }
            _uiState.update { it.copy(isRecording = false, isFinalizing = false) }
            if (finalized && file != null && file.exists() && file.length() > 0L) {
                withContext(Dispatchers.IO) {
                    val creatorHandle = com.example.core.data.SocialProfileRepository.profileState.value.handle
                    val branded = com.japx.media.signature.JapXVideoSignature.prepareBrandedVideo(context, file, creatorHandle) ?: file
                    VideoStorageHelper.saveVideoToDeviceGallery(context, branded)
                }
                onSuccess(Uri.fromFile(file))
            } else {
                runCatching { file?.delete() }
                onFailure("Could not save clip. Try switching lens or System Camera.")
            }
        }
    }

    fun releaseCameraOnly() {
        runCatching { boundPreview?.setSurfaceProvider(null) }
        runCatching { cameraProviderRef?.unbindAll() }
        recordingManager.releaseCameraStream()
        boundPreview = null
        boundCamera = null
    }

    override fun onCleared() {
        super.onCleared()
        releaseCameraOnly()
        recordingManager.releaseAll()
        runCatching { surfaceExecutor.shutdown() }
    }

    private fun pickSharpPreviewSize(previewSizes: List<Size>, preset: StudioResolutionPreset): Size? {
        return rankSizesForPreset(previewSizes, preset).firstOrNull()
    }

    private fun rankSizesForPreset(sizes: List<Size>, preset: StudioResolutionPreset): List<Size> {
        return CameraShootingSettings.rankSizesForPreset(sizes, preset)
    }

    private fun isWidescreenRatio(size: Size): Boolean {
        return CameraShootingSettings.isWidescreenSize(size)
    }

    private fun formatResolutionLabel(size: Size?, preset: StudioResolutionPreset, fps: Int): String {
        if (size == null) return "${preset.label} HD • ${fps}fps"
        val shortSide = minOf(size.width, size.height)
        val longSide = maxOf(size.width, size.height)
        return "${longSide}×${shortSide} • ${fps}fps"
    }

    private fun discoverSensors(
        cameraProvider: ProcessCameraProvider,
        cameraManager: CameraManager?
    ): List<CameraSensorDescriptor> {
        return cameraProvider.availableCameraInfos.mapNotNull { info ->
            val camId = runCatching { Camera2CameraInfo.from(info).cameraId }.getOrNull() ?: return@mapNotNull null
            val chars = if (cameraManager != null) {
                runCatching { cameraManager.getCameraCharacteristics(camId) }.getOrNull()
            } else {
                null
            }
            val facing = chars?.get(CameraCharacteristics.LENS_FACING) ?: CameraMetadata.LENS_FACING_BACK
            val facingLabel = when (facing) {
                CameraMetadata.LENS_FACING_BACK -> "Back"
                CameraMetadata.LENS_FACING_FRONT -> "Front"
                CameraMetadata.LENS_FACING_EXTERNAL -> "Webcam"
                else -> "Camera"
            }
            val hwLevel = chars?.get(CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL)
            val hwLabel = when (hwLevel) {
                CameraMetadata.INFO_SUPPORTED_HARDWARE_LEVEL_3 -> "LEVEL_3"
                CameraMetadata.INFO_SUPPORTED_HARDWARE_LEVEL_FULL -> "FULL"
                CameraMetadata.INFO_SUPPORTED_HARDWARE_LEVEL_LIMITED -> "LIMITED"
                CameraMetadata.INFO_SUPPORTED_HARDWARE_LEVEL_LEGACY -> "LEGACY"
                else -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
                    hwLevel == CameraMetadata.INFO_SUPPORTED_HARDWARE_LEVEL_EXTERNAL
                ) {
                    "EXTERNAL"
                } else {
                    ""
                }
            }
            val arraySize = chars?.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE)
            val mpLabel = if (arraySize != null && arraySize.width > 0 && arraySize.height > 0) {
                val mp = (arraySize.width.toDouble() * arraySize.height.toDouble()) / 1_000_000.0
                String.format(Locale.US, "%.1fMP", mp)
            } else {
                ""
            }
            val focal = chars?.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)?.firstOrNull()
            val aperture = chars?.get(CameraCharacteristics.LENS_INFO_AVAILABLE_APERTURES)?.firstOrNull()
            val opticsLabel = buildList {
                if (focal != null && focal > 0f) add(String.format(Locale.US, "%.1fmm", focal))
                if (aperture != null && aperture > 0f) add(String.format(Locale.US, "f/%.1f", aperture))
            }.joinToString(" ")
            CameraSensorDescriptor(
                cameraId = camId,
                lensFacing = facing,
                facingLabel = facingLabel,
                hardwareLevelLabel = hwLabel,
                pixelArrayLabel = mpLabel,
                opticsLabel = opticsLabel,
                isExternal = facing == CameraMetadata.LENS_FACING_EXTERNAL
            )
        }.distinctBy { it.cameraId }
    }

    private fun isEmulatorEnvironment(): Boolean {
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
}
