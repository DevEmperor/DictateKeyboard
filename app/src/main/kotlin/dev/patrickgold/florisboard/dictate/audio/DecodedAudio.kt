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

import java.io.Closeable
import java.io.File
import java.io.RandomAccessFile
import kotlin.math.abs

/**
 * A decoded recording, 16 kHz mono, that can be read anywhere without having to fit into memory.
 *
 * Up to [MEMORY_SAMPLES] it is held as floats, which is every ordinary dictation. Anything longer lies on
 * disk as 16-bit samples: a shared recording can be hours long, and an app's heap is not (issue #537, where
 * half an hour was already too much and the file went to the provider uncut). Readers do not need to know
 * which of the two they have.
 *
 * Not thread-safe, and to be closed by whoever decoded it.
 */
internal class DecodedAudio private constructor(
    /** Length in samples at [AudioDecode.TARGET_SAMPLE_RATE]. */
    val size: Int,
    private val blocks: List<FloatArray>,
    private val stored: Stored?,
) : Closeable {

    /** Whether this is too long for memory, i.e. a job of minutes rather than a dictation. */
    val isLong: Boolean get() = stored != null

    /** A copy of the samples from [from] until [to], cut to what there is. */
    fun slice(from: Int, to: Int): FloatArray {
        val start = from.coerceIn(0, size)
        val end = to.coerceIn(start, size)
        val out = FloatArray(end - start)
        if (stored != null) {
            stored.read(start, out)
            return out
        }
        var position = start
        while (position < end) {
            val inBlock = position % BLOCK
            val count = minOf(BLOCK - inBlock, end - position)
            blocks[position / BLOCK].copyInto(out, position - start, inBlock, inBlock + count)
            position += count
        }
        return out
    }

    /** Everything at once, for audio known to be short. */
    fun toFloatArray(): FloatArray = slice(0, size)

    /** The loudest sample, as an absolute value. Reads the whole recording. */
    fun peak(): Float {
        var peak = 0f
        var position = 0
        while (position < size) {
            for (sample in slice(position, position + BLOCK)) peak = maxOf(peak, abs(sample))
            position += BLOCK
        }
        return peak
    }

    override fun close() {
        stored?.close()
    }

    /** 16-bit mono samples in [file], beginning at [offset]. Reads ahead, so walking through it is cheap. */
    private class Stored(private val file: RandomAccessFile, private val offset: Long) : Closeable {
        private val buffer = ByteArray(BLOCK * 2)
        private var bufferStart = 0
        private var bufferCount = 0

        fun read(from: Int, into: FloatArray) {
            for (i in into.indices) {
                val at = from + i
                if (at < bufferStart || at >= bufferStart + bufferCount) fill(at)
                val byte = (at - bufferStart) * 2
                val sample = (buffer[byte].toInt() and 0xff) or (buffer[byte + 1].toInt() shl 8)
                into[i] = sample / 32768.0f
            }
        }

        private fun fill(at: Int) {
            val position = offset + at.toLong() * 2
            val bytes = minOf(buffer.size.toLong(), file.length() - position).toInt() / 2 * 2
            check(bytes > 0) { "read past the end of the decoded audio" }
            file.seek(position)
            file.readFully(buffer, 0, bytes)
            bufferStart = at
            bufferCount = bytes / 2
        }

        override fun close() = file.close()
    }

    /** Collects samples as they are decoded, and moves them to disk once they outgrow [memorySamples]. */
    class Builder(private val memorySamples: Int = MEMORY_SAMPLES) : Closeable {
        private var blocks = ArrayList<FloatArray>()
        private var size = 0
        private var disk: RandomAccessFile? = null

        fun append(samples: FloatArray, count: Int) {
            check(count <= Int.MAX_VALUE - size) { "recording too long" }
            if (disk == null && size + count > memorySamples) moveToDisk()
            val file = disk
            if (file != null) write(file, samples, count) else store(samples, count)
            size += count
        }

        private fun store(samples: FloatArray, count: Int) {
            var done = 0
            while (done < count) {
                val inBlock = (size + done) % BLOCK
                if (inBlock == 0) blocks.add(FloatArray(BLOCK))
                val part = minOf(BLOCK - inBlock, count - done)
                samples.copyInto(blocks.last(), inBlock, done, done + part)
                done += part
            }
        }

        private fun moveToDisk() {
            // Deleted while open: the space is given back when the file is closed, even if the process dies.
            val temp = File.createTempFile("decoded_", ".pcm")
            val file = try {
                RandomAccessFile(temp, "rw")
            } finally {
                temp.delete()
            }
            disk = file
            var left = size
            for (block in blocks) {
                write(file, block, minOf(block.size, left))
                left -= block.size
            }
            blocks = ArrayList()
        }

        private fun write(file: RandomAccessFile, samples: FloatArray, count: Int) {
            val bytes = ByteArray(count * 2)
            AudioWav.toPcm16(samples, 0, count, bytes)
            file.write(bytes)
        }

        fun build(): DecodedAudio {
            val stored = disk?.let { Stored(it, 0L) }
            disk = null
            return DecodedAudio(size, blocks, stored)
        }

        /** Lets go of an unfinished decode; does nothing after [build]. */
        override fun close() {
            disk?.close()
            disk = null
        }
    }

    companion object {
        /** Five minutes: 19 MB as floats, which leaves room on the smallest heap a phone gives an app. */
        const val MEMORY_SAMPLES = 5 * 60 * AudioDecode.TARGET_SAMPLE_RATE

        private const val BLOCK = 65_536

        /**
         * [samples] 16-bit mono samples that already lie in [file] from [offset] on, as in the recorder's own
         * WAV: nothing to decode, nothing to copy. Takes over [file] and closes it.
         */
        fun over(file: RandomAccessFile, offset: Long, samples: Int): DecodedAudio =
            DecodedAudio(samples, emptyList(), Stored(file, offset))
    }
}
