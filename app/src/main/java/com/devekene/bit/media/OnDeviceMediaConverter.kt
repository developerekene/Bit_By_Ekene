package com.devekene.bit.media

import android.content.ContentResolver
import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Handler
import android.os.HandlerThread
import androidx.annotation.OptIn
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import com.devekene.bit.model.AudioEqPreset
import com.devekene.bit.model.AudioQuality
import com.devekene.bit.model.ConversionStatus
import com.devekene.bit.model.MediaFormatType
import com.devekene.bit.model.Mp3TagConfig
import com.devekene.bit.model.VideoResolution
import de.sciss.jump3r.mp3.BitStream
import de.sciss.jump3r.mp3.GainAnalysis
import de.sciss.jump3r.mp3.ID3Tag
import de.sciss.jump3r.mp3.Lame
import de.sciss.jump3r.mp3.LameGlobalFlags
import de.sciss.jump3r.mp3.MPEGMode
import de.sciss.jump3r.mp3.Presets
import de.sciss.jump3r.mp3.Quantize
import de.sciss.jump3r.mp3.QuantizePVT
import de.sciss.jump3r.mp3.Reservoir
import de.sciss.jump3r.mp3.Takehiro
import de.sciss.jump3r.mp3.VBRTag
import de.sciss.jump3r.mp3.Version
import de.sciss.jump3r.mpg.MPGLib
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.URI
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.abs
import kotlin.math.tanh

data class ConversionRequest(
    val taskId: String,
    val sourceUrl: String,
    val fileName: String,
    val format: MediaFormatType,
    val videoResolution: VideoResolution,
    val audioQuality: AudioQuality,
    val subfolder: String = "",
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = 0L,
    val mp3TagConfig: Mp3TagConfig = Mp3TagConfig(),
    val batteryFriendlyMode: Boolean = false,
    val autoRetryEnabled: Boolean = true
)

data class ConversionOutput(
    val savedLocation: SavedMediaLocation,
    val durationMs: Long,
    val videoWidth: Int,
    val videoHeight: Int,
    val videoCodec: String?,
    val audioCodec: String?,
    val sampleRateHz: Int,
    val thumbnailPath: String?
)

