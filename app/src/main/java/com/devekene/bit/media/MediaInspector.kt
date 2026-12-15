package com.devekene.bit.media

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.devekene.bit.model.MediaPreviewInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.concurrent.TimeUnit

class MediaInspector(private val context: Context) {

    private val probeClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .build()
    }

    suspend fun inspectMedia(normalizedUrl: String): MediaPreviewInfo = withContext(Dispatchers.IO) {
        val uri = runCatching { Uri.parse(normalizedUrl) }.getOrNull()
            ?: return@withContext MediaPreviewInfo(sourceUrl = normalizedUrl)
        val scheme = uri.scheme?.lowercase(Locale.ROOT).orEmpty()
        val isLocal = scheme == ContentResolver.SCHEME_CONTENT || scheme == ContentResolver.SCHEME_FILE

        var contentLength = 0L
        if (isLocal) {
            contentLength = runCatching {
                context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: 0L
            }.getOrDefault(0L).coerceAtLeast(0L)
        } else if (scheme == "http" || scheme == "https") {
            contentLength = runCatching {
                val req = Request.Builder()
                    .url(normalizedUrl)
                    .head()
                    .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) Mobile Safari/537.36")
                    .build()
                probeClient.newCall(req).execute().use { res ->
                    res.header("Content-Length")?.toLongOrNull() ?: 0L
                }
            }.getOrDefault(0L).coerceAtLeast(0L)
        }

        val retriever = MediaMetadataRetriever()
        try {
            if (isLocal) {
                retriever.setDataSource(context, uri)
            } else if (scheme == "http" || scheme == "https") {
                retriever.setDataSource(
                    normalizedUrl,
                    mapOf("User-Agent" to "Mozilla/5.0 (Linux; Android 14) Mobile Safari/537.36")
                )
            } else {
                return@withContext MediaPreviewInfo(sourceUrl = normalizedUrl)
            }

            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull() ?: 0
            val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull() ?: 0
            val hasVideo = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO)
                ?.equals("yes", ignoreCase = true) ?: (width > 0 && height > 0)
            val hasAudio = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO)
                ?.equals("yes", ignoreCase = true) ?: true

            val title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                ?.takeIf { it.isNotBlank() }
            val artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                ?.takeIf { it.isNotBlank() }
            val album = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
                ?.takeIf { it.isNotBlank() }

            val thumbPath = extractThumbnailToCache(retriever, normalizedUrl, hasVideo)

            MediaPreviewInfo(
                sourceUrl = normalizedUrl,
                isLoading = false,
                thumbnailPath = thumbPath,
                durationMs = durationMs,
                widthPx = width,
                heightPx = height,
                sourceSizeBytes = contentLength,
                hasVideo = hasVideo,
                hasAudio = hasAudio,
                embeddedTitle = title,
                embeddedArtist = artist,
                embeddedAlbum = album
            )
        } catch (_: Throwable) {
            MediaPreviewInfo(
                sourceUrl = normalizedUrl,
                isLoading = false,
                sourceSizeBytes = contentLength,
                note = if (isLocal) "Ready for local conversion" else "Metadata loads during background fetch"
            )
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun extractThumbnailToCache(
        retriever: MediaMetadataRetriever,
        key: String,
        hasVideo: Boolean
    ): String? {
        return runCatching {
            val thumbDir = File(context.cacheDir, "bit_previews").apply { mkdirs() }
            val outFile = File(thumbDir, "prev_${key.hashCode().toUInt()}.jpg")

            val embeddedPic = retriever.embeddedPicture
            if (embeddedPic != null && embeddedPic.isNotEmpty()) {
                outFile.writeBytes(embeddedPic)
                return outFile.absolutePath
            }

            if (hasVideo) {
                val frame = retriever.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?: retriever.frameAtTime
                if (frame != null) {
                    val scaled = scaleBitmapToMax(frame, 480)
                    FileOutputStream(outFile).use { fos ->
                        scaled.compress(Bitmap.CompressFormat.JPEG, 82, fos)
                    }
                    if (scaled !== frame) scaled.recycle()
                    frame.recycle()
                    return outFile.absolutePath
                }
            }
            null
        }.getOrNull()
    }

    companion object {
        fun extractPersistentThumbnail(context: Context, mediaFile: File, taskId: String): String? {
            val retriever = MediaMetadataRetriever()
            return try {
                retriever.setDataSource(mediaFile.absolutePath)
                val thumbDir = File(context.filesDir, "bit_thumbs").apply { mkdirs() }
                val outFile = File(thumbDir, "thumb_$taskId.jpg")

                val embedded = retriever.embeddedPicture
                if (embedded != null && embedded.isNotEmpty()) {
                    outFile.writeBytes(embedded)
                    return outFile.absolutePath
                }

                val frame = retriever.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?: retriever.frameAtTime
                if (frame != null) {
                    val scaled = scaleBitmapToMax(frame, 360)
                    FileOutputStream(outFile).use { fos ->
                        scaled.compress(Bitmap.CompressFormat.JPEG, 80, fos)
                    }
                    if (scaled !== frame) scaled.recycle()
                    frame.recycle()
                    return outFile.absolutePath
                }
                null
            } catch (_: Throwable) {
                null
            } finally {
                runCatching { retriever.release() }
            }
        }

        private fun scaleBitmapToMax(bitmap: Bitmap, maxDim: Int): Bitmap {
            val w = bitmap.width
            val h = bitmap.height
            if (w <= maxDim && h <= maxDim) return bitmap
            val scale = maxDim.toFloat() / maxOf(w, h).toFloat()
            val nw = (w * scale).toInt().coerceAtLeast(1)
            val nh = (h * scale).toInt().coerceAtLeast(1)
            return Bitmap.createScaledBitmap(bitmap, nw, nh, true)
        }
    }
}
