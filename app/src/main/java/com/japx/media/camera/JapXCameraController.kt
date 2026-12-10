package com.japx.media.camera

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.ImageFormat
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.MediaCodec
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.util.Size
import android.view.Surface
import android.view.TextureView
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2CameraInfo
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
import java.util.concurrent.atomic.AtomicInteger

data class JapXCameraUiState(
    val isReady: Boolean = false,
    val isRecording: Boolean = false,
    val isFinalizing: Boolean = false,
    val recordingDurationMs: Long = 0L,
    val maxDurationMs: Long = 60_000L,
    val preset: StudioResolutionPreset = StudioResolutionPreset.FHD_1080,
    val activeFilter: StudioFilterPreset = StudioFilterPreset.NATURAL,
    val filterIntensity: Float = 1.0f,
    val useFrontCamera: Boolean = false,
    val isMicEnabled: Boolean = true,
    val isTorchEnabled: Boolean = false,
    val hasFlashUnit: Boolean = false,
    val canSwitchCamera: Boolean = true,
    val activeResolutionLabel: String = "1080p HD",
    val zoomRatio: Float = 1f,
    val minZoomRatio: Float = 1f,
    val maxZoomRatio: Float = 1f,
    val errorMessage: String? = null,
    val isEmulatorVirtualScene: Boolean = false
)

@OptIn(ExperimentalCamera2Interop::class)
class JapXCameraController : ViewModel() {

    private val _uiState = MutableStateFlow(
        JapXCameraUiState(isEmulatorVirtualScene = isEmulatorEnvironment())
    )
    val uiState: StateFlow<JapXCameraUiState> = _uiState.asStateFlow()

    val recordingManager = CameraRecordingManager()

    private val surfaceExecutor = Executors.newSingleThreadExecutor()
    private val bindGeneration = AtomicInteger(0)
    private var cameraProviderRef: ProcessCameraProvider? = null
    private var boundCamera: Camera? = null
    private var boundPreview: Preview? = null
    private var activeRecordingFile: File? = null
    private var activeSurfaceProvided: Surface? = null

    init {
        recordingManager.updateSharpness(StudioSharpnessMode.STANDARD)
        recordingManager.updateMirrorFrontRecording(false)
        recordingManager.setFirstFrameCallback {
            _uiState.update { it.copy(isReady = true) }
        }
    }

