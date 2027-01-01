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

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.RectF
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.patrickgold.florisboard.dictate.DictateController

/** About the time between two frames of the microphone, which is how often the countdown moves on. */
internal const val STOP_RING_STEP_MS = 100

/**
 * A line along the inside of a button's edge that runs out clockwise from the top. Drawn on the plain canvas, because
 * the floating button has no Compose and the announcement has to look the same wherever the recording is shown.
 */
internal class StopRing {
    private val edge = Path()
    private val rest = Path()
    private val measure = PathMeasure()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    /** [progress] is how much of the line has run out, 0 to 1, and [inset] the gap between it and the edge of [shape]. */
    fun draw(canvas: Canvas, shape: RectF, corner: Float, inset: Float, stroke: Float, color: Int, progress: Float) {
        if (progress <= 0f || progress >= 1f) return
        val in0 = inset + stroke / 2f
        val left = shape.left + in0
        val top = shape.top + in0
        val right = shape.right - in0
        val bottom = shape.bottom - in0
        if (right <= left || bottom <= top) return
        val d = 2 * (corner - in0).coerceIn(0f, minOf(right - left, bottom - top) / 2f)
        edge.rewind()
        edge.moveTo((left + right) / 2f, top)
        edge.arcTo(right - d, top, right, top + d, -90f, 90f, false)
        edge.arcTo(right - d, bottom - d, right, bottom, 0f, 90f, false)
        edge.arcTo(left, bottom - d, left + d, bottom, 90f, 90f, false)
        edge.arcTo(left, top, left + d, top + d, 180f, 90f, false)
        edge.close()
        measure.setPath(edge, false)
        rest.rewind()
        measure.getSegment(measure.length * progress, measure.length, rest, true)
        paint.strokeWidth = stroke
        paint.color = color
        canvas.drawPath(rest, paint)
    }
}

/** Keeps a pause from ending the recording while a menu of it is [open]: choosing takes time, and is done in silence. */
@Composable
internal fun HoldPauseWhile(open: Boolean) {
    DisposableEffect(open) {
        if (open) DictateController.recordingMenuOpen = true
        onDispose { if (open) DictateController.recordingMenuOpen = false }
    }
}

/**
 * Announces on a button of [shape] that a pause is about to end the recording (issue #541). Nothing is drawn, and
 * nothing recomposes, while no stop is in sight.
 */
@Composable
internal fun StopCountdownRing(shape: Shape, color: Color, modifier: Modifier, inset: Dp = 1.5.dp, stroke: Dp = 2.dp) {
    val countdown by DictateController.stopCountdown.collectAsState()
    if (countdown <= 0f) return
    val progress by animateFloatAsState(countdown, tween(STOP_RING_STEP_MS, easing = LinearEasing), label = "stopRing")
    val ring = remember { StopRing() }
    Canvas(modifier) {
        val corner = when (val outline = shape.createOutline(size, layoutDirection, this)) {
            is Outline.Rounded -> outline.roundRect.topLeftCornerRadius.x
            is Outline.Rectangle -> 0f
            is Outline.Generic -> size.minDimension / 2f
        }
        drawIntoCanvas {
            ring.draw(
                canvas = it.nativeCanvas,
                shape = RectF(0f, 0f, size.width, size.height),
                corner = corner,
                inset = inset.toPx(),
                stroke = stroke.toPx(),
                color = color.toArgb(),
                progress = progress,
            )
        }
    }
}
