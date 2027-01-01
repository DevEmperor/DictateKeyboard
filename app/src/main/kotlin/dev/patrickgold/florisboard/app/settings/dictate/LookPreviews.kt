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

package dev.patrickgold.florisboard.app.settings.dictate

import android.animation.ValueAnimator
import android.os.SystemClock
import android.view.animation.DecelerateInterpolator
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import dev.patrickgold.florisboard.app.FlorisPreferenceStore
import dev.patrickgold.florisboard.dictate.DictateController
import dev.patrickgold.florisboard.dictate.DictateFloatingButtonDesign
import dev.patrickgold.florisboard.dictate.DictateFloatingButtonSize
import dev.patrickgold.florisboard.dictate.DictateRecordingAnimation
import dev.patrickgold.florisboard.dictate.overlay.BubbleSkin
import dev.patrickgold.florisboard.dictate.overlay.BubbleSkins
import dev.patrickgold.florisboard.dictate.ui.BeamWay
import dev.patrickgold.florisboard.dictate.ui.LightMode
import dev.patrickgold.florisboard.dictate.ui.LightPainter
import dev.patrickgold.florisboard.dictate.ui.PULSE_DURATION_MS
import dev.patrickgold.florisboard.dictate.ui.PULSE_MAX_SCALE
import dev.patrickgold.florisboard.dictate.ui.PULSE_MIN_SCALE
import dev.patrickgold.florisboard.dictate.ui.RecordingRed
import dev.patrickgold.florisboard.dictate.ui.VoiceLight
import dev.patrickgold.florisboard.dictate.ui.lightShades
import dev.patrickgold.jetpref.datastore.model.collectAsState
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.sin

/**
 * How loud somebody is who speaks a sentence, takes a breath and speaks the next one, 0 to 1. Nobody does here:
 * the looks in the settings that follow the voice need one to follow.
 */
internal fun sampleVoice(seconds: Float): Float {
    val within = seconds.mod(SENTENCE_SECONDS + BREATH_SECONDS)
    if (within >= SENTENCE_SECONDS) return 0f
    val syllables = abs(sin(seconds * 7.1f)) * (0.72f + 0.28f * sin(seconds * 2.3f + 0.7f))
    // The first syllable and the last one are spoken, too, and not cut into.
    val edge = (minOf(within, SENTENCE_SECONDS - within) / 0.25f).coerceIn(0f, 1f)
    return ((0.18f + 0.82f * syllables) * edge).coerceIn(0f, 1f)
}

private const val SENTENCE_SECONDS = 3.2f
private const val BREATH_SECONDS = 0.9f

// --- The floating button ----------------------------------------------------------------------------

private const val IDLE_MS = 1_300L
private const val RECORDING_MS = 5_000L
private const val WORKING_MS = 2_200L
private const val TICK_MS = 50L

/**
 * The floating button in [design], going through a dictation over and over. It is the very view the button is
 * made of ([BubbleSkins]), in the user's colour, so what is chosen here is what one gets.
 */
@Composable
internal fun ButtonDesignPreview(design: DictateFloatingButtonDesign) {
    val prefs by FlorisPreferenceStore
    val context = LocalContext.current
    val accent by prefs.dictate.floatingButtonColor.collectAsState()
    val skin = remember(design, accent) {
        BubbleSkins(context, accent.toArgb(), DictateFloatingButtonSize.MEDIUM.scale).create(design)
            .apply { onAnchorSideChanged(onRight = false) }
    }
    DisposableEffect(skin) { onDispose { skin.destroy() } }
    LaunchedEffect(skin) {
        skin.show(DictateController.UiState.Idle)
        if (!ValueAnimator.areAnimatorsEnabled()) return@LaunchedEffect
        while (true) {
            delay(IDLE_MS)
            skin.show(DictateController.UiState.Recording(startedAtMs = SystemClock.elapsedRealtime()))
            var elapsed = 0L
            while (elapsed < RECORDING_MS) {
                skin.onRecordingTick(sampleVoice(elapsed / 1000f), elapsed)
                delay(TICK_MS)
                elapsed += TICK_MS
            }
            skin.show(DictateController.UiState.Transcribing(startedAtMs = SystemClock.elapsedRealtime()))
            delay(WORKING_MS)
            skin.show(DictateController.UiState.Idle)
        }
    }
    key(skin) {
        // As large as it wants to be: the pill brings room for both of the sides it can open to.
        AndroidView(factory = { skin.root }, modifier = Modifier.wrapContentSize(unbounded = true))
    }
}

