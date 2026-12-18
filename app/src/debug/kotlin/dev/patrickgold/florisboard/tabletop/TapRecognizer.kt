/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 * SPDX-License-Identifier: Apache-2.0
 */

package dev.patrickgold.florisboard.tabletop

import kotlin.math.abs

/** Experimental single-finger press/release recognition, not a physical contact detector. */
class TapRecognizer {
    private var lastFrameMs: Long? = null
    private var calibration: Calibration? = null
    private var layout: Layout? = null
    private var pulse: Pulse? = null
    private var waitForRelease = false
    private var lastTapMs: Long? = null

    /** Progress through two continuous seconds in the home pose. */
    var progress: Float = 0f
        private set
    val ready: Boolean get() = layout != null

    /** Key centers in the displayed bitmap, empty until calibrated. */
    val keys: Map<Char, Point3> get() = layout?.keys?.mapValues { (_, p) ->
        p.copy(y = p.y * frameAspect)
    } ?: emptyMap()

    fun reset() {
        lastFrameMs = null
        calibration = null
        layout = null
        progress = 0f
        pulse = null
        waitForRelease = false
        lastTapMs = null
    }

    /** Never transfer a partially observed gesture from preview into the editor. */
    fun awaitRelease() {
        pulse = null
        waitForRelease = true
    }

    private var frameAspect = 1f

    fun accept(frame: HandsFrame, aspect: Float = 1f): Char? {
        if (frameAspect != aspect) {
            reset()
            frameAspect = aspect
        }
        val now = frame.timeMs
        lastFrameMs?.let { previous ->
            if (now <= previous) {
                reset()
                return null
            }
            if (now - previous > MAX_FRAME_GAP_MS) reset()
        }
        lastFrameMs = now

        if (frame.hands.size != 2 || frame.hands.any { hand ->
                hand.size != 21 || hand.any { !it.x.isFinite() || !it.y.isFinite() || !it.z.isFinite() }
            }
        ) {
            reset()
            return null
        }
        // Work in units of image width, like MediaPipe z. The overlay uses normalized y.
        val poses = frame.hands.map { hand ->
            readPose(hand.map { it.copy(y = it.y / aspect) }, aspect)
        }.sortedBy { it.palm.x }
        val currentLayout = layout
        if (currentLayout == null) {
            calibrate(now, poses)
            return null
        }
        if (poses.indices.any { side ->
                val home = currentLayout.home[side]
                // Do not move the virtual deck with a tracking jump or a sliding hand.
                !poses[side].facesInward(side) ||
                    xyDistanceSquared(poses[side].palm, home.palm) > square(home.pitch * PALM_DRIFT)
            }
        ) {
            reset()
            return null
        }
        return detectTap(now, currentLayout, poses)
    }

    private fun calibrate(now: Long, poses: List<Pose>) {
        val validHome = poses[1].palm.x - poses[0].palm.x >= poses.maxOf { it.pitch } * 2f &&
            poses.indices.all { poses[it].isHome(it) }
        if (!validHome) {
            calibration = null
            progress = 0f
            return
        }
        val window = calibration
        if (window == null || poses.indices.any { !poses[it].isStableNear(window.anchor[it]) }) {
            calibration = Calibration(now, poses)
            progress = 0f
            return
        }
        window.add(poses)
        progress = ((now - window.startMs).toFloat() / HOME_MS).coerceIn(0f, 1f)
        if (progress == 1f) {
            layout = makeLayout(window.mean)
            calibration = null
        }
    }

