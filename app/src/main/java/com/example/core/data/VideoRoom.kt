package com.example.core.data

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import com.example.services.video.VideoModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import androidx.core.net.toUri
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID

@Entity(tableName = "short_videos")
data class VideoEntity(
    @PrimaryKey val id: String,
    val videoUri: String,
    val thumbnailPath: String = "",
    val authorName: String,
    val isVerified: Boolean = true,
    val description: String,
    val topic: String = "Crypto",
    val audioTrack: String = "Original Sound",
    val likesCount: Int = 0,
    val isLiked: Boolean = false,
    val commentsCount: Int = 0,
    val bookmarksCount: Int = 0,
    val isBookmarked: Boolean = false,
    val sharesCount: Int = 0,
    val viewsCount: Int = 0,
    val isFollowingAuthor: Boolean = false,
    val authorAvatarUrl: String = "",
    val sourceWidthPx: Int = 0,
    val sourceHeightPx: Int = 0,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = 0L,
    val volume: Float = 1f,
    val textOverlay: String = "",
    val isUserUploaded: Boolean = false,
    val publicId: String? = null,
    val syncStatus: String = "PUBLISHED",
    val cloudVideoUrl: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "video_comments")
data class VideoCommentEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val videoId: String,
    val authorName: String,
    val text: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Dao
interface VideoDao {
    @Query("SELECT * FROM short_videos ORDER BY isUserUploaded DESC, createdAt DESC")
    fun getAllVideos(): Flow<List<VideoEntity>>

    @Query("SELECT * FROM short_videos WHERE isUserUploaded = 1 ORDER BY createdAt DESC")
    fun getUserUploadedVideos(): Flow<List<VideoEntity>>

    @Query("SELECT COUNT(*) FROM short_videos")
    suspend fun getVideoCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVideo(video: VideoEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertVideos(videos: List<VideoEntity>)

    @Query("SELECT * FROM short_videos WHERE id = :videoId LIMIT 1")
    suspend fun getVideoById(videoId: String): VideoEntity?

    @Query("UPDATE short_videos SET isLiked = :isLiked, likesCount = :likesCount WHERE id = :videoId")
    suspend fun updateLike(videoId: String, isLiked: Boolean, likesCount: Int)

    @Query("UPDATE short_videos SET isBookmarked = :isBookmarked, bookmarksCount = :bookmarksCount WHERE id = :videoId")
    suspend fun updateBookmark(videoId: String, isBookmarked: Boolean, bookmarksCount: Int)

    @Query("UPDATE short_videos SET sharesCount = sharesCount + 1 WHERE id = :videoId")
    suspend fun incrementSharesCount(videoId: String)

    @Query("UPDATE short_videos SET viewsCount = viewsCount + 1 WHERE id = :videoId")
    suspend fun incrementViewsCount(videoId: String)

    @Query("UPDATE short_videos SET viewsCount = :viewsCount, likesCount = :likesCount, bookmarksCount = :bookmarksCount, sharesCount = :sharesCount WHERE id = :videoId")
    suspend fun updateEngagementCounts(
        videoId: String,
        viewsCount: Int,
        likesCount: Int,
        bookmarksCount: Int,
        sharesCount: Int
    )

    @Query("UPDATE short_videos SET isFollowingAuthor = :isFollowing WHERE authorName = :authorName")
    suspend fun updateFollowForAuthor(authorName: String, isFollowing: Boolean)

    @Query("UPDATE short_videos SET commentsCount = commentsCount + 1 WHERE id = :videoId")
    suspend fun incrementCommentsCount(videoId: String)

    @Query("UPDATE short_videos SET publicId = :publicId, syncStatus = :syncStatus, cloudVideoUrl = :cloudVideoUrl WHERE id = :videoId")
    suspend fun updateCloudSync(videoId: String, publicId: String?, syncStatus: String, cloudVideoUrl: String)

    @Query("DELETE FROM short_videos WHERE id = :videoId")
    suspend fun deleteVideo(videoId: String)

    @Query("SELECT * FROM video_comments WHERE videoId = :videoId ORDER BY createdAt DESC")
    fun getCommentsForVideo(videoId: String): Flow<List<VideoCommentEntity>>

    @Insert
    suspend fun insertComment(comment: VideoCommentEntity)
}

data class PersistedVideoResult(
    val localVideoUri: String,
    val thumbnailUri: String,
    val durationMs: Long,
    val widthPx: Int = 0,
    val heightPx: Int = 0
)

data class VideoMetadata(
    val durationMs: Long = 0L,
    val width: Int = 0,
    val height: Int = 0,
    val fileSizeBytes: Long = 0L,
    val previewBitmap: Bitmap? = null,
    val isReadable: Boolean = true
) {
    val qualityLabel: String
        get() {
            val minDim = minOf(width, height)
            return when {
                minDim >= 2160 -> "4K"
                minDim >= 1080 -> "1080p"
                minDim >= 720 -> "720p"
                minDim >= 480 -> "480p"
                minDim > 0 -> "${minDim}p"
                else -> ""
            }
        }
}

object PendingUploadUriStore {
    @Volatile
    private var pendingUri: Uri? = null

