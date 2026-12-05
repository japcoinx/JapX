package com.japx.media.upload

import android.content.Context
import android.net.Uri
import com.example.core.data.VideoStorageHelper
import com.japx.media.editor.JapXCoverStorage
import com.japx.media.editor.JapXVideoTrimmer
import com.japx.media.picker.MediaUriResolver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

object UploadWorker {

    private val workerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val runningJobs = ConcurrentHashMap<String, Job>()

    fun enqueue(context: Context, taskId: String) {
        val appContext = context.applicationContext
        runningJobs[taskId]?.cancel()

        val job = workerScope.launch {
            try {
                executeTask(appContext, taskId)
            } finally {
                runningJobs.remove(taskId)
            }
        }
        runningJobs[taskId] = job
    }

    fun cancel(taskId: String) {
        runningJobs.remove(taskId)?.cancel()
        UploadRepository.updateTask(taskId) { existing ->
            if (existing.stage.isTerminal) {
                existing
            } else {
                existing.copy(
                    stage = UploadStage.CANCELLED,
                    statusDetail = "Upload cancelled by user",
                    errorMessage = null
                )
            }
        }
    }

    private suspend fun executeTask(context: Context, taskId: String) {
        val initial = UploadRepository.getTask(taskId) ?: return
        val request = initial.request
        var destVideoFile: File? = null

        try {
            UploadRepository.updateTask(taskId) {
                it.copy(
                    stage = UploadStage.PREPARING,
                    progress = 6f,
                    statusDetail = "Validating media file...",
                    errorMessage = null
                )
            }

            val sourceInfo = MediaUriResolver.resolve(context, request.sourceUri)
            if (!sourceInfo.isReadable) {
                throw IllegalStateException("Selected media cannot be read from device.")
            }
            if (sourceInfo.validationError != null) {
                throw IllegalStateException(sourceInfo.validationError)
            }

            val totalDurationMs = maxOf(request.durationMs, sourceInfo.durationMs)
            val videosDir = File(context.filesDir, "videos").apply { mkdirs() }
            val uuid = UUID.randomUUID().toString()
            destVideoFile = File(videosDir, "vid_$uuid.mp4")

            val requestedEndMs = if (request.trimEndMs > 0L) request.trimEndMs else totalDurationMs
            val shouldPhysicalTrim = totalDurationMs > 0L &&
                requestedEndMs > request.trimStartMs &&
                (request.trimStartMs > 250L || requestedEndMs < totalDurationMs - 250L)

            var finalTrimStartMs = request.trimStartMs
            var finalTrimEndMs = request.trimEndMs
            var trimmedPhysically = false

            if (shouldPhysicalTrim) {
                UploadRepository.updateTask(taskId) {
                    it.copy(
                        stage = UploadStage.TRIMMING,
                        progress = 18f,
                        statusDetail = "Applying lossless trim cut..."
                    )
                }

                trimmedPhysically = JapXVideoTrimmer.exportTrimmedVideo(
                    context = context,
                    sourceUri = request.sourceUri,
                    destFile = destVideoFile,
                    startMs = request.trimStartMs,
                    endMs = requestedEndMs
                ) { fraction ->
                    UploadRepository.updateTask(taskId) {
                        it.copy(
                            stage = UploadStage.TRIMMING,
                            progress = 18f + (fraction * 36f),
                            statusDetail = "Trimming clip (${(fraction * 100).toInt()}%)..."
                        )
                    }
                }
            }

            if (trimmedPhysically) {
                finalTrimStartMs = 0L
                finalTrimEndMs = 0L
                UploadRepository.updateTask(taskId) {
                    it.copy(
                        stage = UploadStage.UPLOADING,
                        progress = 72f,
                        statusDetail = "Trimmed clip saved to JapX Studio"
                    )
                }
            } else {
                val sizeLabel = VideoStorageHelper.formatFileSize(sourceInfo.fileSizeBytes)
                UploadRepository.updateTask(taskId) {
                    it.copy(
                        stage = UploadStage.UPLOADING,
                        progress = 20f,
                        statusDetail = if (sizeLabel.isNotEmpty()) {
                            "Saving HD video ($sizeLabel)..."
                        } else {
                            "Saving HD video..."
                        }
                    )
                }

                val copied = MediaUriResolver.copyToFile(
                    context = context,
                    sourceUri = request.sourceUri,
                    destFile = destVideoFile
                ) { fraction ->
                    val pct = (fraction * 100f).toInt().coerceIn(0, 100)
                    UploadRepository.updateTask(taskId) {
                        it.copy(
                            stage = UploadStage.UPLOADING,
                            progress = 20f + (fraction * 54f),
                            statusDetail = if (sizeLabel.isNotEmpty()) {
                                "Saving HD video ($pct% of $sizeLabel)..."
                            } else {
                                "Saving HD video ($pct%)..."
                            }
                        )
                    }
                }

                if (!copied || !destVideoFile.exists() || destVideoFile.length() <= 0L) {
                    throw IllegalStateException("Failed to copy video into JapX Studio storage.")
                }
            }

            coroutineScopeEnsureActive(taskId)

            UploadRepository.updateTask(taskId) {
                it.copy(
                    stage = UploadStage.PROCESSING,
                    progress = 82f,
                    statusDetail = "Generating HD cover image..."
                )
            }

            val savedUri = Uri.fromFile(destVideoFile)
            val savedInfo = MediaUriResolver.resolve(context, savedUri)

            val thumbnailUri = when {
                request.customCoverUri != null -> {
                    JapXCoverStorage.copyCoverImageUri(context, request.customCoverUri)
                }
                request.customCoverBitmap != null -> {
                    JapXCoverStorage.saveCoverBitmap(context, request.customCoverBitmap)
                }
                savedInfo.previewBitmap != null -> {
                    JapXCoverStorage.saveCoverBitmap(context, savedInfo.previewBitmap)
                }
                else -> {
                    val frame = MediaUriResolver.extractFrameAtTime(context, savedUri, 250_000L)
                    if (frame != null) JapXCoverStorage.saveCoverBitmap(context, frame) else ""
                }
            }

            val finalWidth = savedInfo.widthPx.takeIf { it > 0 } ?: request.widthPx
            val finalHeight = savedInfo.heightPx.takeIf { it > 0 } ?: request.heightPx
            val signedIn = com.example.core.network.JapXCloudSessionStore.isSignedIn()

            var publishedPublicId: String? = null
            var publishedCloudUrl = ""
            var finalSyncStatus = "LOCAL_DRAFT"

            if (signedIn) {
                val thumbFile = thumbnailUri.takeIf { it.isNotBlank() }?.let { path ->
                    Uri.parse(path).path?.let(::File)
                }
                val durationSecs = (savedInfo.durationMs / 1000L).toInt().coerceAtLeast(1)
                val publisher = com.example.features.mediastudio.VibelyVideoPublisher(
                    context = context,
                    apiBaseUrl = com.example.core.network.JapXCloudSessionStore.currentBaseUrl(),
                    accessToken = { com.example.core.network.JapXCloudSessionStore.currentToken() }
                )
                val cloudResult = publisher.publishVideoFile(
                    videoFile = destVideoFile,
                    mimeType = "video/mp4",
                    thumbnailFile = thumbFile,
                    title = request.caption.take(120).ifBlank { "JapX Short #${request.topic}" },
                    description = request.caption,
                    topic = request.topic,
                    durationSecondsOverride = durationSecs
                ) { pct ->
                    val mapped = 82f + (pct * 0.16f)
                    val detail = if (pct >= 88) {
                        "Verifying JapX Cloud processing..."
                    } else {
                        "Uploading to JapX AWS Storage ($pct%)..."
                    }
                    UploadRepository.updateTask(taskId) {
                        it.copy(
                            stage = if (pct >= 88) UploadStage.PROCESSING else UploadStage.UPLOADING,
                            progress = mapped.coerceIn(82f, 98f),
                            statusDetail = detail
                        )
                    }
                }
                publishedPublicId = cloudResult.publicId
                publishedCloudUrl = cloudResult.playbackUrl
                finalSyncStatus = cloudResult.processingStatus
            } else {
                UploadRepository.updateTask(taskId) {
                    it.copy(
                        stage = UploadStage.PROCESSING,
                        progress = 94f,
                        statusDetail = "Saving offline draft locally..."
                    )
                }
            }

            val publishedVideo = UploadRepository.publishToFeedDatabase(
                context = context,
                request = request,
                localVideoUri = savedUri.toString(),
                thumbnailUri = thumbnailUri,
                finalTrimStartMs = finalTrimStartMs,
                finalTrimEndMs = finalTrimEndMs,
                widthPx = finalWidth,
                heightPx = finalHeight,
                publicId = publishedPublicId,
                syncStatus = finalSyncStatus,
                cloudVideoUrl = publishedCloudUrl
            )

            UploadRepository.updateTask(taskId) {
                it.copy(
                    stage = UploadStage.PUBLISHED,
                    progress = 100f,
                    statusDetail = if (signedIn && !publishedPublicId.isNullOrBlank()) {
                        "Published live on JapX Cloud (ID: $publishedPublicId)"
                    } else if (signedIn) {
                        "Published live on JapX Cloud!"
                    } else {
                        "Saved as Offline Draft (Sign in to sync to JapX Cloud)"
                    },
                    persistedVideoUri = savedUri.toString(),
                    persistedThumbnailUri = thumbnailUri,
                    publishedVideo = publishedVideo,
                    errorMessage = null
                )
            }
        } catch (cancel: CancellationException) {
            runCatching { destVideoFile?.delete() }
            UploadRepository.updateTask(taskId) {
                it.copy(
                    stage = UploadStage.CANCELLED,
                    statusDetail = "Upload cancelled",
                    errorMessage = null
                )
            }
            throw cancel
        } catch (e: Exception) {
            runCatching { destVideoFile?.delete() }
            UploadRepository.updateTask(taskId) {
                it.copy(
                    stage = UploadStage.FAILED,
                    progress = 0f,
                    statusDetail = "Publish failed",
                    errorMessage = e.message ?: "Unable to publish short video."
                )
            }
        }
    }

    private suspend fun coroutineScopeEnsureActive(taskId: String) {
        kotlin.coroutines.coroutineContext.ensureActive()
        if (UploadRepository.getTask(taskId)?.stage == UploadStage.CANCELLED) {
            throw CancellationException("Cancelled")
        }
    }
}
