package com.example.core.ai

import android.content.Context
import android.graphics.ImageFormat
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraMetadata
import android.media.MediaRecorder
import android.os.Build
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "CameraGeminiVM"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

data class CameraTuningPlan(
    val recommendedPreset: String,
    val preferredLens: String,
    val focusMode: String,
    val enableStabilization: Boolean,
    val targetBitrateMbps: Int,
    val hardwareSummary: String,
    val activationGuidance: String
)

sealed interface GeminiCameraUiState {
    data object Idle : GeminiCameraUiState
    data object Loading : GeminiCameraUiState
    data class Success(val plan: CameraTuningPlan) : GeminiCameraUiState
    data class Error(val message: String) : GeminiCameraUiState
}

class CameraHardwareGeminiViewModel : ViewModel() {

    private val cameraTuningSchema = Schema.obj(
        properties = mapOf(
            "recommendedPreset" to Schema.enumeration(
                values = listOf("1080p", "720p"),
                description = "Best video capture resolution preset for this device camera hardware."
            ),
            "preferredLens" to Schema.enumeration(
                values = listOf("back", "front"),
                description = "Recommended initial camera lens to activate on this device."
            ),
            "focusMode" to Schema.enumeration(
                values = listOf("continuous_video", "auto"),
                description = "Optimal Camera2 autofocus mode for sharp, non-blurry video."
            ),
            "enableStabilization" to Schema.boolean(
                description = "Whether preview/video stabilization should be enabled on this camera."
            ),
            "targetBitrateMbps" to Schema.integer(
                description = "Recommended H.264 video bitrate in Mbps between 4 and 12."
            ),
            "hardwareSummary" to Schema.string(
                description = "Concise 6-10 word summary of the device camera activation profile."
            ),
            "activationGuidance" to Schema.string(
                description = "Short 1-sentence guidance for smooth camera response on this hardware."
            )
        )
    )

    private val sharedSystemInstruction = content {
        text(
            "You are a mobile Camera2 & CameraX hardware tuning assistant for JapX. " +
                "Given raw Android device and CameraCharacteristics telemetry (including SurfaceTexture preview sizes, " +
                "YUV_420_888 capture sizes, and whether the device is physical or virtual/emulator), return optimal JSON " +
                "camera settings so both preview and recorded video activate sharply with zero blocky scaling or FOV crop blur."
        )
    }