    fun set(uri: Uri?) {
        pendingUri = uri
    }

    fun consume(): Uri? {
        val current = pendingUri
        pendingUri = null
        return current
    }
}

class PickGalleryVideoContract : androidx.activity.result.contract.ActivityResultContract<Unit, Uri?>() {
    override fun createIntent(context: Context, input: Unit): Intent {
        return Intent(
            Intent.ACTION_PICK,
            android.provider.MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        ).apply {
            type = "video/*"
        }
    }

    override fun parseResult(resultCode: Int, intent: Intent?): Uri? {
        return if (resultCode == android.app.Activity.RESULT_OK) intent?.data else null
    }
}

data class LocalClipInfo(
    val uri: Uri,
    val title: String,
    val sizeBytes: Long,
    val createdAt: Long
)

object VideoStorageHelper {
    fun createTempCameraVideoFile(context: Context): File {
        val cameraDir = File(context.cacheDir, "camera_videos").apply { mkdirs() }
        return File(cameraDir, "capture_${System.currentTimeMillis()}.mp4")
    }

    fun createTempCameraVideoUriAndFile(context: Context): Pair<Uri, File> {
        val file = createTempCameraVideoFile(context)
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        return uri to file
    }

    fun createTempCameraVideoUri(context: Context): Uri =
        createTempCameraVideoUriAndFile(context).first

    fun takePersistableReadPermission(context: Context, uri: Uri) {
        if (uri.scheme == "content") {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
        }
    }

    suspend fun saveVideoToDeviceGallery(
        context: Context,
        videoFile: File
    ): Uri? = withContext(Dispatchers.IO) {
        if (!videoFile.exists() || videoFile.length() <= 0L) return@withContext null
        runCatching {
            val resolver = context.contentResolver
            val values = android.content.ContentValues().apply {
                put(android.provider.MediaStore.Video.Media.DISPLAY_NAME, "JapX_${System.currentTimeMillis()}.mp4")
                put(android.provider.MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(android.provider.MediaStore.Video.Media.RELATIVE_PATH, "Movies/JapX")
                    put(android.provider.MediaStore.Video.Media.IS_PENDING, 1)
                }
            }
            val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                android.provider.MediaStore.Video.Media.getContentUri(android.provider.MediaStore.VOLUME_EXTERNAL_PRIMARY)
            } else {
                android.provider.MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            }
            val insertedUri = resolver.insert(collection, values) ?: return@withContext null
            resolver.openOutputStream(insertedUri)?.use { out ->
                videoFile.inputStream().use { input ->
                    input.copyTo(out, 256 * 1024)
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val doneValues = android.content.ContentValues().apply {
                    put(android.provider.MediaStore.Video.Media.IS_PENDING, 0)
                }
                resolver.update(insertedUri, doneValues, null, null)
            }
            insertedUri
        }.getOrNull()
    }

