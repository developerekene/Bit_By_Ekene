package com.devekene.bit.model

import kotlinx.serialization.Serializable

enum class MediaFormatType(
    val extension: String,
    val mimeType: String,
    val displayName: String,
    val shortLabel: String
) {
    MP3(
        extension = "mp3",
        mimeType = "audio/mpeg",
        displayName = "Audio (MP3)",
        shortLabel = "MP3"
    ),
    MP4(
        extension = "mp4",
        mimeType = "video/mp4",
        displayName = "Video (MP4)",
        shortLabel = "MP4"
    );

    companion object {
        fun fromString(value: String): MediaFormatType =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: MP4
    }
}

enum class VideoResolution(
    val label: String,
    val shortLabel: String,
    val heightPx: Int,
    val targetBitrateBps: Int,
    val description: String
) {
    P1080(
        label = "1080p Full HD",
        shortLabel = "1080p",
        heightPx = 1080,
        targetBitrateBps = 6_000_000,
        description = "Crisp detail"
    ),
    P720(
        label = "720p HD",
        shortLabel = "720p",
        heightPx = 720,
        targetBitrateBps = 3_000_000,
        description = "Balanced"
    ),
    P480(
        label = "480p SD",
        shortLabel = "480p",
        heightPx = 480,
        targetBitrateBps = 1_500_000,
        description = "Compact"
    ),
    P360(
        label = "360p Lite",
        shortLabel = "360p",
        heightPx = 360,
        targetBitrateBps = 850_000,
        description = "Ultra fast"
    );

    fun estimateSizeBytes(durationMs: Long): Long {
        if (durationMs <= 0L) return 0L
        val seconds = durationMs / 1000.0
        val totalBps = targetBitrateBps + 128_000L
        return ((totalBps / 8.0) * seconds).toLong().coerceAtLeast(16_384L)
    }

    companion object {
        fun fromHeight(height: Int): VideoResolution =
            entries.firstOrNull { it.heightPx == height } ?: P720
    }
}

enum class AudioQuality(
    val label: String,
    val shortLabel: String,
    val bitrateKbps: Int,
    val description: String
) {
    KBPS_320(
        label = "320 kbps",
        shortLabel = "320k",
        bitrateKbps = 320,
        description = "Studio fidelity"
    ),
    KBPS_192(
        label = "192 kbps",
        shortLabel = "192k",
        bitrateKbps = 192,
        description = "High quality"
    ),
    KBPS_128(
        label = "128 kbps",
        shortLabel = "128k",
        bitrateKbps = 128,
        description = "Compact size"
    );

    fun estimateSizeBytes(durationMs: Long): Long {
        if (durationMs <= 0L) return 0L
        val seconds = durationMs / 1000.0
        return ((bitrateKbps * 1000.0 / 8.0) * seconds).toLong().coerceAtLeast(8_192L)
    }

    companion object {
        fun fromBitrate(kbps: Int): AudioQuality =
            entries.firstOrNull { it.bitrateKbps == kbps } ?: KBPS_192
    }
}

enum class AudioEqPreset(
    val label: String,
    val description: String
) {
    FLAT("Flat", "Natural neutral response"),
    VOICE_CLARITY("Voice Clarity", "Crisp speech & vocal presence"),
    BASS_BOOST("Bass Boost", "Warm punchy low-end"),
    TREBLE_CRISP("Crisp Air", "Bright sparkle & detail");

    companion object {
        fun fromString(value: String?): AudioEqPreset =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: FLAT
    }
}

enum class AppThemeMode(val label: String, val subtitle: String) {
    LIGHT("Light", "Crisp white & vibrant accent"),
    DARK("Dark", "Deep slate & luminous accent"),
    AMOLED("AMOLED", "Pure black for OLED displays");

    companion object {
        fun fromString(value: String?): AppThemeMode =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: LIGHT
    }
}

enum class AppAccentPalette(
    val label: String,
    val previewColorHex: Long
) {
    PURPLE("Electric Purple", 0xFF6D28D9),
    EMERALD("Studio Emerald", 0xFF059669),
    CRIMSON("Pulse Crimson", 0xFFDC2626),
    MONOCHROME("Ink Mono", 0xFF1F2937),
    DYNAMIC("Material You", 0xFF7C3AED);

    companion object {
        fun fromString(value: String?): AppAccentPalette =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: PURPLE
    }
}

enum class SleepTimerOption(val label: String, val minutes: Int) {
    OFF("Off", 0),
    MIN_15("15 min", 15),
    MIN_30("30 min", 30),
    MIN_60("60 min", 60),
    END_OF_TRACK("End of Track", -1)
}

enum class AudioMergeTransition(val label: String, val description: String, val durationMs: Int) {
    NONE("Seamless Join", "No gap between clips", 0),
    GAP_1S("1s Pause", "Clean 1-second silence gap", 1000),
    CROSSFADE_1_5S("1.5s Crossfade", "Smooth overlap blend", 1500)
}

