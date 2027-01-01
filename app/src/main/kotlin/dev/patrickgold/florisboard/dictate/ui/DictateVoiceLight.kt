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
import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.os.Build
import android.view.RoundedCorner
import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.patrickgold.florisboard.app.FlorisPreferenceStore
import dev.patrickgold.florisboard.dictate.DictateController
import dev.patrickgold.florisboard.dictate.DictateRecordingAnimation
import dev.patrickgold.florisboard.ime.window.LocalWindowController
import dev.patrickgold.jetpref.datastore.model.collectAsState
import kotlinx.coroutines.delay
import org.florisboard.lib.snygg.SnyggSinglePropertySet
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin
import androidx.compose.runtime.collectAsState as collectFlowAsState

/** The crest in a loud voice, and the haze above it. Each at most this share of a keyboard that is not very high. */
private val CrestHeight = 74.dp
private const val CrestShare = 0.27f
private val HazeHeight = 176.dp
private const val HazeShare = 0.60f

/** What is left of both in silence: a seam along the edge, by which one sees that the microphone is open. */
private val CrestAtRest = 2.5.dp
private val HazeAtRest = 20.dp

private const val TextureWidth = 64
private const val TextureHeight = 160
private const val MeshColumns = 36
private const val MeshRowsAbove = 5
private const val MeshRowsBelow = 3

/** The light that runs around: how long it is, as a share of the way, how far it shines in, and its bright seam. */
private const val BeamLength = 0.24f
private val BeamReach = 20.dp
private val BeamSeam = 2.2.dp

/** While only silence is to be seen, this much time passes between two pictures. */
private const val QuietFrameMs = 42L

/**
 * The recording indicator GLOW: a light at the bottom edge of the keyboard that rises with the voice, and that
 * sinks back when the recording ends and runs around the keyboard until the text is there.
 *
 * It lies over the keys, since there is next to no room between them, but it is mixed in so that it looks as if it
 * stood behind the letters. On a dark keyboard it is added to what is there (white writing cannot get brighter),
 * on a light one it may only darken (black writing cannot get darker by it).
 *
 * It has no pointer input, so every touch reaches the keys, and a layer to itself: a new picture of it draws one
 * bent bitmap or a row of small ones and recomposes nothing.
 */
@Composable
internal fun BoxScope.DictateVoiceLight(style: SnyggSinglePropertySet, isFloating: Boolean) {
    val prefs by FlorisPreferenceStore
    val animation by prefs.dictate.recordingAnimation.collectAsState()
    if (animation != DictateRecordingAnimation.GLOW) return

    val state by DictateController.state.collectFlowAsState()
    val gesture by DictateController.pushToTalkVisuals.collectFlowAsState()
    val windowController = LocalWindowController.current
    val isShown by windowController.isWindowShown.collectFlowAsState()
    val mode = when (val now = state) {
        // Thrown away: nothing is listening any more, and the bar is only still there to show it.
        is DictateController.UiState.Recording if gesture.discarding -> LightMode.OFF
        is DictateController.UiState.Recording if now.paused -> LightMode.PAUSED
        is DictateController.UiState.Recording -> LightMode.LISTENING
        is DictateController.UiState.Transcribing, is DictateController.UiState.Rewording -> LightMode.WAITING
        else -> LightMode.OFF
    }

    val light = remember { VoiceLight() }
    var picture by remember { mutableIntStateOf(0) }
    var isOn by remember { mutableStateOf(false) }
    LaunchedEffect(mode, isShown) {
        if (!isShown) {
            light.hold(LightMode.OFF)
            isOn = false
            return@LaunchedEffect
        }
        // Battery saver does not count: it is a dictation's only sign of life, and lasts no longer than one.
        if (!ValueAnimator.areAnimatorsEnabled()) {
            light.hold(mode)
            isOn = mode != LightMode.OFF
            picture++
            return@LaunchedEffect
        }
        if (mode != LightMode.OFF) isOn = true
        var last = 0L
        while (mode != LightMode.OFF || !light.isOut) {
            withFrameNanos { now ->
                val dt = if (last == 0L) 0f else ((now - last) / 1_000_000_000f).coerceAtMost(0.1f)
                last = now
                light.step(dt, mode, DictateController.audioLevel.value)
                picture++
            }
            if (light.isQuiet) delay(QuietFrameMs)
        }
        isOn = false
    }
    if (!isOn) return

    val accent by prefs.theme.accentColor.collectAsState()
    val ground = style.background(default = Color.DarkGray)
    val shades = remember(accent, ground) { lightShades(accent, ground) }
    val painter = remember(shades) { LightPainter(shades) }
    val shape = style.shape()
    val view = LocalView.current

    Box(
        modifier = Modifier
            .matchParentSize()
            .graphicsLayer {
                this.shape = shape
                clip = true
            }
            .drawWithCache {
                val own = (shape as? CornerBasedShape)?.topStart?.toPx(size, this) ?: 0f
                // The lower corners are the display's, as long as the keyboard stands in them.
                val lower = if (isFloating) own else view.displayCorner()
                val way = BeamWay(size.width, size.height, own, lower, inset = BeamSeam.toPx() / 2f)
                onDrawBehind {
                    picture
                    drawIntoCanvas { canvas ->
                        painter.drawGlow(canvas.nativeCanvas, light, size.width, size.height, this)
                        painter.drawBeam(canvas.nativeCanvas, light, way, this)
                    }
                }
            },
    )
}

