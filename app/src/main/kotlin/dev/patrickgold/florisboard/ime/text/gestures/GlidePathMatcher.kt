// SPDX-License-Identifier: Apache-2.0
package dev.patrickgold.florisboard.ime.text.gestures

import dev.patrickgold.florisboard.ime.text.gestures.StatisticalGlideTypingClassifier.Gesture
import kotlin.math.sqrt

/** Higher log scores are better. Keep the individual terms for subsequent language and personal ranking. */
internal data class GlideMatch(
    val word: String,
    val logScore: Double,
    val shapeCost: Double,
    val locationCost: Double,
    val logFrequency: Double,
    val pathPenalty: Double,
)

/**
 * A second pass over the shortlist. Banded dynamic time warping allows a corner to occur a little
 * earlier or later without shifting the rest of the word. All distances use key widths.
 * Scratch rows belong to one scoring request and are reused across its candidates.
 */
internal class GlidePathMatcher(user: Gesture, private val keySize: Float) {
    companion object {
        const val SHORTLIST = 48
        private const val SAMPLES = 32
        private const val BAND = 4
    }

    private val input = Trace(user, keySize)
    private var previous = FloatArray(SAMPLES + 1)
    private var current = FloatArray(SAMPLES + 1)

    fun penalty(ideal: Gesture): Double {
        val target = Trace(ideal, keySize)
        previous.fill(Float.POSITIVE_INFINITY)
        previous[0] = 0f
        for (i in 1..SAMPLES) {
            current.fill(Float.POSITIVE_INFINITY)
            for (j in maxOf(1, i - BAND)..minOf(SAMPLES, i + BAND)) {
                // Slightly prefer diagonal steps so that a sharp turn cannot be skipped for free.
                val prior = minOf(previous[j - 1], 0.04f + minOf(previous[j], current[j - 1]))
                current[j] = prior + input.cost(i - 1, target, j - 1)
            }
            val swap = current
            current = previous
            previous = swap
        }
        // A brief early lift is common. Penalize it less than an equally inaccurate start.
        val start = input.distanceSquared(0, target, 0).coerceAtMost(4f)
        val end = input.distanceSquared(SAMPLES - 1, target, SAMPLES - 1).coerceAtMost(4f)
        return 0.65 * previous[SAMPLES] / SAMPLES + 0.28 * start + 0.16 * end
    }

    private class Trace(path: Gesture, keySize: Float) {
        private val x = FloatArray(SAMPLES)
        private val y = FloatArray(SAMPLES)
        private val dx = FloatArray(SAMPLES)
        private val dy = FloatArray(SAMPLES)

        init {
            val points = path.resample(SAMPLES)
            for (i in x.indices) {
                x[i] = points.getX(i) / keySize
                y[i] = points.getY(i) / keySize
                if (i == 0) continue
                val vx = x[i] - x[i - 1]
                val vy = y[i] - y[i - 1]
                val length = sqrt(vx * vx + vy * vy).coerceAtLeast(0.001f)
                dx[i] = vx / length
                dy[i] = vy / length
            }
            dx[0] = dx[1]
            dy[0] = dy[1]
        }

        fun distanceSquared(i: Int, other: Trace, j: Int): Float {
            val vx = x[i] - other.x[j]
            val vy = y[i] - other.y[j]
            return vx * vx + vy * vy
        }

        fun cost(i: Int, other: Trace, j: Int): Float {
            // Compare headings on both sides of each turn, including reversals and repeated keys.
            val vx = dx[i] - other.dx[j]
            val vy = dy[i] - other.dy[j]
            return distanceSquared(i, other, j).coerceAtMost(4f) + 0.2f * (vx * vx + vy * vy)
        }
    }
}
