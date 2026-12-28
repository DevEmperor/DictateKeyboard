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

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.patrickgold.florisboard.R
import dev.patrickgold.florisboard.dictate.DiscardMotion
import dev.patrickgold.florisboard.ime.theme.FlorisImeUi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.florisboard.lib.compose.stringRes
import org.florisboard.lib.snygg.ui.SnyggIcon
import org.florisboard.lib.snygg.ui.SnyggIconButton

/** Recording red, shared by everything on the bar that says "this is being recorded" or "this is thrown away". */
internal val RecordingRed = Color(0xFFE53935)

private fun binPart(name: String, path: String): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
        .addPath(addPathNodes(path), fill = SolidColor(Color.Black))
        .build()

/** Material's `Delete`, cut where the lid meets the can. At rest the two together are that very icon. */
private val BinCan = binPart("DictateBinCan", "M6,19c0,1.1 0.9,2 2,2h8c1.1,0 2,-0.9 2,-2V7H6v12z")
private val BinLid = binPart("DictateBinLid", "M19,4h-3.5l-1,-1h-5l-1,1H5v2h14V4z")

/** How far the lid swings open, on its far end: what is thrown comes from the right, as a rule. */
private const val LID_OPEN_DEGREES = -38f

/**
 * The discard button of the recording bar. A bin that takes part (#235): it opens as the held mic comes
 * towards it, swallows what is thrown in and closes over it, and it does the same for the tap that sweeps
 * the running recording in.
 *
 * [slide] is how far the finger has come, 0..1, read while drawing.
 */
@Composable
internal fun RecordingBin(slide: State<Float>, discard: DiscardMotion, onClick: () -> Unit) {
    // On the bar turned around for a mic at the left edge, what is thrown comes from the left.
    val mirrored = LocalLayoutDirection.current == LayoutDirection.Rtl
    // Everything after the finger is gone: the lid from open (1) to shut (0), and the can shaking under it.
    // Made anew with the discard and not set by its effect, which would come one frame of a shut lid late.
    val lid = remember(discard) { Animatable(if (discard == DiscardMotion.THROWN) 1f else 0f) }
    val shake = remember(discard) { Animatable(0f) }
    LaunchedEffect(discard) {
        when (discard) {
            DiscardMotion.NONE -> return@LaunchedEffect
            DiscardMotion.THROWN -> delay(DiscardMotion.FLIGHT_MS)
            DiscardMotion.SWEPT -> {
                lid.animateTo(1f, tween(110))
                delay(DiscardMotion.SWEEP_MS - 110L)
            }
        }
        launch {
            shake.animateTo(
                0f,
                keyframes {
                    durationMillis = DiscardMotion.BIN_CLOSE_MS.toInt()
                    0f at 60
                    -10f at 120
                    8f at 190
                    -4f at 250
                },
            )
        }
        lid.animateTo(0f, tween(110, easing = FastOutLinearInEasing))
    }
    fun near(): Float = if (discard == DiscardMotion.NONE) slide.value else 1f

    SnyggIconButton(
        elementName = FlorisImeUi.SmartbarActionKey.elementName,
        onClick = onClick,
        modifier = Modifier
            .fillMaxHeight()
            .aspectRatio(1f)
            // The mic is thrown by an overlay that can only aim at a position someone measured.
            .onGloballyPositioned { DictateHoldTargets.binBounds = it.boundsInWindow() },
    ) {
        val ink = LocalContentColor.current
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.graphicsLayer {
                val scale = 1f + 0.22f * smooth(near(), 0.1f, 1f)
                scaleX = scale
                scaleY = scale
                rotationZ = shake.value
                transformOrigin = TransformOrigin(0.5f, 0.85f)
            },
        ) {
            val tint = lerp(ink, RecordingRed, smooth(near(), 0.3f, 0.9f))
            SnyggIcon(
                imageVector = BinCan,
                contentDescription = stringRes(R.string.dictate__action_cancel),
                tint = tint,
            )
            SnyggIcon(
                imageVector = BinLid,
                tint = tint,
                modifier = Modifier.graphicsLayer {
                    val open = if (discard == DiscardMotion.NONE) smooth(slide.value, 0.35f, 0.95f) else lid.value
                    rotationZ = (if (mirrored) -LID_OPEN_DEGREES else LID_OPEN_DEGREES) * open
                    transformOrigin = TransformOrigin((if (mirrored) 18.5f else 5.5f) / 24f, 6f / 24f)
                },
            )
        }
    }
}
