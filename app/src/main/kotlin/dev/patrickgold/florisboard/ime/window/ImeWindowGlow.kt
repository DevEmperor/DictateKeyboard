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

package dev.patrickgold.florisboard.ime.window

import android.animation.ValueAnimator
import android.os.PowerManager
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import dev.patrickgold.florisboard.editorInstance
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.florisboard.lib.snygg.SnyggSinglePropertySet
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * One soft light on the ground of the keyboard. Everything about it is a share of the keyboard's width and
 * height: it is as wide as the keyboard and never reaches its lower rows, whichever shape the keyboard has.
 *
 * @property reachX how far it goes to either side, [reachY] the same up and down
 * @property driftX how far it wanders to either side, [driftY] the same up and down
 * @property seconds how long it takes to come back to where it was
 */
internal data class GlowField(
    val color: Color,
    val x: Float,
    val y: Float,
    val reachX: Float,
    val reachY: Float,
    val driftX: Float,
    val driftY: Float,
    val seconds: Float,
)

/** How bright the lights are on a dark ground and on a light one (Oklab lightness, 0 to 1), the main one first. */
private val LightnessOnDark = floatArrayOf(0.49f, 0.41f)
private val LightnessOnLight = floatArrayOf(0.86f, 0.91f)

/** Beyond this a field looks like a lamp behind the keys instead of like light on them. */
private const val MaxChroma = 0.15f

/** Time between two pictures. A field moves so slowly and is so soft that nobody sees a step at this rate. */
private const val FrameMs = 80L

/** How long the fields go on after the last thing that happened in the text field. */
private const val RestAfterNanos = 30_000_000_000L

/**
 * The lights of a theme's `window { background-glow }`.
 *
 * Most apps leave one flat colour behind the keyboard, and nothing shines through a pane that has nothing
 * behind it. So a translucent theme brings something of its own to look at (issue #378).
 *
 * Both lights have the hue of the one colour the stylesheet names, a brighter and a deeper shade of it, and both
 * stand along the upper edge, where the app ends and the keyboard begins. There were three once, the other two
 * in neighbouring hues and all over the keyboard, and that was a colourful ground instead of glass.
 *
 * Only the hue of [glow] and its strength (the alpha) are used, the brightness comes from [ground]: an accent may
 * be anything from white to nearly black, and the writing on top has to stay readable on all of them. The more
 * of the app a ground lets through, the more the lights stand back, or they would cover again what is meant to
 * be seen.
 */
internal fun glowFields(glow: Color, ground: Color): List<GlowField> {
    val lightness = if (ground.luminance() < 0.5f) LightnessOnDark else LightnessOnLight
    val strength = glow.alpha * (0.4f + 0.4f * ground.alpha)
    return listOf(
        GlowField(
            color = glow.copy(alpha = strength).broughtTo(lightness[0]),
            x = 0.24f, y = -0.02f, reachX = 0.72f, reachY = 0.64f, driftX = 0.18f, driftY = 0.06f, seconds = 23f,
        ),
        GlowField(
            color = glow.copy(alpha = strength * 0.8f).broughtTo(lightness[1]),
            x = 0.86f, y = 0.06f, reachX = 0.56f, reachY = 0.56f, driftX = 0.20f, driftY = 0.08f, seconds = 31f,
        ),
    )
}

/**
 * The same ground once more, faded in from top to bottom, so that the pane is twice as thick below as above.
 *
 * The app shows best along the upper edge, where it goes on behind the keyboard. Further down are the keys, and
 * without a blur everything the app has there stands sharp between the letters; with one, half of it will do. It
 * also softens the line many apps leave behind a keyboard, drawing a little further than its upper edge and then
 * stopping.
 */
private fun depthBrush(ground: Color, isBlurred: Boolean, height: Float): Brush {
    val added = if (isBlurred) ground.alpha / 2f else ground.alpha
    return Brush.verticalGradient(
        // Not straight from nothing to all: the two bends would show as lines across the keyboard.
        colorStops = arrayOf(
            0.00f to ground.copy(alpha = 0f),
            0.12f to ground.copy(alpha = added * 0.14f),
            0.25f to ground.copy(alpha = added * 0.50f),
            0.38f to ground.copy(alpha = added * 0.86f),
            0.50f to ground.copy(alpha = added),
        ),
        startY = 0f,
        endY = height,
    )
}

/**
 * This colour at another [lightness] and no stronger than [maxChroma], keeping its hue and its alpha.
 *
 * Not every hue is as strong at every brightness on a screen. One that is too strong is made paler until it can
 * be shown, because cutting off what does not fit turns it into another hue.
 */
internal fun Color.broughtTo(lightness: Float, maxChroma: Float = MaxChroma): Color {
    val lab = convert(ColorSpaces.Oklab)
    val hue = atan2(lab.blue, lab.green)
    var chroma = min(hypot(lab.green, lab.blue), maxChroma)
    fun strongest() = Color(lightness, chroma * cos(hue), chroma * sin(hue), alpha, ColorSpaces.Oklab)
        .convert(ColorSpaces.ExtendedSrgb)
    while (chroma > 0.001f && !strongest().isOnScreen()) chroma *= 0.96f
    return strongest().convert(ColorSpaces.Srgb)
}

