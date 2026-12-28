/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.dictate.ui

import android.animation.ValueAnimator
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState as collectFlowAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import dev.patrickgold.florisboard.app.FlorisPreferenceStore
import dev.patrickgold.florisboard.dictate.DictateController
import dev.patrickgold.florisboard.dictate.DictateRecordingAnimation
import dev.patrickgold.florisboard.dictate.DiscardMotion
import dev.patrickgold.florisboard.dictate.PushToTalkPhase
import dev.patrickgold.florisboard.dictate.PushToTalkVisuals
import dev.patrickgold.florisboard.ime.text.key.KeyCode
import dev.patrickgold.florisboard.ime.theme.FlorisImeUi
import dev.patrickgold.jetpref.datastore.model.collectAsState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.florisboard.lib.compose.onAccent
import org.florisboard.lib.snygg.ui.rememberSnyggThemeQuery
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/** How far the finger must slide towards the bin to discard; the mic travels along with it (#235). */
internal val HoldCancelTravel = 105.dp

/** How far the finger must slide up to latch a held recording (#235). */
internal val HoldLockTravel = 70.dp

private val BubbleRadius = 46.dp
private val BubbleGlyph = 36.dp

/** Where the lock waits above the mic. It gives way upwards when the mic comes, see [lockPillRect]. */
private val LockPillWidth = 40.dp
private val LockPillTop = 128.dp
private val LockPillBottom = 60.dp

/** Peak of the throw above the straight line to the bin. */
private val ThrowHeight = 64.dp

/** Fast off the mark and then settling, without going past the end: an overshoot read as a second press. */
private val GrowEasing = CubicBezierEasing(0.12f, 0.75f, 0.25f, 1f)

/** What the swollen mic is doing. One step up from [PushToTalkVisuals]: only what changes the drawing. */
private enum class Stage { HOME, PRESSED, HELD, LOCKED, THROWN }

private val PushToTalkVisuals.stage: Stage
    get() = when {
        discard == DiscardMotion.THROWN -> Stage.THROWN
        phase == PushToTalkPhase.PRESSED -> Stage.PRESSED
        phase == PushToTalkPhase.HOLDING -> Stage.HELD
        phase == PushToTalkPhase.LOCKED -> Stage.LOCKED
        else -> Stage.HOME
    }

/** Everything that moves, read by the canvas while it draws, so no frame of this costs a recomposition. */
private class HoldBubble {
    var onScreen by mutableStateOf(false)
    var stage by mutableStateOf(Stage.HOME)

    /** The key it grows out of. Frozen for the press, since the bar may move the key meanwhile. */
    var from by mutableStateOf(Rect.Zero)

    /** From the size of the key (0) to the full bubble (1). */
    val swell = Animatable(0f)

    /** The lock target, from hidden (0) to in place (1). */
    val lock = Animatable(0f)

    /** The way back into the key, or into the bin. */
    val trip = Animatable(0f)

    /** Which way the bin is: -1 to the left, 1 to the right. */
    var toBin by mutableFloatStateOf(-1f)
    var slide by mutableFloatStateOf(0f)
    var lift by mutableFloatStateOf(0f)

    /** How far [slide] and [lift] are still from the finger after a jump, see [followFinger]. */
    private var slideGap = 0f
    private var liftGap = 0f

    var level by mutableFloatStateOf(0f)
    var seconds by mutableFloatStateOf(0f)

    suspend fun enter(next: Stage) {
        val before = stage
        when (next) {
            Stage.PRESSED -> {
                from = DictateHoldTargets.micBounds ?: return
                toBin = if (DictateHoldTouch.binToTheRight) 1f else -1f
                swell.snapTo(0f)
                lock.snapTo(0f)
                trip.snapTo(0f)
                slide = 0f
                lift = 0f
                slideGap = 0f
                liftGap = 0f
                level = 0f
                stage = next
                onScreen = true
                DictateHoldTargets.micKeyAlpha = 0f
                followFinger { swell.animateTo(1f, tween(170, easing = GrowEasing)) }
            }
            Stage.HELD -> {
                if (!onScreen) return
                stage = next
                followFinger {
                    launch { swell.animateTo(1f, tween(80)) }
                    lock.animateTo(1f, tween(170, easing = GrowEasing))
                }
            }
            Stage.LOCKED -> leave(next, durationMs = 300)
            Stage.THROWN -> leave(next, durationMs = DiscardMotion.FLIGHT_MS.toInt())
            Stage.HOME -> when {
                !onScreen -> stage = next
                // The recording was stopped while the lock was still falling into the key.
                before == Stage.LOCKED || before == Stage.THROWN -> finish()
                else -> leave(next, durationMs = 170)
            }
        }
    }

