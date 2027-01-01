/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.dictate.overlay

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import dev.patrickgold.florisboard.R
import dev.patrickgold.florisboard.dictate.DictateController
import dev.patrickgold.florisboard.dictate.DictateFloatingButtonDesign
import dev.patrickgold.florisboard.dictate.ui.AudioReactiveCloudOrbView
import dev.patrickgold.florisboard.dictate.ui.DictateAuroraOrbView
import dev.patrickgold.florisboard.dictate.ui.DictateLatticeSphereView
import dev.patrickgold.florisboard.dictate.ui.DictateVoiceRingView

/** A transient, non-state flash shown briefly on the button. */
internal enum class FlashKind { ERROR, SUCCESS }

/** Strategy that renders the bubble for a given design: on the screen by the controller, in the settings as a preview. */
internal interface BubbleSkin {
    /**
     * The visuals. Laid out in the untouchable canvas window, which is never resized while it is on
     * screen, so a design that changes shape has to do so *inside* its root.
     */
    val root: View

    /**
     * The footprint of the shape as it settles in the current state, in px: what the touch window is
     * sized to, and what every geometry question (travel, clamping, the side buttons) is asked about.
     * Reported for the settled state as soon as the state is applied, even while an animation is
     * still on its way there, so the touch window and the cancel button are placed once rather than
     * dragged along frame by frame. The height must equal the root's.
     */
    val shapeWidth: Int
    val shapeHeight: Int

    /**
     * How far [root] reaches beyond the shape on the wall side, in px.
     *
     * A design that grows inwards needs room to grow into, and the canvas gives it that room on
     * *both* sides of the button — as much beyond the wall (off-screen, which FLAG_LAYOUT_NO_LIMITS
     * allows) as inboard — so the canvas is symmetric about the button and changing sides moves
     * nothing but the direction of growth. This is the width of that room; the fixed designs have none.
     */
    val canvasOverhang: Int get() = 0

    /**
     * Transparent margin between the window edge and the shape the user actually sees, in px.
     *
     * The glow designs reserve a ring of empty space for their halo, the pill none at all. Measuring
     * the wall gap and the cancel button from the window edge therefore parked them at visibly
     * different distances depending on the design; both subtract this instead.
     */
    val visualInset: Int get() = 0

    /** The same margin up to the filled part of that shape, which is the ground the [StopRing] is drawn on. */
    val fillInset: Int get() = visualInset

    /** What the resting button is mostly made of, where that is not its own colour: the hold menu starts from it. */
    val groundColor: Int? get() = null

    /**
     * Fill for the round cancel/undo buttons beside the bubble, and the colour of the glyph on it.
     *
     * The flat designs are happy with the shared neutral disc, but beside a cloud, an aurora or a dot
     * orb that same disc read as a control borrowed from another app. Returning null keeps the shared
     * one; a design that has a surface of its own cuts the button from it.
     */
    fun sideButtonBackground(): GradientDrawable? = null
    val sideButtonForeground: Int? get() = null

    /**
     * Which side of the screen the bubble is parked at, told to the skin whenever it changes.
     *
     * Only a design that *grows* has anything to do with it. A design that stays the same size never
     * moves its glyph, so the default is to ignore it; see the pill's override for why the side
     * matters there (#399).
     */
    fun onAnchorSideChanged(onRight: Boolean) {}

    fun applyState(state: DictateController.UiState)
    fun showFlash(kind: FlashKind)
    fun onRecordingTick(level: Float, elapsedMs: Long)
    fun destroy()
}

/**
 * The designs of the floating button, in the user's [accentColor] and at the chosen size. The button itself is one
 * of them, and the settings show all of them side by side: both get the same view, so a picture of a design cannot
 * become something the button does not look like.
 */
