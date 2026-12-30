package com.aistudiopro.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import java.io.File
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class SceneMediaPlan(
    val sceneIndex: Int,
    val hindiCaption: String,
    val englishPrompt: String,
    val promptVariants: List<String> = emptyList(),
    val candidateUris: List<Uri> = emptyList(),
    val selectedUri: Uri? = null,
    val status: SceneMediaStatus = SceneMediaStatus.PENDING_REVIEW,
    val rejectionReason: String? = null,
    val fallbackOptions: List<String> = listOf(
        "AI से दोबारा बनाएं",
        "गैलरी से चुनें",
        "सादा न्यूज़ कार्ड (बिना कटे टेक्स्ट के)"
    )
)

enum class SceneMediaStatus {
    PENDING_REVIEW,
    READY,
    DUPLICATE_SKIPPED,
    REJECTED_MISMATCH,
    NEEDS_USER_CHOICE
}

object ScenePromptBuilder {
    fun buildBaseEnglishPrompt(hindiCaption: String, headline: String = ""): String {
        val clean = hindiCaption.replace(Regex("""\s+"""), " ").trim()
        val topicHint = when {
            listOf("ट्रेन", "रेल", "यात्री", "स्टेशन", "कोच", "चादर").any { clean.contains(it) } ->
                "Indian railways passenger coach, documentary news photography"
            listOf("कोर्ट", "सुप्रीम", "कानून", "संसद", "बिल", "जुर्माना").any { clean.contains(it) } ->
                "Indian parliament or courtroom editorial news scene"
            listOf("बाढ़", "बारिश", "मौसम", "तूफ़ान").any { clean.contains(it) } ->
                "severe weather and rain in India, documentary coverage"
            else -> "Indian editorial news documentary scene"
        }
        val titleContext = headline.trim().take(80)
        return "$topicHint, context: $titleContext, realistic lighting, no text, no watermark, no logos"
    }

    fun buildThreeVariants(hindiCaption: String, headline: String = ""): List<String> {
        val base = buildBaseEnglishPrompt(hindiCaption, headline)
        return listOf(
            "$base, wide establishing shot, natural camera framing",
            "$base, medium subject-focused shot, crisp depth of field",
            "$base, clean environmental detail shot, broadcast news style"
        )
    }
}

object SceneMediaGuard {
    private val topicKeywords = mapOf(
        "rail" to listOf("ट्रेन", "रेल", "यात्री", "स्टेशन", "कोच", "चादर", "train", "railway", "station"),
        "law" to listOf("कोर्ट", "सुप्रीम", "कानून", "संसद", "बिल", "जुर्माना", "court", "parliament"),
        "weather" to listOf("बाढ़", "बारिश", "मौसम", "तूफ़ान", "rain", "flood", "storm")
    )