    private fun detectTap(now: Long, layout: Layout, poses: List<Pose>): Char? {
        // MediaPipe z increases away from the lens. Subtract the palm each frame to
        // remove common depth shifts, and scale the excursion by calibrated finger spacing.
        val depths = FloatArray(10) { slot ->
            val side = slot / 5
            val finger = slot % 5
            (poses[side].relativeDepth(finger) - layout.home[side].relativeDepth(finger)) /
                layout.home[side].pitch
        }
        val leader = depths.indices.maxBy { depths[it] }
        if (depths[leader] <= RELEASE_DEPTH) {
            waitForRelease = false
            val finished = pulse
            pulse = null
            if (finished == null || now - finished.startMs !in MIN_TAP_MS..MAX_TAP_MS) return null
            return finished.confirmedKey.also { if (it != null) lastTapMs = now }
        }
        if (waitForRelease || (pulse == null && depths[leader] < PRESS_DEPTH)) return null
        if (lastTapMs?.let { now - it < DEBOUNCE_MS } == true) return rejectPulse()
        val active = pulse ?: Pulse(now, leader).also { pulse = it }
        if (now - active.startMs > MAX_TAP_MS ||
            depths.indices.any { it != active.slot && depths[it] >= PRESS_DEPTH }
        ) {
            return rejectPulse()
        }
        if (depths[active.slot] >= PRESS_DEPTH) {
            val side = active.slot / 5
            val finger = active.slot % 5
            val key = layout.hit(active.slot, poses[side].tips[finger]) ?: return rejectPulse()
            if ((active.key != null && active.key != key) ||
                (active.confirmedKey != null && active.confirmedKey != key)
            ) return rejectPulse()
            val since = active.strongSinceMs
            if (since == null) {
                active.key = key
                active.strongSinceMs = now
            } else if (now - since >= MIN_STRONG_MS) {
                active.confirmedKey = key
            }
        } else {
            active.key = null
            active.strongSinceMs = null
        }
        return null
    }

    private fun rejectPulse(): Char? {
        pulse = null
        waitForRelease = true
        return null
    }

    private class Pulse(val startMs: Long, val slot: Int) {
        var key: Char? = null
        var strongSinceMs: Long? = null
        var confirmedKey: Char? = null
    }

    private class Calibration(val startMs: Long, val anchor: List<Pose>) {
        var mean = anchor
            private set
        private var samples = 1

        fun add(poses: List<Pose>) {
            samples++
            mean = mean.zip(poses) { current, sample ->
                current.copy(
                    palm = blend(current.palm, sample.palm, samples),
                    tips = current.tips.zip(sample.tips) { a, b -> blend(a, b, samples) },
                    pitch = current.pitch + (sample.pitch - current.pitch) / samples,
                )
            }
        }
    }

    private data class Pose(
        val palm: Point3,
        val wrist: Point3,
        val tips: List<Point3>,
        val pitch: Float,
        val indexToPinky: Float,
        val aspect: Float,
    ) {
        fun relativeDepth(finger: Int) = tips[finger].z - palm.z

        fun facesInward(side: Int) = if (side == 0) indexToPinky > 0f else indexToPinky < 0f

        private fun inBitmap(point: Point3) = point.x in 0f..1f && point.y in 0f..(1f / aspect)

        fun isHome(side: Int): Boolean {
            if (pitch !in 0.012f..0.16f || !facesInward(side) || abs(indexToPinky) < pitch) return false
            val fingers = tips.drop(1)
            return fingers.all { it.y < wrist.y - pitch && inBitmap(it) } &&
                fingers.zipWithNext().all { (inner, outer) ->
                    val dx = if (side == 0) inner.x - outer.x else outer.x - inner.x
                    dx in (pitch * 0.40f)..(pitch * 2.2f)
                } && inBitmap(tips[0]) && inBitmap(wrist)
        }

        fun isStableNear(anchor: Pose): Boolean {
            val tolerance = anchor.pitch * HOME_STILLNESS
            return xyDistanceSquared(palm, anchor.palm) <= square(tolerance) &&
                xyDistanceSquared(wrist, anchor.wrist) <= square(tolerance) &&
                tips.indices.all { finger ->
                    xyDistanceSquared(tips[finger], anchor.tips[finger]) <= square(tolerance) &&
                        abs(relativeDepth(finger) - anchor.relativeDepth(finger)) <= tolerance
                }
        }
    }

