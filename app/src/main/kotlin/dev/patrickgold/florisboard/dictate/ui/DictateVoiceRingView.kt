/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package dev.patrickgold.florisboard.dictate.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.SweepGradient
import android.view.View
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

/**
 * The floating button's voice ring: a few threads of light around an empty middle, each a circle that the voice
 * bends out of shape in its own way.
 *
 * It brings its own dark ground. Light needs one, and the app under the button is white more often than not.
 */
internal class DictateVoiceRingView(context: Context) : View(context) {

    /** [pace] is how fast time runs for the threads, [bend] how far out of round they are without a voice. */
    enum class Mood(val pace: Float, val bend: Float) {
        IDLE(pace = 0.5f, bend = 0.13f),
        LISTENING(pace = 1.0f, bend = 0.10f),

        /** A bright head runs around the ring with the rest of the light trailing behind it. */
        WORKING(pace = 1.5f, bend = 0.15f),
    }

    /** The radius of the dark ground, in px. 0 fills the view. */
    var bodyRadius = 0f

    private val blend = PorterDuffXfermode(PorterDuff.Mode.SCREEN)
    private val groundPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        xfermode = blend
    }
    private val path = Path()
    private val turn = Matrix()

    private var mood = Mood.IDLE
    private var tint = 0
    private var paused = false
    private var shades = lightShades(Color.White, Color.Black)
    private var light: SweepGradient? = null

    private var seconds = 0f
    private var around = 0f
    private var bend = Mood.IDLE.bend
    private var heard = 0f
    private var voice = 0f
    private var animator: ValueAnimator? = null
    private var last = 0L

    fun setMood(mood: Mood, color: Int, paused: Boolean = false) {
        if (mood != this.mood || color != tint) light = null
        if (color != tint) {
            shades = lightShades(Color(color), Color.Black)
            groundPaint.color = groundOf(color)
        }
        if (mood != Mood.LISTENING) heard = 0f
        this.mood = mood
        this.tint = color
        this.paused = paused
        start()
        invalidate()
    }

    fun pushLevel(level: Float) {
        heard = level.coerceIn(0f, 1f)
    }

    private fun start() {
        if (!ValueAnimator.areAnimatorsEnabled()) {
            // Still, but bent: with every thread a perfect circle there would be one line instead of a ring of them.
            stop()
            bend = Mood.WORKING.bend
            voice = 0f
            return
        }
        if (animator != null || !isAttachedToWindow) return
        last = 0L
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 1_000L
            repeatCount = ValueAnimator.INFINITE
            addUpdateListener { step() }
            start()
        }
    }

    private fun step() {
        val now = System.nanoTime()
        if (last == 0L) last = now
        val dt = (now - last) / 1_000_000_000f
        // Nothing happens quickly while it waits, and waiting is what it does nearly all day.
        if (mood == Mood.IDLE && dt < IDLE_FRAME_SECONDS) return
        last = now
        advance(dt.coerceAtMost(0.1f))
        invalidate()
    }

    private fun advance(dt: Float) {
        val loud = if (paused) 0f else heard
        voice += (loud - voice) * (1f - exp(-dt / if (loud > voice) 0.05f else 0.16f))
        bend += (mood.bend - bend) * (1f - exp(-dt / 0.25f))
        seconds += dt * if (paused) 0.25f else mood.pace + 1.4f * voice
        around = (around + dt * if (mood == Mood.WORKING) 0.95f else 0.06f) % 1f
    }

    fun stop() {
        animator?.cancel()
        animator = null
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        start()
    }

    override fun onDetachedFromWindow() {
        stop()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        val body = bodyRadius.takeIf { it > 0f } ?: (minOf(width, height) / 2f)
        if (body <= 0f) return
        val cx = width / 2f
        val cy = height / 2f
        canvas.drawCircle(cx, cy, body, groundPaint)

        val sweep = light ?: lightAround(cx, cy).also { light = it }
        turn.setRotate(360f * around - 90f, cx, cy)
        sweep.setLocalMatrix(turn)
        paint.shader = sweep
        val dim = if (paused) 0.45f else 1f
        for (thread in 0 until THREADS) {
            trace(thread, cx, cy, body)
            // No blur, which the hardware cannot do below Android 12: a wide faint line under a narrow bright one.
            val width = body * THREAD_WIDTH[thread]
            drawThread(canvas, width * 6.5f, 0.07f * dim)
            drawThread(canvas, width * 3f, 0.18f * dim)
            drawThread(canvas, width, (if (thread == 0) 1f else 0.8f) * dim)
        }
    }

    private fun drawThread(canvas: Canvas, width: Float, strength: Float) {
        paint.strokeWidth = width
        paint.alpha = (255 * strength).toInt()
        canvas.drawPath(path, paint)
    }

    private fun trace(thread: Int, cx: Float, cy: Float, body: Float) {
        path.rewind()
        for (n in 0 until POINTS) {
            val angle = FULL_TURN * n / POINTS
            val radius = body * ringRadius(thread, angle, seconds, bend, voice)
            val x = cx + cos(angle) * radius
            val y = cy + sin(angle) * radius
            if (n == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
    }

    /** The light along the threads: two brighter stretches at rest, one head with a tail while working. */
    private fun lightAround(cx: Float, cy: Float): SweepGradient {
        val core = shades.core.toArgb()
        val body = shades.body.toArgb()
        val haze = shades.haze.toArgb()
        return if (mood == Mood.WORKING) {
            SweepGradient(
                cx, cy,
                intArrayOf(ColorUtils.setAlphaComponent(haze, 0x50), haze, body, core, ColorUtils.setAlphaComponent(haze, 0x50)),
                floatArrayOf(0f, 0.35f, 0.72f, 0.97f, 1f),
            )
        } else {
            SweepGradient(
                cx, cy,
                intArrayOf(core, body, haze, body, core, body, body, core),
                floatArrayOf(0f, 0.12f, 0.34f, 0.50f, 0.60f, 0.70f, 0.90f, 1f),
            )
        }
    }

    companion object {
        private const val FULL_TURN = 2f * PI.toFloat()
        private const val POINTS = 90
        private const val IDLE_FRAME_SECONDS = 0.030f

        internal const val THREADS = 4

        /** How thick each thread is, as a share of the ground's radius. */
        private val THREAD_WIDTH = floatArrayOf(0.060f, 0.046f, 0.038f, 0.032f)

        private val TWO_START = floatArrayOf(0.0f, 1.9f, 3.6f, 5.1f)
        private val TWO_PACE = floatArrayOf(0.9f, -0.7f, 1.2f, -1.05f)
        private val THREE_START = floatArrayOf(0.6f, 2.8f, 4.4f, 1.5f)
        private val THREE_PACE = floatArrayOf(-0.8f, 1.1f, 0.65f, -1.3f)
        private val OFF_PACE = floatArrayOf(0.5f, -0.45f, 0.7f, -0.6f)

        /**
         * How far from the middle [thread] runs at [angle], as a share of the ground's radius.
         *
         * An oval and a rounded triangle on top of each other, both turning, and the whole a little off the middle:
         * that bends it everywhere without a corner, and since every thread does it at a pace of its own, they
         * cross and part again.
         */
        internal fun ringRadius(thread: Int, angle: Float, seconds: Float, bend: Float, voice: Float): Float {
            val much = bend + 0.20f * voice
            val shape = 0.48f * sin(2f * angle + TWO_START[thread] + TWO_PACE[thread] * seconds) +
                0.30f * sin(3f * angle + THREE_START[thread] + THREE_PACE[thread] * seconds) +
                0.22f * cos(angle - TWO_START[thread] - OFF_PACE[thread] * seconds)
            return (0.66f + 0.04f * voice) * (1f + much * shape)
        }

        /** Nearly black, with just enough of the colour in it to belong to the light on it. */
        internal fun groundOf(color: Int): Int =
            ColorUtils.blendARGB(ColorUtils.setAlphaComponent(color, 0xFF), android.graphics.Color.rgb(12, 13, 16), 0.90f)
    }
}