    fun computeDHash(context: Context, uri: Uri): Long? {
        return try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val bmp = BitmapFactory.decodeStream(stream) ?: return null
                val scaled = Bitmap.createScaledBitmap(bmp, 9, 8, true)
                bmp.recycle()

                var hash = 0L
                var bit = 0
                for (y in 0 until 8) {
                    for (x in 0 until 8) {
                        val left = luminance(scaled.getPixel(x, y))
                        val right = luminance(scaled.getPixel(x + 1, y))
                        if (left > right) {
                            hash = hash or (1L shl bit)
                        }
                        bit++
                    }
                }
                scaled.recycle()
                hash
            }
        } catch (_: Exception) {
            null
        }
    }

    fun hammingDistance(a: Long, b: Long): Int = java.lang.Long.bitCount(a xor b)

    private fun luminance(pixel: Int): Int {
        val r = (pixel ushr 16) and 0xFF
        val g = (pixel ushr 8) and 0xFF
        val b = pixel and 0xFF
        return (r * 30 + g * 59 + b * 11) / 100
    }

    fun expectedDomain(hindiCaption: String, headline: String): String? {
        val text = "$hindiCaption $headline".lowercase()
        return topicKeywords.entries.firstOrNull { (_, words) ->
            words.any { text.contains(it.lowercase()) }
        }?.key
    }

    fun isSubjectCompatible(
        context: Context,
        uri: Uri,
        hindiCaption: String,
        headline: String
    ): Pair<Boolean, String?> {
        val dims = try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeStream(stream, null, opts)
                opts.outWidth to opts.outHeight
            }
        } catch (_: Exception) {
            null
        } ?: return false to "इमेज डिकोड नहीं हो सकी"

        val (w, h) = dims
        if (w < 320 || h < 320) return false to "इमेज का रिज़ॉल्यूशन बहुत कम है"

        val domain = expectedDomain(hindiCaption, headline)
        val nameLower = uri.toString().lowercase()
        if (domain == "rail" && (nameLower.contains("cartoon") || nameLower.contains("meme"))) {
            return false to "रेल न्यूज़ के लिए कार्टून/मीम अस्वीकार"
        }
        return true to null
    }

    fun planSceneMedia(
        context: Context,
        sceneIndex: Int,
        hindiCaption: String,
        headline: String,
        candidates: List<Uri>,
        usedHashes: MutableSet<Long>,
        duplicateThreshold: Int = 8
    ): SceneMediaPlan {
        val variants = ScenePromptBuilder.buildThreeVariants(hindiCaption, headline)
        val basePrompt = variants.first()

        if (candidates.isEmpty()) {
            return SceneMediaPlan(
                sceneIndex = sceneIndex,
                hindiCaption = hindiCaption,
                englishPrompt = basePrompt,
                promptVariants = variants,
                candidateUris = emptyList(),
                selectedUri = null,
                status = SceneMediaStatus.NEEDS_USER_CHOICE,
                rejectionReason = "कोई संबंधित फ़ोटो या AI इमेज नहीं मिली"
            )
        }

        var lastReason: String? = null
        var sawDuplicate = false

        for (uri in candidates.take(3)) {
            val (ok, reason) = isSubjectCompatible(context, uri, hindiCaption, headline)
            if (!ok) {
                lastReason = reason
                continue
            }

            val hash = computeDHash(context, uri)
            if (hash != null) {
                val isDup = usedHashes.any { hammingDistance(it, hash) <= duplicateThreshold }
                if (isDup) {
                    sawDuplicate = true
                    continue
                }
                usedHashes.add(hash)
            }

            return SceneMediaPlan(
                sceneIndex = sceneIndex,
                hindiCaption = hindiCaption,
                englishPrompt = basePrompt,
                promptVariants = variants,
                candidateUris = candidates,
                selectedUri = uri,
                status = SceneMediaStatus.READY
            )
        }

        val status = if (sawDuplicate) SceneMediaStatus.DUPLICATE_SKIPPED else SceneMediaStatus.REJECTED_MISMATCH
        return SceneMediaPlan(
            sceneIndex = sceneIndex,
            hindiCaption = hindiCaption,
            englishPrompt = basePrompt,
            promptVariants = variants,
            candidateUris = candidates,
            selectedUri = null,
            status = status,
            rejectionReason = lastReason ?: "सभी 3 विकल्प डुप्लिकेट या असंगत पाए गए"
        )
    }
}