    private suspend fun leave(next: Stage, durationMs: Int) {
        if (!onScreen) return
        trip.snapTo(0f)
        stage = next
        trip.animateTo(1f, tween(durationMs, easing = LinearEasing))
        finish()
    }

    private fun finish() {
        onScreen = false
        stage = Stage.HOME
        DictateHoldTargets.micKeyAlpha = 1f
    }

    /**
     * Keeps the bubble under the finger and in time with the voice while [grow] runs. It is where the finger
     * is, in the same frame: easing its way there left it a finger's width behind a quick one. Only when the
     * slide commits to a direction, or gives it up again, does what the finger did the other way go at once,
     * and that jump is eased over a few frames. Both stop at the release, where the controller resets its own
     * values: the way home starts from where the bubble was last seen.
     */
    private suspend fun followFinger(grow: suspend CoroutineScope.() -> Unit) = coroutineScope {
        launch { grow() }
        val animate = ValueAnimator.areAnimatorsEnabled()
        var last = 0L
        var axisChanges = DictateHoldTouch.axisChanges
        while (true) {
            withFrameNanos { now ->
                val dt = if (last == 0L) 0f else ((now - last) / 1_000_000_000f).coerceAtMost(0.05f)
                last = now
                if (!DictateController.pushToTalkPhase.value.fingerDown) return@withFrameNanos
                val slideNow = DictateController.cancelSlideProgress.value
                val liftNow = DictateController.lockSlideProgress.value
                if (axisChanges != DictateHoldTouch.axisChanges) {
                    axisChanges = DictateHoldTouch.axisChanges
                    slideGap = slide - slideNow
                    liftGap = lift - liftNow
                }
                val left = if (animate) exp(-dt / 0.04f) else 0f
                slideGap *= left
                liftGap *= left
                slide = slideNow + slideGap
                lift = liftNow + liftGap
                if (animate) {
                    level += (DictateController.audioLevel.value - level) * (1f - exp(-dt / 0.07f))
                    seconds += dt
                }
            }
        }
    }
}

/** What the canvas needs from the theme, resolved once per composition. */
private class HoldColors(
    val key: Color,
    val onKey: Color,
    val pill: Color,
    val onPill: Color,
)

/**
 * The mic while it is held for push-to-talk (#235), the lock above it and its flight into the bin.
 *
 * One canvas over the whole keyboard window rather than popups, which is what this used to be. A popup is
 * a window of its own and takes several frames to appear; during those the key was already hidden and
 * nothing stood in its place, so every hold began with the button vanishing. In the same window the mic
 * takes over from the key within one frame, and it may still be drawn far above the keyboard, because the
 * keyboard's window covers the screen and only its touchable area ends at the keyboard.
 *
 * It has no pointer input of any kind, so every touch goes through to the keyboard below. And the key
 * itself is never scaled: Compose maps finger positions through a node's transform, and a growing key
 * moved the reported finger by just what counts as a slide.
 */
@Composable
fun DictateHoldOverlay(modifier: Modifier = Modifier) {
    val bubble = remember { HoldBubble() }
    LaunchedEffect(bubble) {
        DictateController.pushToTalkVisuals
            .map { it.stage }
            .distinctUntilChanged()
            .collectLatest { bubble.enter(it) }
    }
    if (bubble.onScreen) HoldBubbleCanvas(bubble, modifier)
}

