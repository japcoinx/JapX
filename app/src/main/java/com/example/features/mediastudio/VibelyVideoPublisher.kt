package com.example.features.mediastudio

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

/**
 * Authenticated adapter for the Vibely media upload contract.
 *
 * Video flow:
 * 1) POST /api/videos/upload/presign (Bearer access token)
 * 2) PUT bytes to the returned S3 uploadUrl (no Authorization header on this PUT)
 * 3) POST /api/videos with videoUrl + durationSeconds
 *
 * Intentionally rejects files >= 5 GiB (single-PUT limit).
 */
class VibelyVideoPublisher(
    private val context: Context,
    private val apiBaseUrl: String,
    private val accessToken: () -> String,
    private val http: OkHttpClient = OkHttpClient.Builder()
        .callTimeout(15, TimeUnit.MINUTES)
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.MINUTES)
        .build()
) {

    data class PublishResult(
        val publicId: String?,
        val responseJson: String
    )

    companion object {
        const val MAX_SINGLE_PUT_BYTES: Long = 5L * 1024L * 1024L * 1024L
        val SUPPORTED_VIDEO_MIMES = setOf("video/mp4", "video/webm", "video/quicktime")
        val SUPPORTED_IMAGE_MIMES = setOf("image/jpeg", "image/png", "image/webp")

        fun validatePublishInputs(
            apiBaseUrl: String,
            token: String,
            title: String,
            fileSizeBytes: Long
        ): String? {
            if (apiBaseUrl.isBlank()) {
                return "Configure VIBELY_API_BASE_URL to publish to Vibely."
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
    }

    suspend fun publishVideo(
        uri: Uri,
        title: String,
        description: String,
        onProgress: (Int) -> Unit = {}
    ): PublishResult = withContext(Dispatchers.IO) {
        val base = apiBaseUrl.trim().takeIf { it.isNotBlank() }
            ?: error("Configure VIBELY_API_BASE_URL in Secrets or Media Studio settings.")
        require(title.isNotBlank()) { "A title is required." }
        val token = accessToken().takeIf { it.isNotBlank() }
            ?: error("Sign in to JapX before uploading.")

        onProgress(5)
        val localFile = copyUriToCache(uri, "japx_upload_${System.currentTimeMillis()}.mp4")
        try {
            require(localFile.length() > 0L) { "Selected video is empty." }
            require(localFile.length() < MAX_SINGLE_PUT_BYTES) {
                "This video requires the multipart upload adapter."
            }

            val mime = context.contentResolver.getType(uri)
                ?.takeIf { it in SUPPORTED_VIDEO_MIMES }
                ?: "video/mp4"
            val durationSeconds = readDurationSeconds(uri)
            require(durationSeconds > 0) { "Could not read video duration." }

            onProgress(15)
            val presignBody = JSONObject()
                .put("contentType", mime)
                .put("fileName", localFile.name)
                .put("fileSizeBytes", localFile.length())

            val presign = apiJson(
                baseUrl = base,
                path = "/api/videos/upload/presign",
                token = token,
                json = presignBody.toString()
            )
            val uploadUrl = presign.getString("uploadUrl")
            val playbackUrl = presign.getString("playbackUrl")
            val signedContentType = presign.optString("contentType", mime)

            onProgress(35)
            val put = Request.Builder()
                .url(uploadUrl)
                .put(localFile.asRequestBody(signedContentType.toMediaType()))
                .header("Content-Type", signedContentType)
                .build()

            http.newCall(put).execute().use { response ->
                check(response.isSuccessful) { "Storage upload failed (HTTP ${response.code})." }
            }
            onProgress(85)

            val createBody = JSONObject()
                .put("title", title.take(120))
                .put("description", description.take(1000))
                .put("videoUrl", playbackUrl)
                .put("durationSeconds", durationSeconds)
                .put("studioDraft", false)
                .put("privacy", "everyone")
                .put("mediaKind", "VIDEO")

            val created = apiJson(
                baseUrl = base,
                path = "/api/videos",
                token = token,
                json = createBody.toString()
            )
            onProgress(100)

            PublishResult(
                publicId = created.optString("publicId").takeIf { it.isNotBlank() },
                responseJson = created.toString()
            )
        } finally {
            runCatching { localFile.delete() }
        }
    }

    suspend fun publishPhotoPost(
        uris: List<Uri>,
        title: String,
        description: String,
        onProgress: (Int) -> Unit = {}
    ): PublishResult = withContext(Dispatchers.IO) {
        val base = apiBaseUrl.trim().takeIf { it.isNotBlank() }
            ?: error("Configure VIBELY_API_BASE_URL in Secrets or Media Studio settings.")
        require(uris.isNotEmpty()) { "Select at least one photo." }
        require(title.isNotBlank()) { "A title is required." }
        val token = accessToken().takeIf { it.isNotBlank() }
            ?: error("Sign in to JapX before uploading.")

        val uploadedPhotoUrls = mutableListOf<String>()
        val total = uris.size.coerceAtLeast(1)

        uris.forEachIndexed { index, uri ->
            val localFile = copyUriToCache(uri, "japx_photo_${System.currentTimeMillis()}_$index.jpg")
            try {
                require(localFile.length() > 0L) { "Selected photo is empty." }
                require(localFile.length() < MAX_SINGLE_PUT_BYTES) {
                    "Selected photo exceeds maximum single upload limit."
                }
                val mime = context.contentResolver.getType(uri)
                    ?.takeIf { it in SUPPORTED_IMAGE_MIMES }
                    ?: "image/jpeg"

                val presignBody = JSONObject()
                    .put("contentType", mime)
                    .put("fileName", localFile.name)
                    .put("fileSizeBytes", localFile.length())

                val presign = apiJson(
                    baseUrl = base,
                    path = "/api/videos/upload/presign-thumbnail",
                    token = token,
                    json = presignBody.toString()
                )
                val uploadUrl = presign.getString("uploadUrl")
                val playbackUrl = presign.getString("playbackUrl")
                val signedContentType = presign.optString("contentType", mime)

                val put = Request.Builder()
                    .url(uploadUrl)
                    .put(localFile.asRequestBody(signedContentType.toMediaType()))
                    .header("Content-Type", signedContentType)
                    .build()

                http.newCall(put).execute().use { response ->
                    check(response.isSuccessful) { "Photo storage upload failed (HTTP ${response.code})." }
                }
                uploadedPhotoUrls.add(playbackUrl)
                val pct = 15 + (((index + 1) * 70) / total)
                onProgress(pct.coerceIn(15, 85))
            } finally {
                runCatching { localFile.delete() }
            }
        }

        val createBody = JSONObject()
            .put("title", title.take(120))
            .put("description", description.take(1000))
            .put("photoUrls", JSONArray(uploadedPhotoUrls))
            .put("studioDraft", false)
            .put("privacy", "everyone")
            .put("mediaKind", "PHOTO")

        val created = apiJson(
            baseUrl = base,
            path = "/api/videos",
            token = token,
            json = createBody.toString()
        )
        onProgress(100)

        PublishResult(
            publicId = created.optString("publicId").takeIf { it.isNotBlank() },
            responseJson = created.toString()
        )
    }

    private fun apiJson(baseUrl: String, path: String, token: String, json: String): JSONObject {
        val request = Request.Builder()
            .url(baseUrl.trimEnd('/') + path)
            .header("Authorization", "Bearer $token")
            .header("Accept", "application/json")
            .post(json.toRequestBody("application/json".toMediaType()))
            .build()

        http.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            check(response.isSuccessful) { "JapX/Vibely API failed (HTTP ${response.code}): $raw" }
            val root = JSONObject(raw)
            return root.optJSONObject("data") ?: root
        }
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

    private fun readDurationSeconds(uri: Uri): Int {
        val retriever = MediaMetadataRetriever()
        return try {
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
    }
}