class OnDeviceMediaConverter(private val context: Context) {

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .build()
    }

    suspend fun convertAndSave(
        request: ConversionRequest,
        onProgress: suspend (ConversionStatus, Float, String) -> Unit
    ): ConversionOutput = withContext(Dispatchers.IO) {
        val workDir = File(context.cacheDir, "bit_work_${request.taskId}").apply { mkdirs() }
        val inputFile = File(workDir, "source_input.bin")
        val outputFile = File(workDir, "converted_output.${request.format.extension}")

        try {
            onProgress(ConversionStatus.FETCHING, 0.04f, "Inspecting source...")
            acquireSource(
                sourceUrl = request.sourceUrl,
                destFile = inputFile,
                autoRetry = request.autoRetryEnabled,
                onStatusMessage = { msg -> onProgress(ConversionStatus.FETCHING, 0.06f, msg) },
                onDownloadProgress = { frac ->
                    onProgress(
                        ConversionStatus.FETCHING,
                        0.05f + frac * 0.38f,
                        "Downloading media (${(frac * 100).toInt()}%)..."
                    )
                }
            )

            coroutineContext.ensureActive()

            val sourceMeta = extractBasicMeta(inputFile)
            val safeTrimStart = request.trimStartMs.coerceAtLeast(0L)
            val safeTrimEnd = if (request.trimEndMs > safeTrimStart) request.trimEndMs else 0L

            when (request.format) {
                MediaFormatType.MP4 -> {
                    val trimTag = if (safeTrimStart > 0L || safeTrimEnd > 0L) " (trimmed)" else ""
                    onProgress(
                        ConversionStatus.CONVERTING,
                        0.44f,
                        "Transcoding ${request.videoResolution.shortLabel} MP4$trimTag..."
                    )
                    transcodeToMp4(
                        inputFile = inputFile,
                        outputFile = outputFile,
                        resolution = request.videoResolution,
                        trimStartMs = safeTrimStart,
                        trimEndMs = safeTrimEnd,
                        onTranscodeProgress = { frac ->
                            onProgress(
                                ConversionStatus.CONVERTING,
                                0.44f + frac * 0.48f,
                                "Converting ${request.videoResolution.shortLabel} MP4 (${(frac * 100).toInt()}%)..."
                            )
                        }
                    )
                }

                MediaFormatType.MP3 -> {
                    val polishTag = buildList {
                        if (safeTrimStart > 0L || safeTrimEnd > 0L) add("trimmed")
                        if (request.mp3TagConfig.trimSilence) add("silence-cut")
                        if (request.mp3TagConfig.normalizeAudio) add("normalized")
                        if (request.mp3TagConfig.fadeInOut) add("faded")
                        if (request.mp3TagConfig.eqPreset != AudioEqPreset.FLAT) add(request.mp3TagConfig.eqPreset.label)
                        if (abs(request.mp3TagConfig.tempoFactor - 1.0f) > 0.02f) add("${String.format(Locale.US, "%.2fx", request.mp3TagConfig.tempoFactor)}")
                        if (abs(request.mp3TagConfig.pitchSemitones) > 0.1f) add("${if (request.mp3TagConfig.pitchSemitones > 0) "+" else ""}${request.mp3TagConfig.pitchSemitones.toInt()}st")
                    }.joinToString(", ").let { if (it.isNotEmpty()) " ($it)" else "" }

                    onProgress(
                        ConversionStatus.CONVERTING,
                        0.44f,
                        "Encoding ${request.audioQuality.label} MP3$polishTag..."
                    )
                    transcodeToMp3(
                        inputFile = inputFile,
                        outputFile = outputFile,
                        bitrateKbps = request.audioQuality.bitrateKbps,
                        trimStartMs = safeTrimStart,
                        trimEndMs = safeTrimEnd,
                        normalizeAudio = request.mp3TagConfig.normalizeAudio,
                        fadeInOut = request.mp3TagConfig.fadeInOut,
                        trimSilence = request.mp3TagConfig.trimSilence,
                        tempoFactor = request.mp3TagConfig.tempoFactor,
                        pitchSemitones = request.mp3TagConfig.pitchSemitones,
                        eqPreset = request.mp3TagConfig.eqPreset,
                        batteryFriendly = request.batteryFriendlyMode,
                        onEncodeProgress = { frac ->
                            onProgress(
                                ConversionStatus.CONVERTING,
                                0.44f + frac * 0.46f,
                                "Encoding ${request.audioQuality.label} MP3 (${(frac * 100).toInt()}%)..."
                            )
                        }
                    )

                    val tags = request.mp3TagConfig
                    if (tags.title.isNotBlank() || tags.artist.isNotBlank() ||
                        tags.album.isNotBlank() || !tags.coverArtUri.isNullOrBlank()
                    ) {
                        onProgress(ConversionStatus.SAVING, 0.92f, "Writing ID3v2.3 tags & cover art...")
                        Id3TagWriter.prependTagsToMp3(
                            context = context,
                            mp3File = outputFile,
                            title = tags.title.ifBlank { request.fileName },
                            artist = tags.artist,
                            album = tags.album,
                            coverArtUri = tags.coverArtUri
                        )
                    }
                }
            }

            coroutineContext.ensureActive()
            val folderNote = if (request.subfolder.isNotBlank()) "Downloads/bit/${request.subfolder}" else "Downloads/bit"
            onProgress(ConversionStatus.SAVING, 0.95f, "Saving to $folderNote...")

            val outputMeta = extractBasicMeta(outputFile)
            val persistentThumb = MediaInspector.extractPersistentThumbnail(context, outputFile, request.taskId)
                ?: MediaInspector.extractPersistentThumbnail(context, inputFile, request.taskId)

            val saved = MediaStoreStorage.saveConvertedFile(
                context = context,
                tempFile = outputFile,
                baseFileName = request.fileName,
                format = request.format,
                subfolder = request.subfolder
            )

            ConversionOutput(
                savedLocation = saved,
                durationMs = if (outputMeta.durationMs > 0L) outputMeta.durationMs else sourceMeta.durationMs,
                videoWidth = outputMeta.width,
                videoHeight = outputMeta.height,
                videoCodec = outputMeta.videoCodec,
                audioCodec = outputMeta.audioCodec ?: if (request.format == MediaFormatType.MP3) "MP3 (LAME)" else "AAC",
                sampleRateHz = outputMeta.sampleRateHz,
                thumbnailPath = persistentThumb
            )
        } finally {
            runCatching { workDir.deleteRecursively() }
        }
    }

    private suspend fun acquireSource(
        sourceUrl: String,
        destFile: File,
        autoRetry: Boolean,
        onStatusMessage: suspend (String) -> Unit,
        onDownloadProgress: suspend (Float) -> Unit
    ) {
        val uri = Uri.parse(sourceUrl)
        val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: ""

        if (scheme == ContentResolver.SCHEME_CONTENT || scheme == ContentResolver.SCHEME_FILE) {
            val totalBytes = queryLocalSize(uri)
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    val buffer = ByteArray(32 * 1024)
                    var copied = 0L
                    var lastReport = 0L
                    while (true) {
                        coroutineContext.ensureActive()
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        copied += read
                        val now = System.currentTimeMillis()
                        if (now - lastReport > 120L) {
                            lastReport = now
                            val frac = if (totalBytes > 0L) (copied.toFloat() / totalBytes).coerceIn(0f, 1f) else 0.5f
                            onDownloadProgress(frac)
                        }
                    }
                    output.flush()
                }
            } ?: throw IOException("Unable to read selected local file.")
            onDownloadProgress(1f)
            return
        }

        if (scheme != "http" && scheme != "https") {
            throw IllegalArgumentException("Unsupported URL scheme: $scheme")
        }

        val maxAttempts = if (autoRetry) 3 else 1
        var attempt = 1
        var lastError: Throwable? = null
        while (attempt <= maxAttempts) {
            coroutineContext.ensureActive()
            try {
                if (attempt > 1) {
                    onStatusMessage("Reconnecting (attempt $attempt/$maxAttempts)...")
                }
                downloadWithHtmlMediaFallback(sourceUrl, destFile, onDownloadProgress, depth = 0)
                return
            } catch (e: IOException) {
                lastError = e
                if (attempt >= maxAttempts) throw e
                delay(if (attempt == 1) 1500L else 3200L)
                attempt++
            } catch (e: IllegalStateException) {
                if (e.cause is IOException && attempt < maxAttempts) {
                    lastError = e
                    delay(if (attempt == 1) 1500L else 3200L)
                    attempt++
                } else {
                    throw e
                }
            }
        }
        throw lastError ?: IOException("Unable to fetch remote link.")
    }

    private suspend fun downloadWithHtmlMediaFallback(
        url: String,
        destFile: File,
        onDownloadProgress: suspend (Float) -> Unit,
        depth: Int
    ) {
        val request = Request.Builder()
            .url(url)
            .header(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Mobile Safari/537.36"
            )
            .build()

        val response = try {
            httpClient.newCall(request).execute()
        } catch (e: IOException) {
            throw IllegalStateException(
                "Unable to reach link while offline or network unavailable. " +
                    "Connect to fetch web links, or pick a local file to convert offline.",
                e
            )
        }

        response.use { res ->
            if (!res.isSuccessful) {
                throw IOException("Link returned HTTP ${res.code} (${res.message}).")
            }

            val body = res.body ?: throw IOException("Empty response from link.")
            val contentType = res.header("Content-Type")?.lowercase(Locale.ROOT).orEmpty()

            if (contentType.contains("text/html") || contentType.contains("application/xhtml")) {
                if (depth >= 1) {
                    throw IllegalStateException("No downloadable media stream found at this link.")
                }
                val htmlBytes = body.byteStream().use { stream ->
                    val cap = ByteArray(512 * 1024)
                    var total = 0
                    while (total < cap.size) {
                        val read = stream.read(cap, total, cap.size - total)
                        if (read <= 0) break
                        total += read
                    }
                    String(cap, 0, total, Charsets.UTF_8)
                }
                val extractedUrl = extractDirectMediaUrlFromHtml(url, htmlBytes)
                    ?: throw IllegalStateException(
                        "This webpage does not expose a direct MP3/MP4 media stream. " +
                            "Paste a direct media URL or pick a local file."
                    )
                downloadWithHtmlMediaFallback(extractedUrl, destFile, onDownloadProgress, depth + 1)
                return
            }

            val contentLength = body.contentLength()
            body.byteStream().use { input ->
                FileOutputStream(destFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    var downloaded = 0L
                    var lastUpdate = 0L
                    while (true) {
                        coroutineContext.ensureActive()
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        val now = System.currentTimeMillis()
                        if (now - lastUpdate > 120L) {
                            lastUpdate = now
                            val frac = if (contentLength > 0L) {
                                (downloaded.toFloat() / contentLength).coerceIn(0f, 1f)
                            } else {
                                (1f - 1f / (1f + downloaded / (1024f * 1024f))).coerceIn(0.05f, 0.92f)
                            }
                            onDownloadProgress(frac)
                        }
                    }
                    output.flush()
                }
            }
            if (destFile.length() == 0L) {
                throw IOException("Downloaded media file was empty.")
            }
            onDownloadProgress(1f)
        }
    }

    private fun extractDirectMediaUrlFromHtml(baseUrl: String, html: String): String? {
        val patterns = listOf(
            Regex("""<meta[^>]+property=["']og:video(?::secure_url|:url)?["'][^>]+content=["']([^"']+)["']""", RegexOption.IGNORE_CASE),
            Regex("""<meta[^>]+content=["']([^"']+)["'][^>]+property=["']og:video(?::secure_url|:url)?["']""", RegexOption.IGNORE_CASE),
            Regex("""<meta[^>]+property=["']og:audio(?::secure_url|:url)?["'][^>]+content=["']([^"']+)["']""", RegexOption.IGNORE_CASE),
            Regex("""<video[^>]+src=["']([^"']+)["']""", RegexOption.IGNORE_CASE),
            Regex("""<audio[^>]+src=["']([^"']+)["']""", RegexOption.IGNORE_CASE),
            Regex("""<source[^>]+src=["']([^"']+)["']""", RegexOption.IGNORE_CASE),
            Regex(""""contentUrl"\s*:\s*"([^"]+)"""", RegexOption.IGNORE_CASE),
            Regex("""https?://[^\s"'<>\\]+\.(?:mp4|mp3|m4a|webm)(?:\?[^\s"'<>\\]*)?""", RegexOption.IGNORE_CASE)
        )

        for (regex in patterns) {
            val match = regex.find(html) ?: continue
            val candidate = (match.groupValues.getOrNull(1)?.takeIf { it.isNotBlank() } ?: match.value)
                .replace("&amp;", "&")
                .replace("\\u002F", "/")
                .trim()
            if (candidate.startsWith("data:", ignoreCase = true) || candidate.startsWith("blob:", ignoreCase = true)) {
                continue
            }
            val resolved = runCatching { URI(baseUrl).resolve(candidate).toString() }.getOrNull()
            if (!resolved.isNullOrBlank() && (resolved.startsWith("http://") || resolved.startsWith("https://"))) {
                return resolved
            }
        }
        return null
    }

    @OptIn(UnstableApi::class)
    private suspend fun transcodeToMp4(
        inputFile: File,
        outputFile: File,
        resolution: VideoResolution,
        trimStartMs: Long,
        trimEndMs: Long,
        onTranscodeProgress: suspend (Float) -> Unit
    ) {
        if (!hasTrackMimePrefix(inputFile, "video/")) {
            throw IllegalStateException("Source contains audio only. Switch output format to Audio (MP3).")
        }

        val handlerThread = HandlerThread("BitMedia3Transformer").apply { start() }
        val handler = Handler(handlerThread.looper)
        var progressCallback: Runnable? = null
        val progressFlow = MutableStateFlow(0f)

        try {
            coroutineScope {
                val collectorJob = launch(Dispatchers.Default) {
                    progressFlow.collect { frac ->
                        if (frac > 0f) {
                            onTranscodeProgress(frac)
                        }
                    }
                }

                try {
                    suspendCancellableCoroutine<Unit> { continuation ->
                        handler.post {
                            try {
                                val mediaItemBuilder = MediaItem.Builder()
                                    .setUri(Uri.fromFile(inputFile))

                                if (trimStartMs > 0L || trimEndMs > trimStartMs) {
                                    val clipBuilder = MediaItem.ClippingConfiguration.Builder()
                                        .setStartPositionMs(trimStartMs)
                                    if (trimEndMs > trimStartMs) {
                                        clipBuilder.setEndPositionMs(trimEndMs)
                                    }
                                    mediaItemBuilder.setClippingConfiguration(clipBuilder.build())
                                }

                                val videoEffects = listOf<Effect>(
                                    Presentation.createForHeight(resolution.heightPx)
                                )
                                val editedMediaItem = EditedMediaItem.Builder(mediaItemBuilder.build())
                                    .setEffects(Effects(emptyList(), videoEffects))
                                    .build()

                                val encoderFactory = DefaultEncoderFactory.Builder(context)
                                    .setRequestedVideoEncoderSettings(
                                        VideoEncoderSettings.Builder()
                                            .setBitrate(resolution.targetBitrateBps)
                                            .build()
                                    )
                                    .build()

                                val transformer = Transformer.Builder(context)
                                    .setVideoMimeType(MimeTypes.VIDEO_H264)
                                    .setAudioMimeType(MimeTypes.AUDIO_AAC)
                                    .setEncoderFactory(encoderFactory)
                                    .setLooper(handlerThread.looper)
                                    .addListener(object : Transformer.Listener {
                                        override fun onCompleted(
                                            composition: Composition,
                                            exportResult: ExportResult
                                        ) {
                                            progressCallback?.let { handler.removeCallbacks(it) }
                                            if (continuation.isActive) {
                                                continuation.resume(Unit)
                                            }
                                        }

                                        override fun onError(
                                            composition: Composition,
                                            exportResult: ExportResult,
                                            exportException: ExportException
                                        ) {
                                            progressCallback?.let { handler.removeCallbacks(it) }
                                            if (continuation.isActive) {
                                                continuation.resumeWithException(exportException)
                                            }
                                        }
                                    })
                                    .build()

                                continuation.invokeOnCancellation {
                                    handler.post {
                                        progressCallback?.let { handler.removeCallbacks(it) }
                                        runCatching { transformer.cancel() }
                                    }
                                }

                                transformer.start(editedMediaItem, outputFile.absolutePath)

                                val progressHolder = ProgressHolder()
                                val poll = object : Runnable {
                                    override fun run() {
                                        if (!continuation.isActive) return
                                        val state = transformer.getProgress(progressHolder)
                                        if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                                            progressFlow.value =
                                                (progressHolder.progress / 100f).coerceIn(0f, 0.99f)
                                        }
                                        handler.postDelayed(this, 150L)
                                    }
                                }
                                progressCallback = poll
                                handler.postDelayed(poll, 150L)
                            } catch (t: Throwable) {
                                if (continuation.isActive) {
                                    continuation.resumeWithException(t)
                                }
                            }
                        }
                    }
                } finally {
                    collectorJob.cancel()
                }
            }
        } finally {
            handler.post { progressCallback?.let { handler.removeCallbacks(it) } }
            handlerThread.quitSafely()
        }
        onTranscodeProgress(1f)
    }

    private suspend fun transcodeToMp3(
        inputFile: File,
        outputFile: File,
        bitrateKbps: Int,
        trimStartMs: Long,
        trimEndMs: Long,
        normalizeAudio: Boolean,
        fadeInOut: Boolean,
        trimSilence: Boolean,
        tempoFactor: Float,
        pitchSemitones: Float,
        eqPreset: AudioEqPreset,
        batteryFriendly: Boolean,
        onEncodeProgress: suspend (Float) -> Unit
    ) = withContext(Dispatchers.Default) {
        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        val lame = createConfiguredLame()
        var lameFlags: LameGlobalFlags? = null

        try {
            extractor.setDataSource(inputFile.absolutePath)
            var audioTrackIndex = -1
            var audioFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    audioFormat = fmt
                    break
                }
            }

            if (audioTrackIndex < 0 || audioFormat == null) {
                throw IllegalStateException("No audio track found in the provided media.")
            }

            extractor.selectTrack(audioTrackIndex)
            val mime = audioFormat.getString(MediaFormat.KEY_MIME)
                ?: throw IllegalStateException("Missing audio MIME type.")
            var sampleRate = if (audioFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                audioFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            } else 44100
            var channelCount = if (audioFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                audioFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 2)
            } else 2
            val totalDurationUs = if (audioFormat.containsKey(MediaFormat.KEY_DURATION)) {
                audioFormat.getLong(MediaFormat.KEY_DURATION)
            } else 0L

            val trimStartUs = trimStartMs * 1000L
            val effectiveEndUs = when {
                trimEndMs > trimStartMs -> trimEndMs * 1000L
                totalDurationUs > 0L -> totalDurationUs
                else -> Long.MAX_VALUE
            }
            val spanUs = if (effectiveEndUs < Long.MAX_VALUE) {
                (effectiveEndUs - trimStartUs).coerceAtLeast(1L)
            } else {
                totalDurationUs.coerceAtLeast(1L)
            }

            if (trimStartUs > 0L) {
                extractor.seekTo(trimStartUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
            }

            val lameQuality = if (batteryFriendly) 7 else 4
            lameFlags = initLameFlags(lame, sampleRate, channelCount, bitrateKbps, lameQuality)

            decoder = MediaCodec.createDecoderByType(mime)
            decoder.configure(audioFormat, null, null, 0)
            decoder.start()

            val bufferInfo = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var lastProgressMs = 0L
            var frameCounter = 0

            // Adaptive peak tracker for single-pass soft normalization & lightweight EQ state
            var smoothedGain = 1.0f
            val fadeWindowUs = 1_500_000L
            var lpLeft = 0f
            var lpRight = 0f
            var hpPrevInL = 0f
            var hpPrevOutL = 0f
            var hpPrevInR = 0f
            var hpPrevOutR = 0f

            // Silence trimmer state (-42 dBFS threshold ≈ 260 on 16-bit PCM)
            val silenceThreshold = 260
            var seenNonSilent = !trimSilence
            val trailingSilentQueue = ArrayDeque<Pair<IntArray, IntArray>>()
            val maxTrailingSilentFrames = 60

            // Combined tempo + pitch playback rate multiplier
            val pitchMultiplier = Math.pow(2.0, pitchSemitones.toDouble() / 12.0).toFloat()
            val speedRate = (tempoFactor.coerceIn(0.75f, 1.50f) * pitchMultiplier).coerceIn(0.55f, 2.0f)
            val applyRateResample = abs(speedRate - 1.0f) > 0.015f

            BufferedOutputStream(FileOutputStream(outputFile), 32 * 1024).use { mp3Out ->
                var mp3Buf = ByteArray(16384)

                fun encodeInt32Pair(activeFlags: LameGlobalFlags, l: IntArray, r: IntArray) {
                    val count = l.size
                    if (count <= 0) return
                    val neededMp3Size = (1.25 * count + 7200).toInt()
                    if (mp3Buf.size < neededMp3Size) {
                        mp3Buf = ByteArray(neededMp3Size)
                    }
                    val encoded = lame.lame_encode_buffer_int(
                        activeFlags,
                        l,
                        r,
                        count,
                        mp3Buf,
                        0,
                        mp3Buf.size
                    )
                    if (encoded > 0) {
                        mp3Out.write(mp3Buf, 0, encoded)
                    }
                }

                while (!outputDone) {
                    coroutineContext.ensureActive()

                    if (!inputDone) {
                        val inIdx = decoder.dequeueInputBuffer(10_000L)
                        if (inIdx >= 0) {
                            val inBuf = decoder.getInputBuffer(inIdx)
                            val sampleSize = if (inBuf != null) extractor.readSampleData(inBuf, 0) else -1
                            val ptsUs = extractor.sampleTime
                            if (sampleSize < 0 || (effectiveEndUs < Long.MAX_VALUE && ptsUs > effectiveEndUs + 250_000L)) {
                                decoder.queueInputBuffer(
                                    inIdx,
                                    0,
                                    0,
                                    0L,
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                )
                                inputDone = true
                            } else {
                                decoder.queueInputBuffer(inIdx, 0, sampleSize, ptsUs, 0)
                                extractor.advance()
                            }
                        }
                    }

                    val outIdx = decoder.dequeueOutputBuffer(bufferInfo, 10_000L)
                    when {
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            val newFormat = decoder.outputFormat
                            val newRate = if (newFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                                newFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                            } else sampleRate
                            val newChannels = if (newFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                                newFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 2)
                            } else channelCount

                            if (newRate != sampleRate || newChannels != channelCount) {
                                sampleRate = newRate
                                channelCount = newChannels
                                lameFlags?.let { lame.lame_close(it) }
                                lameFlags = initLameFlags(lame, sampleRate, channelCount, bitrateKbps, lameQuality)
                            }
                        }

                        outIdx >= 0 -> {
                            val outBuf = decoder.getOutputBuffer(outIdx)
                            val activeFlags = lameFlags
                            val ptsUs = bufferInfo.presentationTimeUs
                            val inTrimWindow = ptsUs >= trimStartUs - 20_000L && ptsUs <= effectiveEndUs

                            if (outBuf != null && bufferInfo.size > 0 && activeFlags != null && inTrimWindow) {
                                outBuf.position(bufferInfo.offset)
                                outBuf.limit(bufferInfo.offset + bufferInfo.size)

                                val pcmBytes = ByteArray(bufferInfo.size)
                                outBuf.get(pcmBytes)

                                val totalShorts = pcmBytes.size / 2
                                val samplesPerChannel = totalShorts / channelCount
                                if (samplesPerChannel > 0) {
                                    val shortBuf = ShortArray(totalShorts)
                                    ByteBuffer.wrap(pcmBytes)
                                        .order(ByteOrder.LITTLE_ENDIAN)
                                        .asShortBuffer()
                                        .get(shortBuf)

                                    var framePeak = 0
                                    for (sample in shortBuf) {
                                        val mag = abs(sample.toInt())
                                        if (mag > framePeak) framePeak = mag
                                    }

                                    // Leading silence gate
                                    if (!seenNonSilent) {
                                        if (framePeak < silenceThreshold) {
                                            decoder.releaseOutputBuffer(outIdx, false)
                                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                                outputDone = true
                                            }
                                            continue
                                        }
                                        seenNonSilent = true
                                    }

                                    // Compute optional dynamic normalization gain
                                    var frameGain = 1.0f
                                    if (normalizeAudio) {
                                        val peak = framePeak.coerceAtLeast(1)
                                        val desiredGain = (28_000f / peak.toFloat()).coerceIn(0.6f, 2.4f)
                                        smoothedGain = smoothedGain * 0.85f + desiredGain * 0.15f
                                        frameGain = smoothedGain
                                    }

                                    // Compute optional fade-in / fade-out multiplier
                                    if (fadeInOut) {
                                        val elapsedUs = (ptsUs - trimStartUs).coerceAtLeast(0L)
                                        val fadeInFactor = if (elapsedUs < fadeWindowUs) {
                                            (elapsedUs.toFloat() / fadeWindowUs).coerceIn(0.05f, 1f)
                                        } else 1f
                                        val fadeOutFactor = if (effectiveEndUs < Long.MAX_VALUE) {
                                            val remainingUs = (effectiveEndUs - ptsUs).coerceAtLeast(0L)
                                            if (remainingUs < fadeWindowUs) {
                                                (remainingUs.toFloat() / fadeWindowUs).coerceIn(0.05f, 1f)
                                            } else 1f
                                        } else 1f
                                        frameGain *= minOf(fadeInFactor, fadeOutFactor)
                                    }

                                    val left = IntArray(samplesPerChannel)
                                    val right = IntArray(samplesPerChannel)
                                    if (channelCount == 1) {
                                        for (s in 0 until samplesPerChannel) {
                                            val raw = shortBuf[s].toFloat() / 32768f
                                            val shaped = when (eqPreset) {
                                                AudioEqPreset.FLAT -> raw
                                                AudioEqPreset.BASS_BOOST -> {
                                                    lpLeft += 0.08f * (raw - lpLeft)
                                                    raw + lpLeft * 0.45f
                                                }
                                                AudioEqPreset.VOICE_CLARITY -> {
                                                    hpPrevOutL = 0.92f * (hpPrevOutL + raw - hpPrevInL)
                                                    hpPrevInL = raw
                                                    lpLeft += 0.35f * (hpPrevOutL - lpLeft)
                                                    raw * 0.65f + lpLeft * 0.55f
                                                }
                                                AudioEqPreset.TREBLE_CRISP -> {
                                                    hpPrevOutL = 0.80f * (hpPrevOutL + raw - hpPrevInL)
                                                    hpPrevInL = raw
                                                    raw + hpPrevOutL * 0.32f
                                                }
                                            }
                                            val sample32 = applyFloatGainToInt32(shaped, frameGain)
                                            left[s] = sample32
                                            right[s] = sample32
                                        }
                                    } else {
                                        for (s in 0 until samplesPerChannel) {
                                            val rawL = shortBuf[s * 2].toFloat() / 32768f
                                            val rawR = shortBuf[s * 2 + 1].toFloat() / 32768f
                                            val shapedL = when (eqPreset) {
                                                AudioEqPreset.FLAT -> rawL
                                                AudioEqPreset.BASS_BOOST -> {
                                                    lpLeft += 0.08f * (rawL - lpLeft)
                                                    rawL + lpLeft * 0.45f
                                                }
                                                AudioEqPreset.VOICE_CLARITY -> {
                                                    hpPrevOutL = 0.92f * (hpPrevOutL + rawL - hpPrevInL)
                                                    hpPrevInL = rawL
                                                    lpLeft += 0.35f * (hpPrevOutL - lpLeft)
                                                    rawL * 0.65f + lpLeft * 0.55f
                                                }
                                                AudioEqPreset.TREBLE_CRISP -> {
                                                    hpPrevOutL = 0.80f * (hpPrevOutL + rawL - hpPrevInL)
                                                    hpPrevInL = rawL
                                                    rawL + hpPrevOutL * 0.32f
                                                }
                                            }
                                            val shapedR = when (eqPreset) {
                                                AudioEqPreset.FLAT -> rawR
                                                AudioEqPreset.BASS_BOOST -> {
                                                    lpRight += 0.08f * (rawR - lpRight)
                                                    rawR + lpRight * 0.45f
                                                }
                                                AudioEqPreset.VOICE_CLARITY -> {
                                                    hpPrevOutR = 0.92f * (hpPrevOutR + rawR - hpPrevInR)
                                                    hpPrevInR = rawR
                                                    lpRight += 0.35f * (hpPrevOutR - lpRight)
                                                    rawR * 0.65f + lpRight * 0.55f
                                                }
                                                AudioEqPreset.TREBLE_CRISP -> {
                                                    hpPrevOutR = 0.80f * (hpPrevOutR + rawR - hpPrevInR)
                                                    hpPrevInR = rawR
                                                    rawR + hpPrevOutR * 0.32f
                                                }
                                            }
                                            left[s] = applyFloatGainToInt32(shapedL, frameGain)
                                            right[s] = applyFloatGainToInt32(shapedR, frameGain)
                                        }
                                    }

                                    // Optional pitch/tempo linear resampling
                                    val (finalL, finalR) = if (applyRateResample) {
                                        resampleInt32Stereo(left, right, speedRate)
                                    } else {
                                        left to right
                                    }

                                    // Trailing silence buffering when trimSilence is enabled
                                    if (trimSilence && framePeak < silenceThreshold) {
                                        trailingSilentQueue.addLast(finalL to finalR)
                                        if (trailingSilentQueue.size > maxTrailingSilentFrames) {
                                            val oldest = trailingSilentQueue.removeFirst()
                                            encodeInt32Pair(activeFlags, oldest.first, oldest.second)
                                        }
                                    } else {
                                        while (trailingSilentQueue.isNotEmpty()) {
                                            val buffered = trailingSilentQueue.removeFirst()
                                            encodeInt32Pair(activeFlags, buffered.first, buffered.second)
                                        }
                                        encodeInt32Pair(activeFlags, finalL, finalR)
                                    }
                                }

                                frameCounter++
                                if (batteryFriendly && frameCounter % 12 == 0) {
                                    delay(3L)
                                } else if (frameCounter % 24 == 0) {
                                    yield()
                                }

                                val now = System.currentTimeMillis()
                                if (spanUs > 1L && now - lastProgressMs > 120L) {
                                    lastProgressMs = now
                                    val frac = ((ptsUs - trimStartUs).toFloat() / spanUs)
                                        .coerceIn(0f, 0.99f)
                                    onEncodeProgress(frac)
                                }
                            }

                            decoder.releaseOutputBuffer(outIdx, false)
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0 ||
                                (effectiveEndUs < Long.MAX_VALUE && ptsUs >= effectiveEndUs)
                            ) {
                                outputDone = true
                            }
                        }
                    }
                }

                // Drop trailing buffered silence if trimSilence was enabled; flush LAME encoder
                trailingSilentQueue.clear()
                lameFlags?.let { activeFlags ->
                    val flushed = lame.lame_encode_flush(activeFlags, mp3Buf, 0, mp3Buf.size)
                    if (flushed > 0) {
                        mp3Out.write(mp3Buf, 0, flushed)
                    }
                }
                mp3Out.flush()
            }
            onEncodeProgress(1f)
        } finally {
            runCatching { decoder?.stop() }
            runCatching { decoder?.release() }
            runCatching { extractor.release() }
            runCatching { lameFlags?.let { lame.lame_close(it) } }
        }
    }

    private fun resampleInt32Stereo(left: IntArray, right: IntArray, rate: Float): Pair<IntArray, IntArray> {
        val outLen = (left.size / rate).toInt().coerceAtLeast(1)
        val outL = IntArray(outLen)
        val outR = IntArray(outLen)
        val last = left.lastIndex
        for (i in 0 until outLen) {
            val pos = i * rate
            val idx0 = pos.toInt().coerceIn(0, last)
            val idx1 = (idx0 + 1).coerceAtMost(last)
            val frac = pos - idx0
            val l0 = (left[idx0] shr 16).toFloat()
            val l1 = (left[idx1] shr 16).toFloat()
            val r0 = (right[idx0] shr 16).toFloat()
            val r1 = (right[idx1] shr 16).toFloat()
            outL[i] = (l0 + (l1 - l0) * frac).toInt().coerceIn(-32768, 32767) shl 16
            outR[i] = (r0 + (r1 - r0) * frac).toInt().coerceIn(-32768, 32767) shl 16
        }
        return outL to outR
    }

    private fun applyFloatGainToInt32(sampleNormalized: Float, gain: Float): Int {
        val scaled = sampleNormalized * gain
        val limited = if (abs(scaled) > 0.95f) tanh(scaled.toDouble()).toFloat() else scaled
        val clamped = (limited * 32767f).toInt().coerceIn(-32768, 32767)
        return clamped shl 16
    }

    private fun createConfiguredLame(): Lame {
        val lame = Lame()
        val ga = GainAnalysis()
        val bs = BitStream()
        val p = Presets()
        val qupvt = QuantizePVT()
        val qu = Quantize()
        val vbr = VBRTag()
        val ver = Version()
        val id3 = ID3Tag()
        val rv = Reservoir()
        val tak = Takehiro()
        val mpg = MPGLib()

        lame.setModules(ga, bs, p, qupvt, qu, vbr, ver, id3, mpg)
        bs.setModules(ga, mpg, ver, vbr)
        id3.setModules(bs, ver)
        p.setModules(lame)
        qu.setModules(bs, rv, qupvt, tak)
        qupvt.setModules(tak, rv, lame.enc.psy)
        rv.setModules(bs)
        tak.setModules(qupvt)
        vbr.setModules(lame, bs, ver)
        return lame
    }

    private fun initLameFlags(
        lame: Lame,
        sampleRate: Int,
        channelCount: Int,
        bitrateKbps: Int,
        quality: Int
    ): LameGlobalFlags {
        val flags = lame.lame_init()
        flags.in_samplerate = sampleRate
        flags.num_channels = channelCount
        flags.brate = bitrateKbps
        flags.mode = if (channelCount == 1) MPEGMode.MONO else MPEGMode.JOINT_STEREO
        flags.quality = quality
        val initRc = lame.lame_init_params(flags)
        if (initRc < 0) {
            throw IllegalStateException("Failed to initialize MP3 encoder (code $initRc).")
        }
        return flags
    }

    private fun hasTrackMimePrefix(file: File, prefix: String): Boolean {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(file.absolutePath)
            for (i in 0 until extractor.trackCount) {
                val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith(prefix)) return true
            }
            false
        } catch (_: Throwable) {
            false
        } finally {
            runCatching { extractor.release() }
        }
    }

    private data class BasicMeta(
        val durationMs: Long,
        val width: Int,
        val height: Int,
        val videoCodec: String? = null,
        val audioCodec: String? = null,
        val sampleRateHz: Int = 0
    )

    private fun extractBasicMeta(file: File): BasicMeta {
        val retriever = MediaMetadataRetriever()
        val extractor = MediaExtractor()
        return try {
            retriever.setDataSource(file.absolutePath)
            val dur = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0

            var vCodec: String? = null
            var aCodec: String? = null
            var sampleRate = 0
            runCatching {
                extractor.setDataSource(file.absolutePath)
                for (i in 0 until extractor.trackCount) {
                    val fmt = extractor.getTrackFormat(i)
                    val mime = fmt.getString(MediaFormat.KEY_MIME) ?: continue
                    if (mime.startsWith("video/") && vCodec == null) {
                        vCodec = friendlyCodecName(mime)
                    } else if (mime.startsWith("audio/") && aCodec == null) {
                        aCodec = friendlyCodecName(mime)
                        if (fmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            sampleRate = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        }
                    }
                }
            }
            BasicMeta(dur, w, h, vCodec, aCodec, sampleRate)
        } catch (_: Throwable) {
            BasicMeta(0L, 0, 0)
        } finally {
            runCatching { retriever.release() }
            runCatching { extractor.release() }
        }
    }

    private fun friendlyCodecName(mime: String): String = when (mime.lowercase(Locale.ROOT)) {
        "video/avc" -> "H.264 / AVC"
        "video/hevc" -> "H.265 / HEVC"
        "video/x-vnd.on2.vp9" -> "VP9"
        "video/av01" -> "AV1"
        "audio/mpeg" -> "MP3 (MPEG Layer III)"
        "audio/mp4a-latm" -> "AAC-LC"
        "audio/opus" -> "Opus"
        "audio/vorbis" -> "Vorbis"
        "audio/flac" -> "FLAC"
        else -> mime.substringAfter('/').uppercase(Locale.ROOT)
    }

    private fun queryLocalSize(uri: Uri): Long {
        return runCatching {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
        }.getOrDefault(-1L)
    }
}
