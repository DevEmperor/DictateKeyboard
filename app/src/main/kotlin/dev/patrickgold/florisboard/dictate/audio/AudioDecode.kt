/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.dictate.audio

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Decodes a recorded or picked audio file into the raw waveform
 * that on-device speech recognition expects: a single channel of 32-bit float samples in `[-1, 1]` at
 * [TARGET_SAMPLE_RATE].
 *
 * On-device engines (sherpa-onnx for issue #104) consume `FloatArray` PCM directly via
 * `acceptWaveform(samples, sampleRate)` — they do not take compressed files like the cloud upload
 * endpoints do. The recorder already writes 16 kHz mono PCM16 WAV, which takes the direct WAV path;
 * picked compressed files still go through MediaExtractor/MediaCodec, then down-mix/resample to 16 kHz.
 *
 * Every sample is brought to the target rate the moment it is decoded, and [DecodedAudio] keeps long results
 * on disk, so the memory this takes does not depend on how long the recording is (issue #537).
 *
 * Decoding is CPU-only and synchronous; run it off the main thread.
 */
object AudioDecode {

    /** Sample rate every on-device model in this app is fed at (Whisper/Zipformer all use 16 kHz). */
    const val TARGET_SAMPLE_RATE = 16_000

    private const val DEQUEUE_TIMEOUT_US = 10_000L
    private const val READ_BUFFER_SIZE = 64 * 1024

    /** [decode] as one array, for a clip known to be short. */
    fun decodeToMono16k(file: File): FloatArray = decode(file).use { it.toFloatArray() }

    /**
     * Decodes [file] to mono audio at [TARGET_SAMPLE_RATE]. The caller closes the result.
     *
     * [checkpoint] is called again and again along the way and may throw to stop: hours of audio take a while,
     * and somebody who cancelled should not have to wait for them.
     *
     * @throws IllegalStateException if the file has no decodable audio track or decoding fails.
     */
    internal fun decode(file: File, checkpoint: () -> Unit = {}): DecodedAudio {
        require(file.exists() && file.length() > 0L) { "audio file missing or empty: ${file.absolutePath}" }
        // The recorder's own PCM16 WAV first (issue #130): MediaCodec has no decoder for raw `audio/raw`
        // WAV tracks, so the PCM is read directly instead of going through MediaExtractor.
        val wav = runCatching { RandomAccessFile(file, "r").use { parseWav(it) } }.getOrNull()
        if (wav != null) return decodeWav(file, wav, checkpoint)
        return DecodedAudio.Builder().use { audio ->
            decodeCompressed(file, audio, checkpoint)
            audio.build()
        }
    }

    private fun decodeCompressed(file: File, audio: DecodedAudio.Builder, checkpoint: () -> Unit) {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(file.absolutePath)
            val trackIndex = (0 until extractor.trackCount).firstOrNull { i ->
                extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: error("no audio track in ${file.absolutePath}")
            extractor.selectTrack(trackIndex)
            val inputFormat = extractor.getTrackFormat(trackIndex)
            val mime = inputFormat.getString(MediaFormat.KEY_MIME) ?: error("audio track has no MIME type")

            val codec = MediaCodec.createDecoderByType(mime)
            try {
                codec.configure(inputFormat, null, null, 0)
                codec.start()
                drain(extractor, codec, inputFormat, audio, checkpoint)
            } finally {
                runCatching { codec.stop() }
                codec.release()
            }
        } finally {
            extractor.release()
        }
    }

    /**
     * Reads the PCM of a WAV, down-mixing and resampling as needed: any channel count and sample rate, 16 or 8
     * bits. One that already is what we want and too long for memory is not copied at all, only read from.
     */
    private fun decodeWav(file: File, wav: WavInfo, checkpoint: () -> Unit): DecodedAudio {
        val input = RandomAccessFile(file, "r")
        var handedOver = false
        try {
            if (wav.sampleRate == TARGET_SAMPLE_RATE && wav.channels == 1 && wav.bitsPerSample == 16 &&
                wav.frames > DecodedAudio.MEMORY_SAMPLES
            ) {
                handedOver = true
                return DecodedAudio.over(input, wav.dataOffset, wav.frames)
            }
            return DecodedAudio.Builder().use { audio ->
                val resampler = LinearResampler(wav.sampleRate, TARGET_SAMPLE_RATE, audio::append)
                input.seek(wav.dataOffset)
                readPcm(input, wav, resampler, checkpoint)
                resampler.finish()
                audio.build()
            }
        } finally {
            if (!handedOver) input.close()
        }
    }

    private class WavInfo(
        val channels: Int,
        val sampleRate: Int,
        val bitsPerSample: Int,
        val dataOffset: Long,
        val frames: Int,
    )

    /** What [input] says about itself, or null if it is not a WAV [decodeWav] can read. */
    private fun parseWav(input: RandomAccessFile): WavInfo? {
        if (input.length() < 44) return null
        val header = ByteArray(12)
        input.readFully(header)
        if (!header.hasTag(0, "RIFF") || !header.hasTag(8, "WAVE")) return null

        var audioFormat = 1
        var channels = 1
        var sampleRate = TARGET_SAMPLE_RATE
        var bitsPerSample = 16
        var hasFormat = false
        val chunkHeader = ByteArray(8)
        while (input.filePointer + chunkHeader.size <= input.length()) {
            input.readFully(chunkHeader)
            val size = chunkHeader.le32(4).toLong() and 0xffff_ffffL
            val body = input.filePointer
            when {
                chunkHeader.hasTag(0, "fmt ") -> {
                    if (size >= 16L && body + 16L <= input.length()) {
                        val bytes = ByteArray(16)
                        input.readFully(bytes)
                        audioFormat = bytes.le16(0)
                        channels = bytes.le16(2).coerceAtLeast(1)
                        sampleRate = bytes.le32(4).takeIf { it > 0 } ?: TARGET_SAMPLE_RATE
                        bitsPerSample = bytes.le16(14)
                        hasFormat = true
                    }
                }
                chunkHeader.hasTag(0, "data") -> {
                    if (!hasFormat) return null
                    val length = size.coerceAtMost(input.length() - body)
                    if (length <= 0L) return null
                    if (audioFormat != 1 || (bitsPerSample != 16 && bitsPerSample != 8)) return null
                    val frames = length / (bitsPerSample / 8 * channels)
                    if (frames > Int.MAX_VALUE) return null
                    return WavInfo(channels, sampleRate, bitsPerSample, body, frames.toInt())
                }
            }
            val next = (body + size + (size and 1L)).coerceAtMost(input.length())
            input.seek(next)
        }
        return null
    }

    private fun readPcm(input: RandomAccessFile, wav: WavInfo, out: LinearResampler, checkpoint: () -> Unit) {
        val bytesPerFrame = wav.bitsPerSample / 8 * wav.channels
        val framesPerChunk = maxOf(1, READ_BUFFER_SIZE / bytesPerFrame)
        val chunk = ByteArray(framesPerChunk * bytesPerFrame)
        var left = wav.frames
        while (left > 0) {
            checkpoint()
            val count = minOf(framesPerChunk, left)
            input.readFully(chunk, 0, count * bytesPerFrame)
            var i = 0
            repeat(count) {
                var sum = 0
                repeat(wav.channels) {
                    if (wav.bitsPerSample == 16) {
                        sum += (chunk[i].toInt() and 0xff) or (chunk[i + 1].toInt() shl 8)
                        i += 2
                    } else {
                        sum += (chunk[i].toInt() and 0xff) - 128
                        i += 1
                    }
                }
                out.push((sum / wav.channels) / if (wav.bitsPerSample == 16) 32768.0f else 128.0f)
            }
            left -= count
        }
    }

    private fun ByteArray.hasTag(offset: Int, tag: String): Boolean =
        this[offset] == tag[0].code.toByte() &&
            this[offset + 1] == tag[1].code.toByte() &&
            this[offset + 2] == tag[2].code.toByte() &&
            this[offset + 3] == tag[3].code.toByte()

    private fun ByteArray.le16(offset: Int): Int =
        (this[offset].toInt() and 0xff) or ((this[offset + 1].toInt() and 0xff) shl 8)

    private fun ByteArray.le32(offset: Int): Int =
        (this[offset].toInt() and 0xff) or
            ((this[offset + 1].toInt() and 0xff) shl 8) or
            ((this[offset + 2].toInt() and 0xff) shl 16) or
            ((this[offset + 3].toInt() and 0xff) shl 24)

    /** Runs the decode loop, passing on each buffer as it comes out of the decoder. */
    private fun drain(
        extractor: MediaExtractor,
        codec: MediaCodec,
        inputFormat: MediaFormat,
        audio: DecodedAudio.Builder,
        checkpoint: () -> Unit,
    ) {
        val bufferInfo = MediaCodec.BufferInfo()
        var sawInputEos = false
        var sawOutputEos = false

        // Fall back to the demuxed track format; corrected from the real output format once it arrives.
        var channelCount = inputFormat.getIntOr(MediaFormat.KEY_CHANNEL_COUNT, 1)
        var sampleRate = inputFormat.getIntOr(MediaFormat.KEY_SAMPLE_RATE, TARGET_SAMPLE_RATE)
        var pcmEncoding = inputFormat.getIntOr(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
        // Made for the first buffer, when the rate is certain, and anew should the rate change midway.
        var resampler: LinearResampler? = null

        while (!sawOutputEos) {
            checkpoint()
            var fed = false
            if (!sawInputEos) {
                val inIndex = codec.dequeueInputBuffer(0L)
                if (inIndex >= 0) {
                    fed = true
                    val inBuf = codec.getInputBuffer(inIndex)!!
                    val size = extractor.readSampleData(inBuf, 0)
                    if (size < 0) {
                        codec.queueInputBuffer(inIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        sawInputEos = true
                    } else {
                        codec.queueInputBuffer(inIndex, 0, size, extractor.sampleTime, 0)
                        extractor.advance()
                    }
                }
            }

            // Waited for only when the codec takes no more input: it is full then, and what frees it is output.
            when (val outIndex = codec.dequeueOutputBuffer(bufferInfo, if (fed) 0L else DEQUEUE_TIMEOUT_US)) {
                MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    val f = codec.outputFormat
                    channelCount = f.getIntOr(MediaFormat.KEY_CHANNEL_COUNT, channelCount)
                    pcmEncoding = f.getIntOr(MediaFormat.KEY_PCM_ENCODING, pcmEncoding)
                    val rate = f.getIntOr(MediaFormat.KEY_SAMPLE_RATE, sampleRate)
                    if (rate != sampleRate) {
                        resampler?.finish()
                        resampler = null
                        sampleRate = rate
                    }
                }
                MediaCodec.INFO_TRY_AGAIN_LATER -> Unit // no output yet; loop and feed more input
                else -> if (outIndex >= 0) {
                    val outBuf = codec.getOutputBuffer(outIndex)
                    if (outBuf != null && bufferInfo.size > 0) {
                        outBuf.position(bufferInfo.offset)
                        outBuf.limit(bufferInfo.offset + bufferInfo.size)
                        val out = resampler
                            ?: LinearResampler(sampleRate, TARGET_SAMPLE_RATE, audio::append).also { resampler = it }
                        appendMono(outBuf, channelCount, pcmEncoding, out)
                    }
                    codec.releaseOutputBuffer(outIndex, false)
                    if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) sawOutputEos = true
                }
            }
        }
        resampler?.finish()
    }

    /** Reads one decoded buffer, down-mixing interleaved channels to a single mono float track. */
    private fun appendMono(buf: ByteBuffer, channelCount: Int, pcmEncoding: Int, out: LinearResampler) {
        val channels = channelCount.coerceAtLeast(1)
        when (pcmEncoding) {
            AudioFormat.ENCODING_PCM_FLOAT -> {
                val fb = buf.order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
                val frames = fb.remaining() / channels
                repeat(frames) {
                    var sum = 0f
                    repeat(channels) { sum += fb.get() }
                    out.push(sum / channels)
                }
            }
            else -> { // ENCODING_PCM_16BIT (the AAC decoder default)
                val sb = buf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                val frames = sb.remaining() / channels
                repeat(frames) {
                    var sum = 0
                    repeat(channels) { sum += sb.get().toInt() }
                    out.push((sum / channels) / 32768.0f)
                }
            }
        }
    }

    private fun MediaFormat.getIntOr(key: String, default: Int): Int =
        if (containsKey(key)) getInteger(key) else default
}
