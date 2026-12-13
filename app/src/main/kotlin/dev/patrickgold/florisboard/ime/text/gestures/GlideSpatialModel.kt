/*
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.ime.text.gestures

import dev.patrickgold.florisboard.ime.text.gestures.StatisticalGlideTypingClassifier.Gesture
import dev.patrickgold.florisboard.ime.text.gestures.StatisticalGlideTypingClassifier.Snapshot

internal val GlideLearningState.spatial: GlideSpatialModel
    get() = extras["spatial"]?.let { GlideSpatialModel.decode(it) } ?: GlideSpatialModel()

internal fun GlideLearningState.withSpatial(model: GlideSpatialModel) = withExtra("spatial", model.encode())

/**
 * One model per subtype/layout, stored alongside the correction preferences. Track separate
 * biases for landing and lifting in the left, middle and right thirds of the keyboard.
 * All distances are in key widths/heights so resizing a layout preserves its calibration.
 */
internal class GlideSpatialModel private constructor(private val means: List<Mean>) {
    constructor() : this(List(2 * REGIONS) { Mean() })

    private data class Mean(val count: Int = 0, val x: Float = 0f, val y: Float = 0f) {
        fun update(sample: Residual): Mean {
            // Once full this becomes an exponentially weighted mean, so changes in grip can be learned.
            val n = (count + 1).coerceAtMost(HISTORY)
            return Mean(n, x + (sample.x - x) / n, y + (sample.y - y) / n)
        }

        fun shift(value: Float): Float {
            // Require repeated confirmations, then shrink towards zero and cap each axis.
            if (count < 4) return 0f
            return (value * count / (count + 6)).coerceIn(-0.22f, 0.22f)
        }
    }

    // Only these relative errors may be captured by the correction callback. No word, keyboard
    // object or stroke is retained. Derive them from the original, unadjusted gesture.
    internal data class Residual(val bucket: Int, val x: Float, val y: Float)

    fun learn(sample: List<Residual>): GlideSpatialModel {
        if (sample.isEmpty()) return this
        val updated = means.toMutableList()
        for (r in sample) {
            if (r.bucket in updated.indices && r.x * r.x + r.y * r.y <= MAX_ERROR_SQUARED) {
                updated[r.bucket] = updated[r.bucket].update(r)
            }
        }
        return GlideSpatialModel(updated)
    }

    fun adjust(snapshot: Snapshot): Snapshot {
        if (means.none { it.count >= 4 }) return snapshot
        val stroke = snapshot.gesture
        val length = stroke.getLength()
        if (length <= 0f) return snapshot
        val layout = layout(snapshot) ?: return snapshot
        val start = means[layout.region(stroke.getFirstX())]
        val end = means[REGIONS + layout.region(stroke.getLastX())]
        val dx0 = start.shift(start.x) * layout.width
        val dy0 = start.shift(start.y) * layout.height
        val dx1 = end.shift(end.x) * layout.width
        val dy1 = end.shift(end.y) * layout.height
        if (dx0 == 0f && dy0 == 0f && dx1 == 0f && dy1 == 0f) return snapshot

        // Taper over 1.5 keys by arc length. Keep the interior turns and the input snapshot intact.
        val fade = minOf(1.5f * layout.width, length / 2f)
        val corrected = Gesture()
        var distance = 0f
        for (i in 0 until stroke.pointCount) {
            val x = stroke.getX(i)
            val y = stroke.getY(i)
            if (i > 0) distance += Gesture.distance(x, y, stroke.getX(i - 1), stroke.getY(i - 1))
            val a = (1f - distance / fade).coerceAtLeast(0f)
            val b = (1f - (length - distance) / fade).coerceIn(0f, 1f)
            corrected.addPoint(x - a * dx0 - b * dx1, y - a * dy0 - b * dy1)
        }
        return Snapshot(corrected, snapshot.keyMap, snapshot.keys, snapshot.pruner, snapshot.subtype)
    }

    fun encode(): String = means.joinToString(";") { "${it.count},${it.x},${it.y}" }

    private class Layout(val left: Float, val right: Float, val width: Float, val height: Float) {
        fun region(x: Float) = ((x - left) * REGIONS / (right - left)).toInt().coerceIn(0, REGIONS - 1)
    }

    companion object {
        private const val REGIONS = 3
        private const val HISTORY = 16
        private const val MAX_ERROR_SQUARED = 0.85f * 0.85f

        private fun layout(snapshot: Snapshot): Layout? {
            val letters = snapshot.keys.filter {
                Character.isLetter(it.glideCode()) && it.visibleBounds.width > 0 && it.visibleBounds.height > 0
            }
            val bounds = letters.firstOrNull()?.visibleBounds ?: return null
            return Layout(letters.minOf { it.visibleBounds.left }, letters.maxOf { it.visibleBounds.right },
                bounds.width, bounds.height)
        }

        fun sample(snapshot: Snapshot, word: String): List<Residual> {
            val stroke = snapshot.gesture
            if (word.length < 2 || stroke.getLength() <= 0f) return emptyList()
            val layout = layout(snapshot) ?: return emptyList()
            fun residual(letter: Char, x: Float, y: Float, base: Int): Residual? {
                // An accented letter may be reached through several base keys. Use the closest one.
                val key = snapshot.keyMap.keysFor(letter).minByOrNull {
                    val center = it.visibleBounds.center
                    Gesture.distance(x, y, center.x, center.y)
                } ?: return null
                val center = key.visibleBounds.center
                return Residual(base + layout.region(x), (x - center.x) / layout.width, (y - center.y) / layout.height)
            }
            return listOfNotNull(
                residual(word.first(), stroke.getFirstX(), stroke.getFirstY(), 0),
                residual(word.last(), stroke.getLastX(), stroke.getLastY(), REGIONS),
            )
        }

        fun decode(value: String): GlideSpatialModel {
            val rows = value.split(';', limit = 2 * REGIONS + 1)
            if (rows.size != 2 * REGIONS) return GlideSpatialModel()
            return GlideSpatialModel(rows.map { row ->
                val parts = row.split(',', limit = 4)
                if (parts.size != 3) return GlideSpatialModel()
                val n = parts[0].toIntOrNull()?.takeIf { it in 0..HISTORY } ?: return GlideSpatialModel()
                val x = parts[1].toFloatOrNull()?.takeIf { it in -1f..1f } ?: return GlideSpatialModel()
                val y = parts[2].toFloatOrNull()?.takeIf { it in -1f..1f } ?: return GlideSpatialModel()
                Mean(n, x, y)
            })
        }
    }
}
