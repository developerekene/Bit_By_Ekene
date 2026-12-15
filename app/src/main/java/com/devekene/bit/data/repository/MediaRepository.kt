package com.devekene.bit.data.repository

import android.content.Context
import com.devekene.bit.data.local.BitDatabase
import com.devekene.bit.data.local.MediaTaskDao
import com.devekene.bit.data.local.MediaTaskEntity
import com.devekene.bit.media.MediaStoreStorage
import com.devekene.bit.model.ConversionStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

class MediaRepository(
    private val context: Context,
    private val dao: MediaTaskDao
) {
    val allTasks: Flow<List<MediaTaskEntity>> = dao.observeAllTasks()

    suspend fun getTaskById(id: String): MediaTaskEntity? = withContext(Dispatchers.IO) {
        dao.getTaskById(id)
    }

    suspend fun getNextQueuedTask(): MediaTaskEntity? = withContext(Dispatchers.IO) {
        dao.getNextQueuedTask()
    }

    suspend fun getWidgetCounts(): Pair<Int, Int> = withContext(Dispatchers.IO) {
        dao.getCompletedCount() to dao.getActiveCount()
    }

    suspend fun upsertTask(task: MediaTaskEntity) = withContext(Dispatchers.IO) {
        dao.upsertTask(task)
    }

    suspend fun upsertTasks(tasks: List<MediaTaskEntity>) = withContext(Dispatchers.IO) {
        dao.upsertTasks(tasks)
    }

    suspend fun updateProgress(
        id: String,
        status: ConversionStatus,
        progress: Float,
        stageLabel: String
    ) = withContext(Dispatchers.IO) {
        dao.updateProgress(
            id = id,
            status = status.name,
            progress = progress.coerceIn(0f, 1f),
            stageLabel = stageLabel
        )
    }

    suspend fun swapQueueOrder(first: MediaTaskEntity, second: MediaTaskEntity) =
        withContext(Dispatchers.IO) {
            dao.updateQueueOrder(first.id, second.queueOrder)
            dao.updateQueueOrder(second.id, first.queueOrder)
        }

    suspend fun pauseAllQueued() = withContext(Dispatchers.IO) {
        dao.pauseAllQueued()
    }

    suspend fun resumeAllPaused() = withContext(Dispatchers.IO) {
        dao.resumeAllPaused()
    }

    suspend fun markCompleted(
        id: String,
        stageLabel: String,
        outputUri: String,
        displayLocation: String,
        fileSizeBytes: Long,
        durationMs: Long,
        videoWidth: Int,
        videoHeight: Int,
        thumbnailPath: String?
    ) = withContext(Dispatchers.IO) {
        dao.markCompleted(
            id = id,
            status = ConversionStatus.COMPLETED.name,
            stageLabel = stageLabel,
            outputUri = outputUri,
            displayLocation = displayLocation,
            fileSizeBytes = fileSizeBytes,
            durationMs = durationMs,
            videoWidth = videoWidth,
            videoHeight = videoHeight,
            thumbnailPath = thumbnailPath,
            completedAt = System.currentTimeMillis()
        )
    }

    suspend fun markFailed(
        id: String,
        status: ConversionStatus,
        stageLabel: String,
        errorMessage: String?
    ) = withContext(Dispatchers.IO) {
        dao.markFailed(
            id = id,
            status = status.name,
            stageLabel = stageLabel,
            errorMessage = errorMessage
        )
    }

    suspend fun deleteTask(task: MediaTaskEntity) = withContext(Dispatchers.IO) {
        MediaStoreStorage.deleteSavedMedia(context, task.outputUri)
        dao.deleteTaskById(task.id)
    }

    suspend fun clearFailedTasks() = withContext(Dispatchers.IO) {
        dao.clearInactiveFailed()
    }

    companion object {
        @Volatile
        private var INSTANCE: MediaRepository? = null

        fun getInstance(context: Context): MediaRepository {
            return INSTANCE ?: synchronized(this) {
                val appContext = context.applicationContext
                val db = BitDatabase.getInstance(appContext)
                INSTANCE ?: MediaRepository(appContext, db.mediaTaskDao()).also { INSTANCE = it }
            }
        }
    }
}