    private data class Layout(val home: List<Pose>, val keys: Map<Char, Point3>) {
        fun hit(slot: Int, point: Point3): Char? {
            val side = slot / 5
            val pose = home[side]
            val finger = slot % 5
            if (finger == 0) {
                // Either thumb can press space from its own rest point towards the middle.
                val thumb = pose.tips[0]
                val center = keys.getValue(' ')
                val x = point.x.coerceIn(minOf(thumb.x, center.x), maxOf(thumb.x, center.x))
                val span = abs(center.x - thumb.x)
                val fraction = if (span > 0f) abs(x - thumb.x) / span else 0f
                val y = thumb.y + fraction * (center.y - thumb.y)
                return ' '.takeIf { square((point.x - x) / pose.pitch) +
                    square((point.y - y) / (pose.pitch * ROW_PITCH)) <= square(HIT_RADIUS) }
            }
            val targets = LETTERS[side][finger - 1]
            return targets.minByOrNull { target -> distance(point, keys.getValue(target.key), pose.pitch) }
                ?.takeIf { distance(point, keys.getValue(it.key), pose.pitch) <= square(HIT_RADIUS) }
                ?.key
        }
    }

    private data class Target(val key: Char, val column: Int, val row: Int)

    private companion object {
        const val HOME_MS = 2_000L
        const val MAX_FRAME_GAP_MS = 250L
        const val MIN_TAP_MS = 40L
        const val MIN_STRONG_MS = 16L
        const val MAX_TAP_MS = 325L
        const val DEBOUNCE_MS = 75L
        const val HOME_STILLNESS = 0.35f
        const val PALM_DRIFT = 0.95f
        const val PRESS_DEPTH = 0.48f
        const val RELEASE_DEPTH = 0.20f
        const val ROW_PITCH = 0.75f
        const val HIT_RADIUS = 0.62f
        val TIP = listOf(4, 8, 12, 16, 20)
        val PALM = listOf(0, 5, 9, 13, 17)

        // MediaPipe finger order (excluding thumb), relative to each individual home tip.
        // The right pinky rests on the unrecognized semicolon position.
        val LETTERS = listOf(
            listOf(row("rfv") + row("tgb", 1), row("edc"), row("wsx"), row("qaz")),
            listOf(row("ujm") + row("yhn", -1), row("ik-"), row("ol-"), row("p--")),
        )

        fun row(topHomeBottom: String, column: Int = 0) = topHomeBottom.mapIndexedNotNull { index, key ->
            if (key == '-') null else Target(key, column, index - 1)
        }

        fun readPose(points: List<Point3>, aspect: Float): Pose {
            val tips = TIP.map(points::get)
            val pitch = tips.drop(1).zipWithNext { a, b -> abs(a.x - b.x) }.sorted()[1]
            val palm = PALM.map(points::get)
            return Pose(
                Point3(
                    palm.sumOf { it.x.toDouble() }.toFloat() / palm.size,
                    palm.sumOf { it.y.toDouble() }.toFloat() / palm.size,
                    palm.sumOf { it.z.toDouble() }.toFloat() / palm.size,
                ),
                points[0],
                tips,
                pitch,
                points[5].x - points[17].x,
                aspect,
            )
        }

        fun makeLayout(home: List<Pose>): Layout {
            val keys = buildMap {
                home.forEachIndexed { side, pose ->
                    LETTERS[side].forEachIndexed { finger, targets ->
                        val tip = pose.tips[finger + 1]
                        for ((key, column, row) in targets) {
                            val stagger = if (row == 0) 0f else if (row < 0) -0.24f else 0.25f
                            put(key, Point3(
                                (tip.x + (column + stagger) * pose.pitch).coerceIn(0f, 1f),
                                (tip.y + row * ROW_PITCH * pose.pitch).coerceIn(0f, 1f / pose.aspect),
                                tip.z,
                            ))
                        }
                    }
                }
                put(' ', blend(home[0].tips[0], home[1].tips[0], 2))
            }
            return Layout(home, keys)
        }

        fun blend(a: Point3, b: Point3, samples: Int) = Point3(
            a.x + (b.x - a.x) / samples,
            a.y + (b.y - a.y) / samples,
            a.z + (b.z - a.z) / samples,
        )

        fun square(value: Float) = value * value

        fun xyDistanceSquared(a: Point3, b: Point3) = square(a.x - b.x) + square(a.y - b.y)

        fun distance(point: Point3, center: Point3, pitch: Float) =
            square((point.x - center.x) / pitch) + square((point.y - center.y) / (pitch * ROW_PITCH))
    }
}
