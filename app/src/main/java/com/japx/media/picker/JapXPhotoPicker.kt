package com.japx.media.picker

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.platform.LocalContext
import com.example.core.data.MediaAccessHelper
import com.example.core.data.PickGalleryMediaContract
import com.example.core.data.PickGooglePhotosContract

enum class JapXPickerMediaType(
    val mimeType: String,
    val visualMediaType: ActivityResultContracts.PickVisualMedia.VisualMediaType
) {
    VIDEO_ONLY("video/*", ActivityResultContracts.PickVisualMedia.VideoOnly),
    IMAGE_ONLY("image/*", ActivityResultContracts.PickVisualMedia.ImageOnly),
    IMAGE_AND_VIDEO("image/* video/*", ActivityResultContracts.PickVisualMedia.ImageAndVideo)
}

@Immutable
data class JapXPhotoPickerHandle(
    val launchGooglePhotos: () -> Unit,
    val launchSystemPhotoPicker: () -> Unit,
    val launchDeviceGallery: () -> Unit
)

@Composable
fun rememberJapXPhotoPicker(
    mediaType: JapXPickerMediaType = JapXPickerMediaType.VIDEO_ONLY,
    onMediaPicked: (Uri) -> Unit
): JapXPhotoPickerHandle {
    val context = LocalContext.current

    val onResult: (Uri?) -> Unit = { uri ->
        if (uri != null) {
            MediaUriResolver.takePersistablePermission(context, uri)
            onMediaPicked(uri)
        }
    }

    val googlePhotosLauncher = rememberLauncherForActivityResult(
        contract = PickGooglePhotosContract(
            mimeType = if (mediaType == JapXPickerMediaType.IMAGE_AND_VIDEO) "*/*" else mediaType.mimeType,
            extraMimeTypes = if (mediaType == JapXPickerMediaType.IMAGE_AND_VIDEO) arrayOf("video/*", "image/*") else null
        ),
        onResult = onResult
    )

    val systemPhotoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = onResult
    )

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = PickGalleryMediaContract(
            mimeType = if (mediaType == JapXPickerMediaType.IMAGE_AND_VIDEO) "*/*" else mediaType.mimeType,
            extraMimeTypes = if (mediaType == JapXPickerMediaType.IMAGE_AND_VIDEO) arrayOf("video/*", "image/*") else null
        ),
        onResult = onResult
    )

    val getContentFallback = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
        onResult = onResult
    )

    val launchSystemPhotoPicker: () -> Unit = {
        try {
            if (ActivityResultContracts.PickVisualMedia.isPhotoPickerAvailable(context)) {
                systemPhotoPickerLauncher.launch(PickVisualMediaRequest(mediaType.visualMediaType))
            } else {
                getContentFallback.launch(
                    if (mediaType == JapXPickerMediaType.IMAGE_ONLY) "image/*" else "video/*"
                )
            }
        } catch (_: Exception) {
            runCatching {
                getContentFallback.launch(
                    if (mediaType == JapXPickerMediaType.IMAGE_ONLY) "image/*" else "video/*"
                )
            }.onFailure {
                Toast.makeText(context, "Unable to open photo picker", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val launchGooglePhotos: () -> Unit = {
        try {
            if (MediaAccessHelper.isGooglePhotosInstalled(context)) {
                googlePhotosLauncher.launch(Unit)
            } else {
                launchSystemPhotoPicker()
            }
        } catch (_: Exception) {
            launchSystemPhotoPicker()
        }
    }

    val launchDeviceGallery: () -> Unit = {
        try {
            galleryLauncher.launch(Unit)
        } catch (_: Exception) {
            launchSystemPhotoPicker()
        }
    }

    return JapXPhotoPickerHandle(
        launchGooglePhotos = launchGooglePhotos,
        launchSystemPhotoPicker = launchSystemPhotoPicker,
        launchDeviceGallery = launchDeviceGallery
    )
}
