package com.example.features.livestream.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.MediaStoreOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ui.theme.Gold500
import com.example.ui.theme.Rose500
import com.example.ui.theme.Slate300
import com.example.ui.theme.Slate50
import com.example.ui.theme.Slate900
import com.example.ui.theme.Slate950
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executor

/**
 * Real CameraX preview & broadcast recording pipeline for JapX Livestream Studio.
 * Uses PreviewView.ImplementationMode.COMPATIBLE to prevent SurfaceView YUV artifacts
 * and binds Preview + VideoCapture<Recorder> to lifecycleOwner cleanly.
 */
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
    val mainExecutor: Executor = remember(context) { ContextCompat.getMainExecutor(context) }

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
    var previewView by remember { mutableStateOf<PreviewView?>(null) }
    var cameraProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    var videoCapture by remember { mutableStateOf<VideoCapture<Recorder>?>(null) }
    var activeRecording by remember { mutableStateOf<Recording?>(null) }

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

    DisposableEffect(hasPermissions, useFrontCamera, previewView, lifecycleOwner) {
        if (!hasPermissions || previewView == null) {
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

                    val preview = Preview.Builder().build().also {
                        it.surfaceProvider = previewView?.surfaceProvider
                    }
                    val qualitySelector = QualitySelector.fromOrderedList(
                        listOf(Quality.HD, Quality.SD),
                        FallbackStrategy.lowerQualityOrHigherThan(Quality.SD)
                    )
                    val recorder = Recorder.Builder()
                        .setQualitySelector(qualitySelector)
                        .build()
                    val capture = VideoCapture.withOutput(recorder)
                    videoCapture = capture

                    val preferredSelector = if (useFrontCamera) {
                        CameraSelector.DEFAULT_FRONT_CAMERA
                    } else {
                        CameraSelector.DEFAULT_BACK_CAMERA
                    }
                    val selector = if (provider.hasCamera(preferredSelector)) {
                        preferredSelector
                    } else if (provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)) {
                        useFrontCamera = false
                        CameraSelector.DEFAULT_BACK_CAMERA
                    } else {
                        CameraSelector.DEFAULT_FRONT_CAMERA
                    }

                    provider.unbindAll()
                    val camera = provider.bindToLifecycle(lifecycleOwner, selector, preview, capture)
                    boundCamera = camera
                    hasFlashUnit = !useFrontCamera && camera.cameraInfo.hasFlashUnit()
                    if (useFrontCamera) torchEnabled = false
                    onCameraReady(true)
                } catch (error: Exception) {
                    onCameraReady(false)
                    cameraError = error.localizedMessage ?: "Unable to start the camera preview."
                }
            }, mainExecutor)

            onDispose {
                active = false
                runCatching { activeRecording?.stop() }
                activeRecording = null
                boundCamera = null
                videoCapture = null
                cameraProvider?.unbindAll()
                onCameraReady(false)
            }
        }
    }

    // Torch synchronization
    LaunchedEffect(torchEnabled, hasFlashUnit, boundCamera) {
        if (hasFlashUnit) {
            runCatching { boundCamera?.cameraControl?.enableTorch(torchEnabled) }
        }
    }

    // Mute/unmute active recording dynamically (CameraX Recording.mute)
    LaunchedEffect(isMuted, activeRecording) {
        runCatching { activeRecording?.mute(isMuted) }
    }

    // Start / Stop real CameraX VideoCapture recording synchronized with live session state
    LaunchedEffect(isLive, videoCapture, hasPermissions) {
        val capture = videoCapture
        if (isLive && hasPermissions && capture != null && activeRecording == null) {
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val contentValues = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, "JAPX_LIVE_$stamp.mp4")
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/JapX Live")
                }
            }
            val outputOptions = MediaStoreOutputOptions.Builder(
                context.contentResolver,
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            ).setContentValues(contentValues).build()

            try {
                val pending = capture.output
                    .prepareRecording(context, outputOptions)
                    .withAudioEnabled()
                val rec = pending.start(mainExecutor) { event ->
                    when (event) {
                        is VideoRecordEvent.Start -> {
                            onRecordingStarted()
                        }
                        is VideoRecordEvent.Finalize -> {
                            activeRecording = null
                            if (!event.hasError()) {
                                onRecordingFinalized(event.outputResults.outputUri, null)
                            } else {
                                onRecordingFinalized(null, "Stream capture error (${event.error})")
                            }
                        }
                    }
                }
                rec.mute(isMuted)
                activeRecording = rec
            } catch (e: Exception) {
                cameraError = e.localizedMessage ?: "Failed to start camera broadcast recorder."
                onRecordingFinalized(null, cameraError)
            }
        } else if (!isLive && activeRecording != null) {
            runCatching { activeRecording?.stop() }
        }
    }

    Box(
        modifier = modifier.background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        if (hasPermissions) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { viewContext ->
                    PreviewView(viewContext).also {
                        // COMPATIBLE avoids SurfaceView green/brown YUV artifacts across devices/emulators
                        it.implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                        it.scaleType = PreviewView.ScaleType.FILL_CENTER
                        previewView = it
                    }
                },
                update = { previewView = it }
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
                        onClick = { if (!isLive) useFrontCamera = !useFrontCamera },
                        enabled = !isLive,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Slate950.copy(alpha = 0.65f))
                            .testTag("livestream_flip_camera_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Cameraswitch,
                            contentDescription = if (useFrontCamera) "Switch to rear camera" else "Switch to front camera",
                            tint = if (isLive) Slate300.copy(alpha = 0.4f) else Slate50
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