@Composable
private fun HoldBubbleCanvas(bubble: HoldBubble, modifier: Modifier) {
    val prefs by FlorisPreferenceStore
    val accent by prefs.theme.accentColor.collectAsState()
    val animation by prefs.dictate.recordingAnimation.collectAsState()
    val keyAttributes = remember { mapOf(FlorisImeUi.Attr.Code to KeyCode.IME_UI_MODE_DICTATE) }
    val keyStyle = rememberSnyggThemeQuery(FlorisImeUi.SmartbarActionKey.elementName, keyAttributes)
    val iconStyle = rememberSnyggThemeQuery("${FlorisImeUi.SmartbarActionKey.elementName}-icon", keyAttributes)
    val keyColors = rememberSnyggThemeQuery(FlorisImeUi.Key.elementName)
    val popupColors = rememberSnyggThemeQuery(FlorisImeUi.KeyPopupBox.elementName)

    // The colours of the very key it grows out of, so the first frame cannot be told from it.
    val keyBackground = keyStyle.background(default = Color.Transparent)
    val keyFill = if (keyBackground.alpha > 0.9f) keyBackground else accent
    val onKeyFill = if (keyBackground.alpha > 0.9f) iconStyle.foreground(default = keyFill.onAccent()) else accent.onAccent()
    // The lock floats over the app, so it needs a ground of its own, and always the theme's own pair of
    // ground and content: white content on whatever a theme calls a popup was a white padlock on white in
    // the contrast, e-ink and sand themes. The borderless and the clear glass themes have no key ground.
    val keyGround = keyColors.background(default = Color.Transparent)
    val pillStyle = if (keyGround.alpha > 0.9f) keyColors else popupColors
    val pillFill = pillStyle.background(default = Color.DarkGray)
    val colors = HoldColors(
        key = keyFill,
        onKey = onKeyFill,
        pill = pillFill,
        onPill = pillStyle.foreground(default = pillFill.onAccent()),
    )
    val iconSize = iconStyle.fontSize(default = TextUnit.Unspecified)
    val restGlyph = with(LocalDensity.current) { (if (iconSize.isSp && iconSize >= 1.sp) iconSize else 20.sp).toPx() }

    val mic = rememberVectorPainter(Icons.Default.Mic)
    // A painter keeps one rendering of its size, so the mic in the air and the one back on the key, both on
    // screen during a throw, need one each: sharing it drew pieces of either into the other.
    val thrownMic = rememberVectorPainter(Icons.Default.Mic)
    val lock =rememberVectorPainter(Icons.Default.Lock)
    val send = rememberVectorPainter(Icons.AutoMirrored.Filled.Send)
    val stop = rememberVectorPainter(Icons.Default.Stop)
    // What the key shows once the bubble is back in it, so the two agree when it takes over again.
    val state by DictateController.state.collectFlowAsState()
    val keyGlyph = when (state) {
        is DictateController.UiState.Recording -> if (DictateController.isRealtimeRecording()) stop else send
        is DictateController.UiState.Transcribing, is DictateController.UiState.Rewording -> stop
        else -> mic
    }

    var windowOffset by remember { mutableStateOf(Offset.Zero) }
    Canvas(modifier.fillMaxSize().onGloballyPositioned { windowOffset = it.positionInWindow() }) {
        translate(-windowOffset.x, -windowOffset.y) {
            when (bubble.stage) {
                Stage.THROWN -> drawThrow(bubble, colors, thrownMic, mic, restGlyph)
                Stage.HOME -> drawHomecoming(bubble, colors, mic, keyGlyph, restGlyph)
                Stage.LOCKED -> drawLocking(bubble, colors, mic, lock, restGlyph)
                else -> {
                    val (center, radius) = heldPose(bubble)
                    drawHalo(bubble, colors, animation, center, radius)
                    drawLockPill(bubble, colors, center.y - radius)
                    drawDisc(center, radius, colors.key)
                    // Red wells up from the middle. Blending the two colours went through a muddy grey.
                    drawCircle(RecordingRed, radius * smooth(bubble.slide, 0.4f, 0.97f), center)
                    drawGlyph(mic, center, lerp(restGlyph, BubbleGlyph.toPx(), bubble.swell.value), colors.onKey)
                }
            }
        }
    }
}

