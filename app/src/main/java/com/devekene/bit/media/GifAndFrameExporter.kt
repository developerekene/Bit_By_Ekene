package com.devekene.bit.media

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream
import kotlin.coroutines.coroutineContext
import kotlin.math.roundToInt

/**
 * 100% local, zero-native-binary Frame Snapshot (PNG) and Animated GIF89a exporter
 * for saved MP4 videos.
 */
object GifAndFrameExporter {

    suspend fun captureFrameSnapshot(
        context: Context,
        videoUriString: String,
        positionMs: Long,
        baseTitle: String
    ): SavedMediaLocation = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        val tempFile = File(context.cacheDir, "bit_snap_${System.currentTimeMillis()}.png")
        try {
            retriever.setDataSource(context, Uri.parse(videoUriString))
            val bitmap = retriever.getFrameAtTime(
                positionMs.coerceAtLeast(0L) * 1000L,
                MediaMetadataRetriever.OPTION_CLOSEST
            ) ?: retriever.getFrameAtTime(0L)
                ?: throw IOException("Unable to capture video frame at this timestamp.")

            try {
                FileOutputStream(tempFile).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                    out.flush()
                }
            } finally {
                bitmap.recycle()
            }

            MediaStoreStorage.saveImageToPictures(
                context = context,
                tempImageFile = tempFile,
                baseName = "${baseTitle}_frame",
                mimeType = "image/png",
                extension = "png",
                albumSubfolder = "Snapshots"
            )
        } finally {
            runCatching { retriever.release() }
            runCatching { tempFile.delete() }
        }
    }

    suspend fun exportAnimatedGif(
        context: Context,
        videoUriString: String,
        startMs: Long,
        clipDurationMs: Long,
        fps: Int = 10,
        targetWidthPx: Int = 360,
        baseTitle: String,
        onProgress: (Float, String) -> Unit
    ): SavedMediaLocation = withContext(Dispatchers.IO) {
        val safeFps = fps.coerceIn(5, 15)
        val safeDurationMs = clipDurationMs.coerceIn(1000L, 10_000L)
        val frameCount = ((safeDurationMs / 1000f) * safeFps).roundToInt().coerceIn(5, 120)
        val delayCentis = (100 / safeFps).coerceAtLeast(5)

        val retriever = MediaMetadataRetriever()
        val tempGif = File(context.cacheDir, "bit_gif_${System.currentTimeMillis()}.gif")
        try {
            retriever.setDataSource(context, Uri.parse(videoUriString))
            val firstRaw = retriever.getFrameAtTime(
                startMs.coerceAtLeast(0L) * 1000L,
                MediaMetadataRetriever.OPTION_CLOSEST_SYNC
            ) ?: retriever.getFrameAtTime(0L)
                ?: throw IOException("Unable to decode video frames for GIF export.")

            val aspect = firstRaw.height.toFloat() / firstRaw.width.coerceAtLeast(1).toFloat()
            val outW = targetWidthPx.coerceIn(200, 540)
            val outH = (outW * aspect).roundToInt().coerceIn(120, 640)
            firstRaw.recycle()

            BufferedOutputStream(FileOutputStream(tempGif), 32 * 1024).use { out ->
                val encoder = PureKotlinGifEncoder(out, outW, outH)
                encoder.writeHeader()

                val stepMs = safeDurationMs.toDouble() / frameCount.toDouble()
                for (i in 0 until frameCount) {
                    coroutineContext.ensureActive()
                    val tUs = ((startMs + (i * stepMs).toLong()).coerceAtLeast(0L)) * 1000L
                    val raw = retriever.getFrameAtTime(tUs, MediaMetadataRetriever.OPTION_CLOSEST)
                        ?: continue
                    val scaled = Bitmap.createScaledBitmap(raw, outW, outH, true)
                    if (scaled !== raw) raw.recycle()
                    try {
                        encoder.addFrame(scaled, delayCentis)
                    } finally {
                        scaled.recycle()
                    }
                    val frac = (i + 1).toFloat() / frameCount.toFloat()
                    onProgress(frac * 0.92f, "Encoding GIF frame ${i + 1}/$frameCount...")
                }

                encoder.finish()
                out.flush()
            }

            onProgress(0.96f, "Saving GIF to Pictures/bit/GIFs...")
            val saved = MediaStoreStorage.saveImageToPictures(
                context = context,
                tempImageFile = tempGif,
                baseName = "${baseTitle}_clip",
                mimeType = "image/gif",
                extension = "gif",
                albumSubfolder = "GIFs"
            )
            onProgress(1f, "GIF saved!")
            saved
        } finally {
            runCatching { retriever.release() }
            runCatching { tempGif.delete() }
        }
    }
}

/**
 * Compact standards-compliant GIF89a encoder with a 256-color RGB332 Global Color Table
 * and variable-width LZW compression (100% pure Kotlin, works offline on every Android device).
 */
