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

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * The 44-byte PCM WAV header every audio file this app writes starts with, and the writer that puts
 * decoded samples behind it.
 *
 * Four places need the header — the recorder ([RecordingController]), the splice of a continued
 * recording ([AudioConcat]), the silence trimmer ([SpeechGate]) and the speed-up ([AudioSpeedUp]) — and
 * each one had grown its own private copy of the same 15 lines. One copy, one place to be wrong.
 *
 * [write] is the same story one level up (issue #322): the trimmer, the speed-up and the import
 * splitter each carried their own float-to-PCM16 loop, differing only in how many ranges they walked.
 */
internal object AudioWav {

    const val HEADER_SIZE = 44

    /** Samples written at a time, so that a recording of hours passes through without being held. */
    private const val STEP = 65_536

    /**
     * Writes [ranges] of [audio] — each `[startInclusive, endExclusive]` — as one mono PCM16 WAV.
     * Ranges are written back to back, which is what makes cutting silence out of a recording a single pass.
     * Returns false and removes the partial file on any failure, and when there is nothing to write.
     */
    fun write(
        audio: DecodedAudio,
        output: File,
        ranges: List<IntArray> = listOf(intArrayOf(0, audio.size)),
    ): Boolean = write(output, AudioDecode.TARGET_SAMPLE_RATE) { append ->
        for (range in ranges) {
            val end = range[1].coerceIn(0, audio.size)
            var position = range[0].coerceIn(0, audio.size)
            while (position < end) {
                val next = minOf(position + STEP, end)
                append(audio.slice(position, next))
                position = next
            }
        }
    }

    /**
     * The same for samples that come into being while they are written, so nobody knows yet how many there
     * will be: [produce] is given the function that appends some.
     */
    fun write(output: File, sampleRate: Int, produce: (append: (FloatArray) -> Unit) -> Unit): Boolean {
        val written = runCatching {
            RandomAccessFile(output, "rw").use { file ->
                file.setLength(0)
                file.write(ByteArray(HEADER_SIZE)) // placeholder; patched once the length is known
                var bytes = 0L
                produce { samples ->
                    val pcm = ByteArray(samples.size * 2)
                    toPcm16(samples, 0, samples.size, pcm)
                    file.write(pcm)
                    bytes += pcm.size
                }
                file.seek(0)
                file.write(header(sampleRate, channels = 1, bitsPerSample = 16, dataLen = bytes))
                bytes > 0L
            }
        }.getOrDefault(false)
        if (!written) runCatching { output.delete() }
        return written
    }

    /** Converts [count] of [samples], beginning at [from], to little-endian PCM16 at the start of [into]. */
    fun toPcm16(samples: FloatArray, from: Int, count: Int, into: ByteArray) {
        for (i in 0 until count) {
            val v = (samples[from + i].coerceIn(-1f, 1f) * 32767f).toInt()
            into[i * 2] = (v and 0xff).toByte()
            into[i * 2 + 1] = ((v shr 8) and 0xff).toByte()
        }
    }

    /**
     * Builds the header for [dataLen] bytes of raw little-endian PCM.
     *
     * A WAV header states the data length up front, so a writer that does not yet know it writes
     * `HEADER_SIZE` placeholder bytes first and patches this over them at the end (see [AudioConcat]).
     */
    fun header(sampleRate: Int, channels: Int, bitsPerSample: Int, dataLen: Long): ByteArray {
        val byteRate = sampleRate * channels * bitsPerSample / 8
        return ByteBuffer.allocate(HEADER_SIZE).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt((36 + dataLen).toInt())
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16)              // PCM subchunk size
            putShort(1)             // audio format = PCM
            putShort(channels.toShort())
            putInt(sampleRate)
            putInt(byteRate)
            putShort((channels * bitsPerSample / 8).toShort()) // block align
            putShort(bitsPerSample.toShort())
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(dataLen.toInt())
        }.array()
    }
}