/** Where the held mic is and how big: swollen, and smaller again the closer it gets to either target. */
private fun DrawScope.heldPose(bubble: HoldBubble): Pair<Offset, Float> {
    val rest = bubble.from.minDimension / 2f
    val full = BubbleRadius.toPx() * (1f - 0.3f * bubble.slide) * (1f - 0.3f * bubble.lift)
    val center = bubble.from.center + Offset(
        x = bubble.toBin * bubble.slide * HoldCancelTravel.toPx(),
        y = -bubble.lift * HoldLockTravel.toPx(),
    )
    return center to lerp(rest, full, bubble.swell.value)
}

/** The voice around the mic. Two rings, because one looked like a border that cannot decide how thick it is. */
private fun DrawScope.drawHalo(
    bubble: HoldBubble,
    colors: HoldColors,
    animation: DictateRecordingAnimation,
    center: Offset,
    radius: Float,
) {
    val presence = bubble.swell.value * (1f - bubble.slide)
    if (presence <= 0.01f) return
    // A slow breath, so the mic is alive in silence too and one sees that it is waiting for a voice. It
    // answers the voice whichever indicator the bar has: that choice is about the dot, and only the one for
    // no movement at all speaks about this too.
    val still = animation == DictateRecordingAnimation.STATIC
    val breath = if (still) 0.5f else 0.5f + 0.5f * sin(bubble.seconds * 2f * PI.toFloat() / 1.8f)
    val voice = if (still) 0f else bubble.level
    val outer = radius + (3f + 4f * breath + 22f * voice).dp.toPx() * presence
    val inner = radius + (1.5f + 2f * breath + 11f * voice).dp.toPx() * presence
    drawCircle(colors.key, outer, center, alpha = 0.18f * presence)
    drawCircle(colors.key, inner, center, alpha = 0.26f * presence)
}

private fun DrawScope.drawDisc(center: Offset, radius: Float, color: Color, alpha: Float = 1f) {
    if (radius <= 0f) return
    val spread = radius * 1.16f
    val below = center + Offset(0f, radius * 0.06f)
    drawCircle(
        brush = Brush.radialGradient(
            0.80f to Color.Black.copy(alpha = 0.24f * alpha),
            1f to Color.Transparent,
            center = below,
            radius = spread,
        ),
        radius = spread,
        center = below,
    )
    drawCircle(color, radius, center, alpha = alpha)
}

private fun DrawScope.drawGlyph(painter: Painter, center: Offset, size: Float, tint: Color, alpha: Float = 1f) {
    if (alpha <= 0f || size <= 0f) return
    translate(center.x - size / 2f, center.y - size / 2f) {
        with(painter) { draw(Size(size, size), alpha, ColorFilter.tint(tint)) }
    }
}

/** The key's place, wherever the recording bar has put it by now. */
private fun homeOf(bubble: HoldBubble): Rect = DictateHoldTargets.micBounds ?: bubble.from

/** Let go: the bubble runs back into the key, and its mic turns into what the key shows from now on. */
private fun DrawScope.drawHomecoming(
    bubble: HoldBubble,
    colors: HoldColors,
    mic: Painter,
    keyGlyph: Painter,
    restGlyph: Float,
) {
    val t = FastOutSlowInEasing.transform(bubble.trip.value)
    val (held, heldRadius) = heldPose(bubble)
    val home = homeOf(bubble)
    val center = lerp(held, home.center, t)
    drawDisc(center, lerp(heldRadius, home.minDimension / 2f, t), colors.key)
    val size = lerp(lerp(restGlyph, BubbleGlyph.toPx(), bubble.swell.value), restGlyph, t)
    val turned = smooth(t, 0.25f, 0.8f)
    if (keyGlyph === mic) {
        drawGlyph(mic, center, size, colors.onKey)
    } else {
        drawGlyph(mic, center, size, colors.onKey, alpha = 1f - turned)
        drawGlyph(keyGlyph, center, size, colors.onKey, alpha = turned)
    }
}

