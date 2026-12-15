package com.devekene.bit.media

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.devekene.bit.data.preferences.BitPreferences
import com.devekene.bit.model.MediaFormatType
import java.io.File
import java.io.FileInputStream
import java.io.IOException

data class SavedMediaLocation(
    val uriString: String,
    val displayLocation: String,
    val fileSizeBytes: Long
)

object MediaStoreStorage {

    private const val BIT_FOLDER = "bit"

    fun saveConvertedFile(
        context: Context,
        tempFile: File,
        baseFileName: String,
        format: MediaFormatType,
        subfolder: String = ""
    ): SavedMediaLocation {
        val safeBase = UrlParser.sanitizeFileBaseName(baseFileName)
        val cleanSub = BitPreferences.sanitizeFolderName(subfolder)
        val timestampSuffix = (System.currentTimeMillis() / 1000L) % 10000L
        val finalFileName = "${safeBase}_$timestampSuffix.${format.extension}"

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            saveViaMediaStore(context, tempFile, finalFileName, format, cleanSub)
        } else {
            saveViaAppExternalDownloads(context, tempFile, finalFileName, cleanSub)
        }
    }

    fun deleteSavedMedia(context: Context, uriString: String?) {
        if (uriString.isNullOrBlank()) return
        runCatching {
            val uri = Uri.parse(uriString)
            if (uri.scheme == "content") {
                context.contentResolver.delete(uri, null, null)
            } else if (uri.scheme == "file") {
                uri.path?.let { File(it).delete() }
            }
        }
    }

    private fun saveViaMediaStore(
        context: Context,
        tempFile: File,
        finalFileName: String,
        format: MediaFormatType,
        cleanSubfolder: String
    ): SavedMediaLocation {
        val resolver = context.contentResolver
        val relativePath = if (cleanSubfolder.isNotEmpty()) {
            "${Environment.DIRECTORY_DOWNLOADS}/$BIT_FOLDER/$cleanSubfolder"
        } else {
            "${Environment.DIRECTORY_DOWNLOADS}/$BIT_FOLDER"
        }
        val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)

        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, finalFileName)
            put(MediaStore.Downloads.MIME_TYPE, format.mimeType)
            put(MediaStore.Downloads.RELATIVE_PATH, relativePath)
            put(MediaStore.Downloads.IS_PENDING, 1)
        }

        val itemUri = resolver.insert(collection, values)
            ?: throw IOException("Unable to create MediaStore entry in $relativePath")

        try {
            resolver.openOutputStream(itemUri)?.use { output ->
                FileInputStream(tempFile).use { input ->
                    input.copyTo(output, bufferSize = 32 * 1024)
                }
            } ?: throw IOException("Unable to open output stream for $itemUri")

            val updateValues = ContentValues().apply {
                put(MediaStore.Downloads.IS_PENDING, 0)
            }
            resolver.update(itemUri, updateValues, null, null)
        } catch (t: Throwable) {
            runCatching { resolver.delete(itemUri, null, null) }
            throw t
        }

        val displayFolder = if (cleanSubfolder.isNotEmpty()) {
            "Downloads/$BIT_FOLDER/$cleanSubfolder/$finalFileName"
        } else {
            "Downloads/$BIT_FOLDER/$finalFileName"
        }

        return SavedMediaLocation(
            uriString = itemUri.toString(),
            displayLocation = displayFolder,
            fileSizeBytes = tempFile.length()
        )
    }

    private fun saveViaAppExternalDownloads(
        context: Context,
        tempFile: File,
        finalFileName: String,
        cleanSubfolder: String
    ): SavedMediaLocation {
        val baseDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            ?: File(context.filesDir, "downloads")
        val bitDir = if (cleanSubfolder.isNotEmpty()) {
            File(File(baseDir, BIT_FOLDER), cleanSubfolder)
        } else {
            File(baseDir, BIT_FOLDER)
        }.apply { mkdirs() }
        val targetFile = File(bitDir, finalFileName)
        tempFile.copyTo(targetFile, overwrite = true)

        val contentUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            targetFile
        )
        val displayFolder = if (cleanSubfolder.isNotEmpty()) {
            "Downloads/$BIT_FOLDER/$cleanSubfolder/$finalFileName"
        } else {
            "Downloads/$BIT_FOLDER/$finalFileName"
        }
        return SavedMediaLocation(
            uriString = contentUri.toString(),
            displayLocation = displayFolder,
            fileSizeBytes = targetFile.length()
        )
    }
}
