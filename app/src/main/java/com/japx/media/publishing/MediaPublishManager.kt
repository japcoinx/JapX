package com.japx.media.publishing

import android.content.Context
import com.japx.media.upload.MediaUploadManager
import com.japx.media.upload.UploadRepository
import com.japx.media.upload.UploadRequest
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

object MediaPublishManager {

    val activeStatus: Flow<MediaProcessingStatus?> =
        UploadRepository.activeTask.map { it?.toProcessingStatus() }

    val allStatuses: Flow<List<MediaProcessingStatus>> =
        UploadRepository.tasks.map { list -> list.map { it.toProcessingStatus() } }

    fun observeStatus(taskId: String): Flow<MediaProcessingStatus?> =
        UploadRepository.tasks.map { list -> list.firstOrNull { it.taskId == taskId }?.toProcessingStatus() }

    fun validateBeforePublish(
        request: UploadRequest?,
        copyrightAccepted: Boolean,
        mediaValidationError: String? = null
    ): String? {
        if (request == null) return "Select or record a video before publishing."
        if (!mediaValidationError.isNullOrBlank()) return mediaValidationError
        if (!copyrightAccepted) return "Please confirm you hold rights to the video and audio content."
        if (request.durationMs > 60L * 60L * 1000L) return "Video exceeds maximum 60-minute limit."
        return null
    }

    fun publish(context: Context, request: UploadRequest): String {
        return MediaUploadManager.enqueueUpload(context, request)
    }

    fun cancel(taskId: String) {
        MediaUploadManager.cancelUpload(taskId)
    }

    fun retry(context: Context, taskId: String) {
        MediaUploadManager.retryUpload(context, taskId)
    }

    fun resetActiveState() {
        UploadRepository.setActiveTask(null)
    }
}
