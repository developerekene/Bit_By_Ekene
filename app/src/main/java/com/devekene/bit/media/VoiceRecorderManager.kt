package com.devekene.bit.media

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.net.Uri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

data class VoiceRecorderState(
    val isRecording: Boolean = false,
    val isPaused: Boolean = false,
    val elapsedMs: Long = 0L,
    val levels: List<Float> = List(36) { 0.08f },
    val errorMessage: String? = null
)

/**
 * 100% on-device PCM voice recorder writing a lossless local WAV file into app cache
 * so recordings flow straight into bit's MP3 Studio (trim, silence-trim, EQ, ID3 tags).
 */
class VoiceRecorderManager(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow(VoiceRecorderState())
    val state: StateFlow<VoiceRecorderState> = _state.asStateFlow()

    private var recordJob: Job? = null
    private var audioRecord: AudioRecord? = null
    private var rawPcmFile: File? = null

    @Volatile
    private var paused = false

    @Volatile
    private var totalPcmBytes = 0L

    @SuppressLint("MissingPermission")
    fun startRecording() {
        if (_state.value.isRecording) return

        val sampleRate = SAMPLE_RATE
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)

        val recorder = try {
            AudioRecord(
                MediaRecorder.AudioSource.MIC,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBuf * 2
            )
        } catch (t: Throwable) {
            _state.update { it.copy(errorMessage = t.message ?: "Unable to initialize microphone.") }
            return
        }

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            _state.update { it.copy(errorMessage = "Microphone could not be initialized on this device.") }
            return
        }

        val dir = File(context.cacheDir, "voice_recordings").apply { mkdirs() }
        val pcmFile = File(dir, "rec_${System.currentTimeMillis()}.pcm")
        rawPcmFile = pcmFile
        audioRecord = recorder
        paused = false
        totalPcmBytes = 0L

        _state.value = VoiceRecorderState(isRecording = true, isPaused = false)

        recordJob = scope.launch {
            val readBuf = ShortArray(minBuf / 2)
            val byteBuf = ByteArray(readBuf.size * 2)
            try {
                recorder.startRecording()
                FileOutputStream(pcmFile).use { fos ->
                    while (isActive && _state.value.isRecording) {
                        val readShorts = recorder.read(readBuf, 0, readBuf.size)
                        if (readShorts <= 0) continue
                        if (paused) continue

                        var peak = 0
                        for (i in 0 until readShorts) {
                            val s = readBuf[i].toInt()
                            val mag = abs(s)
                            if (mag > peak) peak = mag
                            byteBuf[i * 2] = (s and 0xFF).toByte()
                            byteBuf[i * 2 + 1] = ((s ushr 8) and 0xFF).toByte()
                        }
                        fos.write(byteBuf, 0, readShorts * 2)
                        totalPcmBytes += readShorts * 2L

                        val normalized = (peak.toFloat() / 24_000f).coerceIn(0.08f, 1.0f)
                        val elapsedMs = (totalPcmBytes * 1000L) / (SAMPLE_RATE * 2L)
                        _state.update { current ->
                            val updatedLevels = (current.levels.drop(1) + normalized)
                            current.copy(elapsedMs = elapsedMs, levels = updatedLevels)
                        }
                    }
                    fos.flush()
                }
            } catch (t: Throwable) {
                _state.update { it.copy(errorMessage = t.message ?: "Recording interrupted.") }
            } finally {
                runCatching { recorder.stop() }
                runCatching { recorder.release() }
                audioRecord = null
            }
        }
    }

    fun togglePause() {
        if (!_state.value.isRecording) return
        paused = !paused
        _state.update { it.copy(isPaused = paused) }
    }

    suspend fun stopAndFinalizeWav(): Uri? = withContext(Dispatchers.IO) {
        _state.update { it.copy(isRecording = false, isPaused = false) }
        recordJob?.join()
        recordJob = null

        val pcm = rawPcmFile ?: return@withContext null
        if (!pcm.exists() || pcm.length() == 0L) {
            runCatching { pcm.delete() }
            return@withContext null
        }

        val wavFile = File(pcm.parentFile, pcm.nameWithoutExtension + ".wav")
        try {
            writeWavFile(pcm, wavFile, SAMPLE_RATE, channels = 1, bitsPerSample = 16)
            runCatching { pcm.delete() }
            rawPcmFile = null
            Uri.fromFile(wavFile)
        } catch (_: IOException) {
            null
        }
    }

    fun cancelAndDiscard() {
        _state.update { it.copy(isRecording = false, isPaused = false) }
        recordJob?.cancel()
        recordJob = null
        runCatching { rawPcmFile?.delete() }
        rawPcmFile = null
        _state.value = VoiceRecorderState()
    }

    private fun writeWavFile(
        pcmFile: File,
        wavFile: File,
        sampleRate: Int,
        channels: Int,
        bitsPerSample: Int
    ) {
        val pcmSize = pcmFile.length().toInt()
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val blockAlign = channels * bitsPerSample / 8
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(36 + pcmSize)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16)
            putShort(1) // PCM
            putShort(channels.toShort())
            putInt(sampleRate)
            putInt(byteRate)
            putShort(blockAlign.toShort())
            putShort(bitsPerSample.toShort())
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(pcmSize)
        }.array()

        FileOutputStream(wavFile).use { out ->
            out.write(header)
            FileInputStream(pcmFile).use { input ->
                input.copyTo(out, 32 * 1024)
            }
            out.flush()
        }
    }

    companion object {
        const val SAMPLE_RATE = 44_100
    }
}