    suspend fun listSavedLocalClips(context: Context): List<LocalClipInfo> = withContext(Dispatchers.IO) {
        val dirs = listOf(
            File(context.cacheDir, "camera_videos"),
            File(context.filesDir, "videos")
        )
        dirs.flatMap { dir ->
            dir.listFiles()
                ?.filter { it.isFile && it.length() > 0L }
                ?.map { file ->
                    LocalClipInfo(
                        uri = Uri.fromFile(file),
                        title = file.nameWithoutExtension.replace("capture_", "Camera ").replace("vid_", "Clip "),
                        sizeBytes = file.length(),
                        createdAt = file.lastModified()
                    )
                }.orEmpty()
        }
            .sortedByDescending { it.createdAt }
            .take(12)
    }

    suspend fun getVideoDurationMs(context: Context, uri: Uri): Long =
        extractVideoDurationAndFrame(context, uri).first

    suspend fun getVideoFileSizeBytes(context: Context, uri: Uri): Long = withContext(Dispatchers.IO) {
        try {
            if (uri.scheme == "file" && uri.path != null) {
                return@withContext File(uri.path!!).length()
            }
            context.contentResolver.query(
                uri,
                arrayOf(android.provider.OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(android.provider.OpenableColumns.SIZE)
                    if (idx >= 0 && !cursor.isNull(idx)) {
                        val queriedSize = cursor.getLong(idx)
                        if (queriedSize > 0L) return@withContext queriedSize
                    }
                }
            }
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                if (afd.length > 0L) return@withContext afd.length
            }
            0L
        } catch (_: Exception) {
            0L
        }
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return ""
        val mb = bytes / (1024.0 * 1024.0)
        return if (mb >= 1.0) {
            String.format(Locale.US, "%.1f MB", mb)
        } else {
            val kb = maxOf(1L, bytes / 1024L)
            "$kb KB"
        }
    }

    private const val MAX_UPLOAD_DURATION_MS = 60L * 60L * 1000L

    fun validateVideoSelection(
        meta: VideoMetadata,
        mimeType: String? = null,
        fileName: String? = null
    ): String? {
        val type = mimeType?.lowercase(Locale.US)?.trim().orEmpty()
        val name = fileName?.lowercase(Locale.US)?.trim().orEmpty()
        val hasAllowedMime = type.startsWith("video/") ||
            type == "video/mp4" ||
            type == "video/webm" ||
            type == "video/quicktime" ||
            type == "video/x-m4v"
        val hasAllowedExt = name.isEmpty() ||
            name.endsWith(".mp4") ||
            name.endsWith(".m4v") ||
            name.endsWith(".mov") ||
            name.endsWith(".webm") ||
            name.endsWith(".mkv") ||
            name.endsWith(".3gp")
        if (type.isNotEmpty() && !hasAllowedMime && !hasAllowedExt) {
            return "Unsupported format. Please select .mp4, .mov, or .webm."
        }
        if (!meta.isReadable) {
            return "Could not read selected video file."
        }
        if (meta.fileSizeBytes <= 0L && meta.durationMs <= 0L) {
            return "Selected video appears to be empty."
        }
        if (meta.durationMs > MAX_UPLOAD_DURATION_MS) {
            return "Video exceeds maximum 60 minute duration."
        }
        return null
    }