/** Puts [state] on, and keeps the shape in the middle of the tile: the pill grows to one side. */
private fun BubbleSkin.show(state: DictateController.UiState) {
    applyState(state)
    root.animate()
        .translationX(-(shapeWidth - shapeHeight) / 2f)
        .setDuration(240)
        .setInterpolator(DecelerateInterpolator())
        .start()
}

// --- The recording indicator ------------------------------------------------------------------------

private const val LISTENING_SECONDS = 5.0f
private const val WAITING_SECONDS = 3.2f

/** The one moment that is shown where nothing may move. */
private const val STILL_SECONDS = 1.7f

/** How small the keyboard of the preview is, which everything that is measured in dp has to follow. */
private const val PREVIEW_SCALE = 0.42f

/** A small keyboard in the middle of a dictation, with [animation] telling that it is recording. */
@Composable
internal fun RecordingIndicatorPreview(animation: DictateRecordingAnimation) {
    val prefs by FlorisPreferenceStore
    val accent by prefs.theme.accentColor.collectAsState()
    val colors = MaterialTheme.colorScheme
    // The two that lie furthest apart, or the keys are not to be seen in a tile.
    val isDark = colors.surface.luminance() < 0.5f
    val ground = if (isDark) colors.surfaceContainerLowest else colors.surfaceDim
    val keyColor = if (isDark) colors.surfaceContainerHighest else colors.surfaceContainerLowest
    val ink = colors.onSurface
    val light = remember { VoiceLight() }
    val painter = remember(accent, ground) { LightPainter(lightShades(accent, ground)) }
    val text = rememberTextMeasurer()
    var seconds by remember { mutableFloatStateOf(STILL_SECONDS) }
    LaunchedEffect(animation) {
        if (!ValueAnimator.areAnimatorsEnabled()) {
            light.hold(LightMode.LISTENING)
            return@LaunchedEffect
        }
        val start = withFrameNanos { it }
        var last = start
        while (true) {
            withFrameNanos { now ->
                val at = (now - start) / 1_000_000_000f
                light.step(((now - last) / 1_000_000_000f).coerceAtMost(0.1f), lightAt(at), sampleVoice(recorded(at)))
                last = now
                seconds = at
            }
        }
    }
    Canvas(modifier = Modifier.fillMaxSize().padding(10.dp).clip(RoundedCornerShape(10.dp))) {
        drawRect(ground)
        val bar = size.height * 0.24f
        drawKeys(keyColor, top = bar)
        val isWaiting = animation == DictateRecordingAnimation.GLOW && lightAt(seconds) == LightMode.WAITING
        val clock = text.measure(
            text = if (isWaiting) "…" else "0:0${recorded(seconds).toInt()}",
            style = TextStyle(color = ink, fontSize = 9.sp, fontWeight = FontWeight.Medium),
        )
        val voice = sampleVoice(recorded(seconds))
        val dot = 2.6.dp.toPx()
        val gap = 4.dp.toPx()
        val withDot = animation != DictateRecordingAnimation.GLOW
        val needed = clock.size.width + if (withDot) 2 * dot + gap else 0f
        val atStart = animation == DictateRecordingAnimation.WAVE
        var x = if (atStart) 8.dp.toPx() else (size.width - needed) / 2f
        if (withDot) {
            val scale = when (animation) {
                DictateRecordingAnimation.PULSE -> pulseAt(seconds)
                DictateRecordingAnimation.LEVEL -> 0.85f + 0.5f * voice
                else -> 1f
            }
            val alpha = if (animation == DictateRecordingAnimation.LEVEL) 0.55f + 0.45f * voice else 1f
            drawCircle(RecordingRed, radius = dot * scale, center = Offset(x + dot, bar / 2f), alpha = alpha)
            x += 2 * dot + gap
        }
        drawText(clock, topLeft = Offset(x, (bar - clock.size.height) / 2f))
        x += clock.size.width + 2 * gap
        if (atStart) drawWave(ink, from = x, to = size.width - 8.dp.toPx(), height = bar * 0.62f, middle = bar / 2f, seconds)
        if (animation == DictateRecordingAnimation.GLOW) {
            val small = Density(density * PREVIEW_SCALE, fontScale)
            val corner = 10.dp.toPx()
            drawIntoCanvas { canvas ->
                painter.drawGlow(canvas.nativeCanvas, light, size.width, size.height, small)
                painter.drawBeam(canvas.nativeCanvas, light, BeamWay(size.width, size.height, corner, corner, 1f), small)
            }
        }
    }
}