internal class PureKotlinGifEncoder(
    private val out: OutputStream,
    private val width: Int,
    private val height: Int
) {
    private val pixelBuffer = IntArray(width * height)
    private val indexBuffer = ByteArray(width * height)

    fun writeHeader() {
        // GIF89a Header
        out.write("GIF89a".toByteArray(Charsets.US_ASCII))
        // Logical Screen Descriptor
        writeShortLE(width)
        writeShortLE(height)
        out.write(0xF7) // Global Color Table flag=1, color res=7, sort=0, size=7 (256 colors)
        out.write(0x00) // Background color index
        out.write(0x00) // Pixel aspect ratio

        // 256-color RGB332 Global Color Table (3 bits R, 3 bits G, 2 bits B)
        for (idx in 0 until 256) {
            val r = ((idx ushr 5) and 0x07) * 255 / 7
            val g = ((idx ushr 2) and 0x07) * 255 / 7
            val b = (idx and 0x03) * 255 / 3
            out.write(r)
            out.write(g)
            out.write(b)
        }

        // NETSCAPE2.0 Application Extension for infinite looping
        out.write(0x21)
        out.write(0xFF)
        out.write(11)
        out.write("NETSCAPE2.0".toByteArray(Charsets.US_ASCII))
        out.write(3)
        out.write(1)
        writeShortLE(0) // Loop forever
        out.write(0)
    }

    fun addFrame(bitmap: Bitmap, delayCentis: Int) {
        bitmap.getPixels(pixelBuffer, 0, width, 0, 0, width, height)
        for (i in pixelBuffer.indices) {
            val c = pixelBuffer[i]
            val r = (c ushr 16) and 0xFF
            val g = (c ushr 8) and 0xFF
            val b = c and 0xFF
            val q = ((r and 0xE0) or ((g and 0xE0) ushr 3) or ((b and 0xC0) ushr 6))
            indexBuffer[i] = q.toByte()
        }

        // Graphic Control Extension
        out.write(0x21)
        out.write(0xF9)
        out.write(4)
        out.write(0x04) // Disposal: do not dispose
        writeShortLE(delayCentis)
        out.write(0) // Transparent color index (unused)
        out.write(0)

        // Image Descriptor
        out.write(0x2C)
        writeShortLE(0)
        writeShortLE(0)
        writeShortLE(width)
        writeShortLE(height)
        out.write(0x00) // No local color table

        // LZW Image Data (min code size = 8)
        writeLzwCompressed(indexBuffer)
    }

    fun finish() {
        out.write(0x3B) // GIF Trailer
    }

    private fun writeLzwCompressed(pixels: ByteArray) {
        val minCodeSize = 8
        out.write(minCodeSize)

        val clearCode = 1 shl minCodeSize // 256
        val eoiCode = clearCode + 1 // 257
        var nextCode = eoiCode + 1
        var codeSize = minCodeSize + 1
        var maxCodeForSize = (1 shl codeSize) - 1

        val tableSize = 4096
        val hashSize = 8192
        val hashKeys = IntArray(hashSize) { -1 }
        val hashValues = IntArray(hashSize)

        val subBlock = ByteArrayOutputStream(256)
        var bitBuf = 0
        var bitCount = 0

        fun flushSubBlock() {
            if (subBlock.size() > 0) {
                val bytes = subBlock.toByteArray()
                out.write(bytes.size)
                out.write(bytes)
                subBlock.reset()
            }
        }

        fun emitCode(code: Int) {
            bitBuf = bitBuf or (code shl bitCount)
            bitCount += codeSize
            while (bitCount >= 8) {
                subBlock.write(bitBuf and 0xFF)
                bitBuf = bitBuf ushr 8
                bitCount -= 8
                if (subBlock.size() == 255) {
                    flushSubBlock()
                }
            }
        }

        fun resetTable() {
            hashKeys.fill(-1)
            nextCode = eoiCode + 1
            codeSize = minCodeSize + 1
            maxCodeForSize = (1 shl codeSize) - 1
        }

        emitCode(clearCode)
        if (pixels.isNotEmpty()) {
            var prefix = pixels[0].toInt() and 0xFF
            for (i in 1 until pixels.size) {
                val k = pixels[i].toInt() and 0xFF
                val key = (prefix shl 8) or k
                var slot = ((key * 2654435761L).toInt() ushr 19) and (hashSize - 1)
                var found = -1
                while (hashKeys[slot] != -1) {
                    if (hashKeys[slot] == key) {
                        found = hashValues[slot]
                        break
                    }
                    slot = (slot + 1) and (hashSize - 1)
                }

                if (found != -1) {
                    prefix = found
                } else {
                    emitCode(prefix)
                    if (nextCode < tableSize) {
                        hashKeys[slot] = key
                        hashValues[slot] = nextCode++
                        if (nextCode - 1 > maxCodeForSize && codeSize < 12) {
                            codeSize++
                            maxCodeForSize = (1 shl codeSize) - 1
                        }
                    } else {
                        emitCode(clearCode)
                        resetTable()
                    }
                    prefix = k
                }
            }
            emitCode(prefix)
        }
        emitCode(eoiCode)

        if (bitCount > 0) {
            subBlock.write(bitBuf and 0xFF)
        }
        flushSubBlock()
        out.write(0) // Block terminator
    }

    private fun writeShortLE(value: Int) {
        out.write(value and 0xFF)
        out.write((value ushr 8) and 0xFF)
    }
}
