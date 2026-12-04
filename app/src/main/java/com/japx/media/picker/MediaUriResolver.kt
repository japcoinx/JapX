package com.japx.media.picker

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import com.example.core.data.LocalClipInfo
import com.example.core.data.VideoMetadata
import com.example.core.data.VideoStorageHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

data class ResolvedMediaInfo(
    val uri: Uri,
    val displayName: String,
    val mimeType: String,
    val isVideo: Boolean,
    val durationMs: Long = 0L,
    val widthPx: Int = 0,
    val heightPx: Int = 0,
    val fileSizeBytes: Long = 0L,
    val qualityLabel: String = "",
    val previewBitmap: Bitmap? = null,
    val isReadable: Boolean = true,
    val validationError: String? = null
)

object MediaUriResolver {

    fun takePersistablePermission(context: Context, uri: Uri) {
        if (uri.scheme == "content") {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
        }
    }

    suspend fun resolve(context: Context, uri: Uri): ResolvedMediaInfo = withContext(Dispatchers.IO) {
        takePersistablePermission(context, uri)
        val mimeType = runCatching { context.contentResolver.getType(uri).orEmpty() }.getOrDefault("")
        val displayName = queryDisplayName(context, uri) ?: uri.lastPathSegment.orEmpty().ifBlank { "media_item" }
        val fileSize = VideoStorageHelper.getVideoFileSizeBytes(context, uri)

        val lowerMime = mimeType.lowercase(Locale.US)
        val lowerName = displayName.lowercase(Locale.US)
        val isVideo = lowerMime.startsWith("video/") ||
            lowerName.endsWith(".mp4") ||
            lowerName.endsWith(".mov") ||
            lowerName.endsWith(".m4v") ||
            lowerName.endsWith(".webm") ||
            lowerName.endsWith(".mkv") ||
            lowerName.endsWith(".3gp")

        if (isVideo) {
            val meta = VideoStorageHelper.extractVideoMetadata(context, uri)
            val err = VideoStorageHelper.validateVideoSelection(
                meta = meta,
                mimeType = mimeType,
                fileName = displayName
            )
            return@withContext ResolvedMediaInfo(
                uri = uri,
                displayName = displayName,
                mimeType = mimeType.ifBlank { "video/mp4" },
                isVideo = true,
                durationMs = meta.durationMs,
                widthPx = meta.width,
                heightPx = meta.height,
                fileSizeBytes = maxOf(fileSize, meta.fileSizeBytes),
                qualityLabel = meta.qualityLabel,
                previewBitmap = meta.previewBitmap,
                isReadable = meta.isReadable,
                validationError = err
            )
        } else {
            val readable = runCatching {
                if (uri.scheme == "file" && uri.path != null) {
                    File(uri.path!!).exists()
                } else {
                    context.contentResolver.openInputStream(uri)?.use { true } ?: false
                }
            }.getOrDefault(false)
            return@withContext ResolvedMediaInfo(
                uri = uri,
                displayName = displayName,
                mimeType = mimeType.ifBlank { "image/jpeg" },
                isVideo = false,
                fileSizeBytes = fileSize,
                isReadable = readable,
                validationError = if (readable) null else "Selected file cannot be read."
            )
        }
    }

    suspend fun extractFrameAtTime(
        context: Context,
        uri: Uri,
        timeUs: Long,
        maxWidth: Int = 720,
        maxHeight: Int = 1280
    ): Bitmap? = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            if (uri.scheme == "file" && uri.path != null) {
                retriever.setDataSource(uri.path)
            } else {
                retriever.setDataSource(context, uri)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                retriever.getScaledFrameAtTime(
                    timeUs,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    maxWidth,
                    maxHeight
                ) ?: retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            } else {
                retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            }
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    suspend fun copyToFile(
        context: Context,
        sourceUri: Uri,
        destFile: File,
        onProgress: (Float) -> Unit = {}
    ): Boolean = withContext(Dispatchers.IO) {
        val totalBytes = VideoStorageHelper.getVideoFileSizeBytes(context, sourceUri)
        val buffer = ByteArray(256 * 1024)
        var copied = 0L
        var lastReported = 0f

        val success = if (sourceUri.scheme == "file" && sourceUri.path != null) {
            val src = File(sourceUri.path!!)
            if (!src.exists() || src.length() <= 0L) return@withContext false
            val srcLen = src.length().coerceAtLeast(1L)
            src.inputStream().use { input ->
                BufferedOutputStream(FileOutputStream(destFile), 256 * 1024).use { output ->
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        copied += read
                        val frac = (copied.toFloat() / srcLen.toFloat()).coerceIn(0f, 1f)
                        if (frac - lastReported >= 0.03f || frac >= 1f) {
                            lastReported = frac
                            onProgress(frac)
                        }
                    }
                    output.flush()
                }
            }
            true
        } else {
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                BufferedOutputStream(FileOutputStream(destFile), 256 * 1024).use { output ->
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        copied += read
                        val frac = if (totalBytes > 0L) {
                            (copied.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                        } else {
                            (copied.toFloat() / (copied.toFloat() + 512f * 1024f)).coerceIn(0.05f, 0.95f)
                        }
                        if (frac - lastReported >= 0.03f || frac >= 1f) {
                            lastReported = frac
                            onProgress(frac)
                        }
                    }
                    output.flush()
                }
                true
            } ?: false
        }

        if (success && destFile.exists() && destFile.length() > 0L) {
            onProgress(1f)
            true
        } else {
            runCatching { destFile.delete() }
            false
        }
    }

    suspend fun listRecentClips(context: Context): List<LocalClipInfo> =
        VideoStorageHelper.listSavedLocalClips(context)

    fun toVideoMetadata(info: ResolvedMediaInfo): VideoMetadata = VideoMetadata(
        durationMs = info.durationMs,
        width = info.widthPx,
        height = info.heightPx,
        fileSizeBytes = info.fileSizeBytes,
        previewBitmap = info.previewBitmap,
        isReadable = info.isReadable
    )

    private fun queryDisplayName(context: Context, uri: Uri): String? {
        if (uri.scheme == "file" && uri.path != null) {
            return File(uri.path!!).name
        }
        return runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0 && !cursor.isNull(idx)) cursor.getString(idx) else null
                } else {
                    null
                }
            }
        }.getOrNull()
    }
}
