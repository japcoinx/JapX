package com.japx.media.picker

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.platform.LocalContext

@Immutable
data class JapXFilePickerHandle(
    val launchSystemMedia: () -> Unit,
    val launchFolderBrowser: () -> Unit
)

@Composable
fun rememberJapXFilePicker(
    primaryMime: String = "video/*",
    allowedMimeTypes: Array<String> = arrayOf("video/*"),
    onFilePicked: (Uri) -> Unit
): JapXFilePickerHandle {
    val context = LocalContext.current

    val onResult: (Uri?) -> Unit = { uri ->
        if (uri != null) {
            MediaUriResolver.takePersistablePermission(context, uri)
            onFilePicked(uri)
        }
    }

    val getContentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
        onResult = onResult
    )

    val openDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = onResult
    )

    val launchFolderBrowser: () -> Unit = {
        try {
            openDocumentLauncher.launch(allowedMimeTypes)
        } catch (_: Exception) {
            runCatching { getContentLauncher.launch(primaryMime) }
                .onFailure { Toast.makeText(context, "Unable to browse device files", Toast.LENGTH_SHORT).show() }
        }
    }

    val launchSystemMedia: () -> Unit = {
        try {
            getContentLauncher.launch(primaryMime)
        } catch (_: Exception) {
            launchFolderBrowser()
        }
    }

    return JapXFilePickerHandle(
        launchSystemMedia = launchSystemMedia,
        launchFolderBrowser = launchFolderBrowser
    )
}
