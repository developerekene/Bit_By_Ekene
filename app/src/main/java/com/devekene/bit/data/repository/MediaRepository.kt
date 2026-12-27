package com.devekene.bit.data.repository

import android.content.Context
import com.devekene.bit.data.local.BitDatabase
import com.devekene.bit.data.local.MediaTaskDao
import com.devekene.bit.data.local.MediaTaskEntity
import com.devekene.bit.data.local.PlaylistDao
import com.devekene.bit.data.local.PlaylistEntity
import com.devekene.bit.data.local.PlaylistSummary
import com.devekene.bit.data.local.PlaylistTrackEntity
import com.devekene.bit.media.MediaStoreStorage
import com.devekene.bit.model.ConversionStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext
import java.util.UUID

class MediaRepository(
    private val context: Context,
    private val dao: MediaTaskDao,
    private val playlistDao: PlaylistDao
) {
    val allTasks: Flow<List<MediaTaskEntity>> = dao.observeAllTasks()

    val playlists: Flow<List<PlaylistSummary>> = combine(
        playlistDao.observePlaylists(),
        playlistDao.observeAllPlaylistTracks()
    ) { lists, tracks ->
        val byPlaylist = tracks.groupBy { it.playlistId }
        lists.map { playlist ->
            PlaylistSummary(
                playlist = playlist,
                taskIds = byPlaylist[playlist.id].orEmpty().sortedBy { it.position }.map { it.taskId }
            )
        }
    }

    suspend fun getTaskById(id: String): MediaTaskEntity? = withContext(Dispatchers.IO) {
        dao.getTaskById(id)
    }

    suspend fun getLatestPublicCompletedTask(): MediaTaskEntity? = withContext(Dispatchers.IO) {
        dao.getLatestPublicCompletedTask()
    }

    suspend fun getAllTasksOnce(): List<MediaTaskEntity> = withContext(Dispatchers.IO) {
        dao.getAllTasksOnce()
    }

    suspend fun getAllPlaylistsOnce(): Pair<List<PlaylistEntity>, List<PlaylistTrackEntity>> =
        withContext(Dispatchers.IO) {
            playlistDao.getAllPlaylistsOnce() to playlistDao.getAllPlaylistTracksOnce()
        }

    suspend fun getNextQueuedTask(): MediaTaskEntity? = withContext(Dispatchers.IO) {
        dao.getNextQueuedTask()
    }

    suspend fun getWidgetCounts(): Pair<Int, Int> = withContext(Dispatchers.IO) {
        dao.getCompletedCount() to dao.getActiveCount()
    }

    suspend fun findCompletedDuplicates(urls: List<String>): List<MediaTaskEntity> =
        withContext(Dispatchers.IO) {
            if (urls.isEmpty()) emptyList() else dao.findCompletedBySourceUrls(urls)
        }

    suspend fun upsertTask(task: MediaTaskEntity) = withContext(Dispatchers.IO) {
        dao.upsertTask(task)
    }

    suspend fun upsertTasks(tasks: List<MediaTaskEntity>) = withContext(Dispatchers.IO) {
        dao.upsertTasks(tasks)
    }

    // Playlist Operations
    suspend fun createPlaylist(name: String, initialTaskIds: List<String> = emptyList()): PlaylistEntity =
        withContext(Dispatchers.IO) {
            val cleanName = name.trim().take(40).ifBlank { "My Playlist" }
            val entity = PlaylistEntity(
                id = "pl_${UUID.randomUUID().toString().take(8)}",
                name = cleanName,
                colorIndex = (System.currentTimeMillis() % 4).toInt()
            )
            playlistDao.upsertPlaylist(entity)
            if (initialTaskIds.isNotEmpty()) {
                val tracks = initialTaskIds.distinct().mapIndexed { idx, taskId ->
                    PlaylistTrackEntity(playlistId = entity.id, taskId = taskId, position = idx)
                }
                playlistDao.upsertPlaylistTracks(tracks)
            }
            entity
        }

    suspend fun renamePlaylist(playlistId: String, newName: String) = withContext(Dispatchers.IO) {
        val clean = newName.trim().take(40)
        if (clean.isNotEmpty()) {
            playlistDao.renamePlaylist(playlistId, clean)
        }
    }

    suspend fun deletePlaylist(playlistId: String) = withContext(Dispatchers.IO) {
        playlistDao.clearPlaylistTracks(playlistId)
        playlistDao.deletePlaylist(playlistId)
    }

    suspend fun addTasksToPlaylist(playlistId: String, taskIds: List<String>) = withContext(Dispatchers.IO) {
        if (taskIds.isEmpty()) return@withContext
        var pos = playlistDao.getMaxPosition(playlistId) + 1
        val entries = taskIds.distinct().map { taskId ->
            PlaylistTrackEntity(playlistId = playlistId, taskId = taskId, position = pos++)
        }
        playlistDao.upsertPlaylistTracks(entries)
    }

    suspend fun removeTaskFromPlaylist(playlistId: String, taskId: String) = withContext(Dispatchers.IO) {
        playlistDao.removeTrackFromPlaylist(playlistId, taskId)
    }

    suspend fun restorePlaylistsAndHistory(
        playlists: List<PlaylistEntity>,
        tracks: List<PlaylistTrackEntity>,
        tasks: List<MediaTaskEntity>
    ) = withContext(Dispatchers.IO) {
        if (tasks.isNotEmpty()) {
            val existingIds = dao.getAllTasksOnce().map { it.id }.toSet()
            val newTasks = tasks.filterNot { it.id in existingIds }
            if (newTasks.isNotEmpty()) {
                dao.upsertTasks(newTasks)
            }
        }
        if (playlists.isNotEmpty()) {
            playlistDao.upsertPlaylists(playlists)
        }
        if (tracks.isNotEmpty()) {
            playlistDao.upsertPlaylistTracks(tracks)
        }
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

    suspend fun moveTasksToSubfolder(ids: List<String>, subfolder: String) =
        withContext(Dispatchers.IO) {
            if (ids.isNotEmpty()) {
                dao.updateSubfolderForIds(ids, subfolder)
            }
        }

    suspend fun togglePrivateVault(task: MediaTaskEntity): MediaTaskEntity =
        withContext(Dispatchers.IO) {
            val currentUri = task.outputUri
                ?: throw IllegalStateException("File URI missing for ${task.fileName}")
            val updatedLocation = if (task.isPrivate) {
                MediaStoreStorage.restoreFromPrivateVault(
                    context = context,
                    privateUriString = currentUri,
                    fileName = task.fileName,
                    format = task.formatType,
                    subfolder = task.subfolder
                )
            } else {
                MediaStoreStorage.moveToPrivateVault(
                    context = context,
                    currentUriString = currentUri,
                    fileName = task.fileName,
                    format = task.formatType
                )
            }
            val nextPrivate = !task.isPrivate
            dao.updatePrivacyLocation(
                id = task.id,
                isPrivate = nextPrivate,
                outputUri = updatedLocation.uriString,
                displayLocation = updatedLocation.displayLocation
            )
            task.copy(
                isPrivate = nextPrivate,
                outputUri = updatedLocation.uriString,
                displayLocation = updatedLocation.displayLocation
            )
        }

    suspend fun pauseAllQueued() = withContext(Dispatchers.IO) {
        dao.pauseAllQueued()
    }

    suspend fun resumeAllPaused() = withContext(Dispatchers.IO) {
        dao.resumeAllPaused()
    }

    suspend fun retryAllFailed() = withContext(Dispatchers.IO) {
        dao.retryAllFailed()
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
        videoCodec: String?,
        audioCodec: String?,
        sampleRateHz: Int,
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
            videoCodec = videoCodec,
            audioCodec = audioCodec,
            sampleRateHz = sampleRateHz,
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
        playlistDao.removeTaskFromAllPlaylists(task.id)
        dao.deleteTaskById(task.id)
    }

    suspend fun deleteTasks(tasks: List<MediaTaskEntity>) = withContext(Dispatchers.IO) {
        tasks.forEach { task ->
            MediaStoreStorage.deleteSavedMedia(context, task.outputUri)
            playlistDao.removeTaskFromAllPlaylists(task.id)
            dao.deleteTaskById(task.id)
        }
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
                INSTANCE ?: MediaRepository(appContext, db.mediaTaskDao(), db.playlistDao())
                    .also { INSTANCE = it }
            }
        }
    }
}
