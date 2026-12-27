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
import java.io.FileOutputStream
import java.io.IOException

data class SavedMediaLocation(
    val uriString: String,
    val displayLocation: String,
    val fileSizeBytes: Long
)

object MediaStoreStorage {

    private const val BIT_FOLDER = "bit"
    private const val VAULT_DIR_NAME = "private_vault"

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

    fun saveZipArchive(
        context: Context,
        tempZipFile: File,
        baseName: String
    ): SavedMediaLocation {
        val safeBase = UrlParser.sanitizeFileBaseName(baseName)
        val suffix = (System.currentTimeMillis() / 1000L) % 10000L
        val finalName = "${safeBase}_$suffix.zip"
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val relativePath = "${Environment.DIRECTORY_DOWNLOADS}/$BIT_FOLDER/Archives"
            val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, finalName)
                put(MediaStore.Downloads.MIME_TYPE, "application/zip")
                put(MediaStore.Downloads.RELATIVE_PATH, relativePath)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val itemUri = resolver.insert(collection, values)
                ?: throw IOException("Unable to create ZIP archive in $relativePath")
            try {
                resolver.openOutputStream(itemUri)?.use { out ->
                    FileInputStream(tempZipFile).use { it.copyTo(out, 32 * 1024) }
                } ?: throw IOException("Unable to open ZIP output stream.")
                resolver.update(itemUri, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
            } catch (t: Throwable) {
                runCatching { resolver.delete(itemUri, null, null) }
                throw t
            }
            SavedMediaLocation(
                uriString = itemUri.toString(),
                displayLocation = "Downloads/$BIT_FOLDER/Archives/$finalName",
                fileSizeBytes = tempZipFile.length()
            )
        } else {
            saveViaAppExternalDownloads(context, tempZipFile, finalName, "Archives")
        }
    }

    /**
     * Saves PNG frame snapshots or animated GIFs to Pictures/bit/<albumSubfolder> via MediaStore
     * without requiring broad storage permissions.
     */
    fun saveImageToPictures(
        context: Context,
        tempImageFile: File,
        baseName: String,
        mimeType: String,
        extension: String,
        albumSubfolder: String
    ): SavedMediaLocation {
        val safeBase = UrlParser.sanitizeFileBaseName(baseName)
        val suffix = (System.currentTimeMillis() / 1000L) % 10000L
        val finalName = "${safeBase}_$suffix.$extension"
        val cleanAlbum = BitPreferences.sanitizeFolderName(albumSubfolder)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val relativePath = if (cleanAlbum.isNotEmpty()) {
                "${Environment.DIRECTORY_PICTURES}/$BIT_FOLDER/$cleanAlbum"
            } else {
                "${Environment.DIRECTORY_PICTURES}/$BIT_FOLDER"
            }
            val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, finalName)
                put(MediaStore.Images.Media.MIME_TYPE, mimeType)
                put(MediaStore.Images.Media.RELATIVE_PATH, relativePath)
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val itemUri = resolver.insert(collection, values)
                ?: throw IOException("Unable to save image in $relativePath")
            try {
                resolver.openOutputStream(itemUri)?.use { out ->
                    FileInputStream(tempImageFile).use { it.copyTo(out, 32 * 1024) }
                } ?: throw IOException("Unable to write image output stream.")
                resolver.update(itemUri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
            } catch (t: Throwable) {
                runCatching { resolver.delete(itemUri, null, null) }
                throw t
            }
            val displayLoc = if (cleanAlbum.isNotEmpty()) {
                "Pictures/$BIT_FOLDER/$cleanAlbum/$finalName"
            } else {
                "Pictures/$BIT_FOLDER/$finalName"
            }
            return SavedMediaLocation(
                uriString = itemUri.toString(),
                displayLocation = displayLoc,
                fileSizeBytes = tempImageFile.length()
            )
        } else {
            val dir = context.getExternalFilesDir(Environment.DIRECTORY_PICTURES)
                ?: File(context.filesDir, "pictures")
            val bitDir = if (cleanAlbum.isNotEmpty()) {
                File(File(dir, BIT_FOLDER), cleanAlbum)
            } else {
                File(dir, BIT_FOLDER)
            }.apply { mkdirs() }
            val dest = File(bitDir, finalName)
            tempImageFile.copyTo(dest, overwrite = true)
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", dest)
            return SavedMediaLocation(
                uriString = uri.toString(),
                displayLocation = "Pictures/$BIT_FOLDER/$cleanAlbum/$finalName",
                fileSizeBytes = dest.length()
            )
        }
    }

    /**
     * Exports an MP3 clip to the device Ringtones directory via MediaStore (zero WRITE_SETTINGS needed).
     */
    fun saveAsRingtone(
        context: Context,
        sourceUriString: String,
        title: String
    ): SavedMediaLocation {
        val safeBase = UrlParser.sanitizeFileBaseName(title)
        val suffix = (System.currentTimeMillis() / 1000L) % 10000L
        val fileName = "${safeBase}_ringtone_$suffix.mp3"
        val sourceUri = Uri.parse(sourceUriString)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val relativePath = "${Environment.DIRECTORY_RINGTONES}/$BIT_FOLDER"
            val collection = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Audio.Media.TITLE, title.ifBlank { safeBase })
                put(MediaStore.Audio.Media.MIME_TYPE, "audio/mpeg")
                put(MediaStore.Audio.Media.RELATIVE_PATH, relativePath)
                put(MediaStore.Audio.Media.IS_RINGTONE, 1)
                put(MediaStore.Audio.Media.IS_NOTIFICATION, 1)
                put(MediaStore.Audio.Media.IS_PENDING, 1)
            }
            val itemUri = resolver.insert(collection, values)
                ?: throw IOException("Unable to save ringtone in $relativePath")
            var writtenBytes = 0L
            try {
                resolver.openOutputStream(itemUri)?.use { out ->
                    resolver.openInputStream(sourceUri)?.use { input ->
                        writtenBytes = input.copyTo(out, 32 * 1024)
                    } ?: throw IOException("Unable to read saved audio file.")
                } ?: throw IOException("Unable to write ringtone output stream.")
                resolver.update(itemUri, ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) }, null, null)
            } catch (t: Throwable) {
                runCatching { resolver.delete(itemUri, null, null) }
                throw t
            }
            return SavedMediaLocation(
                uriString = itemUri.toString(),
                displayLocation = "Ringtones/$BIT_FOLDER/$fileName",
                fileSizeBytes = writtenBytes
            )
        } else {
            val dir = context.getExternalFilesDir(Environment.DIRECTORY_RINGTONES)
                ?: File(context.filesDir, "ringtones")
            val bitDir = File(dir, BIT_FOLDER).apply { mkdirs() }
            val dest = File(bitDir, fileName)
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                FileOutputStream(dest).use { output ->
                    input.copyTo(output, 32 * 1024)
                }
            } ?: throw IOException("Unable to read saved audio file.")
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", dest)
            return SavedMediaLocation(
                uriString = uri.toString(),
                displayLocation = "Ringtones/$BIT_FOLDER/$fileName",
                fileSizeBytes = dest.length()
            )
        }
    }

    /**
     * Moves a saved file into app-internal hidden Private Vault storage (invisible to MediaStore/gallery).
     */
    fun moveToPrivateVault(
        context: Context,
        currentUriString: String,
        fileName: String,
        format: MediaFormatType
    ): SavedMediaLocation {
        val vaultDir = File(context.filesDir, VAULT_DIR_NAME).apply { mkdirs() }
        val safeName = "${UrlParser.sanitizeFileBaseName(fileName)}_${System.currentTimeMillis() % 10000}.${format.extension}"
        val destFile = File(vaultDir, safeName)

        context.contentResolver.openInputStream(Uri.parse(currentUriString))?.use { input ->
            FileOutputStream(destFile).use { output ->
                input.copyTo(output, 32 * 1024)
            }
        } ?: throw IOException("Unable to read media file for Private Vault.")

        // Remove public MediaStore copy once safely stored inside Private Vault
        deleteSavedMedia(context, currentUriString)

        val contentUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            destFile
        )
        return SavedMediaLocation(
            uriString = contentUri.toString(),
            displayLocation = "Private Vault/$safeName",
            fileSizeBytes = destFile.length()
        )
    }

    /**
     * Restores a vaulted file back into public Downloads/bit storage.
     */
    fun restoreFromPrivateVault(
        context: Context,
        privateUriString: String,
        fileName: String,
        format: MediaFormatType,
        subfolder: String
    ): SavedMediaLocation {
        val tempCopy = File(context.cacheDir, "vault_restore_${System.currentTimeMillis()}.${format.extension}")
        try {
            context.contentResolver.openInputStream(Uri.parse(privateUriString))?.use { input ->
                FileOutputStream(tempCopy).use { output ->
                    input.copyTo(output, 32 * 1024)
                }
            } ?: throw IOException("Unable to read vaulted file.")

            val saved = saveConvertedFile(context, tempCopy, fileName, format, subfolder)
            deleteSavedMedia(context, privateUriString)
            return saved
        } finally {
            runCatching { tempCopy.delete() }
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
