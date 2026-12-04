package com.japx.media.camera

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ui.theme.Gold400
import com.example.ui.theme.Gold500
import com.example.ui.theme.Slate200
import com.example.ui.theme.Slate400
import com.example.ui.theme.Slate50
import com.example.ui.theme.Slate700
import com.example.ui.theme.Slate950

@Immutable
data class CameraPermissionState(
    val hasCameraPermission: Boolean,
    val hasAudioPermission: Boolean,
    val isPermanentlyDenied: Boolean,
    val requestCameraAndAudio: () -> Unit,
    val requestAudioOnly: () -> Unit,
    val openAppSettings: () -> Unit
)

object CameraPermissionManager {
    fun isCameraGranted(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED

    fun isAudioGranted(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    fun openSettings(context: Context) {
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

    private tailrec fun Context.findActivity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }

    @Composable
    fun rememberPermissionState(autoRequestOnLaunch: Boolean = true): CameraPermissionState {
        val context = LocalContext.current
        val lifecycleOwner = LocalLifecycleOwner.current

        var hasCamera by remember { mutableStateOf(isCameraGranted(context)) }
        var hasAudio by remember { mutableStateOf(isAudioGranted(context)) }
        var requestedOnce by remember { mutableStateOf(false) }

        val launcher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestMultiplePermissions()
        ) { result ->
            requestedOnce = true
            hasCamera = result[Manifest.permission.CAMERA] == true || isCameraGranted(context)
            hasAudio = result[Manifest.permission.RECORD_AUDIO] == true || isAudioGranted(context)
        }

        DisposableEffect(lifecycleOwner, context) {
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    hasCamera = isCameraGranted(context)
                    hasAudio = isAudioGranted(context)
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose {
                lifecycleOwner.lifecycle.removeObserver(observer)
            }
        }

        LaunchedEffect(autoRequestOnLaunch) {
            if (autoRequestOnLaunch && (!hasCamera || !hasAudio)) {
                launcher.launch(
                    arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
                )
            }
        }

        val activity = remember(context) { context.findActivity() }
        val isPermanentlyDenied = requestedOnce && !hasCamera && activity != null &&
            !ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.CAMERA)

        return CameraPermissionState(
            hasCameraPermission = hasCamera,
            hasAudioPermission = hasAudio,
            isPermanentlyDenied = isPermanentlyDenied,
            requestCameraAndAudio = {
                launcher.launch(
                    arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
                )
            },
            requestAudioOnly = {
                launcher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
            },
            openAppSettings = { openSettings(context) }
        )
    }
}

@Composable
fun CameraPermissionGate(
    permissionState: CameraPermissionState,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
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
            text = if (permissionState.isPermanentlyDenied) {
                "Camera access is turned off in system permissions. Open App Settings to allow Camera for JapX Studio."
            } else {
                "Allow Camera and Microphone permissions so JapX Studio can activate your lens with Gemini hardware tuning."
            },
            color = Slate400,
            fontSize = 14.sp,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(24.dp))
        Button(
            onClick = {
                if (permissionState.isPermanentlyDenied) {
                    permissionState.openAppSettings()
                } else {
                    permissionState.requestCameraAndAudio()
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
                imageVector = if (permissionState.isPermanentlyDenied) Icons.Default.Settings else Icons.Default.Videocam,
                contentDescription = null
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (permissionState.isPermanentlyDenied) "Open App Settings" else "Allow Camera Access",
                fontWeight = FontWeight.Bold
            )
        }
        if (!permissionState.isPermanentlyDenied) {
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedButton(
                onClick = permissionState.openAppSettings,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, Gold500.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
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
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        ) {
            Text("Back", color = Slate200)
        }
    }
}
