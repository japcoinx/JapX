package com.japx.media.upload

import android.graphics.Bitmap
import android.net.Uri
import com.example.services.video.VideoModel

enum class UploadStage {
    IDLE,
    PREPARING,
    TRIMMING,
    UPLOADING,
    PROCESSING,
    PUBLISHED,
    FAILED,
    CANCELLED;

    val isTerminal: Boolean
        get() = this == PUBLISHED || this == FAILED || this == CANCELLED

    val isActive: Boolean
        get() = this == PREPARING || this == TRIMMING || this == UPLOADING || this == PROCESSING
}

data class UploadRequest(
    val sourceUri: Uri,
    val caption: String,
    val topic: String,
    val audioTrack: String,
    val authorName: String = "@japcoinx",
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = 0L,
    val durationMs: Long = 0L,
    val volume: Float = 1f,
    val textOverlay: String = "",
    val customCoverUri: Uri? = null,
    val customCoverBitmap: Bitmap? = null,
    val widthPx: Int = 0,
    val heightPx: Int = 0
)

data class UploadTaskState(
    val taskId: String,
    val request: UploadRequest,
    val stage: UploadStage = UploadStage.IDLE,
    val progress: Float = 0f,
    val statusDetail: String = "Queued for JapX Studio",
    val errorMessage: String? = null,
    val persistedVideoUri: String = "",
    val persistedThumbnailUri: String = "",
    val publishedVideo: VideoModel? = null,
    val updatedAtMs: Long = System.currentTimeMillis()
)
