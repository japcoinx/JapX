package com.example.services.backend

import android.content.Context
import android.net.Uri
import com.example.core.data.AppDatabase
import com.example.core.data.VideoRepository
import com.example.core.data.VideoStorageHelper
import com.example.core.network.JapXCloudSessionStore
import com.example.features.mediastudio.VibelyVideoPublisher
import com.example.services.video.VideoModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.util.UUID

enum class UploadStatus {
    IDLE, UPLOADING, PROCESSING, COMPLETED, FAILED
}

data class UploadJob(
    val jobId: String,
    val videoUri: String,
    val progress: Float,
    val status: UploadStatus,
    val title: String,
    val description: String,
    val authorId: String,
    val statusDetail: String = "Preparing video...",
    val errorMessage: String? = null,
    val publishedVideo: VideoModel? = null
)

class SocialMediaEngine {
    private val _uploadJobs = MutableStateFlow<List<UploadJob>>(emptyList())
    val uploadJobs: StateFlow<List<UploadJob>> = _uploadJobs.asStateFlow()

    suspend fun uploadShortVideo(
        context: Context,
        sourceUri: Uri,
        caption: String,
        topic: String,
        audioTrack: String,
        authorName: String,
        trimStartMs: Long,
        trimEndMs: Long,
        volume: Float,
        textOverlay: String
    ): String {
        val jobId = UUID.randomUUID().toString()
        val effectiveAuthor = if (JapXCloudSessionStore.isSignedIn()) {
            JapXCloudSessionStore.currentAuthorLabel()
        } else {
            authorName.takeIf { it.isNotBlank() && it != "current_user" } ?: "Offline Creator"
        }
        val job = UploadJob(
            jobId = jobId,
            videoUri = sourceUri.toString(),
            progress = 5f,
            status = UploadStatus.UPLOADING,
            title = topic,
            description = caption,
            authorId = effectiveAuthor,
            statusDetail = "Preparing HD video..."
        )
        _uploadJobs.value = _uploadJobs.value + job

        try {
            val totalSize = VideoStorageHelper.getVideoFileSizeBytes(context, sourceUri)
            val sizeLabel = VideoStorageHelper.formatFileSize(totalSize)
            updateJobProgress(
                jobId = jobId,
                progress = 10f,
                status = UploadStatus.UPLOADING,
                statusDetail = if (sizeLabel.isNotEmpty()) "Preparing video ($sizeLabel)..." else "Preparing video..."
            )
            val persisted = VideoStorageHelper.persistVideoAndThumbnail(context, sourceUri) { fraction ->
                val mappedProgress = 10f + (fraction * 30f)
                val percent = (fraction * 100f).toInt().coerceIn(0, 100)
                updateJobProgress(
                    jobId = jobId,
                    progress = mappedProgress,
                    status = UploadStatus.UPLOADING,
                    statusDetail = "Caching local copy ($percent%)..."
                )
            }

            val repository = VideoRepository(AppDatabase.getDatabase(context).videoDao())
            val videoFile = Uri.parse(persisted.localVideoUri).path?.let { File(it) }
            val thumbFile = persisted.thumbnailUri.takeIf { it.isNotBlank() }?.let { path ->
                Uri.parse(path).path?.let { File(it) }
            }

            if (JapXCloudSessionStore.isSignedIn() && videoFile != null && videoFile.exists()) {
                val publisher = VibelyVideoPublisher(
                    context = context,
                    apiBaseUrl = JapXCloudSessionStore.currentBaseUrl(),
                    accessToken = { JapXCloudSessionStore.currentToken() }
                )
                val cloudResult = publisher.publishVideoFile(
                    videoFile = videoFile,
                    thumbnailFile = thumbFile,
                    title = caption.take(120).ifBlank { "JapX Short #$topic" },
                    description = caption,
                    topic = topic,
                    onProgress = { pct ->
                        val stage = if (pct >= 88) UploadStatus.PROCESSING else UploadStatus.UPLOADING
                        val detail = if (pct >= 88) {
                            "Verifying server processing..."
                        } else {
                            "Uploading to JapX AWS Storage ($pct%)..."
                        }
                        updateJobProgress(
                            jobId = jobId,
                            progress = 40f + (pct * 0.58f),
                            status = stage,
                            statusDetail = detail
                        )
                    }
                )
                val published = repository.addUploadedVideo(
                    videoUri = persisted.localVideoUri,
                    thumbnailPath = persisted.thumbnailUri,
                    authorName = effectiveAuthor,
                    description = caption,
                    topic = topic,
                    audioTrack = audioTrack,
                    trimStartMs = trimStartMs,
                    trimEndMs = trimEndMs,
                    volume = volume,
                    textOverlay = textOverlay,
                    sourceWidthPx = persisted.widthPx,
                    sourceHeightPx = persisted.heightPx,
                    publicId = cloudResult.publicId,
                    syncStatus = cloudResult.processingStatus,
                    cloudVideoUrl = cloudResult.playbackUrl
                )
                updateJobProgress(
                    jobId = jobId,
                    progress = 100f,
                    status = UploadStatus.COMPLETED,
                    statusDetail = "Published live on JapX Cloud!",
                    publishedVideo = published
                )
            } else {
                val draft = repository.addUploadedVideo(
                    videoUri = persisted.localVideoUri,
                    thumbnailPath = persisted.thumbnailUri,
                    authorName = effectiveAuthor,
                    description = caption,
                    topic = topic,
                    audioTrack = audioTrack,
                    trimStartMs = trimStartMs,
                    trimEndMs = trimEndMs,
                    volume = volume,
                    textOverlay = textOverlay,
                    sourceWidthPx = persisted.widthPx,
                    sourceHeightPx = persisted.heightPx,
                    publicId = null,
                    syncStatus = "LOCAL_DRAFT",
                    cloudVideoUrl = ""
                )
                updateJobProgress(
                    jobId = jobId,
                    progress = 100f,
                    status = UploadStatus.COMPLETED,
                    statusDetail = "Saved as Offline Draft (Sign in to sync to JapX Cloud)",
                    publishedVideo = draft
                )
            }
        } catch (e: Exception) {
            updateJobProgress(
                jobId = jobId,
                progress = 0f,
                status = UploadStatus.FAILED,
                statusDetail = "Upload failed",
                errorMessage = e.message ?: "Failed to upload short video"
            )
        }

        return jobId
    }

    suspend fun uploadVideo(
        context: Context,
        videoUri: String,
        title: String,
        description: String
    ): String {
        val uri = Uri.parse(videoUri)
        val combinedCaption = listOf(title.trim(), description.trim())
            .filter { it.isNotBlank() }
            .joinToString(" — ")
        return uploadShortVideo(
            context = context,
            sourceUri = uri,
            caption = combinedCaption,
            topic = "Crypto",
            audioTrack = "Original Sound",
            authorName = JapXCloudSessionStore.currentAuthorLabel(),
            trimStartMs = 0L,
            trimEndMs = 0L,
            volume = 1f,
            textOverlay = ""
        )
    }

    private fun updateJobProgress(
        jobId: String,
        progress: Float,
        status: UploadStatus,
        statusDetail: String? = null,
        errorMessage: String? = null,
        publishedVideo: VideoModel? = null
    ) {
        _uploadJobs.value = _uploadJobs.value.map {
            if (it.jobId == jobId) {
                it.copy(
                    progress = progress,
                    status = status,
                    statusDetail = statusDetail ?: it.statusDetail,
                    errorMessage = errorMessage ?: it.errorMessage,
                    publishedVideo = publishedVideo ?: it.publishedVideo
                )
            } else {
                it
            }
        }
    }
}