internal class BubbleSkins(
    private val context: Context,
    private val accentColor: Int,
    private val sizeScale: Float,
) {
    fun create(design: DictateFloatingButtonDesign): BubbleSkin = when (design) {
        DictateFloatingButtonDesign.PILL -> PillSkin(context)
        DictateFloatingButtonDesign.ORB -> OrbSkin(context)
        DictateFloatingButtonDesign.CLOUD -> CloudSkin(context)
        DictateFloatingButtonDesign.AURORA -> AuroraSkin(context)
        DictateFloatingButtonDesign.LATTICE -> LatticeSkin(context)
        DictateFloatingButtonDesign.RING -> RingSkin(context)
        DictateFloatingButtonDesign.VOICE_RING -> VoiceRingSkin(context)
    }

    // --- Shared drawing helpers ------------------------------------------------------------------

    private fun circle(colorRes: Int): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(color(colorRes))
    }

    /**
     * Resolves a color resource — except the accent, which is overridden by the user's chosen button color
     * so every skin's idle/accent visuals follow the preference without each call site needing to change.
     */
    private fun color(colorRes: Int): Int =
        if (colorRes == R.color.dictate_overlay_accent) accentColor
        else ContextCompat.getColor(context, colorRes)

    /** Mixes [color] towards white by [amount] (0..1) — the light inside the aurora orb (#253). */
    private fun lighten(color: Int, amount: Float): Int = Color.rgb(
        (Color.red(color) + (255 - Color.red(color)) * amount).toInt().coerceIn(0, 255),
        (Color.green(color) + (255 - Color.green(color)) * amount).toInt().coerceIn(0, 255),
        (Color.blue(color) + (255 - Color.blue(color)) * amount).toInt().coerceIn(0, 255),
    )

    /** Mixes [color] towards black by [amount] (0..1) — the shaded body behind that light. */
    private fun darken(color: Int, amount: Float): Int = Color.rgb(
        (Color.red(color) * (1f - amount)).toInt().coerceIn(0, 255),
        (Color.green(color) * (1f - amount)).toInt().coerceIn(0, 255),
        (Color.blue(color) * (1f - amount)).toInt().coerceIn(0, 255),
    )

    /**
     * White by default, switching to black only for *very light* button colors, so the glyph stays legible
     * on a near-white accent without flipping on ordinary colors like the default light-blue. Threshold is
     * intentionally high (not the WCAG contrast crossover).
     */
    private fun contrastForeground(bg: Int): Int {
        val opaque = bg or 0xFF000000.toInt()
        return if (ColorUtils.calculateLuminance(opaque) > 0.7) Color.BLACK else Color.WHITE
    }

    private fun dpf(value: Float): Float = value * context.resources.displayMetrics.density

    /** Like [dpf] but scaled by the user's chosen button size; used for the skin dimensions. */
    private fun sdp(value: Int): Int = (value * sizeScale * context.resources.displayMetrics.density).toInt()

    private fun sdpf(value: Float): Float = value * sizeScale * context.resources.displayMetrics.density

    // --- Waveform --------------------------------------------------------------------------------

    /** A small rolling bar waveform fed normalized 0..1 mic levels. */
    private inner class WaveformView(context: Context, barCount: Int = WAVE_BARS) : View(context) {
        var barColor: Int = color(R.color.dictate_overlay_icon)
        private val levels = FloatArray(barCount)
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

        fun push(level: Float) {
            for (i in 0 until levels.size - 1) levels[i] = levels[i + 1]
            levels[levels.size - 1] = level.coerceIn(0f, 1f)
            invalidate()
        }

        fun reset() {
            levels.fill(0f)
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            val n = levels.size
            val gap = dpf(2f)
            val barW = (width - gap * (n - 1)) / n
            val radius = barW / 2f
            val cy = height / 2f
            val minH = dpf(4f)
            val maxH = height - dpf(2f)
            paint.color = barColor
            for (i in 0 until n) {
                val h = (minH + levels[i] * (maxH - minH)).coerceIn(minH, height.toFloat())
                val left = i * (barW + gap)
                canvas.drawRoundRect(left, cy - h / 2f, left + barW, cy + h / 2f, radius, radius, paint)
            }
        }
    }

    // --- Ring skin (design 1) --------------------------------------------------------------------

    private enum class RingMode { SOLID, SPIN, PULSE }

    private inner class RingSkin(context: Context) : BubbleSkin {
        // Filled core with the ring set a touch outside it: a small transparent gap so the ring reads as a
        // ring, but not so wide that it looks detached (a middle ground between the two earlier extremes).
        private val viewSize = sdp(64)
        private val coreSize = sdp(40)
        private val iconInset = sdp(10)
        private val ringStrokePx = sdpf(3f)
        private val ringRadiusPx = sdpf(25f)

        /** The ring spans 50dp of the 64dp window; the rest is room for its glow. */
        override val visualInset: Int = (viewSize - sdp(50)) / 2
        override val fillInset: Int = (viewSize - coreSize) / 2

        private val ring = RingView(context)
        private val core = View(context).apply {
            background = circle(R.color.dictate_overlay_accent)
            elevation = sdpf(6f)
        }
        private val icon = ImageView(context).apply {
            setImageResource(R.drawable.ic_dictate_overlay_mic)
            setPadding(iconInset, iconInset, iconInset, iconInset)
            elevation = sdpf(6f)
            imageTintList = ColorStateList.valueOf(contrastForeground(accentColor))
        }
        private val wave = WaveformView(context).apply {
            visibility = View.GONE
            elevation = sdpf(6f)
        }
        private var ringAnim: ValueAnimator? = null

        override val shapeWidth: Int get() = viewSize
        override val shapeHeight: Int get() = viewSize

        override val root: View = FrameLayout(context).apply {
            addView(ring, FrameLayout.LayoutParams(viewSize, viewSize))
            addView(core, FrameLayout.LayoutParams(coreSize, coreSize, Gravity.CENTER))
            addView(icon, FrameLayout.LayoutParams(coreSize, coreSize, Gravity.CENTER))
            addView(wave, FrameLayout.LayoutParams(sdp(24), sdp(16), Gravity.CENTER))
        }

        override fun applyState(state: DictateController.UiState) {
            when (state) {
                is DictateController.UiState.Recording -> {
                    setCore(R.color.dictate_overlay_recording)
                    showWave(true)
                    pulseRing(R.color.dictate_overlay_recording)
                }
                is DictateController.UiState.Transcribing if state.waitingForConnection -> {
                    setCore(R.color.dictate_overlay_accent)
                    showGlyph(R.drawable.ic_dictate_overlay_cloud_off)
                    setSolidRing(R.color.dictate_overlay_accent)
                }
                is DictateController.UiState.Transcribing -> {
                    setCore(R.color.dictate_overlay_accent)
                    showGlyph(R.drawable.ic_dictate_overlay_mic)
                    spinRing(R.color.dictate_overlay_accent)
                }
                is DictateController.UiState.Rewording -> {
                    setCore(R.color.dictate_overlay_accent)
                    showGlyph(R.drawable.ic_dictate_overlay_mic)
                    spinRing(R.color.dictate_overlay_rewording)
                }
                else -> {
                    setCore(R.color.dictate_overlay_accent)
                    showGlyph(R.drawable.ic_dictate_overlay_mic)
                    setSolidRing(R.color.dictate_overlay_accent)
                }
            }
        }

        override fun showFlash(kind: FlashKind) {
            when (kind) {
                FlashKind.ERROR -> {
                    setCore(R.color.dictate_overlay_recording)
                    showGlyph(R.drawable.ic_dictate_overlay_error)
                    setSolidRing(R.color.dictate_overlay_recording)
                }
                FlashKind.SUCCESS -> {
                    setCore(R.color.dictate_overlay_success)
                    showGlyph(R.drawable.ic_dictate_overlay_check)
                    setSolidRing(R.color.dictate_overlay_success)
                }
            }
        }

        override fun onRecordingTick(level: Float, elapsedMs: Long) {
            wave.push(level)
        }

        override fun destroy() {
            ringAnim?.cancel()
            ringAnim = null
        }

        private fun setCore(colorRes: Int) {
            core.background = circle(colorRes)
            icon.imageTintList = ColorStateList.valueOf(contrastForeground(color(colorRes)))
        }

        private fun showGlyph(resId: Int) {
            icon.setImageResource(resId)
            icon.alpha = 1f
            icon.visibility = View.VISIBLE
            wave.visibility = View.GONE
        }

        private fun showWave(show: Boolean) {
            wave.visibility = if (show) View.VISIBLE else View.GONE
            icon.visibility = if (show) View.GONE else View.VISIBLE
            if (show) wave.reset()
        }

        private fun setSolidRing(colorRes: Int) {
            ringAnim?.cancel()
            ringAnim = null
            ring.ringColor = color(colorRes)
            ring.mode = RingMode.SOLID
            ring.invalidate()
        }

        private fun spinRing(colorRes: Int) {
            ring.ringColor = color(colorRes)
            ring.mode = RingMode.SPIN
            ringAnim?.cancel()
            ringAnim = ValueAnimator.ofFloat(0f, 360f).apply {
                duration = 900
                repeatCount = ValueAnimator.INFINITE
                repeatMode = ValueAnimator.RESTART
                interpolator = LinearInterpolator()
                addUpdateListener {
                    ring.spinDeg = it.animatedValue as Float
                    ring.invalidate()
                }
                start()
            }
        }

        private fun pulseRing(colorRes: Int) {
            ring.ringColor = color(colorRes)
            ring.mode = RingMode.PULSE
            ringAnim?.cancel()
            ringAnim = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 480
                repeatCount = ValueAnimator.INFINITE
                repeatMode = ValueAnimator.REVERSE
                addUpdateListener {
                    ring.pulse = it.animatedValue as Float
                    ring.invalidate()
                }
                start()
            }
        }

        private inner class RingView(context: Context) : View(context) {
            var ringColor: Int = color(R.color.dictate_overlay_accent)
            var mode: RingMode = RingMode.SOLID
            var spinDeg: Float = 0f
            var pulse: Float = 0f

            private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
            }
            private val oval = RectF()

            override fun onDraw(canvas: Canvas) {
                val cx = width / 2f
                val cy = height / 2f
                val r = ringRadiusPx
                paint.color = ringColor
                paint.alpha = 255
                paint.strokeWidth = ringStrokePx
                when (mode) {
                    RingMode.SOLID -> canvas.drawCircle(cx, cy, r, paint)
                    RingMode.SPIN -> {
                        oval.set(cx - r, cy - r, cx + r, cy + r)
                        canvas.drawArc(oval, spinDeg, 270f, false, paint)
                    }
                    RingMode.PULSE -> {
                        // A strong heartbeat: the ring grows and thickens and brightens with the pulse.
                        paint.strokeWidth = ringStrokePx + pulse * sdpf(4f)
                        paint.alpha = (170 + pulse * 85f).toInt().coerceIn(0, 255)
                        canvas.drawCircle(cx, cy, r + pulse * sdpf(3f), paint)
                    }
                }
            }
        }
    }

    // --- Pill skin (design 2) --------------------------------------------------------------------

    private inner class PillSkin(context: Context) : BubbleSkin {
        // Match the ring design's overall footprint, scaled by the chosen size.
        private val pillHeight = sdp(48)
        private val iconSize = sdp(24)
        private val pad = sdp(12)
        private val timerWidth = sdp(48)
        private val waveWidth = sdp(48)
        // The row reads icon, waveform, timer outwards from the button (#399): the waveform is what the
        // button is doing, so it belongs against it, and the elapsed time is the piece you glance at.
        private val waveMarginStart = sdp(8)
        private val waveMarginEnd = sdp(8)
        private val timerMarginEnd = sdp(2)
        // What the opened pill measures, from the same values the layout below is built with — keep the
        // two in step. Pinning to this is what stops the timer from ever resizing the overlay window.
        private val expandedContentWidth =
            waveMarginStart + waveWidth + waveMarginEnd + timerWidth + timerMarginEnd

        private val bg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = pillHeight / 2f
            setColor(color(R.color.dictate_overlay_accent))
        }
        private val icon = ImageView(context).apply {
            setImageResource(R.drawable.ic_dictate_overlay_mic)
            imageTintList = ColorStateList.valueOf(contrastForeground(accentColor))
        }
        private val timer = TextView(context).apply {
            setTextColor(color(R.color.dictate_overlay_icon))
            setTextSize(TypedValue.COMPLEX_UNIT_PX, sdpf(14f))
            // Tabular figures and an exact width: the reserved minimum from #231 held the ordinary values
            // steady, but anything wider than it still grew the pill, so the width is fixed outright (#253).
            fontFeatureSettings = "tnum"
            isSingleLine = true
            gravity = Gravity.CENTER
            // The pill mirrors itself when it is parked at the right edge (see [onAnchorSideChanged]), and
            // that flips the paragraph direction of everything inside it. An elapsed time is not a
            // sentence — it reads the same way round wherever the bubble sits.
            textDirection = View.TEXT_DIRECTION_LTR
        }
        // Thinner bars: more bars across a similar width than the ring's waveform.
        private val wave = WaveformView(context, barCount = 13)

        // The timer + waveform live in this container, which grows from 0 width (circle) to its content
        // width (pill) when recording starts, so the circle→pill transition animates instead of jumping.
        private val expand = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            clipChildren = false
            visibility = View.GONE
            addView(wave, LinearLayout.LayoutParams(waveWidth, sdp(20)).apply {
                marginStart = waveMarginStart
                marginEnd = waveMarginEnd
            })
            addView(timer, LinearLayout.LayoutParams(
                timerWidth,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { marginEnd = timerMarginEnd })
        }

        private var spinAnim: ValueAnimator? = null
        private var expandAnim: ValueAnimator? = null
        private var displayedSecond = -1L

        /** Which way the row currently runs, or null before the side has ever been told. */
        private var mirrored: Boolean? = null

        /** Whether the pill has been told to open: what [shapeWidth] answers for, even mid-animation. */
        private var settledExpanded = false

        override val shapeWidth: Int
            get() = if (settledExpanded) pillHeight + expandedContentWidth else pillHeight
        override val shapeHeight: Int = pillHeight
        override val canvasOverhang: Int = expandedContentWidth

        /** The pill itself: the button, and the waveform and timer that unfold from it. */
        private val row: LinearLayout = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = bg
            elevation = sdpf(6f)
            minimumHeight = pillHeight
            minimumWidth = pillHeight
            setPadding(pad, 0, pad, 0)
            addView(icon, LinearLayout.LayoutParams(iconSize, iconSize))
            addView(expand, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT))
        }

        /**
         * The canvas the pill opens inside: the open pill's width and the same again on the far side,
         * with the button in the middle, so the window never has to change size or position while the
         * row grows away from the wall (see [positionVisual]). [onAnchorSideChanged] pins the row to one
         * end of it.
         */
        override val root: View = FrameLayout(context).apply {
            minimumWidth = pillHeight + 2 * expandedContentWidth
            minimumHeight = pillHeight
            clipChildren = false
            clipToPadding = false
            // The window's surface is padded for the *root's* shadow (ViewRootImpl sizes the surface
            // insets from the root's Z). The canvas has no outline and casts none; this only keeps the
            // room the row's shadow needs.
            elevation = sdpf(6f)
            addView(row, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, pillHeight))
        }

        /**
         * Keeps the button under the finger that tapped it, whichever side of the screen it is on (#399).
         *
         * The pill is the one design that changes size, and it opens to the side. Built one way round, the
         * button is the first thing in the row: fine at the left wall, where the row grows off to the
         * right past a button that does not move — and wrong at the right wall, where the pill can only
         * open inwards, so the window's left edge travels and takes the button with it. You tapped the mic
         * against the wall and the stop glyph was suddenly a pill's width inboard, with the cancel × the
         * nearest thing to where you were looking. The tap itself never moved; nothing on screen said so.
         *
         * Mirroring the whole row answers it: on the right the button is laid out last and stays at the
         * wall, with the waveform and then the elapsed time reaching inwards from it, and the cancel ×
         * beyond them at the far end. On the left it reads outwards from the wall the same way round.
         * The canvas is centred on the button and the row is pinned to its wall-side end, so the button
         * is the one thing in it that never moves; the window itself never changes shape at all — see
         * [positionVisual].
         *
         * Set as a layout direction rather than by reordering the children, so the margins inside the row
         * mirror with it, and pinned explicitly in both directions — an RTL *locale* would otherwise
         * decide this, and which wall the bubble is parked at has nothing to do with the language. The
         * row's place in the canvas is absolute LEFT/RIGHT for the same reason.
         */
        @SuppressLint("RtlHardcoded")
        override fun onAnchorSideChanged(onRight: Boolean) {
            if (mirrored == onRight) return
            mirrored = onRight
            row.layoutDirection = if (onRight) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
            // The button sits in the middle of the canvas whichever way round: the row is pinned to the
            // wall-side end with the far side's room left as a margin, and grows inwards from there.
            row.layoutParams = (row.layoutParams as FrameLayout.LayoutParams).apply {
                gravity = (if (onRight) Gravity.RIGHT else Gravity.LEFT) or Gravity.CENTER_VERTICAL
                leftMargin = if (onRight) 0 else expandedContentWidth
                rightMargin = if (onRight) expandedContentWidth else 0
            }
        }

        override fun applyState(state: DictateController.UiState) {
            stopSpin()
            when (state) {
                is DictateController.UiState.Recording -> {
                    setColor(R.color.dictate_overlay_recording)
                    icon.alpha = 1f
                    icon.rotation = 0f
                    icon.setImageResource(R.drawable.ic_dictate_overlay_stop)
                    wave.reset()
                    timer.text = formatElapsed(0)
                    displayedSecond = 0L
                    setExpanded(true)
                }
                is DictateController.UiState.Transcribing if state.waitingForConnection -> {
                    setColor(R.color.dictate_overlay_accent)
                    icon.alpha = 1f
                    icon.setImageResource(R.drawable.ic_dictate_overlay_cloud_off)
                    setExpanded(false)
                }
                is DictateController.UiState.Transcribing -> busySpinner(R.color.dictate_overlay_accent)
                is DictateController.UiState.Rewording -> busySpinner(R.color.dictate_overlay_rewording)
                else -> {
                    setColor(R.color.dictate_overlay_accent)
                    icon.alpha = 1f
                    icon.rotation = 0f
                    icon.setImageResource(R.drawable.ic_dictate_overlay_mic)
                    setExpanded(false)
                }
            }
        }

        override fun showFlash(kind: FlashKind) {
            stopSpin()
            icon.alpha = 1f
            icon.rotation = 0f
            setExpanded(false)
            when (kind) {
                FlashKind.ERROR -> {
                    setColor(R.color.dictate_overlay_recording)
                    icon.setImageResource(R.drawable.ic_dictate_overlay_error)
                }
                FlashKind.SUCCESS -> {
                    setColor(R.color.dictate_overlay_success)
                    icon.setImageResource(R.drawable.ic_dictate_overlay_check)
                }
            }
        }

        override fun onRecordingTick(level: Float, elapsedMs: Long) {
            wave.push(level)
            // The tick arrives with the audio level, twenty times a second; the label changes once.
            val second = elapsedMs / 1000L
            if (second != displayedSecond) {
                displayedSecond = second
                timer.text = formatElapsed(elapsedMs)
            }
        }

        override fun destroy() {
            stopSpin()
            expandAnim?.cancel()
        }

        private fun busySpinner(colorRes: Int) {
            setColor(colorRes)
            setExpanded(false)
            icon.alpha = 1f
            icon.setImageResource(R.drawable.ic_dictate_overlay_spinner)
            spinAnim?.cancel()
            spinAnim = ValueAnimator.ofFloat(0f, 360f).apply {
                duration = 900
                repeatCount = ValueAnimator.INFINITE
                repeatMode = ValueAnimator.RESTART
                interpolator = LinearInterpolator()
                addUpdateListener { icon.rotation = it.animatedValue as Float }
                start()
            }
        }

        /** Animates the expand container open (pill) or closed (circle). */
        private fun setExpanded(expanded: Boolean) {
            settledExpanded = expanded
            expandAnim?.cancel()
            if (expanded) {
                expand.visibility = View.VISIBLE
                val target = expandedContentWidth
                expandAnim = ValueAnimator.ofInt(expand.width, target).apply {
                    duration = 240
                    interpolator = DecelerateInterpolator()
                    addUpdateListener {
                        val w = it.animatedValue as Int
                        setExpandWidth(w)
                        expand.alpha = if (target > 0) (w.toFloat() / target).coerceIn(0f, 1f) else 1f
                    }
                    addListener(object : AnimatorListenerAdapter() {
                        override fun onAnimationEnd(animation: Animator) {
                            // Stays at the exact width. Handing it back to WRAP_CONTENT was the opening the
                            // timer could still grow through, once its text outran the reserved minimum.
                            setExpandWidth(target)
                            expand.alpha = 1f
                        }
                    })
                    start()
                }
            } else {
                val start = if (expand.width > 0) expand.width else 0
                if (start == 0 || expand.visibility != View.VISIBLE) {
                    setExpandWidth(0)
                    expand.visibility = View.GONE
                    return
                }
                expandAnim = ValueAnimator.ofInt(start, 0).apply {
                    duration = 200
                    interpolator = DecelerateInterpolator()
                    addUpdateListener {
                        val w = it.animatedValue as Int
                        setExpandWidth(w)
                        expand.alpha = (w.toFloat() / start).coerceIn(0f, 1f)
                    }
                    addListener(object : AnimatorListenerAdapter() {
                        override fun onAnimationEnd(animation: Animator) {
                            expand.visibility = View.GONE
                        }
                    })
                    start()
                }
            }
        }

        private fun setExpandWidth(w: Int) {
            val lp = expand.layoutParams
            lp.width = w
            expand.layoutParams = lp
        }

        private fun stopSpin() {
            spinAnim?.cancel()
            spinAnim = null
            icon.rotation = 0f
        }

        private fun setColor(colorRes: Int) {
            bg.setColor(color(colorRes))
            val fg = contrastForeground(color(colorRes))
            icon.imageTintList = ColorStateList.valueOf(fg)
            timer.setTextColor(fg)
        }

        private fun formatElapsed(ms: Long): String {
            val totalSec = (ms / 1000).toInt()
            return "%d:%02d".format(totalSec / 60, totalSec % 60)
        }
    }

    // --- Orb skin (design 3) ---------------------------------------------------------------------

    private inner class OrbSkin(context: Context) : BubbleSkin {
        private val viewSize = sdp(64)
        // The pill's idle circle is the reference every design matches, so they are all the same object
        // at rest and only their decoration differs.
        private val coreSize = sdp(48)
        private val iconInset = sdp(11)
        private val coreRadiusPx = coreSize / 2f
        private val minGlowPx = sdpf(2f)
        private val maxGlowPx = sdpf(8f)

        override val visualInset: Int = (viewSize - coreSize) / 2

        private val glow = GlowView(context)
        private val core = View(context).apply {
            background = circle(R.color.dictate_overlay_accent)
            elevation = sdpf(6f)
        }
        private val icon = ImageView(context).apply {
            setImageResource(R.drawable.ic_dictate_overlay_mic)
            setPadding(iconInset, iconInset, iconInset, iconInset)
            elevation = sdpf(6f)
            imageTintList = ColorStateList.valueOf(contrastForeground(accentColor))
        }
        private var breatheAnim: ValueAnimator? = null
        private var smoothed = 0f

        override val shapeWidth: Int get() = viewSize
        override val shapeHeight: Int get() = viewSize

        override val root: View = FrameLayout(context).apply {
            addView(glow, FrameLayout.LayoutParams(viewSize, viewSize))
            addView(core, FrameLayout.LayoutParams(coreSize, coreSize, Gravity.CENTER))
            addView(icon, FrameLayout.LayoutParams(coreSize, coreSize, Gravity.CENTER))
        }

        override fun applyState(state: DictateController.UiState) {
            stopBreathe()
            when (state) {
                is DictateController.UiState.Recording -> {
                    setCore(R.color.dictate_overlay_recording)
                    setGlyph(R.drawable.ic_dictate_overlay_stop)
                    glow.glowColor = color(R.color.dictate_overlay_recording)
                    smoothed = 0f
                    setGlow(0f) // the ticker drives it from the live amplitude
                }
                is DictateController.UiState.Transcribing if state.waitingForConnection -> {
                    setCore(R.color.dictate_overlay_accent)
                    setGlyph(R.drawable.ic_dictate_overlay_cloud_off)
                    setGlow(0f)
                }
                is DictateController.UiState.Transcribing -> {
                    setCore(R.color.dictate_overlay_accent)
                    setGlyph(R.drawable.ic_dictate_overlay_mic)
                    startBreathe(R.color.dictate_overlay_accent)
                }
                is DictateController.UiState.Rewording -> {
                    setCore(R.color.dictate_overlay_accent)
                    setGlyph(R.drawable.ic_dictate_overlay_mic)
                    startBreathe(R.color.dictate_overlay_rewording)
                }
                else -> {
                    setCore(R.color.dictate_overlay_accent)
                    setGlyph(R.drawable.ic_dictate_overlay_mic)
                    setGlow(0f)
                }
            }
        }

        override fun showFlash(kind: FlashKind) {
            stopBreathe()
            setGlow(0f)
            when (kind) {
                FlashKind.ERROR -> {
                    setCore(R.color.dictate_overlay_recording)
                    setGlyph(R.drawable.ic_dictate_overlay_error)
                }
                FlashKind.SUCCESS -> {
                    setCore(R.color.dictate_overlay_success)
                    setGlyph(R.drawable.ic_dictate_overlay_check)
                }
            }
        }

        override fun onRecordingTick(level: Float, elapsedMs: Long) {
            smoothed += (level - smoothed) * 0.35f
            setGlow(smoothed)
        }

        override fun destroy() {
            stopBreathe()
        }

        private fun setCore(colorRes: Int) {
            core.background = circle(colorRes)
            icon.imageTintList = ColorStateList.valueOf(contrastForeground(color(colorRes)))
        }

        private fun setGlyph(resId: Int) {
            icon.setImageResource(resId)
            icon.alpha = 1f
        }

        /** Drives the glow radius/alpha and a subtle orb scale from a 0..1 level. */
        private fun setGlow(level: Float) {
            val l = level.coerceIn(0f, 1f)
            glow.level = l
            glow.invalidate()
            val s = 1f + l * 0.08f
            core.scaleX = s
            core.scaleY = s
            icon.scaleX = s
            icon.scaleY = s
        }

        private fun startBreathe(colorRes: Int) {
            glow.glowColor = color(colorRes)
            breatheAnim?.cancel()
            breatheAnim = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 1100
                repeatCount = ValueAnimator.INFINITE
                repeatMode = ValueAnimator.REVERSE
                addUpdateListener { setGlow(0.2f + 0.5f * (it.animatedValue as Float)) }
                start()
            }
        }

        private fun stopBreathe() {
            breatheAnim?.cancel()
            breatheAnim = null
        }

        private inner class GlowView(context: Context) : View(context) {
            var glowColor: Int = color(R.color.dictate_overlay_accent)
            var level: Float = 0f
            private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

            override fun onDraw(canvas: Canvas) {
                if (level <= 0.01f || width == 0) return
                val cx = width / 2f
                val cy = height / 2f
                val glowR = coreRadiusPx + minGlowPx + level * maxGlowPx
                if (glowR <= coreRadiusPx) return
                val inner = (coreRadiusPx / glowR).coerceIn(0f, 0.95f)
                val a = (50 + level * 150f).toInt().coerceIn(0, 255)
                val rgb = glowColor and 0x00FFFFFF
                val cIn = rgb or (a shl 24)
                paint.shader = RadialGradient(
                    cx, cy, glowR,
                    intArrayOf(cIn, cIn, rgb),
                    floatArrayOf(0f, inner, 1f),
                    Shader.TileMode.CLAMP,
                )
                canvas.drawCircle(cx, cy, glowR, paint)
            }
        }
    }

    // --- Aurora skin (design 5) ------------------------------------------------------------------

    /**
     * A thinking orb (#253): coloured light moving inside a sphere, in the visual language AI interfaces
     * have converged on. Every state is the same orb at a different temperament rather than a different
     * widget — it drifts when idle, swells with the voice while recording, and churns while the transcript
     * is being worked on, so the button never has to swap in a spinner to say it is busy.
     *
     * Drawn rather than composed from views: three blurred blobs orbiting inside a clipped circle is a
     * handful of drawing calls, where the same look in views would need layers, masks and a blur pass.
     * The blur wants a software layer, which is why the view asks for one.
     */
    private inner class AuroraSkin(context: Context) : BubbleSkin {
        // Same footprint as the ring, orb and cloud designs: a 64dp window with a 44dp body inside it.
        // Drawn edge to edge it looked markedly bigger than the rest, since those keep the outer ring for
        // glow rather than for the shape itself.
        private val viewSize = sdp(64)
        private val coreSize = sdp(48)
        private val iconInset = (viewSize - sdp(22)) / 2

        override val visualInset: Int = (viewSize - coreSize) / 2

        private val orb = DictateAuroraOrbView(context).apply { bodyRadius = coreSize / 2f }
        // No mic or stop glyph: the orb's temperament already says which state it is in, and a badge on top
        // only fought the light inside it. Only the terminal marks below still get one.
        private val icon = ImageView(context).apply {
            setPadding(iconInset, iconInset, iconInset, iconInset)
            imageTintList = ColorStateList.valueOf(Color.WHITE)
            alpha = 0f
        }

        override val shapeWidth: Int get() = viewSize
        override val shapeHeight: Int get() = viewSize

        override val root: View = FrameLayout(context).apply {
            addView(orb, FrameLayout.LayoutParams(viewSize, viewSize))
            addView(icon, FrameLayout.LayoutParams(viewSize, viewSize))
        }

        /** Lit from up-left and falling off into the shaded body: the orb's own shading, in miniature. */
        override fun sideButtonBackground(): GradientDrawable = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            gradientType = GradientDrawable.RADIAL_GRADIENT
            colors = intArrayOf(lighten(accentColor, 0.4f), darken(accentColor, 0.55f))
            setGradientCenter(0.34f, 0.28f)
            gradientRadius = sdp(SIDE_BUTTON_DP) * 0.9f
        }

        override fun applyState(state: DictateController.UiState) {
            icon.alpha = 0f
            when (state) {
                is DictateController.UiState.Recording ->
                    orb.setMood(DictateAuroraOrbView.Mood.RECORDING, color(R.color.dictate_overlay_recording))
                is DictateController.UiState.Transcribing if state.waitingForConnection -> {
                    orb.setMood(DictateAuroraOrbView.Mood.IDLE, accentColor)
                    icon.alpha = 1f
                    icon.setImageResource(R.drawable.ic_dictate_overlay_cloud_off)
                }
                is DictateController.UiState.Transcribing ->
                    thinking(R.color.dictate_overlay_accent)
                is DictateController.UiState.Rewording ->
                    thinking(R.color.dictate_overlay_rewording)
                else -> orb.setMood(DictateAuroraOrbView.Mood.IDLE, accentColor)
            }
        }

        private fun thinking(colorRes: Int) {
            orb.setMood(DictateAuroraOrbView.Mood.THINKING, color(colorRes))
        }

        override fun showFlash(kind: FlashKind) {
            icon.alpha = 1f
            when (kind) {
                FlashKind.ERROR -> {
                    icon.setImageResource(R.drawable.ic_dictate_overlay_error)
                    orb.setMood(DictateAuroraOrbView.Mood.IDLE, color(R.color.dictate_overlay_recording))
                }
                FlashKind.SUCCESS -> {
                    icon.setImageResource(R.drawable.ic_dictate_overlay_check)
                    orb.setMood(DictateAuroraOrbView.Mood.IDLE, color(R.color.dictate_overlay_success))
                }
            }
        }

        override fun onRecordingTick(level: Float, elapsedMs: Long) = orb.pushLevel(level)

        override fun destroy() = orb.stop()
    }

    // --- Cloud skin (design 4) -------------------------------------------------------------------

    private inner class CloudSkin(context: Context) : BubbleSkin {
        private val viewSize = sdp(64)
        private val coreSize = sdp(48)
        private val idleInset = sdp(13)

        override val visualInset: Int = (viewSize - coreSize) / 2

        private val cloud = AudioReactiveCloudOrbView(context)
        private val icon = ImageView(context).apply {
            elevation = sdpf(6f)
        }

        override val shapeWidth: Int get() = viewSize
        override val shapeHeight: Int get() = viewSize

        override val root: View = FrameLayout(context).apply {
            // The cloud spans the whole button so it has room to grow while recording; a small glyph
            // overlays it as the idle/terminal affordance (there is no glyph while recording).
            addView(cloud, FrameLayout.LayoutParams(viewSize, viewSize, Gravity.CENTER))
            addView(icon, FrameLayout.LayoutParams(coreSize, coreSize, Gravity.CENTER))
            minimumWidth = viewSize
            minimumHeight = viewSize
        }

        /** Cut from the same sky as the cloud, down to the dark glyph it puts on that surface. */
        override fun sideButtonBackground(): GradientDrawable = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            AudioReactiveCloudOrbView.SURFACE_GRADIENT,
        ).apply { shape = GradientDrawable.OVAL }

        override val sideButtonForeground: Int = CLOUD_GLYPH_COLOR

        override fun applyState(state: DictateController.UiState) {
            when (state) {
                is DictateController.UiState.Recording -> {
                    cloud.setPaused(state.paused)
                    cloud.setLevel(0f) // the shared level ticker takes over immediately after this state update
                    cloud.setMode(AudioReactiveCloudOrbView.Mode.LISTENING)
                    icon.visibility = View.INVISIBLE // the growing, turbulent cloud alone signals recording
                }
                is DictateController.UiState.Transcribing if state.waitingForConnection -> {
                    cloud.setPaused(false)
                    cloud.setMode(AudioReactiveCloudOrbView.Mode.IDLE)
                    showGlyph(R.drawable.ic_dictate_overlay_cloud_off, idleInset, CLOUD_GLYPH_COLOR, 0.9f)
                }
                is DictateController.UiState.Transcribing,
                is DictateController.UiState.Rewording -> {
                    cloud.setPaused(false)
                    cloud.setMode(AudioReactiveCloudOrbView.Mode.THINKING)
                    icon.visibility = View.INVISIBLE // the cloud draws its own activity spinner
                }
                else -> showIdle()
            }
        }

        override fun showFlash(kind: FlashKind) {
            // Keep the cloud alive and tint the whole field, so the terminal feedback stays part of the
            // same design instead of swapping in a detached colored circle.
            cloud.setPaused(false)
            when (kind) {
                FlashKind.ERROR -> {
                    cloud.setMode(AudioReactiveCloudOrbView.Mode.ERROR)
                    showGlyph(R.drawable.ic_dictate_overlay_error, idleInset, Color.WHITE, 0.95f)
                }
                FlashKind.SUCCESS -> {
                    cloud.setMode(AudioReactiveCloudOrbView.Mode.SUCCESS)
                    showGlyph(R.drawable.ic_dictate_overlay_check, idleInset, Color.WHITE, 0.95f)
                }
            }
        }

        override fun onRecordingTick(level: Float, elapsedMs: Long) {
            cloud.setLevel(level)
        }

        override fun destroy() {
            cloud.stop()
        }

        // Idle: the cloud itself is the button, with a mic hint so it reads as "tap to dictate".
        private fun showIdle() {
            cloud.setPaused(false)
            cloud.setMode(AudioReactiveCloudOrbView.Mode.IDLE)
            showGlyph(R.drawable.ic_dictate_overlay_mic, idleInset, CLOUD_GLYPH_COLOR, 0.9f)
        }

        private fun showGlyph(resId: Int, inset: Int, tint: Int, alpha: Float) {
            icon.visibility = View.VISIBLE
            icon.setImageResource(resId)
            icon.setPadding(inset, inset, inset, inset)
            icon.imageTintList = ColorStateList.valueOf(tint)
            icon.alpha = alpha
        }
    }

    // --- Lattice skin (design 6) -----------------------------------------------------------------

    /**
     * A dot orb (#253): a constellation wiring itself while it waits and the same one racing, red and
     * riding the voice, while recording — then a wave rolling through it while the transcript comes back,
     * and a sphere twisting itself apart and back together while that text is reworded.
     *
     * It carries no mic or stop glyph at all: every state already has its own unmistakable motion, and a
     * badge on top only fought the dots for the middle of the button. Only the terminal error/success marks
     * remain, because those say something the motion does not.
     */
    private inner class LatticeSkin(context: Context) : BubbleSkin {
        private val viewSize = sdp(64)
        private val coreSize = sdp(48)
        private val iconInset = (viewSize - sdp(22)) / 2

        override val visualInset: Int = (viewSize - coreSize) / 2

        private val sphere = DictateLatticeSphereView(context, sizeScale = sizeScale)
            .apply { bodyDiameter = coreSize.toFloat() }
        private val icon = ImageView(context).apply {
            setPadding(iconInset, iconInset, iconInset, iconInset)
            imageTintList = ColorStateList.valueOf(Color.WHITE)
            alpha = 0f
        }

        override val shapeWidth: Int get() = viewSize
        override val shapeHeight: Int get() = viewSize

        override val root: View = FrameLayout(context).apply {
            addView(sphere, FrameLayout.LayoutParams(viewSize, viewSize))
            addView(icon, FrameLayout.LayoutParams(viewSize, viewSize))
        }

        /**
         * The same tinted dark substrate the dots sit on — opaque here, unlike the orb itself: the sphere
         * can afford to be translucent because it is covered in dots, while a lone glyph on a see-through
         * disc would lose its contrast over a light app.
         */
        override fun sideButtonBackground(): GradientDrawable = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(ColorUtils.blendARGB(accentColor, Color.BLACK, 0.58f))
        }

        override fun applyState(state: DictateController.UiState) {
            icon.alpha = 0f
            when (state) {
                is DictateController.UiState.Recording -> {
                    sphere.setPaused(state.paused)
                    // The same constellation as at rest, turned red and run at the tempo the library
                    // actually ships it at — six times the idle one. Because the mode does not change, the
                    // motion carries straight on from wherever it was instead of restarting.
                    sphere.setMode(
                        DictateLatticeSphereView.Mode.WEB,
                        color(R.color.dictate_overlay_recording),
                        speedScale = RECORDING_SPEED_UP,
                    )
                }
                is DictateController.UiState.Transcribing if state.waitingForConnection -> {
                    sphere.setPaused(false)
                    sphere.setMode(DictateLatticeSphereView.Mode.WEB, accentColor)
                    showGlyph(R.drawable.ic_dictate_overlay_cloud_off)
                }
                is DictateController.UiState.Transcribing -> {
                    sphere.setPaused(false)
                    sphere.setMode(DictateLatticeSphereView.Mode.WAVE, color(R.color.dictate_overlay_accent))
                }
                is DictateController.UiState.Rewording -> {
                    sphere.setPaused(false)
                    sphere.setMode(DictateLatticeSphereView.Mode.RUBIK, color(R.color.dictate_overlay_rewording))
                }
                else -> {
                    sphere.setPaused(false)
                    sphere.setMode(DictateLatticeSphereView.Mode.WEB, accentColor)
                }
            }
        }

        /**
         * The terminal marks stay on the *idle* motion, only recoloured: a flash is the button on its way
         * back to rest, so putting a different mode on screen for a second read as yet another state.
         */
        override fun showFlash(kind: FlashKind) {
            sphere.setPaused(false)
            when (kind) {
                FlashKind.ERROR -> {
                    showGlyph(R.drawable.ic_dictate_overlay_error)
                    sphere.setMode(DictateLatticeSphereView.Mode.WEB, color(R.color.dictate_overlay_recording))
                }
                FlashKind.SUCCESS -> {
                    showGlyph(R.drawable.ic_dictate_overlay_check)
                    sphere.setMode(DictateLatticeSphereView.Mode.WEB, color(R.color.dictate_overlay_success))
                }
            }
        }

        override fun onRecordingTick(level: Float, elapsedMs: Long) = sphere.pushLevel(level)

        override fun destroy() = sphere.stop()

        private fun showGlyph(resId: Int) {
            icon.alpha = 1f
            icon.setImageResource(resId)
        }
    }

    // --- Voice ring skin (design 7) --------------------------------------------------------------

    /**
     * Threads of light that the voice bends ([DictateVoiceRingView]), in the colours every design uses for its
     * states. The middle of the ring is empty, so the glyph has a place of its own: the mic at rest, the stop while
     * recording. While the text is being made there is none, since the light running around says it.
     */
    private inner class VoiceRingSkin(context: Context) : BubbleSkin {
        private val viewSize = sdp(64)
        private val coreSize = sdp(48)
        private val glyphSize = sdp(16)

        override val visualInset: Int = (viewSize - coreSize) / 2
        override val groundColor: Int = DictateVoiceRingView.groundOf(accentColor)

        private val ring = DictateVoiceRingView(context).apply { bodyRadius = coreSize / 2f }
        private val icon = ImageView(context).apply {
            imageTintList = ColorStateList.valueOf(Color.WHITE)
        }

        override val shapeWidth: Int get() = viewSize
        override val shapeHeight: Int get() = viewSize

        override val root: View = FrameLayout(context).apply {
            addView(ring, FrameLayout.LayoutParams(viewSize, viewSize))
            addView(icon, FrameLayout.LayoutParams(glyphSize, glyphSize, Gravity.CENTER))
        }

        override fun sideButtonBackground(): GradientDrawable = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(groundColor)
        }

        override fun applyState(state: DictateController.UiState) {
            when (state) {
                is DictateController.UiState.Recording -> {
                    ring.setMood(
                        DictateVoiceRingView.Mood.LISTENING, color(R.color.dictate_overlay_recording), state.paused,
                    )
                    showGlyph(R.drawable.ic_dictate_overlay_stop)
                }
                is DictateController.UiState.Transcribing if state.waitingForConnection -> {
                    ring.setMood(DictateVoiceRingView.Mood.IDLE, accentColor)
                    showGlyph(R.drawable.ic_dictate_overlay_cloud_off)
                }
                is DictateController.UiState.Transcribing -> {
                    ring.setMood(DictateVoiceRingView.Mood.WORKING, accentColor)
                    icon.visibility = View.INVISIBLE
                }
                is DictateController.UiState.Rewording -> {
                    ring.setMood(DictateVoiceRingView.Mood.WORKING, color(R.color.dictate_overlay_rewording))
                    icon.visibility = View.INVISIBLE
                }
                else -> {
                    ring.setMood(DictateVoiceRingView.Mood.IDLE, accentColor)
                    showGlyph(R.drawable.ic_dictate_overlay_mic)
                }
            }
        }

        override fun showFlash(kind: FlashKind) {
            when (kind) {
                FlashKind.ERROR -> {
                    ring.setMood(DictateVoiceRingView.Mood.IDLE, color(R.color.dictate_overlay_recording))
                    showGlyph(R.drawable.ic_dictate_overlay_error)
                }
                FlashKind.SUCCESS -> {
                    ring.setMood(DictateVoiceRingView.Mood.IDLE, color(R.color.dictate_overlay_success))
                    showGlyph(R.drawable.ic_dictate_overlay_check)
                }
            }
        }

        override fun onRecordingTick(level: Float, elapsedMs: Long) = ring.pushLevel(level)

        override fun destroy() = ring.stop()

        private fun showGlyph(resId: Int) {
            icon.setImageResource(resId)
            icon.visibility = View.VISIBLE
        }
    }

    companion object {
        /** The round buttons beside the big one (cancel, undo, pause), at the medium size. */
        const val SIDE_BUTTON_DP = 34

        private const val WAVE_BARS = 7
        private const val CLOUD_GLYPH_COLOR = 0xFF343B8F.toInt()

        /** Lattice (#253): recording runs its idle constellation at the tempo the library ships it at. */
        private const val RECORDING_SPEED_UP = 6f
    }
}