    private fun tuningConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = cameraTuningSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = tuningConfig(ThinkingLevel.LOW),
            systemInstruction = sharedSystemInstruction
        )
    }

    private val fallbackModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = tuningConfig(ThinkingLevel.MINIMAL),
            systemInstruction = sharedSystemInstruction
        )
    }

    private val _uiState = MutableStateFlow<GeminiCameraUiState>(GeminiCameraUiState.Idle)
    val uiState: StateFlow<GeminiCameraUiState> = _uiState.asStateFlow()

    private var activeJob: Job? = null

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary Gemini camera tuning timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary Gemini camera tuning hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    fun analyzeAndTuneDeviceCamera(context: Context, forceRefresh: Boolean = false) {
        if (!forceRefresh && (_uiState.value is GeminiCameraUiState.Loading || _uiState.value is GeminiCameraUiState.Success)) {
            return
        }
        activeJob?.cancel()
        val appContext = context.applicationContext
        activeJob = viewModelScope.launch {
            _uiState.value = GeminiCameraUiState.Loading
            try {
                val telemetry = withContext(Dispatchers.Default) {
                    collectDeviceCameraTelemetry(appContext)
                }
                val prompt = buildString {
                    appendLine("Inspect this Android device's camera hardware telemetry and provide the best activation & recording configuration:")
                    appendLine(telemetry)
                }

                val jsonString = runWithFallback { model ->
                    val buffer = StringBuilder()
                    model.generateContentStream(prompt).collect { chunk ->
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) {
                            buffer.append(delta)
                        }
                    }
                    buffer.toString()
                }

                if (jsonString.isBlank()) {
                    _uiState.value = GeminiCameraUiState.Error("Gemini returned an empty camera tuning response.")
                    return@launch
                }

                val json = JSONObject(jsonString)
                val plan = CameraTuningPlan(
                    recommendedPreset = json.optString("recommendedPreset", "1080p")
                        .let { if (it == "720p") "720p" else "1080p" },
                    preferredLens = json.optString("preferredLens", "back")
                        .let { if (it == "front") "front" else "back" },
                    focusMode = json.optString("focusMode", "continuous_video")
                        .let { if (it == "auto") "auto" else "continuous_video" },
                    enableStabilization = json.optBoolean("enableStabilization", true),
                    targetBitrateMbps = json.optInt("targetBitrateMbps", 10).coerceIn(4, 12),
                    hardwareSummary = json.optString("hardwareSummary", "Tuned for smooth HD camera capture")
                        .ifBlank { "Tuned for smooth HD camera capture" },
                    activationGuidance = json.optString("activationGuidance", "Camera pipeline tuned for this device.")
                        .ifBlank { "Camera pipeline tuned for this device." }
                )
                _uiState.value = GeminiCameraUiState.Success(plan)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Gemini camera tuning timed out after fallback attempt", e)
                _uiState.value = GeminiCameraUiState.Error(
                    "Gemini camera tuning timed out. Tap to retry."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Gemini camera tuning failed", e)
                _uiState.value = GeminiCameraUiState.Error(
                    e.localizedMessage ?: "Unable to reach Gemini camera tuning service."
                )
            }
        }
    }

    private fun isVirtualEmulatorDevice(): Boolean {
        val fp = Build.FINGERPRINT.lowercase()
        val hw = Build.HARDWARE.lowercase()
        val model = Build.MODEL.lowercase()
        val product = Build.PRODUCT.lowercase()
        return hw.contains("ranchu") ||
            hw.contains("goldfish") ||
            fp.contains("generic") ||
            fp.contains("emulator") ||
            model.contains("emulator") ||
            model.contains("sdk_gphone") ||
            product.contains("sdk_gphone")
    }

    private fun collectDeviceCameraTelemetry(context: Context): String {
        val sb = StringBuilder()
        val isEmulator = isVirtualEmulatorDevice()
        sb.appendLine(
            "Device: ${Build.MANUFACTURER} ${Build.MODEL} (SDK ${Build.VERSION.SDK_INT}, " +
                "Hardware ${Build.HARDWARE}, isVirtualEmulator=$isEmulator)"
        )
        val cameraManager = runCatching {
            context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
        }.getOrNull()

        if (cameraManager == null) {
            sb.appendLine("CameraManager unavailable")
            return sb.toString()
        }

        val ids = runCatching { cameraManager.cameraIdList }.getOrNull().orEmpty()
        sb.appendLine("Detected camera IDs: ${ids.joinToString()}")
        for (id in ids) {
            runCatching {
                val chars = cameraManager.getCameraCharacteristics(id)
                val facing = when (chars.get(CameraCharacteristics.LENS_FACING)) {
                    CameraCharacteristics.LENS_FACING_BACK -> "BACK"
                    CameraCharacteristics.LENS_FACING_FRONT -> "FRONT"
                    CameraCharacteristics.LENS_FACING_EXTERNAL -> "EXTERNAL"
                    else -> "UNKNOWN"
                }
                val hwLevel = when (chars.get(CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL)) {
                    CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LEGACY -> "LEGACY"
                    CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LIMITED -> "LIMITED"
                    CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_FULL -> "FULL"
                    CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_3 -> "LEVEL_3"
                    CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_EXTERNAL -> "EXTERNAL"
                    else -> "UNKNOWN"
                }
                val sensorOrientation = chars.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 0
                val afModes = (chars.get(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES) ?: IntArray(0)).toList()
                val hasContinuousVideoAf = CameraMetadata.CONTROL_AF_MODE_CONTINUOUS_VIDEO in afModes
                val stabModes = (chars.get(CameraCharacteristics.CONTROL_AVAILABLE_VIDEO_STABILIZATION_MODES) ?: IntArray(0)).toList()
                val hasVideoStab = !isEmulator && stabModes.any { mode ->
                    mode == CameraMetadata.CONTROL_VIDEO_STABILIZATION_MODE_ON ||
                        mode == CameraMetadata.CONTROL_VIDEO_STABILIZATION_MODE_PREVIEW_STABILIZATION
                }
                val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                val streamMap = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
                val previewSizes = streamMap?.getOutputSizes(SurfaceTexture::class.java).orEmpty()
                val yuvSizes = streamMap?.getOutputSizes(ImageFormat.YUV_420_888).orEmpty()
                val recorderSizes = streamMap?.getOutputSizes(MediaRecorder::class.java).orEmpty()
                val maxPreviewSize = previewSizes.maxByOrNull { it.width * it.height }
                val maxYuvSize = yuvSizes.maxByOrNull { it.width * it.height }
                val hasConcurrent1080p = previewSizes.any {
                    maxOf(it.width, it.height) >= 1920 && minOf(it.width, it.height) >= 1080
                } && yuvSizes.any {
                    maxOf(it.width, it.height) >= 1920 && minOf(it.width, it.height) >= 1080
                }
                val hasConcurrent720p = previewSizes.any {
                    maxOf(it.width, it.height) >= 1280 && minOf(it.width, it.height) >= 720
                } && yuvSizes.any {
                    maxOf(it.width, it.height) >= 1280 && minOf(it.width, it.height) >= 720
                }
                sb.appendLine(
                    "Camera $id: facing=$facing, hwLevel=$hwLevel, sensorOrientation=$sensorOrientation, " +
                        "continuousVideoAF=$hasContinuousVideoAf, videoStab=$hasVideoStab, flash=$hasFlash, " +
                        "maxPreviewRes=${maxPreviewSize?.width}x${maxPreviewSize?.height}, " +
                        "maxYuvRes=${maxYuvSize?.width}x${maxYuvSize?.height}, " +
                        "recorderSizes=${recorderSizes.size}, concurrent1080p=$hasConcurrent1080p, concurrent720p=$hasConcurrent720p"
                )
            }
        }
        return sb.toString()
    }
}
