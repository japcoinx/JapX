package com.example.services.backend

import android.content.Context
import android.net.Uri
import com.example.core.data.AppDatabase
import com.example.core.data.VideoRepository
import com.example.core.data.VideoStorageHelper
import com.example.services.video.VideoModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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
        val job = UploadJob(
            jobId = jobId,
            videoUri = sourceUri.toString(),
            progress = 5f,
            status = UploadStatus.UPLOADING,
            title = topic,
            description = caption,
            authorId = authorName,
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
                statusDetail = if (sizeLabel.isNotEmpty()) "Uploading video ($sizeLabel)..." else "Uploading video..."
            )
            val persisted = VideoStorageHelper.persistVideoAndThumbnail(context, sourceUri) { fraction ->
                val mappedProgress = 10f + (fraction * 68f)
                val percent = (fraction * 100f).toInt().coerceIn(0, 100)
                val detail = if (sizeLabel.isNotEmpty()) {
                    "Saving HD video ($percent% of $sizeLabel)..."
                } else {
                    "Saving HD video ($percent%)..."
                }
                updateJobProgress(jobId, mappedProgress, UploadStatus.UPLOADING, statusDetail = detail)
            }
            updateJobProgress(jobId, 84f, UploadStatus.PROCESSING, statusDetail = "Generating HD cover frame...")
            delay(120)
            updateJobProgress(jobId, 94f, UploadStatus.PROCESSING, statusDetail = "Publishing to JapX feed...")

            val repository = VideoRepository(AppDatabase.getDatabase(context).videoDao())
            val published = repository.addUploadedVideo(
                videoUri = persisted.localVideoUri,
                thumbnailPath = persisted.thumbnailUri,
                authorName = authorName,
                description = caption,
                topic = topic,
                audioTrack = audioTrack,
                trimStartMs = trimStartMs,
                trimEndMs = trimEndMs,
                volume = volume,
                textOverlay = textOverlay,
                sourceWidthPx = persisted.widthPx,
                sourceHeightPx = persisted.heightPx
            )

            updateJobProgress(
                jobId = jobId,
                progress = 100f,
                status = UploadStatus.COMPLETED,
                statusDetail = "Published cleanly to JapX!",
                publishedVideo = published
            )
        } catch (e: Exception) {
            updateJobProgress(
                jobId = jobId,
                progress = 0f,
                status = UploadStatus.FAILED,
                statusDetail = "Upload failed",
                errorMessage = e.message ?: "Failed to process short video"
            )
        }

        return jobId
    }

    suspend fun uploadVideo(videoUri: String, title: String, description: String, authorId: String): String {
        val jobId = UUID.randomUUID().toString()
        val job = UploadJob(
            jobId = jobId,
            videoUri = videoUri,
            progress = 0f,
            status = UploadStatus.UPLOADING,
            title = title,
            description = description,
            authorId = authorId
        )

        _uploadJobs.value = _uploadJobs.value + job

        for (i in 1..10) {
            delay(150)
            updateJobProgress(jobId, i * 8f, UploadStatus.UPLOADING)
        }
        updateJobProgress(jobId, 90f, UploadStatus.PROCESSING)
        delay(200)
        updateJobProgress(jobId, 100f, UploadStatus.COMPLETED)

        return jobId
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
