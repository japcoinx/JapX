package com.japx.media.upload

import android.content.Context
import com.example.core.data.AppDatabase
import com.example.core.data.VideoRepository
import com.example.core.network.JapXCloudSessionStore
import com.example.services.video.VideoModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

object UploadRepository {

    private val _tasks = MutableStateFlow<List<UploadTaskState>>(emptyList())
    val tasks: StateFlow<List<UploadTaskState>> = _tasks.asStateFlow()

    private val _activeTask = MutableStateFlow<UploadTaskState?>(null)
    val activeTask: StateFlow<UploadTaskState?> = _activeTask.asStateFlow()

    fun upsertTask(task: UploadTaskState) {
        _tasks.update { current ->
            val idx = current.indexOfFirst { it.taskId == task.taskId }
            if (idx >= 0) {
                current.toMutableList().apply { set(idx, task) }
            } else {
                listOf(task) + current
            }
        }
        _activeTask.value = task
    }

    fun updateTask(taskId: String, transform: (UploadTaskState) -> UploadTaskState) {
        var updated: UploadTaskState? = null
        _tasks.update { current ->
            current.map { existing ->
                if (existing.taskId == taskId) {
                    transform(existing).copy(updatedAtMs = System.currentTimeMillis()).also { updated = it }
                } else {
                    existing
                }
            }
        }
        updated?.let { next ->
            if (_activeTask.value?.taskId == taskId) {
                _activeTask.value = next
            }
        }
    }

    fun getTask(taskId: String): UploadTaskState? =
        _tasks.value.firstOrNull { it.taskId == taskId }

    fun setActiveTask(taskId: String?) {
        _activeTask.value = taskId?.let { id -> _tasks.value.firstOrNull { it.taskId == id } }
    }

    fun clearFinishedTasks() {
        _tasks.update { list -> list.filter { it.stage.isActive } }
        val active = _activeTask.value
        if (active != null && !active.stage.isActive) {
            _activeTask.value = null
        }
    }

    suspend fun publishToFeedDatabase(
        context: Context,
        request: UploadRequest,
        localVideoUri: String,
        thumbnailUri: String,
        finalTrimStartMs: Long,
        finalTrimEndMs: Long,
        widthPx: Int,
        heightPx: Int,
        publicId: String? = null,
        syncStatus: String = "LOCAL_DRAFT",
        cloudVideoUrl: String = ""
    ): VideoModel {
        val safeAuthor = request.authorName
            .takeIf { it.isNotBlank() && it != "current_user" }
            ?: JapXCloudSessionStore.currentAuthorLabel()
        val repository = VideoRepository(AppDatabase.getDatabase(context).videoDao())
        return repository.addUploadedVideo(
            videoUri = localVideoUri,
            thumbnailPath = thumbnailUri,
            authorName = safeAuthor,
            description = request.caption.ifBlank { "New short video on #JapX #${request.topic}" },
            topic = request.topic,
            audioTrack = request.audioTrack,
            trimStartMs = finalTrimStartMs,
            trimEndMs = finalTrimEndMs,
            volume = request.volume.coerceIn(0f, 1f),
            textOverlay = request.textOverlay,
            sourceWidthPx = widthPx,
            sourceHeightPx = heightPx,
            publicId = publicId,
            syncStatus = syncStatus,
            cloudVideoUrl = cloudVideoUrl
        )
    }
}
