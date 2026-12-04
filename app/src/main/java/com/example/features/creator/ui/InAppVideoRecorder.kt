package com.example.features.creator.ui

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.ai.CameraHardwareGeminiViewModel
import com.japx.media.camera.CameraPreview

@Composable
fun InAppVideoRecorder(
    onVideoRecorded: (Uri) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    cameraGeminiViewModel: CameraHardwareGeminiViewModel = viewModel()
) {
    CameraPreview(
        onVideoRecorded = onVideoRecorded,
        onClose = onClose,
        modifier = modifier,
        cameraGeminiViewModel = cameraGeminiViewModel
    )
}
