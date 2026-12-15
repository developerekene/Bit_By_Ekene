package com.devekene.bit.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets

/**
 * Spec-compliant pure-Kotlin ID3v2.3 binary header writer for MP3 files.
 * Writes TIT2 (Title), TPE1 (Artist), TALB (Album), and APIC (JPEG cover art).
 */
object Id3TagWriter {

    fun buildId3v23Header(
        title: String?,
        artist: String?,
        album: String?,
        coverArtJpeg: ByteArray?
    ): ByteArray {
        val framesOut = ByteArrayOutputStream()

        title?.trim()?.takeIf { it.isNotEmpty() }?.let {
            writeTextFrame(framesOut, "TIT2", it)
        }
        artist?.trim()?.takeIf { it.isNotEmpty() }?.let {
            writeTextFrame(framesOut, "TPE1", it)
        }
        album?.trim()?.takeIf { it.isNotEmpty() }?.let {
            writeTextFrame(framesOut, "TALB", it)
        }
        if (coverArtJpeg != null && coverArtJpeg.isNotEmpty()) {
            writeApicFrame(framesOut, coverArtJpeg)
        }

        val frameBytes = framesOut.toByteArray()
        if (frameBytes.isEmpty()) return ByteArray(0)

        val header = ByteArray(10 + frameBytes.size)
        // "ID3" magic
        header[0] = 'I'.code.toByte()
        header[1] = 'D'.code.toByte()
        header[2] = '3'.code.toByte()
        // Version 2.3.0
        header[3] = 3
        header[4] = 0
        // Flags
        header[5] = 0
        // Synchsafe 28-bit size
        val size = frameBytes.size
        header[6] = ((size ushr 21) and 0x7F).toByte()
        header[7] = ((size ushr 14) and 0x7F).toByte()
        header[8] = ((size ushr 7) and 0x7F).toByte()
        header[9] = (size and 0x7F).toByte()

        System.arraycopy(frameBytes, 0, header, 10, frameBytes.size)
        return header
    }

    fun prependTagsToMp3(
        context: Context,
        mp3File: File,
        title: String?,
        artist: String?,
        album: String?,
        coverArtUri: String?
    ) {
        val coverBytes = coverArtUri?.let { loadScaledJpegBytes(context, it) }
        val header = buildId3v23Header(title, artist, album, coverBytes)
        if (header.isEmpty()) return

        val tempTagged = File(mp3File.parentFile, "${mp3File.name}.id3tmp")
        FileOutputStream(tempTagged).use { out ->
            out.write(header)
            FileInputStream(mp3File).use { input ->
                input.copyTo(out, bufferSize = 32 * 1024)
            }
            out.flush()
        }
        if (mp3File.delete()) {
            tempTagged.renameTo(mp3File)
        } else {
            tempTagged.copyTo(mp3File, overwrite = true)
            tempTagged.delete()
        }
    }

    private fun writeTextFrame(out: ByteArrayOutputStream, frameId: String, value: String) {
        // Encoding byte 0x01 = UTF-16 with BOM (universally supported in ID3v2.3)
        val utf16Bytes = value.toByteArray(StandardCharsets.UTF_16)
        val payloadSize = 1 + utf16Bytes.size

        out.write(frameId.toByteArray(StandardCharsets.US_ASCII))
        writeBigEndianInt(out, payloadSize)
        // Frame flags (2 bytes)
        out.write(0)
        out.write(0)
        // Text encoding = UTF-16 with BOM
        out.write(0x01)
        out.write(utf16Bytes)
    }

    private fun writeApicFrame(out: ByteArrayOutputStream, jpegBytes: ByteArray) {
        val mimeBytes = "image/jpeg".toByteArray(StandardCharsets.US_ASCII)
        // Payload: encoding(1) + mime + 0x00 + picType(1=3 Front Cover) + desc(0x00) + imageData
        val payloadSize = 1 + mimeBytes.size + 1 + 1 + 1 + jpegBytes.size

        out.write("APIC".toByteArray(StandardCharsets.US_ASCII))
        writeBigEndianInt(out, payloadSize)
        out.write(0)
        out.write(0)
        out.write(0x00) // ISO-8859-1 description encoding
        out.write(mimeBytes)
        out.write(0x00) // null terminator for MIME
        out.write(0x03) // Picture type: Cover (front)
        out.write(0x00) // Empty description terminator
        out.write(jpegBytes)
    }

    private fun writeBigEndianInt(out: ByteArrayOutputStream, value: Int) {
        out.write((value ushr 24) and 0xFF)
        out.write((value ushr 16) and 0xFF)
        out.write((value ushr 8) and 0xFF)
        out.write(value and 0xFF)
    }

    private fun loadScaledJpegBytes(context: Context, uriString: String): ByteArray? {
        return runCatching {
            val uri = Uri.parse(uriString)
            val original = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream)
            } ?: return null

            val maxDim = 512
            val scaled = if (original.width > maxDim || original.height > maxDim) {
                val ratio = maxDim.toFloat() / maxOf(original.width, original.height).toFloat()
                Bitmap.createScaledBitmap(
                    original,
                    (original.width * ratio).toInt().coerceAtLeast(1),
                    (original.height * ratio).toInt().coerceAtLeast(1),
                    true
                )
            } else {
                original
            }

            val baos = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 85, baos)
            if (scaled !== original) scaled.recycle()
            original.recycle()
            baos.toByteArray()
        }.getOrNull()
    }
}
