package com.example.core.data

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import androidx.activity.result.contract.ActivityResultContract
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID

object MediaAccessHelper {
    const val GOOGLE_PHOTOS_PACKAGE = "com.google.android.apps.photos"

    fun isGooglePhotosInstalled(context: Context): Boolean {
        return try {
            context.packageManager.getPackageInfo(GOOGLE_PHOTOS_PACKAGE, 0)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun buildGooglePhotosPickerIntent(
        context: Context,
        mimeType: String = "video/*",
        allowMultipleTypes: Array<String>? = null
    ): Intent {
        val storeUri = when {
            mimeType.startsWith("video") -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            mimeType.startsWith("image") -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            else -> MediaStore.Files.getContentUri("external")
        }

        val pickPhotosIntent = Intent(Intent.ACTION_PICK).apply {
            setDataAndType(storeUri, mimeType)
            setPackage(GOOGLE_PHOTOS_PACKAGE)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (allowMultipleTypes != null) {
                putExtra(Intent.EXTRA_MIME_TYPES, allowMultipleTypes)
            }
        }
        if (pickPhotosIntent.resolveActivity(context.packageManager) != null) {
            return pickPhotosIntent
        }

        val getPhotosContentIntent = Intent(Intent.ACTION_GET_CONTENT).apply {
            type = mimeType
            setPackage(GOOGLE_PHOTOS_PACKAGE)
            addCategory(Intent.CATEGORY_OPENABLE)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (allowMultipleTypes != null) {
                putExtra(Intent.EXTRA_MIME_TYPES, allowMultipleTypes)
            }
        }
        if (getPhotosContentIntent.resolveActivity(context.packageManager) != null) {
            return getPhotosContentIntent
        }

        return Intent(Intent.ACTION_GET_CONTENT).apply {
            type = mimeType
            addCategory(Intent.CATEGORY_OPENABLE)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (allowMultipleTypes != null) {
                putExtra(Intent.EXTRA_MIME_TYPES, allowMultipleTypes)
            }
        }
    }

    fun buildDeviceGalleryIntent(
        context: Context,
        mimeType: String = "video/*",
        allowMultipleTypes: Array<String>? = null
    ): Intent {
        val storeUri = when {
            mimeType.startsWith("video") -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            mimeType.startsWith("image") -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            else -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        }
        val pickIntent = Intent(Intent.ACTION_PICK, storeUri).apply {
            type = mimeType
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (allowMultipleTypes != null) {
                putExtra(Intent.EXTRA_MIME_TYPES, allowMultipleTypes)
            }
        }
        if (pickIntent.resolveActivity(context.packageManager) != null) {
            return pickIntent
        }
        return Intent(Intent.ACTION_GET_CONTENT).apply {
            type = mimeType
            addCategory(Intent.CATEGORY_OPENABLE)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (allowMultipleTypes != null) {
                putExtra(Intent.EXTRA_MIME_TYPES, allowMultipleTypes)
            }
        }
    }

    fun createTempCameraPhotoUri(context: Context): Uri {
        val photoDir = File(context.cacheDir, "camera_photos").apply { mkdirs() }
        val photoFile = File(photoDir, "photo_${System.currentTimeMillis()}.jpg")
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            photoFile
        )
    }

    suspend fun persistMediaUriToInternal(
        context: Context,
        sourceUri: Uri
    ): String? = withContext(Dispatchers.IO) {
        if (sourceUri.scheme == "file" && sourceUri.path != null) {
            val existing = File(sourceUri.path!!)
            if (existing.exists() && existing.length() > 0L) {
                return@withContext sourceUri.toString()
            }
        }
        VideoStorageHelper.takePersistableReadPermission(context, sourceUri)
        val mime = runCatching { context.contentResolver.getType(sourceUri).orEmpty() }.getOrDefault("")
        val pathHint = sourceUri.lastPathSegment.orEmpty().lowercase(Locale.US)
        val isVideo = mime.startsWith("video/") ||
            pathHint.endsWith(".mp4") ||
            pathHint.endsWith(".mov") ||
            pathHint.endsWith(".webm")
        if (isVideo) {
            return@withContext runCatching {
                VideoStorageHelper.persistVideoAndThumbnail(context, sourceUri).localVideoUri
            }.getOrNull()
        }

        val imagesDir = File(context.filesDir, "images").apply { mkdirs() }
        val ext = when {
            mime.contains("png", ignoreCase = true) || pathHint.endsWith(".png") -> "png"
            mime.contains("webp", ignoreCase = true) || pathHint.endsWith(".webp") -> "webp"
            else -> "jpg"
        }
        val destFile = File(imagesDir, "img_${UUID.randomUUID()}.$ext")
        val copied = runCatching {
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                FileOutputStream(destFile).use { out ->
                    input.copyTo(out, 64 * 1024)
                }
            }
            destFile.exists() && destFile.length() > 0L
        }.getOrDefault(false)

        if (copied) {
            Uri.fromFile(destFile).toString()
        } else {
            runCatching { destFile.delete() }
            sourceUri.toString()
        }
    }
}

class PickGooglePhotosContract(
    private val mimeType: String = "video/*",
    private val extraMimeTypes: Array<String>? = null
) : ActivityResultContract<Unit, Uri?>() {
    override fun createIntent(context: Context, input: Unit): Intent =
        MediaAccessHelper.buildGooglePhotosPickerIntent(context, mimeType, extraMimeTypes)

    override fun parseResult(resultCode: Int, intent: Intent?): Uri? =
        if (resultCode == Activity.RESULT_OK) intent?.data else null
}

class PickGalleryMediaContract(
    private val mimeType: String = "video/*",
    private val extraMimeTypes: Array<String>? = null
) : ActivityResultContract<Unit, Uri?>() {
    override fun createIntent(context: Context, input: Unit): Intent =
        MediaAccessHelper.buildDeviceGalleryIntent(context, mimeType, extraMimeTypes)

    override fun parseResult(resultCode: Int, intent: Intent?): Uri? =
        if (resultCode == Activity.RESULT_OK) intent?.data else null
}
