package com.devekene.bit.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface MediaTaskDao {
    @Query("SELECT * FROM media_tasks ORDER BY createdAt DESC")
    fun observeAllTasks(): Flow<List<MediaTaskEntity>>

    @Query("SELECT * FROM media_tasks WHERE status = 'QUEUED' ORDER BY queueOrder ASC, createdAt ASC LIMIT 1")
    suspend fun getNextQueuedTask(): MediaTaskEntity?

    @Query("SELECT * FROM media_tasks WHERE status = 'QUEUED' OR status = 'PAUSED' ORDER BY queueOrder ASC")
    suspend fun getPendingTasks(): List<MediaTaskEntity>

    @Query("SELECT COUNT(*) FROM media_tasks WHERE status = 'COMPLETED'")
    suspend fun getCompletedCount(): Int

    @Query("SELECT COUNT(*) FROM media_tasks WHERE status IN ('QUEUED', 'FETCHING', 'CONVERTING', 'SAVING')")
    suspend fun getActiveCount(): Int

    @Query("SELECT * FROM media_tasks WHERE id = :id LIMIT 1")
    suspend fun getTaskById(id: String): MediaTaskEntity?

    @Query("SELECT * FROM media_tasks WHERE status = 'COMPLETED' AND isPrivate = 0 ORDER BY completedAt DESC, createdAt DESC LIMIT 1")
    suspend fun getLatestPublicCompletedTask(): MediaTaskEntity?

    @Query("SELECT * FROM media_tasks ORDER BY createdAt DESC")
    suspend fun getAllTasksOnce(): List<MediaTaskEntity>

    @Query("SELECT * FROM media_tasks WHERE status = 'COMPLETED' AND sourceUrl IN (:urls)")
    suspend fun findCompletedBySourceUrls(urls: List<String>): List<MediaTaskEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTask(task: MediaTaskEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTasks(tasks: List<MediaTaskEntity>)

    @Query(
        "UPDATE media_tasks SET status = :status, progress = :progress, stageLabel = :stageLabel WHERE id = :id"
    )
    suspend fun updateProgress(
        id: String,
        status: String,
        progress: Float,
        stageLabel: String
    )

    @Query("UPDATE media_tasks SET queueOrder = :queueOrder WHERE id = :id")
    suspend fun updateQueueOrder(id: String, queueOrder: Long)

    @Query("UPDATE media_tasks SET subfolder = :subfolder WHERE id IN (:ids)")
    suspend fun updateSubfolderForIds(ids: List<String>, subfolder: String)

    @Query(
        "UPDATE media_tasks SET isPrivate = :isPrivate, outputUri = :outputUri, displayLocation = :displayLocation WHERE id = :id"
    )
    suspend fun updatePrivacyLocation(
        id: String,
        isPrivate: Boolean,
        outputUri: String,
        displayLocation: String
    )

    @Query(
        "UPDATE media_tasks SET status = 'PAUSED', stageLabel = 'Paused' WHERE status = 'QUEUED'"
    )
    suspend fun pauseAllQueued()

    @Query(
        "UPDATE media_tasks SET status = 'QUEUED', stageLabel = 'Queued for background conversion...' WHERE status = 'PAUSED'"
    )
    suspend fun resumeAllPaused()

    @Query(
        "UPDATE media_tasks SET status = 'QUEUED', progress = 0.02, stageLabel = 'Retrying conversion...', errorMessage = NULL WHERE status IN ('FAILED', 'CANCELLED')"
    )
    suspend fun retryAllFailed()

    @Query(
        "UPDATE media_tasks SET status = :status, progress = 1.0, stageLabel = :stageLabel, " +
            "outputUri = :outputUri, displayLocation = :displayLocation, fileSizeBytes = :fileSizeBytes, " +
            "durationMs = :durationMs, videoWidth = :videoWidth, videoHeight = :videoHeight, " +
            "videoCodec = :videoCodec, audioCodec = :audioCodec, sampleRateHz = :sampleRateHz, " +
            "thumbnailPath = COALESCE(:thumbnailPath, thumbnailPath), completedAt = :completedAt, errorMessage = NULL WHERE id = :id"
    )
    suspend fun markCompleted(
        id: String,
        status: String,
        stageLabel: String,
        outputUri: String,
        displayLocation: String,
        fileSizeBytes: Long,
        durationMs: Long,
        videoWidth: Int,
        videoHeight: Int,
        videoCodec: String?,
        audioCodec: String?,
        sampleRateHz: Int,
        thumbnailPath: String?,
        completedAt: Long
    )

    @Query(
        "UPDATE media_tasks SET status = :status, stageLabel = :stageLabel, errorMessage = :errorMessage WHERE id = :id"
    )
    suspend fun markFailed(
        id: String,
        status: String,
        stageLabel: String,
        errorMessage: String?
    )

    @Query("DELETE FROM media_tasks WHERE id = :id")
    suspend fun deleteTaskById(id: String)

    @Query("DELETE FROM media_tasks WHERE status IN ('FAILED', 'CANCELLED')")
    suspend fun clearInactiveFailed()
}
