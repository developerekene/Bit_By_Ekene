package com.devekene.bit.media

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import com.devekene.bit.data.local.MediaTaskEntity
import com.devekene.bit.model.AudioMergeTransition
import com.devekene.bit.model.AudioQuality
import com.devekene.bit.model.MediaFormatType
import de.sciss.jump3r.mp3.BitStream
import de.sciss.jump3r.mp3.GainAnalysis
import de.sciss.jump3r.mp3.ID3Tag
import de.sciss.jump3r.mp3.Lame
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
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.coroutines.coroutineContext
import kotlin.math.min

data class MergedAudioResult(
    val savedLocation: SavedMediaLocation,
    val totalDurationMs: Long,
    val outputFileName: String
)

/**
 * 100% offline local MP3 audio merger and clip stitcher supporting seamless joins,
 * silence pauses, and linear crossfades between tracks.
 */
object AudioMerger {

    private const val TARGET_SAMPLE_RATE = 44_100
    private const val CHANNELS = 2

    suspend fun mergeAudioTasks(
        context: Context,
        tasks: List<MediaTaskEntity>,
        outputTitle: String,
        quality: AudioQuality,
        transition: AudioMergeTransition,
        onProgress: (Float, String) -> Unit
    ): MergedAudioResult = withContext(Dispatchers.IO) {
        if (tasks.size < 2) {
            throw IllegalArgumentException("Select at least 2 saved audio files to merge.")
        }

        val workDir = File(context.cacheDir, "bit_merge_${System.currentTimeMillis()}").apply { mkdirs() }
        val outputFile = File(workDir, "merged_output.mp3")
        val lame = createLame()
        val lameFlags = lame.lame_init().apply {
            in_samplerate = TARGET_SAMPLE_RATE
            num_channels = CHANNELS
            brate = quality.bitrateKbps
            mode = MPEGMode.JOINT_STEREO
            this.quality = 4
        }
        val rc = lame.lame_init_params(lameFlags)
        if (rc < 0) throw IllegalStateException("Failed to initialize MP3 merger encoder ($rc).")

        val crossfadeSamples = if (transition == AudioMergeTransition.CROSSFADE_1_5S) {
            (TARGET_SAMPLE_RATE * transition.durationMs) / 1000
        } else 0
        val gapSamples = if (transition == AudioMergeTransition.GAP_1S) {
            (TARGET_SAMPLE_RATE * transition.durationMs) / 1000
        } else 0

        var pendingTailL = ShortArray(0)
        var pendingTailR = ShortArray(0)
        var totalEncodedFrames = 0L

        try {
            BufferedOutputStream(FileOutputStream(outputFile), 32 * 1024).use { mp3Out ->
                var mp3Buf = ByteArray(32_768)

                fun writePcmChunk(left: ShortArray, right: ShortArray, count: Int) {
                    if (count <= 0) return
                    val leftInt = IntArray(count) { left[it].toInt() shl 16 }
                    val rightInt = IntArray(count) { right[it].toInt() shl 16 }
                    val needed = (1.25 * count + 7200).toInt()
                    if (mp3Buf.size < needed) mp3Buf = ByteArray(needed)
                    val encoded = lame.lame_encode_buffer_int(lameFlags, leftInt, rightInt, count, mp3Buf, 0, mp3Buf.size)
                    if (encoded > 0) mp3Out.write(mp3Buf, 0, encoded)
                    totalEncodedFrames += count
                }

                tasks.forEachIndexed { clipIdx, task ->
                    coroutineContext.ensureActive()
                    val uriStr = task.outputUri ?: throw IOException("Missing file for ${task.fileName}")
                    val tempClip = File(workDir, "clip_$clipIdx.bin")
                    context.contentResolver.openInputStream(Uri.parse(uriStr))?.use { input ->
                        FileOutputStream(tempClip).use { output -> input.copyTo(output, 32 * 1024) }
                    } ?: throw IOException("Unable to open ${task.fileName}")

                    val baseFrac = clipIdx.toFloat() / tasks.size.toFloat()
                    onProgress(baseFrac, "Stitching ${clipIdx + 1}/${tasks.size}: ${task.fileName}...")

                    val pcm = decodeToStereo44k(tempClip)
                    runCatching { tempClip.delete() }

                    val clipL = pcm.first
                    val clipR = pcm.second
                    var startOffset = 0

                    // Handle transition from previous clip
                    if (clipIdx > 0) {
                        if (gapSamples > 0) {
                            val zeros = ShortArray(gapSamples)
                            writePcmChunk(zeros, zeros, gapSamples)
                        } else if (crossfadeSamples > 0 && pendingTailL.isNotEmpty()) {
                            val overlap = minOf(pendingTailL.size, clipL.size, crossfadeSamples)
                            if (overlap > 0) {
                                val fadeL = ShortArray(overlap)
                                val fadeR = ShortArray(overlap)
                                for (i in 0 until overlap) {
                                    val t = i.toFloat() / overlap.toFloat()
                                    val outL = pendingTailL[i] * (1f - t) + clipL[i] * t
                                    val outR = pendingTailR[i] * (1f - t) + clipR[i] * t
                                    fadeL[i] = outL.toInt().coerceIn(-32768, 32767).toShort()
                                    fadeR[i] = outR.toInt().coerceIn(-32768, 32767).toShort()
                                }
                                writePcmChunk(fadeL, fadeR, overlap)
                                // Write any remaining tail beyond overlap
                                if (pendingTailL.size > overlap) {
                                    val rem = pendingTailL.size - overlap
                                    writePcmChunk(
                                        pendingTailL.copyOfRange(overlap, pendingTailL.size),
                                        pendingTailR.copyOfRange(overlap, pendingTailR.size),
                                        rem
                                    )
                                }
                                startOffset = overlap
                            }
                            pendingTailL = ShortArray(0)
                            pendingTailR = ShortArray(0)
                        }
                    }

                    // Decide whether to hold tail for next clip's crossfade
                    val isLast = clipIdx == tasks.lastIndex
                    val holdCount = if (!isLast && crossfadeSamples > 0 && (clipL.size - startOffset) > crossfadeSamples) {
                        crossfadeSamples
                    } else 0
                    val bodyEnd = (clipL.size - holdCount).coerceAtLeast(startOffset)

                    val chunkSize = 8192
                    var pos = startOffset
                    while (pos < bodyEnd) {
                        coroutineContext.ensureActive()
                        val len = min(chunkSize, bodyEnd - pos)
                        writePcmChunk(
                            clipL.copyOfRange(pos, pos + len),
                            clipR.copyOfRange(pos, pos + len),
                            len
                        )
                        pos += len
                        yield()
                    }

                    if (holdCount > 0) {
                        pendingTailL = clipL.copyOfRange(bodyEnd, clipL.size)
                        pendingTailR = clipR.copyOfRange(bodyEnd, clipR.size)
                    }

                    onProgress(
                        ((clipIdx + 1).toFloat() / tasks.size.toFloat()) * 0.9f,
                        "Merged ${clipIdx + 1}/${tasks.size} clips..."
                    )
                }

                if (pendingTailL.isNotEmpty()) {
                    writePcmChunk(pendingTailL, pendingTailR, pendingTailL.size)
                }

                val flushed = lame.lame_encode_flush(lameFlags, mp3Buf, 0, mp3Buf.size)
                if (flushed > 0) mp3Out.write(mp3Buf, 0, flushed)
                mp3Out.flush()
            }

            onProgress(0.94f, "Writing ID3 tags & saving to Downloads/bit/Merged...")
            val cleanBase = UrlParser.sanitizeFileBaseName(outputTitle.ifBlank { "bit_merged_mix" })
            Id3TagWriter.prependTagsToMp3(
                context = context,
                mp3File = outputFile,
                title = outputTitle.ifBlank { cleanBase },
                artist = "bit Audio Merger",
                album = "Merged Mix",
                coverArtUri = null
            )

            val saved = MediaStoreStorage.saveConvertedFile(
                context = context,
                tempFile = outputFile,
                baseFileName = cleanBase,
                format = MediaFormatType.MP3,
                subfolder = "Merged"
            )
            onProgress(1f, "Merged track saved!")
            val totalDurationMs = (totalEncodedFrames * 1000L) / TARGET_SAMPLE_RATE
            MergedAudioResult(
                savedLocation = saved,
                totalDurationMs = totalDurationMs,
                outputFileName = cleanBase
            )
        } finally {
            runCatching { lame.lame_close(lameFlags) }
            runCatching { workDir.deleteRecursively() }
        }
    }