    suspend fun extractVideoMetadata(
        context: Context,
        uri: Uri
    ): VideoMetadata = withContext(Dispatchers.IO) {
        val fileSize = getVideoFileSizeBytes(context, uri)
        val retriever = MediaMetadataRetriever()
        try {
            if (uri.scheme == "file" && uri.path != null) {
                retriever.setDataSource(uri.path)
            } else {
                retriever.setDataSource(context, uri)
            }
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            val rawWidth = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull() ?: 0
            val rawHeight = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull() ?: 0
            val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                ?.toIntOrNull() ?: 0
            val (width, height) = if (rotation == 90 || rotation == 270) {
                rawHeight to rawWidth
            } else {
                rawWidth to rawHeight
            }
            val frameTimeUs = if (durationMs > 1000L) 500_000L else 0L
            val frame = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                retriever.getScaledFrameAtTime(
                    frameTimeUs,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    1080,
                    1920
                ) ?: retriever.getFrameAtTime(frameTimeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            } else {
                retriever.getFrameAtTime(frameTimeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            } ?: retriever.frameAtTime

            VideoMetadata(
                durationMs = durationMs,
                width = width,
                height = height,
                fileSizeBytes = fileSize,
                previewBitmap = frame,
                isReadable = true
            )
        } catch (_: Exception) {
            val streamReadable = runCatching {
                context.contentResolver.openInputStream(uri)?.use { true } ?: false
            }.getOrDefault(false)
            VideoMetadata(
                fileSizeBytes = fileSize,
                isReadable = streamReadable
            )
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }
    }

    suspend fun extractVideoDurationAndFrame(
        context: Context,
        uri: Uri
    ): Pair<Long, Bitmap?> {
        val meta = extractVideoMetadata(context, uri)
        return meta.durationMs to meta.previewBitmap
    }

    suspend fun persistVideoAndThumbnail(
        context: Context,
        sourceUri: Uri,
        onProgress: (Float) -> Unit = {}
    ): PersistedVideoResult = withContext(Dispatchers.IO) {
        val videosDir = File(context.filesDir, "videos").apply { mkdirs() }
        val thumbsDir = File(context.filesDir, "thumbnails").apply { mkdirs() }
        val uuid = UUID.randomUUID().toString()
        val mimeType = runCatching { context.contentResolver.getType(sourceUri).orEmpty() }.getOrDefault("")
        val pathHint = sourceUri.lastPathSegment.orEmpty().lowercase(Locale.US)
        val ext = when {
            mimeType.contains("webm", ignoreCase = true) || pathHint.endsWith(".webm") -> "webm"
            mimeType.contains("quicktime", ignoreCase = true) || pathHint.endsWith(".mov") -> "mov"
            mimeType.contains("matroska", ignoreCase = true) || pathHint.endsWith(".mkv") -> "mkv"
            mimeType.contains("3gpp", ignoreCase = true) || pathHint.endsWith(".3gp") -> "3gp"
            else -> "mp4"
        }
        val destVideoFile = File(videosDir, "vid_$uuid.$ext")
        val totalBytes = getVideoFileSizeBytes(context, sourceUri)

        // Copy picked/captured URI in 256KB buffered chunks into internal storage so playback stays smooth & survives restarts
        val copiedSuccessfully = if (sourceUri.scheme == "file" && sourceUri.path != null) {
            val srcFile = File(sourceUri.path!!)
            if (!srcFile.exists() || srcFile.length() <= 0L) {
                throw IllegalStateException("Recorded or selected video file is empty")
            }
            val srcLength = srcFile.length().coerceAtLeast(1L)
            srcFile.inputStream().use { input ->
                BufferedOutputStream(FileOutputStream(destVideoFile), 256 * 1024).use { output ->
                    val buffer = ByteArray(256 * 1024)
                    var copied = 0L
                    var lastReported = 0f
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        copied += read
                        val fraction = (copied.toFloat() / srcLength.toFloat()).coerceIn(0f, 1f)
                        if (fraction - lastReported >= 0.03f || fraction >= 1f) {
                            lastReported = fraction
                            onProgress(fraction)
                        }
                    }
                    output.flush()
                }
            }
            true
        } else {
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                BufferedOutputStream(FileOutputStream(destVideoFile), 256 * 1024).use { output ->
                    val buffer = ByteArray(256 * 1024)
                    var copied = 0L
                    var lastReported = 0f
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        copied += read
                        val fraction = if (totalBytes > 0L) {
                            (copied.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                        } else {
                            // Smooth monotonic progress curve when ContentProvider omits file size
                            (copied.toFloat() / (copied.toFloat() + 512f * 1024f)).coerceIn(0.05f, 0.95f)
                        }
                        if (fraction - lastReported >= 0.03f || fraction >= 1f) {
                            lastReported = fraction
                            onProgress(fraction)
                        }
                    }
                    output.flush()
                }
                true
            } ?: false
        }

        if (!copiedSuccessfully || !destVideoFile.exists() || destVideoFile.length() <= 0L) {
            runCatching { destVideoFile.delete() }
            throw IllegalStateException("Unable to read selected video from device")
        }
        onProgress(1f)

        val localVideoUri = Uri.fromFile(destVideoFile).toString()
        var thumbnailUri = ""
        var durationMs = 0L
        var widthPx = 0
        var heightPx = 0

        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(destVideoFile.absolutePath)
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            val rawW = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val rawH = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            if (rotation == 90 || rotation == 270) {
                widthPx = rawH
                heightPx = rawW
            } else {
                widthPx = rawW
                heightPx = rawH
            }

