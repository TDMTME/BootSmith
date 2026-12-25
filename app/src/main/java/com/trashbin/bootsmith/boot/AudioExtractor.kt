package com.trashbin.bootsmith.boot

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Decodes the first audio track of a video/audio Uri into a 16-bit PCM WAV,
 * trimmed to [maxSeconds]. Returns null if the source has no audio or can't be
 * decoded. No native deps: uses the platform MediaExtractor + MediaCodec.
 *
 * Android's bootanimation plays a part's sound from part0/audio.wav (PCM WAV),
 * so that's the format we target.
 */
object AudioExtractor {

    fun extractToWav(ctx: Context, uri: Uri, maxSeconds: Int): ByteArray? {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(ctx, uri, null)
        } catch (e: Exception) {
            return null
        }

        try {
            var trackIndex = -1
            var inputFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val m = f.getString(MediaFormat.KEY_MIME) ?: continue
                if (m.startsWith("audio/")) {
                    trackIndex = i
                    inputFormat = f
                    break
                }
            }
            if (trackIndex < 0 || inputFormat == null) return null

            extractor.selectTrack(trackIndex)
            val mime = inputFormat.getString(MediaFormat.KEY_MIME) ?: return null

            val codec = MediaCodec.createDecoderByType(mime)
            try {
                inputFormat.setInteger(
                    MediaFormat.KEY_PCM_ENCODING,
                    AudioFormat.ENCODING_PCM_16BIT
                )
            } catch (_: Exception) { /* ignore, handle output encoding later */ }

            codec.configure(inputFormat, null, null, 0)
            codec.start()

            val info = MediaCodec.BufferInfo()
            val pcm = ByteArrayOutputStream()

            var sampleRate = inputFormat.getIntOr(MediaFormat.KEY_SAMPLE_RATE, 44100)
            var channels = inputFormat.getIntOr(MediaFormat.KEY_CHANNEL_COUNT, 2)
            var outEncoding = AudioFormat.ENCODING_PCM_16BIT

            val maxUs = maxSeconds.toLong() * 1_000_000L
            val hardByteCap = 20 * 1024 * 1024 // 20 MB safety cap
            var sawInputEOS = false
            var sawOutputEOS = false

            while (!sawOutputEOS) {
                if (!sawInputEOS) {
                    val inIndex = codec.dequeueInputBuffer(10_000)
                    if (inIndex >= 0) {
                        val inBuf = codec.getInputBuffer(inIndex)
                        val t = extractor.sampleTime
                        val sampleSize =
                            if (inBuf != null) extractor.readSampleData(inBuf, 0) else -1
                        if (sampleSize < 0 || t < 0 || t > maxUs) {
                            codec.queueInputBuffer(
                                inIndex, 0, 0, 0,
                                MediaCodec.BUFFER_FLAG_END_OF_STREAM
                            )
                            sawInputEOS = true
                        } else {
                            codec.queueInputBuffer(inIndex, 0, sampleSize, t, 0)
                            extractor.advance()
                        }
                    }
                }

                val outIndex = codec.dequeueOutputBuffer(info, 10_000)
                when {
                    outIndex >= 0 -> {
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                            sawOutputEOS = true
                        }
                        if (info.size > 0) {
                            val outBuf = codec.getOutputBuffer(outIndex)
                            if (outBuf != null) {
                                val chunk = ByteArray(info.size)
                                outBuf.position(info.offset)
                                outBuf.get(chunk)
                                pcm.write(chunk)
                            }
                        }
                        codec.releaseOutputBuffer(outIndex, false)
                        if (pcm.size() > hardByteCap) sawOutputEOS = true
                    }
                    outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val of = codec.outputFormat
                        sampleRate = of.getIntOr(MediaFormat.KEY_SAMPLE_RATE, sampleRate)
                        channels = of.getIntOr(MediaFormat.KEY_CHANNEL_COUNT, channels)
                        outEncoding =
                            if (of.containsKey(MediaFormat.KEY_PCM_ENCODING))
                                of.getInteger(MediaFormat.KEY_PCM_ENCODING)
                            else AudioFormat.ENCODING_PCM_16BIT
                    }
                }
            }

            codec.stop()
            codec.release()

            var pcmBytes = pcm.toByteArray()
            if (pcmBytes.isEmpty()) return null

            if (outEncoding == AudioFormat.ENCODING_PCM_FLOAT) {
                pcmBytes = floatToPcm16(pcmBytes)
            }

            return wrapWav(pcmBytes, sampleRate, channels.coerceIn(1, 2), 16)
        } catch (e: Exception) {
            return null
        } finally {
            extractor.release()
        }
    }

    private fun MediaFormat.getIntOr(key: String, default: Int): Int =
        if (containsKey(key)) getInteger(key) else default

    private fun floatToPcm16(src: ByteArray): ByteArray {
        val inBuf = ByteBuffer.wrap(src).order(ByteOrder.LITTLE_ENDIAN)
        val sampleCount = src.size / 4
        val out = ByteArray(sampleCount * 2)
        val outBuf = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until sampleCount) {
            var v = inBuf.float
            if (v > 1f) v = 1f
            if (v < -1f) v = -1f
            outBuf.putShort((v * 32767f).toInt().toShort())
        }
        return out
    }

    private fun wrapWav(pcm: ByteArray, sampleRate: Int, channels: Int, bits: Int): ByteArray {
        val byteRate = sampleRate * channels * bits / 8
        val blockAlign = channels * bits / 8
        val dataLen = pcm.size
        val totalLen = 36 + dataLen
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray(Charsets.US_ASCII))
        header.putInt(totalLen)
        header.put("WAVE".toByteArray(Charsets.US_ASCII))
        header.put("fmt ".toByteArray(Charsets.US_ASCII))
        header.putInt(16)                 // PCM fmt chunk size
        header.putShort(1)                // PCM
        header.putShort(channels.toShort())
        header.putInt(sampleRate)
        header.putInt(byteRate)
        header.putShort(blockAlign.toShort())
        header.putShort(bits.toShort())
        header.put("data".toByteArray(Charsets.US_ASCII))
        header.putInt(dataLen)
        return header.array() + pcm
    }
}