/** The radius of the display's lower corners. Only known since Android 12; before, many phones name it in a resource. */
@SuppressLint("DiscouragedApi")
private fun View.displayCorner(): Float {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val insets = rootWindowInsets ?: return 0f
        return listOf(RoundedCorner.POSITION_BOTTOM_LEFT, RoundedCorner.POSITION_BOTTOM_RIGHT)
            .maxOf { insets.getRoundedCorner(it)?.radius ?: 0 }.toFloat()
    }
    for (name in listOf("rounded_corner_radius_bottom", "rounded_corner_radius")) {
        val id = resources.getIdentifier(name, "dimen", "android")
        val radius = if (id != 0) runCatching { resources.getDimension(id) }.getOrDefault(0f) else 0f
        if (radius > 0f) return radius
    }
    return 0f
}

/**
 * The way around the keyboard, beginning in the middle of the bottom edge, where the light comes down.
 *
 * It is not run through at an even pace by angle, as a sweep gradient would have it: on something twice as wide as
 * high that is a dash along the long sides and a crawl around the corners.
 */
internal class BeamWay(width: Float, height: Float, upper: Float, lower: Float, inset: Float) {
    private val measure: PathMeasure
    private val spot = FloatArray(2)
    val length: Float

    init {
        val box = RectF(inset, inset, width - inset, height - inset)
        val most = min(box.width(), box.height()) / 2f
        val above = (upper - inset).coerceIn(0f, most)
        val below = (lower - inset).coerceIn(0f, most)
        val path = Path().apply {
            moveTo(box.centerX(), box.bottom)
            lineTo(box.right - below, box.bottom)
            corner(box.right - 2 * below, box.bottom - 2 * below, below, 90f)
            lineTo(box.right, box.top + above)
            corner(box.right - 2 * above, box.top, above, 0f)
            lineTo(box.left + above, box.top)
            corner(box.left, box.top, above, -90f)
            lineTo(box.left, box.bottom - below)
            corner(box.left, box.bottom - 2 * below, below, 180f)
            close()
        }
        measure = PathMeasure(path, false)
        length = measure.length
    }

    private fun Path.corner(left: Float, top: Float, radius: Float, from: Float) {
        if (radius > 0f) arcTo(left, top, left + 2 * radius, top + 2 * radius, from, -90f, false)
    }

    /** Where one is at [share] of the way, which goes on around after 1. Valid until the next call. */
    fun at(share: Float): FloatArray {
        measure.getPosTan(length * share.mod(1f), spot, null)
        return spot
    }
}

