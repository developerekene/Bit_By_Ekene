package com.devekene.bit

import com.devekene.bit.data.preferences.BitPreferences
import com.devekene.bit.media.Id3TagWriter
import com.devekene.bit.media.UrlParser
import com.devekene.bit.model.AudioQuality
import com.devekene.bit.model.MediaFormatType
import com.devekene.bit.model.StorageStats
import com.devekene.bit.model.VideoResolution
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets

class BitUnitTest {

    @Test
    fun `url parser validates and extracts direct mp4 metadata`() {
        val result = UrlParser.inspect("https://cdn.example.com/clips/ocean_wave.mp4?token=123")
        assertTrue(result.isValid)
        assertEquals("mp4", result.detectedExtension)
        assertEquals("ocean_wave", result.suggestedTitle)
        assertFalse(result.isLocalUri)
    }

    @Test
    fun `url parser normalizes bare domain link`() {
        val result = UrlParser.inspect("media.example.org/track.mp3")
        assertTrue(result.isValid)
        assertEquals("https://media.example.org/track.mp3", result.normalizedUrl)
        assertEquals("mp3", result.detectedExtension)
        assertEquals("track", result.suggestedTitle)
    }

    @Test
    fun `url parser rejects blank or malformed text`() {
        assertFalse(UrlParser.inspect("   ").isValid)
        assertFalse(UrlParser.inspect("not a valid link").isValid)
    }

    @Test
    fun `url parser handles multi-line batch links and deduplicates`() {
        val raw = """
            https://cdn.example.com/one.mp4
            media.example.org/two.mp3
            https://cdn.example.com/one.mp4
            invalid line
        """.trimIndent()
        val parsed = UrlParser.parseBatch(raw)
        val valid = parsed.filter { it.isValid }
        assertEquals(3, parsed.size)
        assertEquals(2, valid.size)
        assertEquals("https://cdn.example.com/one.mp4", valid[0].normalizedUrl)
        assertEquals("https://media.example.org/two.mp3", valid[1].normalizedUrl)
        assertFalse(parsed.last().isValid)
    }

    @Test
    fun `quality presets map cleanly and estimate output sizes`() {
        assertEquals(VideoResolution.P1080, VideoResolution.fromHeight(1080))
        assertEquals(VideoResolution.P720, VideoResolution.fromHeight(999))
        assertEquals(AudioQuality.KBPS_320, AudioQuality.fromBitrate(320))
        assertEquals(AudioQuality.KBPS_192, AudioQuality.fromBitrate(999))
        assertEquals(MediaFormatType.MP3, MediaFormatType.fromString("mp3"))

        val mp4Size = VideoResolution.P1080.estimateSizeBytes(60_000L)
        val mp4LiteSize = VideoResolution.P360.estimateSizeBytes(60_000L)
        assertTrue(mp4Size > mp4LiteSize)
        assertTrue(mp4LiteSize > 0L)

        val mp3High = AudioQuality.KBPS_320.estimateSizeBytes(60_000L)
        val mp3Compact = AudioQuality.KBPS_128.estimateSizeBytes(60_000L)
        assertTrue(mp3High > mp3Compact)
        assertEquals(2_400_000L, mp3High)
    }

    @Test
    fun `id3v23 writer creates valid header with text and apic frames`() {
        val fakeJpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())
        val header = Id3TagWriter.buildId3v23Header(
            title = "Midnight Echo",
            artist = "Bit Studio",
            album = "Offline Cuts",
            coverArtJpeg = fakeJpeg
        )
        assertTrue(header.size > 40)
        assertEquals("ID3", String(header, 0, 3, StandardCharsets.US_ASCII))
        assertEquals(3, header[3].toInt())
        assertEquals(0, header[4].toInt())

        val asciiDump = String(header, StandardCharsets.ISO_8859_1)
        assertTrue(asciiDump.contains("TIT2"))
        assertTrue(asciiDump.contains("TPE1"))
        assertTrue(asciiDump.contains("TALB"))
        assertTrue(asciiDump.contains("APIC"))
        assertTrue(asciiDump.contains("image/jpeg"))
    }

    @Test
    fun `folder sanitizer and storage stats compute cleanly`() {
        assertEquals("My_Podcasts", BitPreferences.sanitizeFolderName("  My  Podcasts/!! "))
        assertEquals("", BitPreferences.sanitizeFolderName("///"))

        val stats = StorageStats(
            totalBytes = 1000L,
            mp3Bytes = 250L,
            mp4Bytes = 750L,
            mp3Count = 2,
            mp4Count = 3
        )
        assertEquals(5, stats.totalCount)
        assertEquals(0.25f, stats.mp3Fraction, 0.001f)
        assertEquals(0.75f, stats.mp4Fraction, 0.001f)
    }
}
