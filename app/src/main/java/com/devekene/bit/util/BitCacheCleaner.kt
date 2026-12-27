package com.devekene.bit.util

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class CacheCleanupResult(
    val freedBytes: Long,
    val removedFiles: Int
)

object BitCacheCleaner {

    suspend fun calculateTempCacheBytes(context: Context): Long = withContext(Dispatchers.IO) {
        val cacheDir = context.cacheDir ?: return@withContext 0L
        directorySize(cacheDir)
    }

    suspend fun cleanTempCache(context: Context): CacheCleanupResult = withContext(Dispatchers.IO) {
        val cacheDir = context.cacheDir ?: return@withContext CacheCleanupResult(0L, 0)
        var freed = 0L
        var removed = 0
        cacheDir.listFiles()?.forEach { child ->
            // Skip any active bit_work_* directory modified within the last 20 seconds
            val isVeryRecentWork = child.name.startsWith("bit_work_") &&
                (System.currentTimeMillis() - child.lastModified()) < 20_000L
            if (!isVeryRecentWork) {
                val size = directorySize(child)
                val count = countFiles(child)
                if (child.deleteRecursively()) {
                    freed += size
                    removed += count
                }
            }
        }
        CacheCleanupResult(freedBytes = freed, removedFiles = removed)
    }

    private fun directorySize(file: File): Long {
        if (!file.exists()) return 0L
        if (file.isFile) return file.length()
        return file.listFiles()?.sumOf { directorySize(it) } ?: 0L
    }

    private fun countFiles(file: File): Int {
        if (!file.exists()) return 0
        if (file.isFile) return 1
        return file.listFiles()?.sumOf { countFiles(it) } ?: 0
    }
}
