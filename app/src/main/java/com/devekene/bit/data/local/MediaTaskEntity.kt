package com.devekene.bit.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.devekene.bit.model.AudioEqPreset
import com.devekene.bit.model.ConversionStatus
import com.devekene.bit.model.MediaFormatType

@Entity(tableName = "media_tasks")
data class MediaTaskEntity(
    @PrimaryKey val id: String,
    val sourceUrl: String,
    val fileName: String,
    val format: String,
    val qualityLabel: String,
    val targetHeight: Int,
    val targetBitrateKbps: Int,
    val status: String,
    val progress: Float,
    val stageLabel: String,
    val outputUri: String? = null,
    val displayLocation: String? = null,
    val subfolder: String = "",
    val fileSizeBytes: Long = 0L,
    val durationMs: Long = 0L,
    val videoWidth: Int = 0,
    val videoHeight: Int = 0,
    val videoCodec: String? = null,
    val audioCodec: String? = null,
    val sampleRateHz: Int = 0,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = 0L,
    val id3Title: String? = null,
    val id3Artist: String? = null,
    val id3Album: String? = null,
    val coverArtUri: String? = null,
    val normalizeAudio: Boolean = false,
    val fadeInOut: Boolean = false,
    val trimSilence: Boolean = false,
    val tempoFactor: Float = 1.0f,
    val pitchSemitones: Float = 0f,
    val eqPreset: String = AudioEqPreset.FLAT.name,
    val isPrivate: Boolean = false,
    val thumbnailPath: String? = null,
    val queueOrder: Long = System.currentTimeMillis(),
    val errorMessage: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val completedAt: Long? = null
) {
    val formatType: MediaFormatType
        get() = MediaFormatType.fromString(format)

    val statusEnum: ConversionStatus
        get() = ConversionStatus.fromString(status)

    val eqPresetEnum: AudioEqPreset
        get() = AudioEqPreset.fromString(eqPreset)

    val hasTrim: Boolean
        get() = trimStartMs > 0L || trimEndMs > 0L
}
