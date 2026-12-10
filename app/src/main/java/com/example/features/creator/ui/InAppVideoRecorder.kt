package com.example.features.creator.ui

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.japx.media.camera.CameraPreview

@Composable
fun InAppVideoRecorder(
    onVideoRecorded: (Uri) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    CameraPreview(
        onVideoRecorded = onVideoRecorded,
        onClose = onClose,
        modifier = modifier
    )
}