    private suspend fun decodeToStereo44k(inputFile: File): Pair<ShortArray, ShortArray> {
        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        val leftChunks = ArrayList<ShortArray>()
        val rightChunks = ArrayList<ShortArray>()
        var totalSamples = 0

        try {
            extractor.setDataSource(inputFile.absolutePath)
            var audioIdx = -1
            var audioFmt: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    audioIdx = i
                    audioFmt = fmt
                    break
                }
            }
            if (audioIdx < 0 || audioFmt == null) {
                throw IllegalStateException("Clip has no decodable audio track.")
            }
            extractor.selectTrack(audioIdx)
            val mime = audioFmt.getString(MediaFormat.KEY_MIME)!!
            var sampleRate = if (audioFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                audioFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            } else TARGET_SAMPLE_RATE
            var channelCount = if (audioFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                audioFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 2)
            } else 2

            decoder = MediaCodec.createDecoderByType(mime)
            decoder.configure(audioFmt, null, null, 0)
            decoder.start()

            val info = MediaCodec.BufferInfo()
            var inDone = false
            var outDone = false
            while (!outDone) {
                coroutineContext.ensureActive()
                if (!inDone) {
                    val inIdx = decoder.dequeueInputBuffer(10_000L)
                    if (inIdx >= 0) {
                        val inBuf = decoder.getInputBuffer(inIdx)
                        val read = if (inBuf != null) extractor.readSampleData(inBuf, 0) else -1
                        if (read < 0) {
                            decoder.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inDone = true
                        } else {
                            decoder.queueInputBuffer(inIdx, 0, read, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val outIdx = decoder.dequeueOutputBuffer(info, 10_000L)
                if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val nf = decoder.outputFormat
                    if (nf.containsKey(MediaFormat.KEY_SAMPLE_RATE)) sampleRate = nf.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    if (nf.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) channelCount = nf.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 2)
                } else if (outIdx >= 0) {
                    val outBuf = decoder.getOutputBuffer(outIdx)
                    if (outBuf != null && info.size > 0) {
                        outBuf.position(info.offset)
                        outBuf.limit(info.offset + info.size)
                        val bytes = ByteArray(info.size)
                        outBuf.get(bytes)
                        val shorts = ShortArray(bytes.size / 2)
                        ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(shorts)
                        val frames = shorts.size / channelCount
                        if (frames > 0) {
                            val rawL = ShortArray(frames)
                            val rawR = ShortArray(frames)
                            if (channelCount == 1) {
                                for (i in 0 until frames) {
                                    rawL[i] = shorts[i]
                                    rawR[i] = shorts[i]
                                }
                            } else {
                                for (i in 0 until frames) {
                                    rawL[i] = shorts[i * 2]
                                    rawR[i] = shorts[i * 2 + 1]
                                }
                            }
                            val (resL, resR) = if (sampleRate != TARGET_SAMPLE_RATE && sampleRate > 0) {
                                resampleLinear(rawL, rawR, sampleRate, TARGET_SAMPLE_RATE)
                            } else {
                                rawL to rawR
                            }
                            leftChunks.add(resL)
                            rightChunks.add(resR)
                            totalSamples += resL.size
                        }
                    }
                    decoder.releaseOutputBuffer(outIdx, false)
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        outDone = true
                    }
                }
            }
        } finally {
            runCatching { decoder?.stop() }
            runCatching { decoder?.release() }
            runCatching { extractor.release() }
        }

        val fullL = ShortArray(totalSamples)
        val fullR = ShortArray(totalSamples)
        var offset = 0
        for (i in leftChunks.indices) {
            val l = leftChunks[i]
            val r = rightChunks[i]
            System.arraycopy(l, 0, fullL, offset, l.size)
            System.arraycopy(r, 0, fullR, offset, r.size)
            offset += l.size
        }
        return fullL to fullR
    }

    private fun resampleLinear(
        srcL: ShortArray,
        srcR: ShortArray,
        srcRate: Int,
        dstRate: Int
    ): Pair<ShortArray, ShortArray> {
        val ratio = srcRate.toDouble() / dstRate.toDouble()
        val dstLen = ((srcL.size / ratio).toInt()).coerceAtLeast(1)
        val outL = ShortArray(dstLen)
        val outR = ShortArray(dstLen)
        val last = srcL.lastIndex
        for (i in 0 until dstLen) {
            val pos = i * ratio
            val idx0 = pos.toInt().coerceIn(0, last)
            val idx1 = (idx0 + 1).coerceAtMost(last)
            val frac = (pos - idx0).toFloat()
            outL[i] = (srcL[idx0] + (srcL[idx1] - srcL[idx0]) * frac).toInt().coerceIn(-32768, 32767).toShort()
            outR[i] = (srcR[idx0] + (srcR[idx1] - srcR[idx0]) * frac).toInt().coerceIn(-32768, 32767).toShort()
        }
        return outL to outR
    }

    private fun createLame(): Lame {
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
}