    fun selectPreset(preset: StudioResolutionPreset) {
        if (_uiState.value.isRecording) return
        _uiState.update { it.copy(preset = preset) }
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

    fun switchLens() {
        val state = _uiState.value
        if (state.isRecording || !state.canSwitchCamera) return
        _uiState.update {
            it.copy(
                useFrontCamera = !it.useFrontCamera,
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
        val generation = bindGeneration.incrementAndGet()
        val hadActiveSession = cameraProviderRef != null || boundCamera != null
        _uiState.update { it.copy(isReady = false, errorMessage = null) }
        if (hadActiveSession) {
            releaseCameraOnly()
            delay(120L)
        }
        if (bindGeneration.get() != generation) return

        val currentState = _uiState.value
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        cameraProviderFuture.addListener({
            if (bindGeneration.get() != generation) return@addListener
            try {
                val cameraProvider = cameraProviderFuture.get()
                if (bindGeneration.get() != generation) return@addListener
                cameraProviderRef = cameraProvider

                val availableInfos = cameraProvider.availableCameraInfos
                val hasBack = runCatching { cameraProvider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) }
                    .getOrDefault(false) || availableInfos.any { it.lensFacing == CameraSelector.LENS_FACING_BACK }
                val hasFront = runCatching { cameraProvider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) }
                    .getOrDefault(false) || availableInfos.any { it.lensFacing == CameraSelector.LENS_FACING_FRONT }

                val desiredFacing = if (currentState.useFrontCamera) {
                    CameraSelector.LENS_FACING_FRONT
                } else {
                    CameraSelector.LENS_FACING_BACK
                }
                val preferredDefault = if (currentState.useFrontCamera) {
                    CameraSelector.DEFAULT_FRONT_CAMERA
                } else {
                    CameraSelector.DEFAULT_BACK_CAMERA
                }

                val useFront: Boolean
                val selector = when {
                    runCatching { cameraProvider.hasCamera(preferredDefault) }.getOrDefault(false) -> {
                        useFront = currentState.useFrontCamera
                        preferredDefault
                    }
                    availableInfos.any { it.lensFacing == desiredFacing } -> {
                        useFront = currentState.useFrontCamera
                        CameraSelector.Builder()
                            .requireLensFacing(desiredFacing)
                            .build()
                    }
                    hasBack -> {
                        useFront = false
                        CameraSelector.DEFAULT_BACK_CAMERA
                    }
                    hasFront -> {
                        useFront = true
                        CameraSelector.DEFAULT_FRONT_CAMERA
                    }
                    else -> {
                        _uiState.update {
                            it.copy(errorMessage = "No camera hardware detected on this device.")
                        }
                        return@addListener
                    }
                }

                val targetCameraInfo = runCatching { cameraProvider.getCameraInfo(selector) }.getOrNull()
                val cameraId = targetCameraInfo?.let { info ->
                    runCatching { Camera2CameraInfo.from(info).cameraId }.getOrNull()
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
                val mediaSizes = streamMap?.getOutputSizes(MediaRecorder::class.java)?.filterNotNull().orEmpty()
                val codecSizes = streamMap?.getOutputSizes(MediaCodec::class.java)?.filterNotNull().orEmpty()
                val yuvSizes = streamMap?.getOutputSizes(ImageFormat.YUV_420_888)?.filterNotNull().orEmpty()
                val primarySizes = previewSizes.ifEmpty { (mediaSizes + codecSizes + yuvSizes).distinct() }
                val targetSize = CameraShootingSettings.rankSizesForPreset(primarySizes, currentState.preset)
                    .firstOrNull() ?: Size(currentState.preset.longSide, currentState.preset.shortSide)

                val aspectStrategy = if (CameraShootingSettings.isWidescreenSize(targetSize)) {
                    AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY
                } else {
                    AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY
                }
                val resolutionFilter = ResolutionFilter { supportedSizes, _ ->
                    CameraShootingSettings.rankSizesForPreset(supportedSizes, currentState.preset).toMutableList()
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
                val displayDeg = CameraShootingSettings.surfaceRotationToDegrees(targetRotation)
                val initialSensorRot = chars?.get(CameraCharacteristics.SENSOR_ORIENTATION)
                    ?: if (useFront) 270 else 90
                val initialRelativeRot = if (useFront) {
                    (initialSensorRot + displayDeg) % 360
                } else {
                    (initialSensorRot - displayDeg + 360) % 360
                }
                recordingManager.updateTransformInfo(
                    rotationDegrees = initialRelativeRot,
                    frontMirror = useFront,
                    displayDegrees = displayDeg
                )
                recordingManager.updateMirrorFrontRecording(false)

                fun attachSurfaceProvider(targetPreview: Preview) {
                    targetPreview.setSurfaceProvider(surfaceExecutor) { request ->
                        val res = request.resolution
                        request.setTransformationInfoListener(surfaceExecutor) { info ->
                            val rotNow = CameraShootingSettings.surfaceRotationToDegrees(targetPreview.targetRotation)
                            recordingManager.updateTransformInfo(
                                rotationDegrees = info.rotationDegrees,
                                frontMirror = useFront,
                                displayDegrees = rotNow
                            )
                        }
                        val inputSurf = recordingManager.createCameraInputSurface(res.width, res.height)
                        if (inputSurf != null) {
                            activeSurfaceProvided = inputSurf
                            request.provideSurface(inputSurf, surfaceExecutor) {
                                if (activeSurfaceProvided === inputSurf) {
                                    activeSurfaceProvided = null
                                }
                                recordingManager.releaseCameraStream(inputSurf)
                            }
                        } else {
                            request.willNotProvideSurface()
                        }
                    }
                }

                cameraProvider.unbindAll()

                val primaryPreview = Preview.Builder()
                    .setResolutionSelector(previewSelector)
                    .setTargetRotation(targetRotation)
                    .build()
                attachSurfaceProvider(primaryPreview)

                val (boundOkPreview, camera) = try {
                    primaryPreview to cameraProvider.bindToLifecycle(lifecycleOwner, selector, primaryPreview)
                } catch (_: Exception) {
                    runCatching { primaryPreview.setSurfaceProvider(null) }
                    cameraProvider.unbindAll()
                    val fallbackPreview = Preview.Builder()
                        .setTargetRotation(targetRotation)
                        .build()
                    attachSurfaceProvider(fallbackPreview)
                    fallbackPreview to cameraProvider.bindToLifecycle(lifecycleOwner, selector, fallbackPreview)
                }

                boundPreview = boundOkPreview
                boundCamera = camera

                val boundRes = boundOkPreview.resolutionInfo?.resolution
                val resLabel = formatResolutionLabel(boundRes, currentState.preset)
                val shortSide = boundRes?.let { minOf(it.width, it.height) } ?: currentState.preset.shortSide
                val autoFit = currentState.isEmulatorVirtualScene && shortSide < 720
                recordingManager.updateFraming(autoFit)
                recordingManager.updateFilter(currentState.activeFilter, currentState.filterIntensity)
                recordingManager.updateSharpness(StudioSharpnessMode.STANDARD)

                val hasFlash = !useFront && camera.cameraInfo.hasFlashUnit()
                camera.cameraControl.enableTorch(currentState.isTorchEnabled && hasFlash)

                val zoomState = camera.cameraInfo.zoomState.value
                val minZ = zoomState?.minZoomRatio ?: 1f
                val maxZ = zoomState?.maxZoomRatio ?: 1f
                val clampedZoom = 1f.coerceIn(minZ, maxZ)
                camera.cameraControl.setZoomRatio(clampedZoom)

                _uiState.update { state ->
                    state.copy(
                        canSwitchCamera = hasBack && hasFront,
                        useFrontCamera = useFront,
                        activeResolutionLabel = resLabel,
                        hasFlashUnit = hasFlash,
                        isTorchEnabled = if (hasFlash) state.isTorchEnabled else false,
                        minZoomRatio = minZ,
                        maxZoomRatio = maxZ,
                        zoomRatio = clampedZoom,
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
        val started = recordingManager.startRecording(
            outputFile = file,
            preset = state.preset,
            bitrateOverride = state.preset.bitrate,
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
        val releasingSurface = activeSurfaceProvided
        activeSurfaceProvided = null
        runCatching { boundPreview?.setSurfaceProvider(null) }
        runCatching { cameraProviderRef?.unbindAll() }
        recordingManager.releaseCameraStream(releasingSurface)
        boundPreview = null
        boundCamera = null
    }

    override fun onCleared() {
        super.onCleared()
        releaseCameraOnly()
        recordingManager.releaseAll()
        runCatching { surfaceExecutor.shutdown() }
    }

    private fun formatResolutionLabel(size: Size?, preset: StudioResolutionPreset): String {
        if (size == null) return "${preset.label} HD"
        val shortSide = minOf(size.width, size.height)
        val longSide = maxOf(size.width, size.height)
        return "${longSide}×${shortSide}"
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
