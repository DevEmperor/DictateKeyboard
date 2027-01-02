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

import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Resampler for mono float audio that arrives piece by piece, without pulling in a DSP dependency.
 *
 * It filters while it converts (a windowed sinc). 16 kHz audio ends at 8 kHz, and whatever a file holds above
 * that does not vanish by itself: taking every third sample of a 48 kHz recording folds its hiss back into the
 * speech, and the recognizer hears it there.
 *
 * It exists as a stream (issue #537) because the alternative, collecting the source first, needs the whole
 * recording at its *original* rate in memory: 33 minutes at 48 kHz are 381 MB of floats, on a heap of 256.
 * The position is kept as an exact fraction, so the result does not depend on how the input was cut up and
 * does not drift over hours.
 *
 * [sink] receives the output as `(buffer, count)`; the buffer is reused, so a sink that keeps it must copy.
 */
internal class SpeechResampler(
    private val srcRate: Int,
    private val dstRate: Int,
    private val sink: (FloatArray, Int) -> Unit,
) {
    init {
        require(srcRate > 0 && dstRate > 0) { "sample rates must be positive: $srcRate -> $dstRate" }
    }

    private val out = FloatArray(BUFFER)
    private var filled = 0

    private var consumed = 0L

    /** Where the next output sample lies in the source: at `nextIndex + nextRemainder / dstRate`. */
    private var nextIndex = 0L
    private var nextRemainder = 0L

    /** Where the filter cuts, as a fraction of what the source can hold. */
    private val cutoff = min(1.0, dstRate.toDouble() / srcRate) * PASSBAND

    /** How many source samples on either side make up one output sample. Bounded, for a header that lies. */
    private val reach = min(ceil(ZERO_CROSSINGS / cutoff).toInt(), MAX_REACH)
    private val taps = 2 * reach

    /**
     * The filter for each position an output sample can have between two source samples, made when first needed.
     * An odd rate has more positions than [MAX_KERNELS]; there the nearest one before it stands in.
     */
    private val kernels = arrayOfNulls<FloatArray>(min(dstRate / gcd(srcRate, dstRate), MAX_KERNELS))

    /** The last [taps] source samples, written twice so that they always lie in one piece, from [oldest] on. */
    private val history = FloatArray(2 * taps)
    private var oldest = 0

    /** How many samples went into [history]: the [consumed] ones, and at the end what [finish] adds to them. */
    private var stored = 0L

    fun push(sample: Float) {
        if (srcRate == dstRate) {
            consumed++
            emit(sample)
            return
        }
        // Nothing precedes the first sample, so it stands for what the filter would look back to.
        if (consumed == 0L) history.fill(sample)
        consumed++
        advance(sample, end = Long.MAX_VALUE)
    }

    /** Hands over what is left. The last source sample has no successor, so it stands for itself. */
    fun finish() {
        if (srcRate != dstRate) {
            val last = history[(oldest + taps - 1) % taps]
            while (nextIndex < consumed) advance(last, end = consumed)
        }
        flush()
    }

    /** Takes in one more [sample] and hands over what can be computed now, as far as it lies before [end]. */
    private fun advance(sample: Float, end: Long) {
        history[oldest] = sample
        history[oldest + taps] = sample
        oldest = (oldest + 1) % taps
        stored++
        while (nextIndex + reach < stored && nextIndex < end) {
            emit(filtered(kernel((nextRemainder * kernels.size / dstRate).toInt())))
            nextRemainder += srcRate
            nextIndex += nextRemainder / dstRate
            nextRemainder %= dstRate
        }
    }

    private fun filtered(kernel: FloatArray): Float {
        var sum = 0f
        for (i in 0 until taps) sum += history[oldest + i] * kernel[i]
        // Around a clipped peak the filter swings a little past full level.
        return sum.coerceIn(-1f, 1f)
    }

    private fun kernel(index: Int): FloatArray = kernels[index] ?: run {
        val between = index.toDouble() / kernels.size
        val weights = DoubleArray(taps) { i ->
            val distance = i - (reach - 1) - between
            sinc(cutoff * distance) * kaiser(distance / reach)
        }
        val sum = weights.sum()
        FloatArray(taps) { (weights[it] / sum).toFloat() }.also { kernels[index] = it }
    }

    private fun emit(sample: Float) {
        out[filled++] = sample
        if (filled == out.size) flush()
    }

    private fun flush() {
        if (filled > 0) sink(out, filled)
        filled = 0
    }

    private companion object {
        const val BUFFER = 8_192

        /** At 16 kHz this keeps everything up to 6.8 kHz and nothing from 8.4 kHz on. */
        const val PASSBAND = 0.95
        const val ZERO_CROSSINGS = 24
        const val WINDOW_SHAPE = 8.0

        /** Enough for any source up to 320 kHz. */
        const val MAX_REACH = 512
        const val MAX_KERNELS = 1_024

        fun sinc(x: Double): Double = if (x == 0.0) 1.0 else sin(PI * x) / (PI * x)

        /** The Kaiser window at [x], from -1 to 1. */
        fun kaiser(x: Double): Double =
            if (x <= -1.0 || x >= 1.0) 0.0 else bessel(WINDOW_SHAPE * sqrt(1 - x * x)) / bessel(WINDOW_SHAPE)

        /** The modified Bessel function of the first kind, order zero. */
        fun bessel(x: Double): Double {
            var sum = 1.0
            var term = 1.0
            var k = 1
            while (term > sum * 1e-12) {
                term *= (x / 2 / k) * (x / 2 / k)
                sum += term
                k++
            }
            return sum
        }

        tailrec fun gcd(a: Int, b: Int): Int = if (b == 0) a else gcd(b, a % b)
    }
}
