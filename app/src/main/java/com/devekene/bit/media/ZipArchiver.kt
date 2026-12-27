package com.devekene.bit.media

import android.content.Context
import android.net.Uri
import com.devekene.bit.data.local.MediaTaskEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object ZipArchiver {

    suspend fun bundleTasksToZip(
        context: Context,
        tasks: List<MediaTaskEntity>
    ): SavedMediaLocation = withContext(Dispatchers.IO) {
        val validTasks = tasks.filter { !it.outputUri.isNullOrBlank() }
        require(validTasks.isNotEmpty()) { "No saved files selected to archive." }

        val tempZip = File(context.cacheDir, "bit_bundle_${System.currentTimeMillis()}.zip")
        try {
            val usedNames = mutableSetOf<String>()
            ZipOutputStream(BufferedOutputStream(FileOutputStream(tempZip))).use { zos ->
                val buffer = ByteArray(32 * 1024)
                for (task in validTasks) {
                    val uri = Uri.parse(task.outputUri!!)
                    val base = "${UrlParser.sanitizeFileBaseName(task.fileName)}.${task.formatType.extension}"
                    var entryName = base
                    var counter = 1
                    while (!usedNames.add(entryName)) {
                        entryName = "${UrlParser.sanitizeFileBaseName(task.fileName)}_$counter.${task.formatType.extension}"
                        counter++
                    }

                    context.contentResolver.openInputStream(uri)?.use { input ->
                        zos.putNextEntry(ZipEntry(entryName))
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            zos.write(buffer, 0, read)
                        }
                        zos.closeEntry()
                    }
                }
                zos.flush()
            }

            MediaStoreStorage.saveZipArchive(
                context = context,
                tempZipFile = tempZip,
                baseName = "bit_bundle_${validTasks.size}_files"
            )
        } finally {
            runCatching { tempZip.delete() }
        }
    }
}