            val frameTimeUs = if (durationMs > 1000L) 500_000L else 0L
            val bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                retriever.getScaledFrameAtTime(
                    frameTimeUs,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    1080,
                    1920
                ) ?: retriever.getFrameAtTime(frameTimeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            } else {
                retriever.getFrameAtTime(frameTimeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            } ?: retriever.frameAtTime

            if (bitmap != null) {
                val thumbFile = File(thumbsDir, "thumb_$uuid.jpg")
                FileOutputStream(thumbFile).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
                }
                bitmap.recycle()
                thumbnailUri = Uri.fromFile(thumbFile).toString()
            }
        } catch (_: Exception) {
            // Thumbnail extraction is best-effort
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }

        PersistedVideoResult(
            localVideoUri = localVideoUri,
            thumbnailUri = thumbnailUri,
            durationMs = durationMs,
            widthPx = widthPx,
            heightPx = heightPx
        )
    }
}

class VideoRepository(private val videoDao: VideoDao) {

    val allVideos: Flow<List<VideoModel>> = videoDao.getAllVideos().map { list ->
        list.map { it.toVideoModel() }
    }

    val userUploadedVideos: Flow<List<VideoModel>> = videoDao.getUserUploadedVideos().map { list ->
        list.map { it.toVideoModel() }
    }

    suspend fun ensureSeeded(packageName: String = com.example.services.video.VideoService.DEFAULT_PACKAGE_NAME) {
        val now = System.currentTimeMillis()
        val vibelyDemoUri = com.example.services.video.VideoService.buildVibelyDemoUri(packageName)
        val seedVideos = listOf(
            VideoEntity(
                id = "seed_v1",
                videoUri = vibelyDemoUri,
                thumbnailPath = "https://images.unsplash.com/photo-1611162617474-5b21e879e113?w=500&q=80",
                authorName = "Aris.Crypto",
                isVerified = true,
                description = "Vibely HD engine live on #JapX. Encrypted chats integrated directly with your Japcoinpay wallet! #Crypto",
                topic = "Crypto",
                audioTrack = "Original Audio - Aris Studio",
                likesCount = 24800,
                commentsCount = 1402,
                bookmarksCount = 3120,
                sharesCount = 890,
                viewsCount = 184200,
                isFollowingAuthor = true,
                authorAvatarUrl = "https://images.unsplash.com/photo-1534528741775-53994a69daeb?w=200&q=80",
                createdAt = now - 5_000L
            ),
            VideoEntity(
                id = "seed_v2",
                videoUri = "https://flutter.github.io/assets-for-api-docs/assets/videos/butterfly.mp4",
                thumbnailPath = "https://images.unsplash.com/photo-1616469829941-c7200edec809?w=500&q=80",
                authorName = "Jap.Community",
                isVerified = true,
                description = "Exploring the latest updates in our secure ecosystem. Drop a tip if you found this helpful! #JapCoin #Web3",
                topic = "Tech",
                audioTrack = "Secure Vibes - Jap Audio",
                likesCount = 23900,
                commentsCount = 1417,
                bookmarksCount = 1940,
                sharesCount = 615,
                viewsCount = 142900,
                isFollowingAuthor = false,
                authorAvatarUrl = "https://images.unsplash.com/photo-1506794778202-cad84cf45f1d?w=200&q=80",
                createdAt = now - 10_000L
            ),
            VideoEntity(
                id = "seed_v3",
                videoUri = "https://flutter.github.io/assets-for-api-docs/assets/videos/bee.mp4",
                thumbnailPath = "https://images.unsplash.com/photo-1516280440502-124b61b58a14?w=500&q=80",
                authorName = "Vortex.Tech",
                isVerified = true,
                description = "Seamlessly switch between your private messages and the global feed. The future of decentralized social is here. #Tech",
                topic = "Tech",
                audioTrack = "Tech Sounds - Vortex",
                likesCount = 22000,
                commentsCount = 1432,
                bookmarksCount = 2750,
                sharesCount = 740,
                viewsCount = 119400,
                isFollowingAuthor = true,
                authorAvatarUrl = "https://images.unsplash.com/photo-1517841905240-472988babdf9?w=200&q=80",
                createdAt = now - 15_000L
            ),
            VideoEntity(
                id = "seed_v4",
                videoUri = vibelyDemoUri,
                thumbnailPath = "https://images.unsplash.com/photo-1542204165-65bf26472b9b?w=500&q=80",
                authorName = "Crypto.Ninja",
                isVerified = true,
                description = "Market analysis for today. JAP is showing strong resistance at the 1.20 mark. #CryptoTrading #Crypto",
                topic = "Crypto",
                audioTrack = "LoFi Beats - Ninja",
                likesCount = 21100,
                commentsCount = 1447,
                bookmarksCount = 1520,
                sharesCount = 430,
                viewsCount = 96800,
                isFollowingAuthor = false,
                authorAvatarUrl = "https://images.unsplash.com/photo-1507003211169-0a1dd7228f2d?w=200&q=80",
                createdAt = now - 20_000L
            ),
            VideoEntity(
                id = "seed_v5",
                videoUri = "https://flutter.github.io/assets-for-api-docs/assets/videos/butterfly.mp4",
                thumbnailPath = "https://images.unsplash.com/photo-1550745165-9bc0b252726f?w=500&q=80",
                authorName = "Jap.Official",
                isVerified = true,
                description = "Sneak peek of the Creator Studio short-video tools built for the next generation of digital artists. #Creator #Art",
                topic = "Art",
                audioTrack = "Cinematic Track - Official",
                likesCount = 20200,
                commentsCount = 1462,
                bookmarksCount = 4180,
                sharesCount = 1120,
                viewsCount = 165300,
                isFollowingAuthor = true,
                authorAvatarUrl = "https://images.unsplash.com/photo-1539571696357-5a69c17a67c6?w=200&q=80",
                createdAt = now - 25_000L
            )
        )
        if (videoDao.getVideoCount() == 0) {
            videoDao.insertVideos(seedVideos)
        } else {
            seedVideos.forEach { seed ->
                val existing = videoDao.getVideoById(seed.id)
                if (existing != null && (
                        existing.videoUri.contains("commondatastorage.googleapis.com") ||
                        existing.videoUri.contains("320x180") ||
                        existing.videoUri.contains("w3schools.com") ||
                        existing.videoUri.contains("media.w3.org")
                    )
                ) {
                    videoDao.insertVideo(existing.copy(videoUri = seed.videoUri))
                }
            }
        }
    }