/** How much of the preview's recording is over at [seconds], counted anew every time round. */
private fun recorded(seconds: Float): Float = seconds.mod(LISTENING_SECONDS + WAITING_SECONDS)

private fun lightAt(seconds: Float): LightMode =
    if (recorded(seconds) < LISTENING_SECONDS) LightMode.LISTENING else LightMode.WAITING

/** The beat of the dot, as the recording bar has it. */
private fun pulseAt(seconds: Float): Float {
    val beat = (seconds * 1000f / PULSE_DURATION_MS).mod(2f)
    val share = FastOutSlowInEasing.transform(if (beat < 1f) beat else 2f - beat)
    return PULSE_MIN_SCALE + (PULSE_MAX_SCALE - PULSE_MIN_SCALE) * share
}

private fun DrawScope.drawKeys(color: Color, top: Float) {
    val rows = listOf(10, 9, 7, 0) // 0 is the one with the space bar
    val gap = 2.dp.toPx()
    val side = 3.dp.toPx()
    val height = (size.height - top - side - gap * rows.size) / rows.size
    val width = (size.width - 2 * side - 9 * gap) / 10f
    val corner = CornerRadius(2.dp.toPx())
    rows.forEachIndexed { index, keys ->
        val y = top + index * (height + gap)
        if (keys == 0) {
            // The space bar between one wide key on either side.
            val space = 6 * width + 5 * gap
            val beside = (size.width - 2 * side - space - 2 * gap) / 2f
            drawRoundRect(color, Offset(side, y), Size(beside, height), corner)
            drawRoundRect(color, Offset(side + beside + gap, y), Size(space, height), corner)
            drawRoundRect(color, Offset(side + beside + space + 2 * gap, y), Size(beside, height), corner)
        } else {
            val start = (size.width - keys * width - (keys - 1) * gap) / 2f
            for (n in 0 until keys) drawRoundRect(color, Offset(start + n * (width + gap), y), Size(width, height), corner)
        }
    }
}

/** The last seconds as bars, the newest on the right, as [dev.patrickgold.florisboard.dictate.ui.RecordingWaveform]. */
private fun DrawScope.drawWave(color: Color, from: Float, to: Float, height: Float, middle: Float, seconds: Float) {
    val pitch = 4.dp.toPx()
    val width = 1.8.dp.toPx()
    val count = ((to - from) / pitch).toInt()
    val now = recorded(seconds)
    val step = 0.08f
    // The bars wander, they do not change: each keeps the loudness of the moment it stands for.
    val newest = (now / step).toInt()
    val moved = (now / step - newest) * pitch
    for (n in 0 until count) {
        val at = (newest - n) * step
        val bar = (sampleVoice(at.coerceAtLeast(0f)).takeIf { at > 0f } ?: 0f) * height
        val x = to - moved - n * pitch
        if (x < from) continue
        val long = bar.coerceAtLeast(width)
        drawRoundRect(color, Offset(x - width, middle - long / 2f), Size(width, long), CornerRadius(width / 2f), alpha = 0.85f)
    }
}