private fun Color.isOnScreen() = min(red, min(green, blue)) >= -0.002f && max(red, max(green, blue)) <= 1.002f

/** Where the middle of the field is after [seconds] of drifting, as shares of width and height. */
internal fun GlowField.positionAt(seconds: Float): Offset {
    val turn = 2f * PI.toFloat() * seconds / this.seconds
    // The two directions keep different time, so the way is a loop that does not look like one.
    return Offset(x + driftX * sin(turn), y + driftY * sin(turn * 2f / 3f))
}

/** Fades out along a bell curve. A gradient that runs straight to nothing shows a rim where it ends. */
private val Falloff = listOf(
    0.00f to 1.00f, 0.15f to 0.93f, 0.30f to 0.75f, 0.45f to 0.52f,
    0.60f to 0.30f, 0.75f to 0.13f, 0.88f to 0.04f, 1.00f to 0.00f,
)

/** A light of radius 1 around the origin, to be stretched to its size where it is drawn. */
private fun GlowField.brush(): Brush = Brush.radialGradient(
    colorStops = Falloff.map { (stop, share) -> stop to color.copy(alpha = color.alpha * share) }.toTypedArray(),
    center = Offset.Zero,
    radius = 1f,
)

/**
 * Lays the light over the ground of the keyboard, below everything that stands on it. The ground also gets thicker
 * towards the bottom, less so while the app behind it [isBlurred], see [depthBrush].
 *
 * It has a layer to itself. A new picture of it only draws these gradients again and leaves the keys as they
 * were recorded; nothing is laid out or recomposed for it.
 */
@Composable
internal fun BoxScope.ImeWindowGlow(style: SnyggSinglePropertySet, isBlurred: Boolean) {
    val glow = style.backgroundGlow()
    val ground = style.background()
    if (!glow.isSpecified || !ground.isSpecified) return

    val fields = remember(glow, ground) { glowFields(glow, ground) }
    val seconds = rememberDriftSeconds()
    val shape = style.shape()

    Box(
        modifier = Modifier
            .matchParentSize()
            .graphicsLayer {
                this.shape = shape
                clip = true
            }
            .drawWithCache {
                val depth = depthBrush(ground, isBlurred, max(1f, size.height))
                val brushes = fields.map { it to it.brush() }
                onDrawBehind {
                    drawRect(depth)
                    for ((field, brush) in brushes) {
                        val position = field.positionAt(seconds.value)
                        val radiusX = max(1f, field.reachX * size.width)
                        val radiusY = max(1f, field.reachY * size.height)
                        withTransform({
                            translate(position.x * size.width, position.y * size.height)
                            scale(radiusX, radiusY, pivot = Offset.Zero)
                        }) {
                            // The whole keyboard in the light's own measure, seen from its middle.
                            drawRect(
                                brush = brush,
                                topLeft = Offset(-position.x * size.width / radiusX, -position.y * size.height / radiusY),
                                size = Size(size.width / radiusX, size.height / radiusY),
                            )
                        }
                    }
                }
            },
    )
}

/**
 * The clock the fields drift by. It only runs while the keyboard is up and somebody is writing, and comes to a
 * halt softly some time after that: a keyboard left open must not keep a phone busy. It stands still when the
 * user has turned animations off, and in battery saver, which leaves the animations of apps alone. Both are
 * looked up whenever the keyboard comes up.
 */
@Composable
private fun rememberDriftSeconds(): State<Float> {
    val context = LocalContext.current
    val windowController = LocalWindowController.current
    val editorInstance by context.editorInstance()
    val isShown by windowController.isWindowShown.collectAsState()
    val seconds = remember { mutableFloatStateOf(0f) }

    LaunchedEffect(isShown) {
        if (!isShown || !ValueAnimator.areAnimatorsEnabled()) return@LaunchedEffect
        if (context.getSystemService(PowerManager::class.java)?.isPowerSaveMode == true) return@LaunchedEffect
        val restAt = MutableStateFlow(0L)
        launch {
            editorInstance.activeContentFlow.collect { restAt.value = System.nanoTime() + RestAfterNanos }
        }
        while (true) {
            restAt.first { it > System.nanoTime() }
            var speed = 0f
            var last = withFrameNanos { it }
            do {
                delay(FrameMs)
                val now = withFrameNanos { it }
                val step = ((now - last) / 1_000_000_000f).coerceAtMost(0.2f)
                last = now
                val goal = if (System.nanoTime() < restAt.value) 1f else 0f
                speed += (goal - speed) * (step / 0.8f)
                seconds.floatValue += step * speed
            } while (goal > 0f || speed > 0.02f)
        }
    }
    return seconds
}