    suspend fun addUploadedVideo(
        videoUri: String,
        thumbnailPath: String,
        authorName: String,
        description: String,
        topic: String,
        audioTrack: String,
        trimStartMs: Long = 0L,
        trimEndMs: Long = 0L,
        volume: Float = 1f,
        textOverlay: String = "",
        sourceWidthPx: Int = 0,
        sourceHeightPx: Int = 0,
        publicId: String? = null,
        syncStatus: String = "LOCAL_DRAFT",
        cloudVideoUrl: String = ""
    ): VideoModel {
        val entity = VideoEntity(
            id = "user_${UUID.randomUUID()}",
            videoUri = videoUri,
            thumbnailPath = thumbnailPath,
            authorName = authorName,
            isVerified = true,
            description = description.ifBlank { "New short video on #JapX #Short" },
            topic = topic,
            audioTrack = audioTrack.ifBlank { "Original Sound - $authorName" },
            likesCount = 0,
            isLiked = false,
            commentsCount = 0,
            bookmarksCount = 0,
            isBookmarked = false,
            sharesCount = 0,
            isFollowingAuthor = true,
            sourceWidthPx = sourceWidthPx,
            sourceHeightPx = sourceHeightPx,
            trimStartMs = trimStartMs,
            trimEndMs = trimEndMs,
            volume = volume,
            textOverlay = textOverlay,
            isUserUploaded = true,
            publicId = publicId,
            syncStatus = syncStatus,
            cloudVideoUrl = cloudVideoUrl,
            createdAt = System.currentTimeMillis()
        )
        videoDao.insertVideo(entity)
        return entity.toVideoModel()
    }

