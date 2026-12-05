package com.example.features.mediastudio

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.example.core.network.CompletedPartDto
import com.example.core.network.JapXCloudApi
import com.example.core.network.JapXCloudApiClient
import com.example.core.network.JapXCloudSessionStore
import com.example.core.network.MultipartAbortRequest
import com.example.core.network.MultipartCompleteRequest
import com.example.core.network.MultipartInitiateRequest
import com.example.core.network.MultipartPresignPartsRequest
import com.example.core.network.VideoCreateRequest
import com.example.core.network.VideoItemDto
import com.example.core.network.VideoPresignRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okio.BufferedSink
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.util.Locale

/**
 * Authenticated S3 + Vibely backend publisher supporting:
 * 1) Single-object S3 presigned PUT (`<= 50 MiB`)
 * 2) Multipart resumable S3 upload (`> 50 MiB` up to `50 GiB`) with abort cleanup on failure
 * 3) Thumbnail presign upload (`/api/videos/upload/presign-thumbnail`)
 * 4) Multi-photo post creation (`mediaKind = "PHOTO"`)
 * 5) Post registration (`POST /api/videos`) + bounded processing status verification (`GET /api/videos/{publicId}`)
 *
 * Security invariants:
 * - No hardcoded bearer tokens or AWS credentials.
 * - S3 presigned PUT requests use [JapXCloudApiClient.directStorageClient] and never attach `Authorization`.
 */
