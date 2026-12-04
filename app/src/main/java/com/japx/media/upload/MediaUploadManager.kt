package com.japx.media.upload

import android.content.Context
import kotlinx.coroutines.flow.StateFlow
import java.util.UUID

object MediaUploadManager {

    val tasks: StateFlow<List<UploadTaskState>> = UploadRepository.tasks
    val activeTask: StateFlow<UploadTaskState?> = UploadRepository.activeTask

    fun enqueueUpload(context: Context, request: UploadRequest): String {
        val taskId = UUID.randomUUID().toString()
        val initialState = UploadTaskState(
            taskId = taskId,
            request = request,
            stage = UploadStage.PREPARING,
            progress = 2f,
            statusDetail = "Queued for JapX Studio..."
        )
        UploadRepository.upsertTask(initialState)
        UploadWorker.enqueue(context, taskId)
        return taskId
    }

    fun cancelUpload(taskId: String) {
        UploadWorker.cancel(taskId)
    }

    fun retryUpload(context: Context, taskId: String) {
        val existing = UploadRepository.getTask(taskId) ?: return
        if (existing.stage.isActive) return
        UploadRepository.updateTask(taskId) {
            it.copy(
                stage = UploadStage.PREPARING,
                progress = 2f,
                statusDetail = "Retrying JapX Studio upload...",
                errorMessage = null
            )
        }
        UploadRepository.setActiveTask(taskId)
        UploadWorker.enqueue(context, taskId)
    }

    fun clearCompleted() {
        UploadRepository.clearFinishedTasks()
    }
}
