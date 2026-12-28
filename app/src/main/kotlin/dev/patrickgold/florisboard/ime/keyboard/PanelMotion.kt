/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.ime.keyboard

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlin.coroutines.coroutineContext

private const val PANEL_ENTRANCE_MS = 200
private const val TILE_ENTRANCE_MS = 300

/** The part of [TILE_ENTRANCE_MS] one tile takes; the rest is the head start of the first over the last. */
private const val TILE_SHARE = 0.55f

/** How much of an entrance a single frame may use up, see [rememberEntrance]. */
private const val LONGEST_STEP_MS = 32f

/**
 * Runs from 0 to 1 once, when it first appears.
 *
 * Not an ordinary animation, because that goes by the clock: a panel is put together in the very frames its
 * entrance would play in, the emojis take a slow phone several hundred milliseconds of them, and by the
 * next frame the time was up. What one saw was nothing, and then the panel. So a frame that took long counts
 * as a short one here, and the entrance is seen after the work is done.
 */
@Composable
private fun rememberEntrance(durationMs: Int): State<Float> {
    val progress = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        val scale = coroutineContext[MotionDurationScale]?.scaleFactor ?: 1f
        val duration = durationMs * scale
        var played = 0f
        var last = withFrameNanos { it }
        while (played < duration) {
            val now = withFrameNanos { it }
            played += ((now - last) / 1_000_000f).coerceIn(0f, LONGEST_STEP_MS)
            last = now
            progress.floatValue = (played / duration).coerceAtMost(1f)
        }
        progress.floatValue = 1f
    }
    return progress
}

/**
 * Whether the panel this stands in has come to rest. For what a panel does not need to be seen, but would
 * stand still for on its way up if it were done right away.
 */
val LocalPanelArrived = staticCompositionLocalOf<State<Boolean>> { mutableStateOf(true) }

/**
 * A panel comes up over the keys it replaces instead of being there from one frame to the next. Only the
 * way in: back at the letters somebody wants to type, and a keyboard that takes its time about appearing
 * is slow, however nicely it does it.
 *
 * One layer over the whole panel, moved while drawing, so nothing is laid out or recomposed for it. It is
 * never quite invisible, so that a first frame that stands for long is not an empty keyboard.
 */
@Composable
fun PanelEntrance(content: @Composable () -> Unit) {
    val entrance = rememberEntrance(PANEL_ENTRANCE_MS)
    val arrived = remember(entrance) { derivedStateOf { entrance.value >= 1f } }
    CompositionLocalProvider(LocalPanelArrived provides arrived) {
        Box(
            modifier = Modifier.graphicsLayer {
                val shown = LinearOutSlowInEasing.transform(entrance.value)
                alpha = 0.35f + 0.65f * shown
                translationY = (1f - shown) * 32.dp.toPx()
            },
        ) {
            content()
        }
    }
}

/** The clock of a grid whose tiles come in one after the other, for [tileEntrance]. */
@Composable
fun rememberTileEntrance(): State<Float> = rememberEntrance(TILE_ENTRANCE_MS)

/** [turn] is when this tile's turn comes, from 0 for the first to 1 for the last. */
fun Modifier.tileEntrance(entrance: State<Float>, turn: Float): Modifier = graphicsLayer {
    val start = (1f - TILE_SHARE) * turn.coerceIn(0f, 1f)
    val shown = FastOutSlowInEasing.transform(((entrance.value - start) / TILE_SHARE).coerceIn(0f, 1f))
    // Faint before its turn rather than absent, for the same reason as [PanelEntrance].
    alpha = 0.25f + 0.75f * shown
    scaleX = 0.7f + 0.3f * shown
    scaleY = scaleX
}
