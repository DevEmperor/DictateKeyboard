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

/**
 * Linear-interpolation resampler for mono float audio that arrives piece by piece. Adequate for speech
 * recognition, and it avoids pulling in a DSP dependency.
 *
 * It exists as a stream (issue #537) because the alternative, collecting the source first, needs the whole
 * recording at its *original* rate in memory: 33 minutes at 48 kHz are 381 MB of floats, on a heap of 256.
 * The position is kept as an exact fraction, so the result does not depend on how the input was cut up and
 * does not drift over hours.
 *
 * [sink] receives the output as `(buffer, count)`; the buffer is reused, so a sink that keeps it must copy.
 */
internal class LinearResampler(
    private val srcRate: Int,
    private val dstRate: Int,
    private val sink: (FloatArray, Int) -> Unit,
) {
    init {
        require(srcRate > 0 && dstRate > 0) { "sample rates must be positive: $srcRate -> $dstRate" }
    }

    private val out = FloatArray(BUFFER)
    private var filled = 0

    private var previous = 0f
    private var consumed = 0L
    private var produced = 0L

    /** Where the next output sample lies in the source: at `nextIndex + nextRemainder / dstRate`. */
    private var nextIndex = 0L
    private var nextRemainder = 0L

    fun push(sample: Float) {
        if (srcRate == dstRate) {
            consumed++
            emit(sample)
            return
        }
        while (nextIndex < consumed) {
            emit(previous + (sample - previous) * (nextRemainder.toFloat() / dstRate))
            nextRemainder += srcRate
            nextIndex += nextRemainder / dstRate
            nextRemainder %= dstRate
        }
        previous = sample
        consumed++
    }

    /** Hands over what is left. The last source sample has no successor, so it stands for itself. */
    fun finish() {
        val total = (consumed * dstRate + srcRate - 1) / srcRate
        while (produced < total) emit(previous)
        flush()
    }

    private fun emit(sample: Float) {
        out[filled++] = sample
        produced++
        if (filled == out.size) flush()
    }

    private fun flush() {
        if (filled > 0) sink(out, filled)
        filled = 0
    }

    private companion object {
        const val BUFFER = 8_192
    }
}