    suspend fun markVideoSynced(videoId: String, publicId: String?, cloudVideoUrl: String) {
        videoDao.updateCloudSync(
            videoId = videoId,
            publicId = publicId,
            syncStatus = "PUBLISHED",
            cloudVideoUrl = cloudVideoUrl
        )
    }

    suspend fun toggleLike(videoId: String) {
        val existing = videoDao.getVideoById(videoId) ?: return
        val newLiked = !existing.isLiked
        val newCount = if (newLiked) existing.likesCount + 1 else maxOf(0, existing.likesCount - 1)
        videoDao.updateLike(videoId, newLiked, newCount)
    }

    suspend fun toggleBookmark(videoId: String) {
        val existing = videoDao.getVideoById(videoId) ?: return
        val newBookmarked = !existing.isBookmarked
        val newCount = if (newBookmarked) existing.bookmarksCount + 1 else maxOf(0, existing.bookmarksCount - 1)
        videoDao.updateBookmark(videoId, newBookmarked, newCount)
    }

    suspend fun recordShare(videoId: String) {
        videoDao.incrementSharesCount(videoId)
    }

    suspend fun recordView(videoId: String) {
        videoDao.incrementViewsCount(videoId)
    }

    suspend fun applyCloudEngagement(
        videoId: String,
        viewsCount: Int,
        likesCount: Int,
        bookmarksCount: Int,
        sharesCount: Int
    ) {
        videoDao.updateEngagementCounts(
            videoId = videoId,
            viewsCount = viewsCount,
            likesCount = likesCount,
            bookmarksCount = bookmarksCount,
            sharesCount = sharesCount
        )
    }

    suspend fun toggleFollowAuthor(authorName: String, currentlyFollowing: Boolean) {
        videoDao.updateFollowForAuthor(authorName, !currentlyFollowing)
    }

    suspend fun setFollowForAuthor(authorName: String, isFollowing: Boolean) {
        videoDao.updateFollowForAuthor(authorName, isFollowing)
    }

    fun getComments(videoId: String): Flow<List<VideoCommentEntity>> =
        videoDao.getCommentsForVideo(videoId)

    suspend fun addComment(videoId: String, authorName: String, text: String) {
        if (text.isBlank()) return
        videoDao.insertComment(
            VideoCommentEntity(
                videoId = videoId,
                authorName = authorName,
                text = text.trim()
            )
        )
        videoDao.incrementCommentsCount(videoId)
    }

    suspend fun deleteVideo(videoId: String) {
        val existing = videoDao.getVideoById(videoId)
        if (existing != null && existing.isUserUploaded) {
            runCatching {
                existing.videoUri.toUri().path?.let { File(it).delete() }
                if (existing.thumbnailPath.isNotEmpty()) {
                    existing.thumbnailPath.toUri().path?.let { File(it).delete() }
                }
            }
            videoDao.deleteVideo(videoId)
        }
    }
}

fun formatCompactCount(count: Int): String {
    return when {
        count >= 1_000_000 -> String.format(Locale.US, "%.1fM", count / 1_000_000f)
        count >= 1_000 -> String.format(Locale.US, "%.1fk", count / 1_000f)
        else -> count.toString()
    }
}

fun VideoEntity.toVideoModel(): VideoModel = VideoModel(
    id = id,
    url = videoUri,
    authorName = authorName,
    isVerified = isVerified,
    description = description,
    likes = formatCompactCount(likesCount),
    comments = commentsCount.toString(),
    audioTrack = audioTrack,
    thumbnailUrl = thumbnailPath,
    topic = topic,
    likesCount = likesCount,
    isLiked = isLiked,
    commentsCount = commentsCount,
    bookmarksCount = bookmarksCount,
    isBookmarked = isBookmarked,
    sharesCount = sharesCount,
    viewsCount = viewsCount,
    isFollowingAuthor = isFollowingAuthor,
    authorAvatarUrl = authorAvatarUrl,
    sourceWidthPx = sourceWidthPx,
    sourceHeightPx = sourceHeightPx,
    trimStartMs = trimStartMs,
    trimEndMs = trimEndMs,
    volume = volume,
    textOverlay = textOverlay,
    isUserUploaded = isUserUploaded,
    publicId = publicId,
    syncStatus = syncStatus
)