class VibelyVideoPublisher(
    private val context: Context,
    private val apiBaseUrl: String = JapXCloudSessionStore.currentBaseUrl(),
    private val accessToken: () -> String = { JapXCloudSessionStore.currentToken() },
    private val http: OkHttpClient = JapXCloudApiClient.directStorageClient
) {

    data class PublishResult(
        val publicId: String?,
        val playbackUrl: String = "",
        val thumbnailUrl: String = "",
        val processingStatus: String = "READY",
        val responseJson: String = ""
    )

    companion object {
        const val MAX_SINGLE_PUT_BYTES: Long = 5L * 1024L * 1024L * 1024L
        const val MULTIPART_THRESHOLD_BYTES: Long = 50L * 1024L * 1024L
        const val MIN_MULTIPART_PART_BYTES: Long = 5L * 1024L * 1024L
        const val DEFAULT_MULTIPART_PART_BYTES: Long = 10L * 1024L * 1024L
        const val MAX_MULTIPART_BYTES: Long = 50L * 1024L * 1024L * 1024L

        val SUPPORTED_VIDEO_MIMES = setOf("video/mp4", "video/webm", "video/quicktime")
        val SUPPORTED_IMAGE_MIMES = setOf("image/jpeg", "image/png", "image/webp")

        fun validatePublishInputs(
            apiBaseUrl: String,
            token: String,
            title: String,
            fileSizeBytes: Long
        ): String? {
            if (apiBaseUrl.isBlank() || !JapXCloudSessionStore.isValidApiBaseUrl(apiBaseUrl)) {
                return "Configure a valid HTTPS JapX Cloud API URL (e.g. https://api.japx.app/)."
            }
            if (title.isBlank()) {
                return "A title is required."
            }
            if (token.isBlank()) {
                return "Sign in to JapX before uploading."
            }
            if (fileSizeBytes <= 0L) {
                return "Selected media is empty."
            }
            if (fileSizeBytes >= MAX_SINGLE_PUT_BYTES) {
                return "This file requires the multipart upload adapter."
            }
            return null
        }

        fun validateMultipartInputs(
            apiBaseUrl: String,
            token: String,
            title: String,
            fileSizeBytes: Long
        ): String? {
            if (apiBaseUrl.isBlank() || !JapXCloudSessionStore.isValidApiBaseUrl(apiBaseUrl)) {
                return "Configure a valid HTTPS JapX Cloud API URL (e.g. https://api.japx.app/)."
            }
            if (title.isBlank()) {
                return "A title is required."
            }
            if (token.isBlank()) {
                return "Sign in to JapX before uploading."
            }
            if (fileSizeBytes <= 0L) {
                return "Selected media is empty."
            }
            if (fileSizeBytes > MAX_MULTIPART_BYTES) {
                return "Selected video exceeds maximum 50 GiB upload limit."
            }
            return null
        }

        fun calculateMultipartRanges(
            fileSizeBytes: Long,
            requestedPartSizeBytes: Long = DEFAULT_MULTIPART_PART_BYTES
        ): List<Pair<Long, Long>> {
            if (fileSizeBytes <= 0L) return emptyList()
            val effectivePartSize = maxOf(requestedPartSizeBytes, MIN_MULTIPART_PART_BYTES)
            val ranges = mutableListOf<Pair<Long, Long>>()
            var offset = 0L
            while (offset < fileSizeBytes) {
                val len = minOf(effectivePartSize, fileSizeBytes - offset)
                ranges += offset to len
                offset += len
            }
            return ranges
        }
    }

    suspend fun publishVideo(
        uri: Uri,
        title: String,
        description: String,
        privacy: String = "everyone",
        topic: String? = null,
        thumbnailUri: Uri? = null,
        onProgress: (Int) -> Unit = {}
    ): PublishResult = withContext(Dispatchers.IO) {
        require(title.isNotBlank()) { "A title is required." }
        onProgress(3)
        val mime = resolveVideoMime(uri)
        val ext = when (mime) {
            "video/webm" -> "webm"
            "video/quicktime" -> "mov"
            else -> "mp4"
        }
        val localFile = copyUriToCache(uri, "japx_upload_${System.currentTimeMillis()}.$ext")
        val thumbFile = thumbnailUri?.let { thumb ->
            runCatching {
                copyUriToCache(thumb, "japx_thumb_${System.currentTimeMillis()}.jpg")
            }.getOrNull()
        }
        try {
            val durationSeconds = readDurationSecondsFromUriOrFile(uri, localFile)
            publishVideoFile(
                videoFile = localFile,
                mimeType = mime,
                thumbnailFile = thumbFile,
                title = title,
                description = description,
                privacy = privacy,
                topic = topic,
                durationSecondsOverride = durationSeconds,
                onProgress = onProgress
            )
        } finally {
            runCatching { localFile.delete() }
            runCatching { thumbFile?.delete() }
        }
    }

    suspend fun publishVideoFile(
        videoFile: File,
        mimeType: String = "video/mp4",
        thumbnailFile: File? = null,
        title: String,
        description: String,
        privacy: String = "everyone",
        topic: String? = null,
        durationSecondsOverride: Int? = null,
        onProgress: (Int) -> Unit = {}
    ): PublishResult = withContext(Dispatchers.IO) {
        val base = apiBaseUrl.trim().takeIf { JapXCloudSessionStore.isValidApiBaseUrl(it) }
            ?: error("Configure a valid HTTPS JapX Cloud API URL (default: https://api.japx.app/).")
        val token = accessToken().takeIf { it.isNotBlank() }
            ?: error("Sign in to JapX Cloud before uploading.")
        require(title.isNotBlank()) { "A title is required." }
        require(videoFile.exists() && videoFile.length() > 0L) { "Selected video is empty." }

        val fileSize = videoFile.length()
        validateMultipartInputs(base, token, title, fileSize)?.let { error(it) }

        val resolvedMime = mimeType.lowercase(Locale.US)
            .takeIf { it in SUPPORTED_VIDEO_MIMES }
            ?: "video/mp4"
        val durationSeconds = durationSecondsOverride?.takeIf { it > 0 }
            ?: readDurationSecondsFromFile(videoFile)
        require(durationSeconds > 0) { "Could not read video duration." }

        val api = createScopedApi(base, token)
        onProgress(6)

        val uploadedThumbnailUrl = thumbnailFile
            ?.takeIf { it.exists() && it.length() > 0L }
            ?.let { uploadThumbnailFile(api, it) }
        onProgress(12)

        val playbackUrl = if (fileSize > MULTIPART_THRESHOLD_BYTES || fileSize >= MAX_SINGLE_PUT_BYTES) {
            uploadViaMultipart(
                api = api,
                file = videoFile,
                mimeType = resolvedMime,
                onUploadProgress = { pct -> onProgress((12 + (pct * 0.72f)).toInt().coerceIn(12, 84)) }
            )
        } else {
            uploadViaSinglePresign(
                api = api,
                file = videoFile,
                mimeType = resolvedMime,
                onUploadProgress = { pct -> onProgress((12 + (pct * 0.72f)).toInt().coerceIn(12, 84)) }
            )
        }

        onProgress(88)
        val createRequest = VideoCreateRequest(
            title = title.trim().take(120),
            description = description.trim().take(1000),
            videoUrl = playbackUrl,
            durationSeconds = durationSeconds,
            thumbnailUrl = uploadedThumbnailUrl,
            studioDraft = false,
            privacy = privacy,
            mediaKind = "VIDEO",
            topic = topic?.takeIf { it.isNotBlank() }
        )
        val created = JapXCloudApiClient.unwrap(
            api.createVideo(createRequest),
            "Create video post"
        )

        onProgress(95)
        val publicId = created.resolvedPublicId().takeIf { it.isNotBlank() }
        val verifiedItem = if (publicId != null) {
            pollProcessingStatus(api, publicId, fallback = created)
        } else {
            created
        }
        onProgress(100)

        PublishResult(
            publicId = verifiedItem.resolvedPublicId().takeIf { it.isNotBlank() } ?: publicId,
            playbackUrl = verifiedItem.resolvedVideoUrl().ifBlank { playbackUrl },
            thumbnailUrl = verifiedItem.thumbnailUrl ?: uploadedThumbnailUrl.orEmpty(),
            processingStatus = verifiedItem.resolvedProcessingState(),
            responseJson = JapXCloudApiClient.moshi.adapter(VideoItemDto::class.java).toJson(verifiedItem)
        )
    }

    suspend fun publishPhotoPost(
        uris: List<Uri>,
        title: String,
        description: String,
        privacy: String = "everyone",
        topic: String? = null,
        onProgress: (Int) -> Unit = {}
    ): PublishResult = withContext(Dispatchers.IO) {
        val base = apiBaseUrl.trim().takeIf { JapXCloudSessionStore.isValidApiBaseUrl(it) }
            ?: error("Configure a valid HTTPS JapX Cloud API URL (default: https://api.japx.app/).")
        require(uris.isNotEmpty()) { "Select at least one photo." }
        require(title.isNotBlank()) { "A title is required." }
        val token = accessToken().takeIf { it.isNotBlank() }
            ?: error("Sign in to JapX Cloud before uploading.")

        val api = createScopedApi(base, token)
        val uploadedPhotoUrls = mutableListOf<String>()
        val total = uris.size.coerceAtLeast(1)

        uris.forEachIndexed { index, uri ->
            val mime = context.contentResolver.getType(uri)
                ?.lowercase(Locale.US)
                ?.takeIf { it in SUPPORTED_IMAGE_MIMES }
                ?: "image/jpeg"
            val ext = when (mime) {
                "image/png" -> "png"
                "image/webp" -> "webp"
                else -> "jpg"
            }
            val localFile = copyUriToCache(uri, "japx_photo_${System.currentTimeMillis()}_$index.$ext")
            try {
                require(localFile.length() > 0L) { "Selected photo is empty." }
                require(localFile.length() < MAX_SINGLE_PUT_BYTES) {
                    "Selected photo exceeds maximum single upload limit."
                }
                val presign = JapXCloudApiClient.unwrap(
                    api.presignThumbnailUpload(
                        VideoPresignRequest(
                            contentType = mime,
                            fileName = localFile.name,
                            fileSizeBytes = localFile.length()
                        )
                    ),
                    "Presign photo upload"
                )
                val signedContentType = presign.contentType?.takeIf { it.isNotBlank() } ?: mime
                putFileToS3(
                    presignedUrl = presign.uploadUrl,
                    file = localFile,
                    offset = 0L,
                    length = localFile.length(),
                    contentType = signedContentType
                )
                uploadedPhotoUrls += presign.playbackUrl
                val pct = 15 + (((index + 1) * 70) / total)
                onProgress(pct.coerceIn(15, 85))
            } finally {
                runCatching { localFile.delete() }
            }
        }

        val created = JapXCloudApiClient.unwrap(
            api.createVideo(
                VideoCreateRequest(
                    title = title.trim().take(120),
                    description = description.trim().take(1000),
                    thumbnailUrl = uploadedPhotoUrls.firstOrNull(),
                    studioDraft = false,
                    privacy = privacy,
                    mediaKind = "PHOTO",
                    photoUrls = uploadedPhotoUrls,
                    topic = topic?.takeIf { it.isNotBlank() }
                )
            ),
            "Create photo post"
        )
        onProgress(100)

        PublishResult(
            publicId = created.resolvedPublicId().takeIf { it.isNotBlank() },
            playbackUrl = created.resolvedVideoUrl(),
            thumbnailUrl = created.thumbnailUrl ?: uploadedPhotoUrls.firstOrNull().orEmpty(),
            processingStatus = created.resolvedProcessingState(),
            responseJson = JapXCloudApiClient.moshi.adapter(VideoItemDto::class.java).toJson(created)
        )
    }

    private suspend fun uploadThumbnailFile(api: JapXCloudApi, file: File): String? = runCatching {
        val ext = file.extension.lowercase(Locale.US)
        val mime = when (ext) {
            "png" -> "image/png"
            "webp" -> "image/webp"
            else -> "image/jpeg"
        }
        val presign = JapXCloudApiClient.unwrap(
            api.presignThumbnailUpload(
                VideoPresignRequest(
                    contentType = mime,
                    fileName = file.name,
                    fileSizeBytes = file.length()
                )
            ),
            "Presign thumbnail upload"
        )
        val signedContentType = presign.contentType?.takeIf { it.isNotBlank() } ?: mime
        putFileToS3(
            presignedUrl = presign.uploadUrl,
            file = file,
            offset = 0L,
            length = file.length(),
            contentType = signedContentType
        )
        presign.playbackUrl.takeIf { it.isNotBlank() }
    }.getOrNull()

    private suspend fun uploadViaSinglePresign(
        api: JapXCloudApi,
        file: File,
        mimeType: String,
        onUploadProgress: (Int) -> Unit
    ): String {
        val presign = JapXCloudApiClient.unwrap(
            api.presignVideoUpload(
                VideoPresignRequest(
                    contentType = mimeType,
                    fileName = file.name,
                    fileSizeBytes = file.length()
                )
            ),
            "Presign video upload"
        )
        val signedContentType = presign.contentType?.takeIf { it.isNotBlank() } ?: mimeType
        putFileToS3(
            presignedUrl = presign.uploadUrl,
            file = file,
            offset = 0L,
            length = file.length(),
            contentType = signedContentType,
            onBytesTransferred = { written ->
                val pct = ((written * 100L) / file.length().coerceAtLeast(1L)).toInt().coerceIn(0, 100)
                onUploadProgress(pct)
            }
        )
        return presign.playbackUrl
    }

    private suspend fun uploadViaMultipart(
        api: JapXCloudApi,
        file: File,
        mimeType: String,
        onUploadProgress: (Int) -> Unit
    ): String {
        val totalBytes = file.length()
        val initResponse = JapXCloudApiClient.unwrap(
            api.initiateMultipartUpload(
                MultipartInitiateRequest(
                    contentType = mimeType,
                    fileName = file.name,
                    fileSizeBytes = totalBytes
                )
            ),
            "Initiate multipart upload"
        )
        val partRanges = calculateMultipartRanges(totalBytes, initResponse.partSizeBytes)
        require(partRanges.isNotEmpty()) { "Multipart range calculation failed." }

        val partNumbers = (1..partRanges.size).toList()
        val presignParts = JapXCloudApiClient.unwrap(
            api.presignMultipartParts(
                MultipartPresignPartsRequest(
                    uploadId = initResponse.uploadId,
                    objectKey = initResponse.objectKey,
                    partNumbers = partNumbers
                )
            ),
            "Presign multipart parts"
        )
        val urlByPart = presignParts.resolvedParts().associate { it.partNumber to it.uploadUrl }
        val completedParts = mutableListOf<CompletedPartDto>()
        var uploadedBeforeCurrentPart = 0L
        val signedContentType = initResponse.contentType?.takeIf { it.isNotBlank() } ?: mimeType

        try {
            partRanges.forEachIndexed { index, (offset, length) ->
                val partNumber = index + 1
                val partUrl = urlByPart[partNumber]
                    ?: error("Missing presigned URL for multipart chunk $partNumber.")

                val eTag = putFileToS3(
                    presignedUrl = partUrl,
                    file = file,
                    offset = offset,
                    length = length,
                    contentType = signedContentType,
                    onBytesTransferred = { writtenInPart ->
                        val totalWritten = uploadedBeforeCurrentPart + writtenInPart
                        val pct = ((totalWritten * 100L) / totalBytes.coerceAtLeast(1L)).toInt().coerceIn(0, 100)
                        onUploadProgress(pct)
                    }
                )
                uploadedBeforeCurrentPart += length
                completedParts += CompletedPartDto(partNumber = partNumber, eTag = eTag)
            }

            val completed = JapXCloudApiClient.unwrap(
                api.completeMultipartUpload(
                    MultipartCompleteRequest(
                        uploadId = initResponse.uploadId,
                        objectKey = initResponse.objectKey,
                        parts = completedParts
                    )
                ),
                "Complete multipart upload"
            )
            return completed.playbackUrl.ifBlank { initResponse.playbackUrl }
        } catch (t: Throwable) {
            withContext(NonCancellable) {
                runCatching {
                    api.abortMultipartUpload(
                        MultipartAbortRequest(
                            uploadId = initResponse.uploadId,
                            objectKey = initResponse.objectKey
                        )
                    )
                }
            }
            throw t
        }
    }

    private fun putFileToS3(
        presignedUrl: String,
        file: File,
        offset: Long,
        length: Long,
        contentType: String,
        onBytesTransferred: (Long) -> Unit = {}
    ): String {
        val body = ProgressRangeRequestBody(
            file = file,
            offset = offset,
            length = length,
            mediaType = contentType.toMediaType(),
            onBytesWritten = onBytesTransferred
        )
        val request = Request.Builder()
            .url(presignedUrl)
            .put(body)
            .header("Content-Type", contentType)
            .build()

        http.newCall(request).execute().use { response ->
            check(response.isSuccessful) {
                "Cloud storage upload failed (HTTP ${response.code})."
            }
            return response.header("ETag")?.trim('"').orEmpty()
        }
    }

    private suspend fun pollProcessingStatus(
        api: JapXCloudApi,
        publicId: String,
        fallback: VideoItemDto
    ): VideoItemDto {
        var latest = fallback
        repeat(4) { attempt ->
            val currentState = latest.resolvedProcessingState()
            if (currentState == "READY" || currentState == "PUBLISHED" || currentState == "FAILED") {
                if (currentState == "FAILED") {
                    error("Server video processing failed for $publicId.")
                }
                return latest
            }
            delay(if (attempt == 0) 600L else 1100L)
            val fetched = runCatching {
                JapXCloudApiClient.unwrap(api.getVideo(publicId), "Fetch video status")
            }.getOrNull()
            if (fetched != null) {
                latest = fetched
            }
        }
        if (latest.resolvedProcessingState() == "FAILED") {
            error("Server video processing failed for $publicId.")
        }
        return latest
    }

    private fun createScopedApi(baseUrl: String, token: String): JapXCloudApi =
        if (token == JapXCloudSessionStore.currentToken() &&
            JapXCloudSessionStore.normalizeBaseUrl(baseUrl) == JapXCloudSessionStore.currentBaseUrl()
        ) {
            JapXCloudApiClient.api(baseUrl)
        } else {
            JapXCloudApiClient.api(baseUrl) { token }
        }

    private fun resolveVideoMime(uri: Uri): String =
        context.contentResolver.getType(uri)
            ?.lowercase(Locale.US)
            ?.takeIf { it in SUPPORTED_VIDEO_MIMES }
            ?: when {
                uri.toString().endsWith(".webm", ignoreCase = true) -> "video/webm"
                uri.toString().endsWith(".mov", ignoreCase = true) -> "video/quicktime"
                else -> "video/mp4"
            }

    private fun copyUriToCache(uri: Uri, fileName: String): File {
        val file = File(context.cacheDir, fileName)
        context.contentResolver.openInputStream(uri).use { input ->
            requireNotNull(input) { "Cannot open selected media." }
            FileOutputStream(file).use { output ->
                input.copyTo(output, 256 * 1024)
            }
        }
        return file
    }

    private fun readDurationSecondsFromUriOrFile(uri: Uri, file: File): Int {
        val fromUri = runCatching {
            val retriever = MediaMetadataRetriever()
            try {
                if (uri.scheme == "file" && uri.path != null) {
                    retriever.setDataSource(uri.path)
                } else {
                    retriever.setDataSource(context, uri)
                }
                val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull() ?: 0L
                (durationMs / 1000L).toInt().coerceAtLeast(if (durationMs > 0L) 1 else 0)
            } finally {
                runCatching { retriever.release() }
            }
        }.getOrDefault(0)
        return if (fromUri > 0) fromUri else readDurationSecondsFromFile(file)
    }

    private fun readDurationSecondsFromFile(file: File): Int {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            (durationMs / 1000L).toInt().coerceAtLeast(if (durationMs > 0L) 1 else 0)
        } finally {
            runCatching { retriever.release() }
        }
    }

    private class ProgressRangeRequestBody(
        private val file: File,
        private val offset: Long,
        private val length: Long,
        private val mediaType: MediaType,
        private val onBytesWritten: (Long) -> Unit
    ) : RequestBody() {
        override fun contentType(): MediaType = mediaType
        override fun contentLength(): Long = length

        override fun writeTo(sink: BufferedSink) {
            val buffer = ByteArray(128 * 1024)
            var totalSent = 0L
            var lastReported = 0L
            RandomAccessFile(file, "r").use { raf ->
                raf.seek(offset)
                while (totalSent < length) {
                    val toRead = minOf(buffer.size.toLong(), length - totalSent).toInt()
                    val read = raf.read(buffer, 0, toRead)
                    if (read <= 0) break
                    sink.write(buffer, 0, read)
                    totalSent += read
                    if (totalSent - lastReported >= 256 * 1024L || totalSent >= length) {
                        lastReported = totalSent
                        onBytesWritten(totalSent)
                    }
                }
            }
        }
    }
}
