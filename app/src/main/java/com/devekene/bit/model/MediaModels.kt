package com.devekene.bit.model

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
    val fadeInOut: Boolean = false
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
    val mp4Count: Int = 0
) {
    val totalCount: Int get() = mp3Count + mp4Count
    val mp3Fraction: Float get() = if (totalBytes > 0L) (mp3Bytes.toFloat() / totalBytes).coerceIn(0f, 1f) else 0f
    val mp4Fraction: Float get() = if (totalBytes > 0L) (mp4Bytes.toFloat() / totalBytes).coerceIn(0f, 1f) else 0f
}