/** Draws a [VoiceLight] in one set of [shades]. */
internal class LightPainter(private val shades: LightShades) {
    private val blend = PorterDuffXfermode(if (shades.adds) PorterDuff.Mode.SCREEN else PorterDuff.Mode.DARKEN)
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply {
        xfermode = blend
    }
    private val glow = Bitmap.createBitmap(
        lightTexture(shades, TextureWidth, TextureHeight), TextureWidth, TextureHeight, Bitmap.Config.ARGB_8888,
    )
    private val halo = spot(shades.body, 64)
    private val seam = spot(shades.core, 32)
    private val mesh = FloatArray((MeshColumns + 1) * (MeshRowsAbove + MeshRowsBelow + 1) * 2)
    private val target = RectF()

    /** A round light that fades out along a bell curve. */
    private fun spot(color: Color, size: Int): Bitmap {
        val pixels = IntArray(size * size)
        val middle = (size - 1) / 2f
        for (y in 0 until size) for (x in 0 until size) {
            val dx = (x - middle) / middle
            val dy = (y - middle) / middle
            val left = (1f - (dx * dx + dy * dy)).coerceAtLeast(0f)
            pixels[y * size + x] = color.copy(alpha = left * left).toArgb()
        }
        return Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
    }

    fun drawGlow(canvas: Canvas, light: VoiceLight, width: Float, height: Float, density: Density) = with(density) {
        if (light.glow < VoiceLight.GONE) return
        val crestFull = min(CrestHeight.toPx(), height * CrestShare)
        val hazeFull = min(HazeHeight.toPx(), height * HazeShare)
        // The picture is wider than the keyboard and slides to and fro under it.
        val drift = 0.12f * sin(2f * PI.toFloat() * light.seconds / 11f)
        var i = 0
        for (row in 0..MeshRowsAbove + MeshRowsBelow) {
            for (column in 0..MeshColumns) {
                val x = -0.2f + drift + 1.4f * column / MeshColumns
                val crest = CrestAtRest.toPx() * light.glow + crestFull * crestAt(x, light.seconds, light.voice)
                val haze = HazeAtRest.toPx() + hazeFull * hazeAt(x, light.seconds, light.voice)
                mesh[i++] = x * width
                mesh[i++] = height - if (row <= MeshRowsAbove) {
                    crest + haze * (1f - row.toFloat() / MeshRowsAbove)
                } else {
                    crest * (1f - (row - MeshRowsAbove).toFloat() / MeshRowsBelow)
                }
            }
        }
        paint.alpha = (255 * light.glow * (0.72f + 0.28f * light.voice)).toInt().coerceIn(0, 255)
        canvas.drawBitmapMesh(glow, MeshColumns, MeshRowsAbove + MeshRowsBelow, mesh, 0, null, 0, paint)
    }

    /** Two lights opposite each other, each with a soft head and tail. */
    fun drawBeam(canvas: Canvas, light: VoiceLight, way: BeamWay, density: Density) = with(density) {
        if (light.beam < VoiceLight.GONE) return
        // It comes out of the spot the glow sank into and only then gets its full length.
        val length = BeamLength * (light.travelled / 0.16f).coerceIn(0.08f, 1f)
        for (which in 0..1) {
            // The second one joins once the first has left, and not out of nowhere on top of it.
            val presence = light.beam * if (which == 0) 1f else ((light.travelled - 0.10f) / 0.14f).coerceIn(0f, 1f)
            if (presence < VoiceLight.GONE) continue
            val head = light.travelled + 0.5f * which
            drawRow(canvas, halo, BeamReach.toPx(), BeamReach.toPx() * 0.5f, way, head, length, presence * 0.40f)
            drawRow(canvas, seam, BeamSeam.toPx(), BeamSeam.toPx() * 0.6f, way, head, length * 0.8f, presence * 0.85f)
        }
    }

    private fun drawRow(
        canvas: Canvas, spot: Bitmap, radius: Float, pitch: Float, way: BeamWay, head: Float, length: Float, strength: Float,
    ) {
        val count = (length * way.length / pitch).toInt().coerceIn(1, 220)
        for (n in 0..count) {
            val share = n.toFloat() / count
            val bell = sin(PI.toFloat() * share)
            paint.alpha = (255 * strength * bell * bell).toInt()
            if (paint.alpha == 0) continue
            val (x, y) = way.at(head - length * (share - 0.5f))
            target.set(x - radius, y - radius, x + radius, y + radius)
            canvas.drawBitmap(spot, null, target, paint)
        }
    }
}
