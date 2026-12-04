package com.example.features.creator.ui

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.japx.media.editor.JapXStudioScreen

@Composable
fun JueUploadWizard(
    modifier: Modifier = Modifier,
    initialVideoUri: Uri? = null,
    startInRecorder: Boolean = false,
    onBack: (() -> Unit)? = null,
    onOpenMediaStudioV2: (() -> Unit)? = null,
    onUploadComplete: (() -> Unit)? = null
) {
    JapXStudioScreen(
        modifier = modifier,
        initialVideoUri = initialVideoUri,
        startInRecorder = startInRecorder,
        onBack = onBack,
        onOpenMediaStudioV2 = onOpenMediaStudioV2,
        onUploadComplete = onUploadComplete
    )
}