object NewsAudioMuxer {
    fun muxVideoWithMixedAudio(
        videoMp4: File,
        voiceFile: File?,
        bgMusicFile: File?,
        outputMp4: File,
        bgVolume: Float = 0.15f
    ): Boolean {
        val videoExtractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        return try {
            videoExtractor.setDataSource(videoMp4.absolutePath)
            var videoTrackIndex = -1
            var videoFormat: MediaFormat? = null
            for (i in 0 until videoExtractor.trackCount) {
                val fmt = videoExtractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("video/")) {
                    videoTrackIndex = i
                    videoFormat = fmt
                    break
                }
            }
            if (videoTrackIndex < 0 || videoFormat == null) return false

            val mixedAudioFile = when {
                voiceFile != null && voiceFile.exists() && bgMusicFile != null && bgMusicFile.exists() -> {
                    val out = File(outputMp4.parentFile, "mixed_${System.currentTimeMillis()}.m4a")
                    if (mixPcmTracksToM4a(voiceFile, bgMusicFile, out, bgVolume)) out else voiceFile
                }
                voiceFile != null && voiceFile.exists() -> voiceFile
                bgMusicFile != null && bgMusicFile.exists() -> bgMusicFile
                else -> null
            }

            muxer = MediaMuxer(outputMp4.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val muxVideoTrack = muxer.addTrack(videoFormat)

            val audioExtractor = MediaExtractor()
            var audioTrackIndex = -1
            var muxAudioTrack = -1
            if (mixedAudioFile != null) {
                audioExtractor.setDataSource(mixedAudioFile.absolutePath)
                for (i in 0 until audioExtractor.trackCount) {
                    val fmt = audioExtractor.getTrackFormat(i)
                    val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                    if (mime.startsWith("audio/")) {
                        audioTrackIndex = i
                        muxAudioTrack = muxer.addTrack(fmt)
                        break
                    }
                }
            }

            muxer.start()

            val buffer = ByteBuffer.allocate(1024 * 1024)
            val info = MediaCodec.BufferInfo()

            videoExtractor.selectTrack(videoTrackIndex)
            while (true) {
                info.size = videoExtractor.readSampleData(buffer, 0)
                if (info.size < 0) break
                info.presentationTimeUs = videoExtractor.sampleTime
                info.flags = videoExtractor.sampleFlags
                muxer.writeSampleData(muxVideoTrack, buffer, info)
                videoExtractor.advance()
            }

            if (audioTrackIndex >= 0 && muxAudioTrack >= 0) {
                audioExtractor.selectTrack(audioTrackIndex)
                while (true) {
                    info.size = audioExtractor.readSampleData(buffer, 0)
                    if (info.size < 0) break
                    info.presentationTimeUs = audioExtractor.sampleTime
                    info.flags = audioExtractor.sampleFlags
                    muxer.writeSampleData(muxAudioTrack, buffer, info)
                    audioExtractor.advance()
                }
            }

            audioExtractor.release()
            true
        } catch (_: Exception) {
            false
        } finally {
            try { videoExtractor.release() } catch (_: Exception) {}
            try { muxer?.stop() } catch (_: Exception) {}
            try { muxer?.release() } catch (_: Exception) {}
        }
    }

    private fun mixPcmTracksToM4a(
        voiceFile: File,
        bgFile: File,
        outM4a: File,
        bgVolume: Float
    ): Boolean {
        val voicePcm = decodeToPcm16(voiceFile) ?: return false
        val bgPcm = decodeToPcm16(bgFile) ?: ShortArray(0)
        val totalSamples = max(voicePcm.size, bgPcm.size)
        if (totalSamples == 0) return false

        val mixed = ShortArray(totalSamples)
        val clampedBg = bgVolume.coerceIn(0f, 1f)
        for (i in 0 until totalSamples) {
            val v = if (i < voicePcm.size) voicePcm[i].toFloat() else 0f
            val bg = if (i < bgPcm.size) bgPcm[i].toFloat() * clampedBg else 0f
            val duckedV = if (bgPcm.isNotEmpty() && abs(v) < 400f) v + bg * 1.4f else v + bg
            mixed[i] = duckedV.coerceIn(Short.MIN_VALUE.toFloat(), Short.MAX_VALUE.toFloat()).toInt().toShort()
        }
        return encodePcm16ToM4a(mixed, 44100, 1, outM4a)
    }