/** The lock above the mic: closes its shackle and gathers itself around it as the finger comes up. */
private fun DrawScope.drawLockPill(bubble: HoldBubble, colors: HoldColors, bubbleTop: Float) {
    // Not yet for the little a finger moves sideways on its way up, before it has committed to either.
    val presence = bubble.lock.value * (1f - smooth(bubble.slide, 0.12f, 0.45f))
    if (presence <= 0.01f) return
    val rect = lockPillRect(bubble, bubbleTop).translate(0f, (1f - bubble.lock.value) * 26.dp.toPx())
    val near = smooth(bubble.lift, 0.35f, 1f)
    drawPill(rect, lerp(colors.pill, colors.key, near), presence)
    // Turns over quickly where the ground is half way: blended along with it, black and white met as grey.
    val ink = lerp(colors.onPill, colors.onKey, smooth(near, 0.42f, 0.58f))
    // A slow nod upwards: which way to go, without a word.
    val nod = sin(bubble.seconds * 2f * PI.toFloat() / 1.4f)
    drawPadlock(
        center = Offset(rect.center.x, rect.top + rect.width / 2f),
        size = 20.dp.toPx(),
        color = ink,
        open = 1f - near,
        alpha = presence,
    )
    val arrow = (1f - bubble.lift * 2.2f).coerceIn(0f, 1f) * presence
    if (arrow > 0f) {
        val half = 4.5.dp.toPx()
        val y = rect.bottom - 14.dp.toPx() - nod * 2.dp.toPx()
        val chevron = Path().apply {
            moveTo(rect.center.x - half, y + half / 2f)
            lineTo(rect.center.x, y - half / 2f)
            lineTo(rect.center.x + half, y + half / 2f)
        }
        drawPath(
            chevron, ink, alpha = 0.7f * arrow,
            style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

private fun DrawScope.lockPillRect(bubble: HoldBubble, bubbleTop: Float): Rect {
    val anchor = bubble.from.center
    val width = LockPillWidth.toPx()
    // Clear of the mic by as much as its ring takes up in silence.
    val bottom = minOf(anchor.y - LockPillBottom.toPx(), bubbleTop - 8.dp.toPx())
    val top = minOf(anchor.y - LockPillTop.toPx(), bottom - width)
    return Rect(anchor.x - width / 2f, top, anchor.x + width / 2f, bottom)
}

private fun DrawScope.drawPill(rect: Rect, color: Color, alpha: Float) {
    val corner = CornerRadius(rect.width / 2f)
    // Two soft steps instead of a blur: enough to lift it off a white page and off a white keyboard.
    for ((grow, shade) in listOf(2.5f to 0.06f, 1.2f to 0.10f)) {
        val by = grow.dp.toPx()
        drawRoundRect(
            Color.Black,
            topLeft = Offset(rect.left - by, rect.top - by + 1.dp.toPx()),
            size = Size(rect.width + 2f * by, rect.height + 2f * by),
            cornerRadius = CornerRadius(corner.x + by),
            alpha = shade * alpha,
        )
    }
    drawRoundRect(color, rect.topLeft, rect.size, corner, alpha = alpha)
}

/** Material's padlock in two parts, so that it can close. */
private fun DrawScope.drawPadlock(center: Offset, size: Float, color: Color, open: Float, alpha: Float) {
    val u = size / 24f
    translate(center.x - size / 2f, center.y - size / 2f) {
        val body = Path().apply {
            fillType = PathFillType.EvenOdd
            addRoundRect(RoundRect(4f * u, 9f * u, 20f * u, 22f * u, CornerRadius(2.2f * u)))
            addOval(Rect(Offset(12f * u, 15.5f * u), 1.9f * u))
        }
        val up = open * 3.4f * u
        val shackle = Path().apply {
            // Only the left leg leaves the body, which is what makes it an open lock and not a tall one.
            moveTo(8f * u, 9.4f * u - up)
            lineTo(8f * u, 6.6f * u - up)
            arcTo(Rect(8f * u, 2.6f * u - up, 16f * u, 10.6f * u - up), 180f, 180f, false)
            lineTo(16f * u, 9.4f * u)
        }
        drawPath(shackle, color, alpha = alpha, style = Stroke(2f * u))
        drawPath(body, color, alpha = alpha)
    }
}

/** Latched: the closed lock jumps once and drops into the key, while the mic shrinks back into it. */
private fun DrawScope.drawLocking(
    bubble: HoldBubble,
    colors: HoldColors,
    mic: Painter,
    lock: Painter,
    restGlyph: Float,
) {
    val t = bubble.trip.value
    val (held, heldRadius) = heldPose(bubble)
    val home = homeOf(bubble)
    val rest = home.minDimension / 2f
    val back = smooth(t, 0.1f, 0.9f)
    val center = lerp(held, home.center, back)
    drawDisc(center, lerp(heldRadius, rest, back), colors.key)
    drawGlyph(mic, center, lerp(BubbleGlyph.toPx(), restGlyph, back), colors.onKey, alpha = 1f - smooth(t, 0.3f, 0.6f))

    // Onto the mic below it and not to where the key will be: the two are one circle at once. Falling after
    // it left an empty disc standing in the bar and a second one above it.
    val pill = lockPillRect(bubble, held.y - heldRadius)
    val fall = smooth(t, 0.22f, 0.72f)
    val hop = sin((t / 0.3f).coerceAtMost(1f) * PI.toFloat())
    val lockCenter = lerp(Offset(pill.center.x, pill.top + pill.width / 2f), center, fall)
    val lockRadius = lerp(pill.width / 2f * (1f + 0.22f * hop), rest, fall)
    drawDisc(lockCenter, lockRadius, colors.key)
    drawGlyph(lock, lockCenter, lerp(20.dp.toPx() * (1f + 0.22f * hop), restGlyph, fall), colors.onKey)
}

/**
 * Thrown away: the bubble closes, and the mic that was in it flies on in recording red, turning over, into
 * the open bin. Only the glyph flies. A whole second button in the accent colour beside the one that is
 * coming back into the bar would look like two of them.
 */
private fun DrawScope.drawThrow(
    bubble: HoldBubble,
    colors: HoldColors,
    thrownMic: Painter,
    mic: Painter,
    restGlyph: Float,
) {
    val f = bubble.trip.value
    val (held, heldRadius) = heldPose(bubble)
    val home = homeOf(bubble)

    val back = smooth(f, 0.4f, 0.7f)
    if (back > 0f) {
        drawDisc(home.center, home.minDimension / 2f * (0.6f + 0.4f * back), colors.key, alpha = back)
        drawGlyph(mic, home.center, restGlyph * (0.6f + 0.4f * back), colors.onKey, alpha = back)
    }

    val close = smooth(f, 0f, 0.24f)
    drawDisc(held, heldRadius * (1f - close), RecordingRed, alpha = 1f - 0.4f * close)

    val bin = DictateHoldTargets.binBounds
    val target = bin?.let { Offset(it.center.x, it.center.y + 1.dp.toPx()) } ?: held
    val travelled = 0.35f * f + 0.65f * smooth(f, 0f, 1f)
    val center = Offset(
        x = lerp(held.x, target.x, travelled),
        y = lerp(held.y, target.y, f * f) - 4f * f * (1f - f) * ThrowHeight.toPx(),
    )
    val size = lerp(BubbleGlyph.toPx(), 11.dp.toPx(), smooth(f, 0.1f, 0.95f))
    val tint = lerp(colors.onKey, RecordingRed, smooth(f, 0.04f, 0.2f))
    withTransform({ rotate(bubble.toBin * 330f * travelled, center) }) {
        drawGlyph(thrownMic, center, size, tint, alpha = 1f - smooth(f, 0.93f, 1f))
    }
}

/** 0 before [from], 1 after [to], and a soft S in between. */
internal fun smooth(value: Float, from: Float, to: Float): Float {
    val t = ((value - from) / (to - from)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}