@Serializable
data class ConversionPreset(
    val id: String,
    val name: String,
    val subtitle: String,
    val format: String,
    val videoHeight: Int = 720,
    val audioBitrateKbps: Int = 192,
    val subfolder: String = "",
    val normalizeAudio: Boolean = false,
    val fadeInOut: Boolean = false,
    val trimSilence: Boolean = false,
    val tempoFactor: Float = 1.0f,
    val pitchSemitones: Float = 0f,
    val eqPreset: String = "FLAT",
    val isBuiltIn: Boolean = false
) {
    val formatType: MediaFormatType get() = MediaFormatType.fromString(format)
    val videoResolution: VideoResolution get() = VideoResolution.fromHeight(videoHeight)
    val audioQuality: AudioQuality get() = AudioQuality.fromBitrate(audioBitrateKbps)
    val audioEqPreset: AudioEqPreset get() = AudioEqPreset.fromString(eqPreset)

    companion object {
        val BUILT_IN: List<ConversionPreset> = listOf(
            ConversionPreset(
                id = "preset_podcast_voice",
                name = "Podcast Voice",
                subtitle = "MP3 128k • Silence Trim • Voice EQ",
                format = MediaFormatType.MP3.name,
                audioBitrateKbps = 128,
                subfolder = "Podcasts",
                normalizeAudio = true,
                fadeInOut = true,
                trimSilence = true,
                eqPreset = AudioEqPreset.VOICE_CLARITY.name,
                isBuiltIn = true
            ),
            ConversionPreset(
                id = "preset_studio_audio",
                name = "Studio Audio",
                subtitle = "MP3 320k • High Fidelity",
                format = MediaFormatType.MP3.name,
                audioBitrateKbps = 320,
                subfolder = "Music",
                normalizeAudio = false,
                fadeInOut = false,
                eqPreset = AudioEqPreset.FLAT.name,
                isBuiltIn = true
            ),
            ConversionPreset(
                id = "preset_social_clip",
                name = "Social Clip",
                subtitle = "MP4 720p • Balanced HD",
                format = MediaFormatType.MP4.name,
                videoHeight = 720,
                subfolder = "Clips",
                isBuiltIn = true
            ),
            ConversionPreset(
                id = "preset_compact_share",
                name = "Compact Share",
                subtitle = "MP4 480p • Fast messaging",
                format = MediaFormatType.MP4.name,
                videoHeight = 480,
                subfolder = "Clips",
                isBuiltIn = true
            ),
            ConversionPreset(
                id = "preset_archival_hd",
                name = "Archival HD",
                subtitle = "MP4 1080p • Full crisp detail",
                format = MediaFormatType.MP4.name,
                videoHeight = 1080,
                subfolder = "",
                isBuiltIn = true
            )
        )
    }
}

enum class ConversionStatus {
    QUEUED,
    PAUSED,
    FETCHING,
    CONVERTING,
    SAVING,
    COMPLETED,
    FAILED,
    CANCELLED;

    val isActive: Boolean
        get() = this == QUEUED || this == PAUSED || this == FETCHING || this == CONVERTING || this == SAVING

    val isRunning: Boolean
        get() = this == FETCHING || this == CONVERTING || this == SAVING

    companion object {
        fun fromString(value: String): ConversionStatus =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: FAILED
    }
}

enum class DownloadsSortOrder(val label: String) {
    DATE_DESC("Newest"),
    SIZE_DESC("Largest"),
    NAME_ASC("A–Z")
}

data class UrlInspectionResult(
    val isValid: Boolean,
    val normalizedUrl: String,
    val sourceKind: String,
    val suggestedTitle: String,
    val detectedExtension: String?,
    val isLocalUri: Boolean
)

data class MediaPreviewInfo(
    val sourceUrl: String,
    val isLoading: Boolean = false,
    val thumbnailPath: String? = null,
    val durationMs: Long = 0L,
    val widthPx: Int = 0,
    val heightPx: Int = 0,
    val sourceSizeBytes: Long = 0L,
    val hasVideo: Boolean = true,
    val hasAudio: Boolean = true,
    val embeddedTitle: String? = null,
    val embeddedArtist: String? = null,
    val embeddedAlbum: String? = null,
    val note: String? = null
) {
    val nativeResolutionLabel: String?
        get() = if (widthPx > 0 && heightPx > 0) "${widthPx}×${heightPx}" else null
}

data class Mp3TagConfig(
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val coverArtUri: String? = null,
    val normalizeAudio: Boolean = false,
    val fadeInOut: Boolean = false,
    val trimSilence: Boolean = false,
    val tempoFactor: Float = 1.0f,
    val pitchSemitones: Float = 0f,
    val eqPreset: AudioEqPreset = AudioEqPreset.FLAT
)

data class TrimConfig(
    val enabled: Boolean = false,
    val startMs: Long = 0L,
    val endMs: Long = 0L
)

data class StorageStats(
    val totalBytes: Long = 0L,
    val mp3Bytes: Long = 0L,
    val mp4Bytes: Long = 0L,
    val mp3Count: Int = 0,
    val mp4Count: Int = 0,
    val privateCount: Int = 0,
    val tempCacheBytes: Long = 0L,
    val failedCount: Int = 0
) {
    val totalCount: Int get() = mp3Count + mp4Count
    val mp3Fraction: Float get() = if (totalBytes > 0L) (mp3Bytes.toFloat() / totalBytes).coerceIn(0f, 1f) else 0f
    val mp4Fraction: Float get() = if (totalBytes > 0L) (mp4Bytes.toFloat() / totalBytes).coerceIn(0f, 1f) else 0f
}