    private fun decodeToPcm16(file: File): ShortArray? {
        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        return try {
            extractor.setDataSource(file.absolutePath)
            var track = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                if (fmt.getString(MediaFormat.KEY_MIME).orEmpty().startsWith("audio/")) {
                    track = i
                    format = fmt
                    break
                }
            }
            if (track < 0 || format == null) return null
            extractor.selectTrack(track)

            val mime = format.getString(MediaFormat.KEY_MIME) ?: return null
            decoder = MediaCodec.createDecoderByType(mime)
            decoder.configure(format, null, null, 0)
            decoder.start()

            val outSamples = ArrayList<Short>()
            val info = MediaCodec.BufferInfo()
            var sawInputEos = false
            var sawOutputEos = false

            while (!sawOutputEos) {
                if (!sawInputEos) {
                    val inIdx = decoder.dequeueInputBuffer(10_000)
                    if (inIdx >= 0) {
                        val buf = decoder.getInputBuffer(inIdx)!!
                        val size = extractor.readSampleData(buf, 0)
                        if (size < 0) {
                            decoder.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            sawInputEos = true
                        } else {
                            decoder.queueInputBuffer(inIdx, 0, size, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val outIdx = decoder.dequeueOutputBuffer(info, 10_000)
                if (outIdx >= 0) {
                    val buf = decoder.getOutputBuffer(outIdx)
                    if (buf != null && info.size > 0) {
                        val shortBuf = buf.asShortBuffer()
                        val temp = ShortArray(shortBuf.remaining())
                        shortBuf.get(temp)
                        for (s in temp) outSamples.add(s)
                    }
                    decoder.releaseOutputBuffer(outIdx, false)
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) sawOutputEos = true
                }
            }
            outSamples.toShortArray()
        } catch (_: Exception) {
            null
        } finally {
            try { decoder?.stop() } catch (_: Exception) {}
            try { decoder?.release() } catch (_: Exception) {}
            try { extractor.release() } catch (_: Exception) {}
        }
    }

    private fun encodePcm16ToM4a(
        samples: ShortArray,
        sampleRate: Int,
        channelCount: Int,
        outFile: File
    ): Boolean {
        var encoder: MediaCodec? = null
        var muxer: MediaMuxer? = null
        return try {
            val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, channelCount).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, 128_000)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
            }
            encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            encoder.start()

            muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var trackIndex = -1
            var muxerStarted = false

            val info = MediaCodec.BufferInfo()
            var offset = 0
            var totalSubmitted = 0L
            var inputDone = false
            var outputDone = false

            while (!outputDone) {
                if (!inputDone) {
                    val inIdx = encoder.dequeueInputBuffer(10_000)
                    if (inIdx >= 0) {
                        val buf = encoder.getInputBuffer(inIdx)!!
                        buf.clear()
                        val maxShorts = min(buf.capacity() / 2, samples.size - offset)
                        if (maxShorts > 0) {
                            for (i in 0 until maxShorts) buf.putShort(samples[offset + i])
                            val ptsUs = (totalSubmitted * 1_000_000L) / sampleRate
                            encoder.queueInputBuffer(inIdx, 0, maxShorts * 2, ptsUs, 0)
                            offset += maxShorts
                            totalSubmitted += maxShorts
                        } else {
                            val ptsUs = (totalSubmitted * 1_000_000L) / sampleRate
                            encoder.queueInputBuffer(inIdx, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        }
                    }
                }

                val outIdx = encoder.dequeueOutputBuffer(info, 10_000)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        if (!muxerStarted) {
                            trackIndex = muxer.addTrack(encoder.outputFormat)
                            muxer.start()
                            muxerStarted = true
                        }
                    }
                    outIdx >= 0 -> {
                        val buf = encoder.getOutputBuffer(outIdx)
                        if (buf != null && info.size > 0 && muxerStarted) {
                            buf.position(info.offset)
                            buf.limit(info.offset + info.size)
                            muxer.writeSampleData(trackIndex, buf, info)
                        }
                        encoder.releaseOutputBuffer(outIdx, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) outputDone = true
                    }
                }
            }
            true
        } catch (_: Exception) {
            false
        } finally {
            try { encoder?.stop() } catch (_: Exception) {}
            try { encoder?.release() } catch (_: Exception) {}
            try { muxer?.stop() } catch (_: Exception) {}
            try { muxer?.release() } catch (_: Exception) {}
        }
    }
}

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

object FreeAiImageClient {
    fun generateToCache(
        context: Context,
        sceneIndex: Int,
        prompt: String,
        width: Int = 1280,
        height: Int = 720
    ): Uri? {
        val encoded = URLEncoder.encode(prompt.trim(), "UTF-8")
        val endpoints = listOf(
            "https://image.pollinations.ai/prompt/$encoded?width=$width&height=$height&nologo=true",
            "https://gen.pollinations.ai/image/$encoded?model=flux"
        )

        for (urlStr in endpoints) {
            try {
                val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 12000
                    readTimeout = 20000
                    requestMethod = "GET"
                    setRequestProperty("User-Agent", "AI-Studio-Pro/1.0")
                }
                if (conn.responseCode !in 200..299) {
                    conn.disconnect()
                    continue
                }
                val bytes = conn.inputStream.use { it.readBytes() }
                conn.disconnect()

                val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: continue
                val outFile = File(context.cacheDir, "scene_ai_${sceneIndex}_${System.currentTimeMillis()}.jpg")
                outFile.writeBytes(bytes)
                bmp.recycle()
                if (outFile.length() > 1024) return Uri.fromFile(outFile)
            } catch (_: Exception) {
                // next fallback endpoint
            }
        }
        return null
    }
}
