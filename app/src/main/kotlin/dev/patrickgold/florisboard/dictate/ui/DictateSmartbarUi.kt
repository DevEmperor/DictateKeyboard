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

import android.os.SystemClock
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.AltRoute
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.DataUsage
import androidx.compose.animation.core.Animatable
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.AddCard
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState as collectFlowAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import dev.patrickgold.florisboard.R
import dev.patrickgold.florisboard.app.FlorisPreferenceStore
import dev.patrickgold.florisboard.dictate.DictateController
import dev.patrickgold.florisboard.dictate.DictateLanguages
import dev.patrickgold.florisboard.dictate.DictateRecordingAnimation
import dev.patrickgold.florisboard.dictate.DiscardMotion
import dev.patrickgold.florisboard.dictate.PushToTalkPhase
import dev.patrickgold.florisboard.dictate.provider.DictateApiException
import dev.patrickgold.florisboard.dictate.provider.LocalTranscriptionProvider
import dev.patrickgold.florisboard.ime.theme.FlorisImeUi
import dev.patrickgold.jetpref.datastore.model.collectAsState
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlinx.coroutines.delay
import org.florisboard.lib.compose.onAccent
import org.florisboard.lib.compose.stringRes
import org.florisboard.lib.snygg.ui.OneLineFirstAutoSize
import org.florisboard.lib.snygg.ui.SnyggIcon
import org.florisboard.lib.snygg.ui.SnyggIconButton
import org.florisboard.lib.snygg.ui.SnyggRow
import org.florisboard.lib.snygg.ui.SnyggText
import org.florisboard.lib.snygg.ui.rememberSnyggThemeQuery

private const val BAR_FADE_IN_MS = 160
private const val BAR_FADE_OUT_MS = 90

/** Room the slide-to-cancel hint leaves for the swollen mic, which reaches this far into the bar (#235). */
private val HintClearance = 46.dp

/** How far the hint is pushed along by a finger that goes all the way to the bin (#235). */
private val HintTravel = 48.dp

/** Narrower than this the words of the hint are only a torn-off syllable, so its arrow stands alone. */
private val HintMinWidth = 72.dp

/**
 * How far a message on the bar shrinks on one line before it takes a second one, and how far it shrinks
 * on two before the end is cut off. See [BarMessage].
 */
private const val BAR_MESSAGE_ONE_LINE_RATIO = 0.85f
private const val BAR_MESSAGE_MIN_RATIO = 0.7f

/**
 * Gboard-style in-Smartbar dictation indicator. Rendered in the Smartbar's center area (left of the
 * sticky mic button) while [DictateController] is recording or transcribing, so the keyboard itself
 * stays fully visible instead of being replaced by a separate panel.
 *
 * - Recording: a bin, a red dot + an elapsed `m:ss` timer in the middle, and a pause/resume button. The
 *   sticky mic (rendered by the Smartbar) stops the recording and starts transcribing.
 * - Transcribing: a small voice at work + label, or a retry indicator while a transient failure is retried.
 * - Error: the error message, auto-cleared after a few seconds.
 *
 * [micOnTheLeft] turns the recording bar around for the layouts that put the mic at the left edge. The bin
 * belongs at the far end from it: a held mic is slid there to discard, and to the left of a mic at the left
 * edge there is no way to slide (#235).
 */
@Composable
fun DictateSmartbarUi(
    state: DictateController.UiState,
    modifier: Modifier = Modifier,
    micOnTheLeft: Boolean = false,
) {
    SnyggRow(
        elementName = FlorisImeUi.SmartbarSharedActionsRow.elementName,
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 6.dp),
    ) {
        // From one state to the next in a short fade: recording, transcribing, reworded and back within a
        // second or two were four hard cuts in a row. Keyed on the kind of state, so a new timer value or a
        // pause is no change of scene. The old one goes first; two of them on top of each other are a muddle.
        AnimatedContent(
            targetState = state,
            contentKey = { it::class },
            transitionSpec = {
                fadeIn(tween(BAR_FADE_IN_MS, delayMillis = BAR_FADE_OUT_MS / 2)) togetherWith
                    fadeOut(tween(BAR_FADE_OUT_MS)) using null
            },
            label = "dictateBar",
            modifier = Modifier.fillMaxSize(),
        ) { shown ->
            val arrangement = when {
                shown is DictateController.UiState.Error &&
                    shown.action != DictateController.ErrorAction.NONE -> Arrangement.SpaceBetween
                // The interrupted-recording chip always carries send/dismiss buttons on the right.
                shown is DictateController.UiState.Interrupted -> Arrangement.SpaceBetween
                else -> Arrangement.Center
            }
            val recording = shown is DictateController.UiState.Recording
            CompositionLocalProvider(
                LocalLayoutDirection provides
                    if (micOnTheLeft && recording) LayoutDirection.Rtl else LocalLayoutDirection.current,
            ) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = arrangement,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    when (shown) {
                        is DictateController.UiState.Recording ->
                            RecordingContent(shown, live = state is DictateController.UiState.Recording)
                        is DictateController.UiState.Transcribing -> TranscribingContent(shown)
                        is DictateController.UiState.Rewording -> RewordingContent(shown)
                        is DictateController.UiState.Error -> ErrorContent(shown)
                        is DictateController.UiState.Interrupted -> InterruptedContent(shown)
                        is DictateController.UiState.Promo -> PromoContent(shown.kind, shown.message)
                        else -> {}
                    }
                }
            }
        }
    }
}

/**
 * [value] while [live], and the last live one after that. A bar that is fading out keeps the look it had:
 * the gesture it showed is over by then, and its buttons would come back for the length of the fade.
 */
@Composable
private fun <T> keptWhile(live: Boolean, value: T): T {
    val kept = remember { arrayOf<Any?>(value) }
    if (live) kept[0] = value
    @Suppress("UNCHECKED_CAST")
    return kept[0] as T
}

/**
 * Puts the parts of the recording bar in their places. The clock stands in the middle of the *bar*, not of
 * what the buttons leave over, and that is what a Row cannot do: with one button at one end and two at the
 * other the time stood visibly off centre (Jannis, 2026-12-28).
 *
 * [clockAtStart] is for the waveform, which needs everything between the clock and the controls to itself.
 * [makeRoom] is the held mic: the hint comes out of it and pushes the clock along, into the middle of what
 * is left between it and the bin. [gone] is how much of a tap on the bin has played, 0..1, read while
 * placing; the clock then travels to the bin from wherever it stands.
 */
@Composable
private fun RecordingBarLayout(
    clockAtStart: Boolean,
    makeRoom: Boolean,
    gone: () -> Float,
    bin: @Composable () -> Unit,
    clock: @Composable () -> Unit,
    voice: @Composable () -> Unit,
    hint: @Composable () -> Unit,
    controls: @Composable () -> Unit,
) {
    val pushed = animateFloatAsState(if (makeRoom) 1f else 0f, tween(190), label = "clockPushed")
    // The hint goes at once, the clock comes back in its own time and has to know where from.
    val lastHintWidth = remember { intArrayOf(0) }
    val toBin = if (LocalLayoutDirection.current == LayoutDirection.Rtl) 1f else -1f
    Layout(
        contents = listOf(bin, clock, voice, hint, controls),
        modifier = Modifier.fillMaxSize(),
    ) { (binPart, clockPart, voicePart, hintPart, controlsPart), constraints ->
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val gap = 4.dp.roundToPx()
        val any = Constraints(maxWidth = width, maxHeight = height)
        val binBox = binPart.first().measure(any)
        val controlsBox = controlsPart.firstOrNull()?.measure(any)
        val controlsStart = width - (controlsBox?.width ?: 0)
        val clockBox = clockPart.first().measure(any.copy(maxWidth = (width - binBox.width).coerceAtLeast(0)))
        val hintBox = hintPart.firstOrNull()
            ?.measure(any.copy(maxWidth = (width - binBox.width - clockBox.width - gap).coerceAtLeast(0)))
        if (hintBox != null) lastHintWidth[0] = hintBox.width
        val atStart = binBox.width + gap
        val voiceStart = atStart + clockBox.width
        val voiceBox = voicePart.firstOrNull()?.measure(
            Constraints.fixedWidth((controlsStart - voiceStart).coerceAtLeast(0)).copy(maxHeight = height),
        )
        layout(width, height) {
            fun y(part: Placeable) = (height - part.height) / 2
            val clockX = if (clockAtStart) {
                atStart
            } else {
                val rightmost = (controlsStart - clockBox.width).coerceAtLeast(atStart)
                val middle = ((width - clockBox.width) / 2).coerceIn(atStart, rightmost)
                val beside = (binBox.width + (width - lastHintWidth[0] - binBox.width - clockBox.width) / 2)
                    .coerceIn(atStart, middle.coerceAtLeast(atStart))
                lerp(middle, beside, pushed.value)
            }
            binBox.placeRelative(0, y(binBox))
            voiceBox?.placeRelative(voiceStart, y(voiceBox))
            hintBox?.placeRelative(width - hintBox.width, y(hintBox))
            controlsBox?.placeRelative(controlsStart, y(controlsBox))
            clockBox.placeRelativeWithLayer(clockX, y(clockBox)) {
                val swept = gone()
                translationX = toBin * swept * (clockX + clockBox.width / 2 - binBox.width / 2)
                scaleX = 1f - 0.75f * swept
                scaleY = 1f - 0.75f * swept
                alpha = 1f - swept * swept
            }
        }
    }
}

/**
 * The recording bar: the bin, the red dot and the time, and the controls beside the mic; with the waveform
 * chosen as the indicator, the voice across the middle. With the finger still on the mic the controls make
 * room for the hint, and the voice shows around the mic instead.
 */
@Composable
private fun RecordingContent(state: DictateController.UiState.Recording, live: Boolean) {
    val prefs by FlorisPreferenceStore
    val context = LocalContext.current
    // The indicator mode is needed out here, not just inside the dot: in WAVE (#371) it is a waveform that
    // takes whatever width the buttons leave over.
    val animation by prefs.dictate.recordingAnimation.collectAsState()
    // Long-form segmented dictation (#170): whether the "Next segment" button is active and how many cut
    // segments are transcribing in the background.
    val segmented by DictateController.segmentedRecording.collectFlowAsState()
    val segmentsInFlight by DictateController.segmentsInFlight.collectFlowAsState()
    // A one-shot flash of the Next button (accent tint + a brief grow) on every segment cut, so the user
    // sees a chunk was sent off (#170).
    val flushCount by DictateController.segmentFlushCount.collectFlowAsState()
    val accent by prefs.theme.accentColor.collectAsState()
    val nextFlash = remember { Animatable(0f) }
    LaunchedEffect(flushCount) {
        if (flushCount > 0) {
            nextFlash.snapTo(1f)
            nextFlash.animateTo(0f, tween(550))
        }
    }

    // Push-to-talk (#235): while the finger is still down nothing on this bar can be tapped, so the
    // buttons give way to the slide affordance — a bin that opens as you slide towards it, and the hint
    // in place of the controls the finger cannot reach anyway. The same while a discarded recording is on
    // its way into the bin: the controls returning underneath it broke the illusion.
    val currentPtt by DictateController.pushToTalkVisuals.collectFlowAsState()
    val ptt = keptWhile(live, currentPtt)
    val slide = DictateController.cancelSlideProgress.collectFlowAsState()
    // Which way things go when they go into the bin: it is at the start of the row, whichever end that is.
    val toBin = if (LocalLayoutDirection.current == LayoutDirection.Rtl) 1f else -1f

    // A tap on the bin takes everything that stands on the bar with it: 0 in place, 1 in the bin.
    val sweep = remember { Animatable(0f) }
    LaunchedEffect(ptt.discard) {
        if (ptt.discard == DiscardMotion.SWEPT) {
            sweep.animateTo(1f, tween(DiscardMotion.SWEEP_MS.toInt(), easing = FastOutLinearInEasing))
        } else {
            sweep.snapTo(0f)
        }
    }
    // Thrown away with the mic in the air: the clock has nothing to say any more, and the eye is up there.
    val clockAlpha by animateFloatAsState(
        targetValue = if (ptt.discard == DiscardMotion.THROWN) 0f else 1f,
        animationSpec = tween(220),
        label = "clockAlpha",
    )

    RecordingBarLayout(
        clockAtStart = animation == DictateRecordingAnimation.WAVE,
        makeRoom = ptt.phase == PushToTalkPhase.HOLDING || ptt.discard == DiscardMotion.THROWN,
        gone = { sweep.value },
        // Cancel button (far left) – discards the recording. In long-form it drops only the current (uncut)
        // segment and keeps recording, so you can scrap the last utterance without losing the transcript
        // (#183). While holding it is the discard target, and reaching it drops the recording immediately
        // (see DictateController.onPushToTalkSlide) rather than on release.
        bin = {
            RecordingBin(
                slide = slide,
                discard = ptt.discard,
                onClick = { DictateController.cancelOrDiscardSegment(context, DiscardMotion.SWEPT) },
            )
        },
        // The indicator dot + elapsed timer.
        clock = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.graphicsLayer { alpha = clockAlpha },
            ) {
                var elapsedMs by remember { mutableLongStateOf(state.accumulatedMs) }
                // Frozen once the recording has been thrown away: nothing is being captured any more, so a
                // timer still counting up and a dot still pulsing would show something that is not happening.
                LaunchedEffect(state.startedAtMs, state.accumulatedMs, state.paused, ptt.discarding) {
                    if (state.paused || ptt.discarding) {
                        if (state.paused) elapsedMs = state.accumulatedMs
                    } else {
                        while (true) {
                            elapsedMs = state.accumulatedMs + (SystemClock.elapsedRealtime() - state.startedAtMs)
                            delay(200L)
                        }
                    }
                }
                // Always there, red for "recording". In WAVE mode it stands still: two mic-reactive things on
                // one bar would only compete.
                RecordingAudioDot(paused = state.paused, frozen = ptt.discarding)
                Spacer(modifier = Modifier.width(8.dp))
                // Wide enough for any second of the first ten minutes, so nothing twitches with the digits, and
                // no wider: the empty rest put what one sees of the clock beside the middle.
                SnyggText(text = formatElapsed(elapsedMs), modifier = Modifier.widthIn(min = 28.dp))
                // Segmented mode: how many cut segments are transcribing in the background right now.
                if (segmentsInFlight > 0) {
                    Spacer(modifier = Modifier.width(8.dp))
                    SnyggIcon(imageVector = Icons.Default.Sync, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(2.dp))
                    SnyggText(text = "$segmentsInFlight")
                }
            }
        },
        // The voice (#371). Not under the finger, where the mic itself shows it. It draws nothing at all
        // once the room is down to a stub (see MIN_BARS).
        voice = {
            if (animation == DictateRecordingAnimation.WAVE) {
                val waveAlpha by animateFloatAsState(
                    targetValue = if (ptt.phase.fingerDown || ptt.discard == DiscardMotion.THROWN) 0f else 1f,
                    animationSpec = tween(200),
                    label = "waveAlpha",
                )
                RecordingWaveform(
                    color = LocalContentColor.current,
                    paused = state.paused,
                    // Same distinction the dot makes: a thrown-away recording stops moving but stays at full
                    // strength, because the bar is only still there for the discard animation.
                    frozen = ptt.discarding,
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(0.5f)
                        .padding(start = 12.dp, end = 8.dp)
                        .graphicsLayer {
                            val gone = sweep.value
                            translationX = toBin * gone * size.width * 0.6f
                            scaleX = 1f - 0.85f * gone
                            scaleY = 1f - 0.6f * gone
                            transformOrigin = TransformOrigin(if (toBin < 0f) 0f else 1f, 0.5f)
                            alpha = 0.85f * waveAlpha * (1f - gone * gone)
                        },
                )
            }
        },
        // Only once the press is a hold: on every tap it would be a flash of something to read. It goes at
        // once and not in a fade: after a throw it is out of sight already, and after a lock the controls
        // take its place.
        hint = {
            if (ptt.phase == PushToTalkPhase.HOLDING) PushToTalkAffordance(slide)
        },
        // Language chip + (in long-form mode) the "Next segment" button, otherwise the pause/resume button —
        // left of the sticky mic. Long-form replaces pause with Next: pausing is redundant there (the Next
        // button / auto-split already handle thought-breaks).
        controls = {
            AnimatedVisibility(
                visible = !ptt.barBusy,
                enter = fadeIn(tween(130)),
                exit = if (ptt.discarding) fadeOut(tween(120)) else ExitTransition.None,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Its menu is a list like any other, whichever way round the bar is.
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) { LanguageChip() }
                    if (segmented) {
                        SnyggIconButton(
                            elementName = FlorisImeUi.SmartbarActionKey.elementName,
                            onClick = { DictateController.flushSegment(context) },
                            modifier = Modifier
                                .fillMaxHeight()
                                .aspectRatio(1f)
                                .scale(1f + nextFlash.value * 0.35f),
                        ) {
                            Icon(
                                imageVector = Icons.Default.FastForward,
                                contentDescription = stringRes(R.string.dictate__action_next_segment),
                                tint = lerp(LocalContentColor.current, accent, nextFlash.value),
                            )
                        }
                    } else {
                        PauseButton(paused = state.paused)
                    }
                }
            }
        },
    )
}

/** Pause and resume. The two signs turn into each other, as the answer to the tap. */
@Composable
private fun PauseButton(paused: Boolean) {
    SnyggIconButton(
        elementName = FlorisImeUi.SmartbarActionKey.elementName,
        onClick = { DictateController.togglePause() },
        modifier = Modifier.fillMaxHeight().aspectRatio(1f),
    ) {
        AnimatedContent(
            targetState = paused,
            transitionSpec = {
                (fadeIn(tween(140)) + scaleIn(tween(180), initialScale = 0.4f)) togetherWith
                    (fadeOut(tween(100)) + scaleOut(tween(140), targetScale = 0.4f)) using null
            },
            label = "pauseResume",
        ) { isPaused ->
            SnyggIcon(
                imageVector = if (isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                contentDescription = stringRes(
                    if (isPaused) R.string.dictate__action_resume else R.string.dictate__action_pause,
                ),
            )
        }
    }
}

/**
 * What the bar shows while a finger is holding the mic (#235): the slide-to-cancel hint, with a chevron
 * and the sweeping highlight voice-message UIs use to say "this is a gesture, not a label". It fades out
 * as the finger nears the discard target, so it never competes with the bin for attention. The lock is
 * not here — it is a target above the mic that the finger drags into (see [DictateHoldOverlay]).
 *
 * Everything that moves is read while drawing: the finger and the sweep both change on every frame.
 */
@Composable
private fun PushToTalkAffordance(slide: State<Float>) {
    val ink = LocalContentColor.current
    val toBin = if (LocalLayoutDirection.current == LayoutDirection.Rtl) 1f else -1f
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) { appear.animateTo(1f, tween(140)) }
    val sweep = rememberInfiniteTransition(label = "pttSweep").animateFloat(
        initialValue = 1.4f,
        targetValue = -0.6f,
        animationSpec = infiniteRepeatable(tween(1900, easing = LinearEasing), RepeatMode.Restart),
        label = "pttSweepX",
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            // The swollen mic reaches leftwards out of the key, so the hint is kept clear of it —
            // otherwise the words sit under the bubble and cannot be read at the moment they matter.
            .padding(start = 8.dp, end = HintClearance)
            .graphicsLayer {
                // Comes out of the mic, is pushed along by the finger, and gone before the mic could run over it.
                translationX = toBin * (slide.value * HintTravel.toPx() - (1f - appear.value) * 24.dp.toPx())
                alpha = appear.value * (1f - slide.value * 1.7f).coerceIn(0f, 1f)
                compositingStrategy = CompositingStrategy.Offscreen
            }
            // Swept by a moving highlight rather than animated as a whole — the sweep is what reads as
            // "keep going in this direction".
            .drawWithContent {
                drawContent()
                val at = if (toBin < 0f) sweep.value else 1f - sweep.value
                drawRect(
                    brush = Brush.horizontalGradient(
                        0f to ink.copy(alpha = 0.6f),
                        0.5f to ink,
                        1f to ink.copy(alpha = 0.6f),
                        startX = (at - 0.35f) * size.width,
                        endX = (at + 0.35f) * size.width,
                    ),
                    blendMode = BlendMode.SrcIn,
                )
            },
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
            contentDescription = null,
            tint = ink,
            modifier = Modifier.size(18.dp),
        )
        BoxWithConstraints(modifier = Modifier.weight(1f, fill = false)) {
            // A floating or one-handed keyboard may have room for the arrow only, and the arrow says it too.
            if (maxWidth >= HintMinWidth) {
                BarMessage(
                    text = stringRes(R.string.dictate__push_to_talk_slide_cancel),
                    color = ink,
                    fontSize = 13.sp,
                )
            }
        }
    }
}

/**
 * Small recording indicator for the Smartbar: a red dot that, depending on the user's choice
 * ([DictateRecordingAnimation], issue #238), follows the shared 20 Hz microphone level, pulses at a
 * fixed rate like the pre-rewrite app, or simply sits still, as it also does beside the waveform.
 *
 * While paused the dot is always still and dimmed, whatever the mode: there is nothing to react to.
 */
/** The 4.0 pulse, kept as named constants so the classic layout can beat in time with the dot. */
internal const val PULSE_MIN_SCALE = 0.65f
internal const val PULSE_MAX_SCALE = 1.15f
internal const val PULSE_DURATION_MS = 650

@Composable
private fun RecordingAudioDot(paused: Boolean, frozen: Boolean = false) {
    val prefs by FlorisPreferenceStore
    val animation by prefs.dictate.recordingAnimation.collectAsState()
    // Frozen differs from paused: it stops every motion but keeps the dot at full strength, because the
    // bar is only still on screen for the discard animation and dimming it would be a second change on
    // top of the one being shown.
    val still = paused || frozen
    // Only collected in LEVEL mode, so the other modes don't recompose at 20 Hz for nothing.
    val level = if (animation == DictateRecordingAnimation.LEVEL && !still) {
        DictateController.audioLevel.collectFlowAsState().value
    } else {
        0f
    }
    // The original 4.0 heartbeat, restored: the dot drops well *below* its resting size and swells past
    // it, which reads as a beat. Growing from full size instead only throbs, and that turned out to be
    // the whole difference in feel. Both ends collapse to 1f when nothing should move.
    val pulsing = animation == DictateRecordingAnimation.PULSE && !still
    val pulse by rememberInfiniteTransition(label = "recordingDot").animateFloat(
        initialValue = if (pulsing) PULSE_MIN_SCALE else 1f,
        targetValue = if (pulsing) PULSE_MAX_SCALE else 1f,
        animationSpec = infiniteRepeatable(tween(PULSE_DURATION_MS), RepeatMode.Reverse),
        label = "recordingDotPulse",
    )
    val scale = when {
        still -> 1f
        animation == DictateRecordingAnimation.LEVEL -> 0.85f + 0.5f * level
        else -> pulse // PULSE animates, STATIC stays at 1f because its target never leaves 1f
    }
    val alpha = when {
        paused -> 0.4f
        frozen -> 1f
        animation == DictateRecordingAnimation.LEVEL -> 0.55f + 0.45f * level
        else -> 1f
    }
    Spacer(
        modifier = Modifier
            .size(10.dp)
            .scale(scale)
            .alpha(alpha)
            .clip(CircleShape)
            .background(RecordingRed),
    )
}

/**
 * Compact dictation-language selector shown on the recording bar. Tap cycles through the user's
 * selected languages ([prefs.dictate.inputLanguages]); long-press opens a quick picker of that same
 * subset. Auto-detect is shown as a globe; any other language as its short code (DE, EN, …). The
 * choice only matters at transcription time, so switching mid-recording is fine.
 */
@Composable
private fun LanguageChip() {
    val prefs by FlorisPreferenceStore
    val activeCode by prefs.dictate.activeInputLanguage.collectAsState()
    val selectionRaw by prefs.dictate.inputLanguages.collectAsState()
    val selection = remember(selectionRaw) { DictateLanguages.parseSelection(selectionRaw) }
    val active = remember(activeCode) { DictateLanguages.of(activeCode) }
    var menuOpen by remember { mutableStateOf(false) }
    HoldPauseWhile(menuOpen)

    // Use the same SnyggIconButton as the cancel/pause buttons so the press ripple and footprint
    // are identical; the dropdown is anchored to the wrapping box.
    Box(modifier = Modifier.fillMaxHeight()) {
        SnyggIconButton(
            elementName = FlorisImeUi.SmartbarActionKey.elementName,
            onClick = { DictateController.cycleLanguage() },
            onLongClick = { if (selection.size > 1) menuOpen = true },
            modifier = Modifier.fillMaxHeight().aspectRatio(1f),
        ) {
            // A tap goes on to the next language, and the next one comes up from below like the next day on a
            // tear-off calendar.
            AnimatedContent(
                targetState = active,
                contentKey = { it.code },
                contentAlignment = Alignment.Center,
                transitionSpec = {
                    (fadeIn(tween(160)) + slideInVertically(tween(200)) { it * 2 / 3 }) togetherWith
                        (fadeOut(tween(110)) + slideOutVertically(tween(200)) { -it * 2 / 3 }) using null
                },
                label = "dictationLanguage",
            ) { language ->
                if (language.code == DictateLanguages.DETECT) {
                    SnyggIcon(
                        imageVector = Icons.Default.Language,
                        contentDescription = stringRes(R.string.dictate__language_detect),
                        modifier = Modifier.size(20.dp),
                    )
                } else {
                    SnyggText(text = language.shortCode)
                }
            }
        }
        // Not focusable: a focusable menu takes the focus off the field, and the system answers by hiding
        // the keyboard, menu and all (#284, see ErrorDetailPopup). Its window watches outside touches
        // either way, so a tap beside the menu still closes it.
        DropdownMenu(
            expanded = menuOpen,
            onDismissRequest = { menuOpen = false },
            properties = PopupProperties(focusable = false),
        ) {
            selection.forEach { lang ->
                DropdownMenuItem(
                    text = {
                        Text(
                            if (lang.code == DictateLanguages.DETECT) {
                                stringRes(R.string.dictate__language_detect)
                            } else {
                                lang.displayName()
                            }
                        )
                    },
                    onClick = {
                        DictateController.setLanguage(lang.code)
                        menuOpen = false
                    },
                )
            }
        }
    }
}

@Composable
private fun RowScope.TranscribingContent(state: DictateController.UiState.Transcribing) {
    val retrying = state.attempt > 1
    if (retrying) {
        SnyggIcon(imageVector = Icons.Default.CloudOff, modifier = Modifier.size(18.dp))
    } else {
        VoiceAtWork()
    }
    Spacer(modifier = Modifier.width(10.dp))
    // Weighted, so the icons and the clock after it are measured first and keep their place when a long
    // translation takes the second line (see [BarMessage]).
    SnyggText(
        text = if (retrying) {
            stringRes(R.string.dictate__status_retrying, "attempt" to state.attempt)
        } else {
            stringRes(R.string.dictate__status_transcribing)
        },
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        autoSizeMinRatio = BAR_MESSAGE_MIN_RATIO,
        autoSizeOneLineRatio = BAR_MESSAGE_ONE_LINE_RATIO,
        modifier = Modifier.weight(1f, fill = false),
    )
    // Transcribing is transcribing — the spinner and the wording stay the same wherever it happens. The
    // phone alongside them says only where: this one is running here, not on a provider's machine. It
    // matters most right after holding the button to escape a hanging request (#270), where it is the
    // confirmation that the escape worked.
    //
    // In the accent once the model is in memory, in the bar's own colour while it is still being loaded:
    // after the idle unload a 670 MB model takes seconds to come back, and the colour tells that wait
    // apart from the decode itself, which is the short part.
    state.localModel?.let { model ->
        val prefs by FlorisPreferenceStore
        val resident by LocalTranscriptionProvider.residentModels.collectFlowAsState()
        val accent by prefs.theme.accentColor.collectAsState()
        Spacer(modifier = Modifier.width(8.dp))
        SnyggIcon(
            imageVector = Icons.Default.PhoneAndroid,
            modifier = Modifier.size(16.dp),
            contentDescription = stringRes(R.string.dictate__status_transcribing_local),
            tint = accent.takeIf { model in resident },
        )
    }
    // The same idea for a fallback provider (#455): the active one could not do it, and this one took
    // the dictation. Only the detour sign, like the phone above: a provider's name does not fit beside the
    // status and the clock on a narrow phone, and which provider it is stands in the settings and in the
    // history. A screen reader is told the name, since it has no settings row in view to look it up from.
    state.via?.let { name ->
        Spacer(modifier = Modifier.width(8.dp))
        SnyggIcon(
            imageVector = Icons.AutoMirrored.Filled.AltRoute,
            modifier = Modifier.size(16.dp),
            contentDescription = "${stringRes(R.string.dictate__fallback_title)}, $name",
        )
    }
    // How long this has been going (#355). A spinner looks identical at second two and at minute seven,
    // and the wait really can reach minutes — four attempts on a 120 s budget is about eight of them — so
    // without a number there is no way to tell a slow answer from a dead one. Smaller than the status it
    // trails, because it is the detail and not the message.
    //
    // Last, after the phone icon rather than before it: the icon qualifies the status word ("transcribing
    // — here"), so splitting the two with a number breaks a phrase apart. The clock belongs at the end.
    TranscribingElapsed(startedAtMs = state.startedAtMs)
}

/** How long a wave takes through the bars of [VoiceAtWork], and [Sparkle] through one twinkle. */
private const val WAIT_CYCLE_MS = 1100

private const val VOICE_BARS = 5

/**
 * The wait for a transcript: what was just spoken, as a handful of bars with a wave running through them.
 * It was the arrows of a file being synchronised, going round. Read while drawing only, so a wait of
 * minutes recomposes nothing.
 */
@Composable
private fun VoiceAtWork() {
    val prefs by FlorisPreferenceStore
    val accent by prefs.theme.accentColor.collectAsState()
    val cycle = rememberInfiniteTransition(label = "transcribing").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(WAIT_CYCLE_MS, easing = LinearEasing)),
        label = "voiceAtWork",
    )
    Spacer(
        modifier = Modifier
            .size(width = 22.dp, height = 18.dp)
            .drawBehind {
                val pitch = size.width / VOICE_BARS
                val bar = pitch * 0.58f
                repeat(VOICE_BARS) { i ->
                    val wave = 0.5f + 0.5f * sin(2f * PI.toFloat() * (cycle.value - i / (VOICE_BARS + 1f)))
                    // The middle ones reach higher, as a voice does.
                    val reach = 1f - 0.18f * abs(i - VOICE_BARS / 2)
                    val height = (size.height * reach * (0.28f + 0.72f * wave)).coerceAtLeast(bar)
                    drawRoundRect(
                        color = accent,
                        topLeft = Offset(pitch * i + (pitch - bar) / 2f, (size.height - height) / 2f),
                        size = Size(bar, height),
                        cornerRadius = CornerRadius(bar / 2f),
                    )
                }
            },
    )
}

/** The wait for a rewording: the sign of the AI prompts, twinkling. */
@Composable
private fun Sparkle() {
    val prefs by FlorisPreferenceStore
    val accent by prefs.theme.accentColor.collectAsState()
    val cycle = rememberInfiniteTransition(label = "rewording").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(WAIT_CYCLE_MS, easing = LinearEasing)),
        label = "sparkle",
    )
    SnyggIcon(
        imageVector = Icons.Default.AutoAwesome,
        tint = accent,
        modifier = Modifier
            .size(20.dp)
            .graphicsLayer {
                val wave = sin(2f * PI.toFloat() * cycle.value)
                scaleX = 1f + 0.16f * wave
                scaleY = scaleX
                rotationZ = 10f * wave
                alpha = 0.86f + 0.14f * wave
            },
    )
}

/**
 * The seconds a transcription has been running, as `12 s` (issue #355).
 *
 * Nothing is drawn for the first second: almost every dictation is answered inside it, and a counter
 * that flashes "0 s" on its way past would be noise on the common path rather than reassurance on the
 * slow one. [startedAtMs] survives retries and the on-device handover, so this is the whole wait.
 */
@Composable
private fun TranscribingElapsed(startedAtMs: Long) {
    var seconds by remember(startedAtMs) { mutableLongStateOf(0L) }
    LaunchedEffect(startedAtMs) {
        while (true) {
            seconds = (SystemClock.elapsedRealtime() - startedAtMs) / 1000L
            delay(250L)
        }
    }
    if (seconds < 1L) return
    Spacer(modifier = Modifier.width(6.dp))
    // The Smartbar row centers its children vertically, so the smaller size sits centered against the
    // status text rather than dropping onto its baseline.
    SnyggText(
        fontSizeMultiplier = 0.75f,
        text = stringRes(R.string.unit__seconds__symbol, "v" to seconds),
    )
}

/**
 * Shown while a rewording/GPT request runs (auto-formatting, auto-apply or live prompt): a twinkling
 * icon plus the active prompt's label. Mirrors [TranscribingContent] visually.
 */
@Composable
private fun RowScope.RewordingContent(state: DictateController.UiState.Rewording) {
    Sparkle()
    Spacer(modifier = Modifier.width(10.dp))
    // A prompt's label is the user's own and can be a whole phrase, so it may take two lines too.
    SnyggText(
        text = state.label.ifBlank { stringRes(R.string.dictate__status_rewording) },
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        autoSizeMinRatio = BAR_MESSAGE_MIN_RATIO,
        autoSizeOneLineRatio = BAR_MESSAGE_ONE_LINE_RATIO,
        modifier = Modifier.weight(1f, fill = false),
    )
}

/**
 * Specific-error variant (roadmap 1.12): a kind-specific icon + a short localized headline, plus the
 * contextual action — resend the kept audio, open the provider settings (e.g. bad API key) or nothing.
 * Tapping the icon/message reveals the full raw provider detail in a popup. Errors that offer an action
 * stay until the user reacts; purely informational ones auto-clear after a few seconds.
 */
@Composable
private fun RowScope.ErrorContent(state: DictateController.UiState.Error) {
    val context = LocalContext.current
    var detailOpen by remember(state) { mutableStateOf(false) }
    val hasDetail = !state.detail.isNullOrBlank()
    val hasAction = state.action != DictateController.ErrorAction.NONE
    // Real errors are tinted a distinct red so they stand out; informational notices (e.g. "no speech
    // detected", issue #93) use the normal themed Smartbar foreground so they don't look like a failure.
    val rowStyle = rememberSnyggThemeQuery(FlorisImeUi.SmartbarSharedActionsRow.elementName)
    val errorColor = if (state.neutral) rowStyle.foreground() else Color(0xFFE53935)

    // Icon + message. Tappable when a raw provider detail is available, opening the detail popup below.
    Box(modifier = if (hasAction) Modifier.weight(1f) else Modifier) {
        Row(
            modifier = Modifier
                .fillMaxHeight()
                .clip(RoundedCornerShape(8.dp))
                .then(
                    if (hasDetail) {
                        Modifier.clickable { detailOpen = !detailOpen }
                    } else {
                        Modifier
                    },
                )
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // The button in words needs the width: next to an icon the sentence was cut off on a 360 dp phone.
            if (state.action != DictateController.ErrorAction.SET_UP_REWORDING) {
                Icon(
                    imageVector = errorIcon(state.kind, state.action, state.neutral),
                    contentDescription = null,
                    tint = errorColor,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            BarMessage(text = state.message, color = errorColor, fontWeight = FontWeight.Medium)
        }
        if (detailOpen && hasDetail) {
            ErrorDetailPopup(detail = state.detail.orEmpty(), onDismiss = { detailOpen = false })
            // Nothing outside the popup can close it (see [ErrorDetailPopup]), so it closes itself rather
            // than sitting over the keys until the next dictation. A detail that explains what to do takes
            // longer to read than a provider's one line.
            LaunchedEffect(Unit) {
                delay((state.detail.orEmpty().length * 70L).coerceIn(10_000L, 25_000L))
                detailOpen = false
            }
        }
    }

    when (state.action) {
        DictateController.ErrorAction.RESEND -> {
            SendButton(onClick = { DictateController.sendRetainedAudio(context) })
            DismissButton()
        }
        DictateController.ErrorAction.OPEN_SETTINGS -> {
            SnyggIconButton(
                elementName = FlorisImeUi.SmartbarActionKey.elementName,
                onClick = { DictateController.openProviderSettings(context) },
                modifier = Modifier.fillMaxHeight().aspectRatio(1f),
            ) {
                SnyggIcon(
                    imageVector = Icons.Default.Settings,
                    contentDescription = stringRes(R.string.dictate__action_settings),
                )
            }
            if (state.canResend) SendButton(onClick = { DictateController.sendRetainedAudio(context) })
            DismissButton()
        }
        DictateController.ErrorAction.TOP_UP -> {
            SnyggIconButton(
                elementName = FlorisImeUi.SmartbarActionKey.elementName,
                onClick = { DictateController.openCloudSettings(context) },
                modifier = Modifier.fillMaxHeight().aspectRatio(1f),
            ) {
                SnyggIcon(
                    imageVector = Icons.Default.AddCard,
                    contentDescription = stringRes(R.string.dictate__action_top_up),
                )
            }
            if (state.canResend) SendButton(onClick = { DictateController.sendRetainedAudio(context) })
            DismissButton()
        }
        DictateController.ErrorAction.SAVE_AUDIO -> {
            SnyggIconButton(
                elementName = FlorisImeUi.SmartbarActionKey.elementName,
                onClick = { DictateController.saveRetainedAudio(context) },
                modifier = Modifier.fillMaxHeight().aspectRatio(1f),
            ) {
                SnyggIcon(
                    imageVector = Icons.Default.SaveAlt,
                    contentDescription = stringRes(R.string.dictate__action_save_audio),
                )
            }
            DismissButton()
        }
        DictateController.ErrorAction.SET_UP_REWORDING -> {
            // In words and not as an icon: whoever sees this for the first time has no idea yet what a gear or a
            // key would open.
            Spacer(modifier = Modifier.width(8.dp))
            BarActionPill(
                text = stringRes(R.string.dictate__action_set_up),
                onClick = { DictateController.openRewordingSetup(context) },
            )
            DismissButton(onClick = { DictateController.clearError() })
            // Nothing is lost with it, the next prompt says it again, so it does not stay in front of the keys.
            LaunchedEffect(state) {
                delay(10_000L)
                DictateController.clearError()
            }
        }
        DictateController.ErrorAction.NONE -> {
            // Purely informational: auto-clear, but pause the timer while the detail popup is open.
            LaunchedEffect(state, detailOpen) {
                if (!detailOpen) {
                    delay(4000L)
                    DictateController.clearError()
                }
            }
        }
    }
}

/**
 * Shared "send the kept audio" (↻) button, used by both the error-resend chip and the interrupted-
 * recording chip (unified resend path). Both route through [DictateController.sendRetainedAudio].
 */
@Composable
private fun RowScope.SendButton(onClick: () -> Unit) {
    SnyggIconButton(
        elementName = FlorisImeUi.SmartbarActionKey.elementName,
        onClick = onClick,
        modifier = Modifier.fillMaxHeight().aspectRatio(1f),
    ) {
        SnyggIcon(
            imageVector = Icons.Default.Refresh,
            contentDescription = stringRes(R.string.dictate__action_resend),
        )
    }
}

/** Filled accent pill: the one thing a message on the bar asks for, in words. */
@Composable
private fun BarActionPill(text: String, onClick: () -> Unit) {
    val prefs by FlorisPreferenceStore
    val accent by prefs.theme.accentColor.collectAsState()
    Text(
        text = text,
        color = accent.onAccent(),
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        modifier = Modifier
            .clip(RoundedCornerShape(percent = 50))
            .background(accent)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 6.dp),
    )
}

/** Shared dismiss (✗) button. For the resend chips, [onClick]'s default drops the kept audio with it. */
@Composable
private fun RowScope.DismissButton(onClick: () -> Unit = { DictateController.dismissRetainedAudio() }) {
    SnyggIconButton(
        elementName = FlorisImeUi.SmartbarActionKey.elementName,
        onClick = onClick,
        modifier = Modifier.fillMaxHeight().aspectRatio(1f),
    ) {
        SnyggIcon(
            imageVector = Icons.Default.Close,
            contentDescription = stringRes(R.string.dictate__action_dismiss),
        )
    }
}

/**
 * Interrupted-recording chip: shown on the next keyboard open after a recording was finalized because
 * the keyboard closed mid-recording. Neutral (not an error): a mic glyph + "recording interrupted"
 * headline with the captured length, then the shared send (↻) and dismiss (✗) buttons. Sending runs
 * the same resend path as the error chip.
 */
@Composable
private fun RowScope.InterruptedContent(state: DictateController.UiState.Interrupted) {
    val context = LocalContext.current
    val rowStyle = rememberSnyggThemeQuery(FlorisImeUi.SmartbarSharedActionsRow.elementName)
    Row(
        modifier = Modifier.weight(1f).fillMaxHeight().padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Default.GraphicEq,
            contentDescription = null,
            tint = rowStyle.foreground(),
            modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        // A size smaller than the other messages: at the themed Smartbar size it wrapped onto two lines
        // next to the three buttons and looked cramped. It still may, but only once one line would have
        // to shrink further (see [BarMessage]).
        BarMessage(
            text = stringRes(
                R.string.dictate__interrupted_recording,
                "time" to formatElapsed(state.seconds * 1000L),
            ),
            color = rowStyle.foreground(),
            fontSize = 13.sp,
        )
    }
    // Continue (🎙) resumes recording on top of the interrupted audio; send (↻) transcribes it as-is.
    SnyggIconButton(
        elementName = FlorisImeUi.SmartbarActionKey.elementName,
        onClick = { DictateController.continueInterruptedRecording(context) },
        modifier = Modifier.fillMaxHeight().aspectRatio(1f),
    ) {
        SnyggIcon(
            imageVector = Icons.Default.Mic,
            contentDescription = stringRes(R.string.dictate__action_continue_recording),
        )
    }
    SendButton(onClick = { DictateController.sendRetainedAudio(context) })
    DismissButton()
}

/**
 * Popup with the full, unabbreviated provider error text (tap-to-expand from the error chip).
 *
 * Deliberately not a [DropdownMenu], which is what this was: a dropdown's window is *focusable*, and a
 * focusable window raised by an input method takes the focus off the field being typed into. The system
 * answers by hiding the keyboard — which tears down the popup, which lets the field have the focus back,
 * which brings the keyboard out again; on some fields that cycle simply repeats. So this uses the same
 * non-focusable popup the quick actions do, and nothing about the app's focus changes at all.
 *
 * The price is that a tap outside can no longer dismiss it (that dismissal is what the focusable window
 * was for), so the popup is its own dismiss target, the chip toggles it, and it closes by itself after
 * long enough to read a provider message.
 */
@Composable
private fun ErrorDetailPopup(detail: String, onDismiss: () -> Unit) {
    Popup(
        properties = PopupProperties(focusable = false, clippingEnabled = false),
        popupPositionProvider = remember {
            object : PopupPositionProvider {
                // Hangs from the chip's lower edge, over the keys — where the dropdown used to open. Moved
                // left as far as it must to stay on the screen: a short headline without a button sits in
                // the middle, and a text wider than what is right of it was cut off at the edge.
                override fun calculatePosition(
                    anchorBounds: IntRect,
                    windowSize: IntSize,
                    layoutDirection: LayoutDirection,
                    popupContentSize: IntSize,
                ) = IntOffset(
                    anchorBounds.left.coerceAtMost(windowSize.width - popupContentSize.width).coerceAtLeast(0),
                    anchorBounds.bottom,
                )
            }
        },
    ) {
        Surface(
            shape = RoundedCornerShape(8.dp),
            tonalElevation = 3.dp,
            shadowElevation = 3.dp,
            modifier = Modifier.padding(4.dp).clickable(onClick = onDismiss),
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 320.dp)
                    .heightIn(max = 200.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Text(
                    text = stringRes(R.string.dictate__error_details_title),
                    fontWeight = FontWeight.Bold,
                )
                Spacer(modifier = Modifier.size(6.dp))
                Text(text = detail)
            }
        }
    }
}

/**
 * Kind-specific icon for the error chip. The key icon is for a missing or refused key only: a missing
 * rewording model or on-device model opens the settings too, and a key next to it pointed the user at the
 * wrong field.
 */
private fun errorIcon(
    kind: DictateApiException.Kind?,
    action: DictateController.ErrorAction,
    neutral: Boolean,
): ImageVector = when {
    // A stopped transcription with its recording kept (#437): the glyph of the interrupted-recording chip,
    // the other offer of a kept recording, rather than a warning sign over something the user chose.
    neutral && action == DictateController.ErrorAction.RESEND -> Icons.Default.GraphicEq
    action == DictateController.ErrorAction.TOP_UP -> Icons.Default.AddCard
    kind == DictateApiException.Kind.INVALID_API_KEY -> Icons.Default.VpnKey
    kind == DictateApiException.Kind.QUOTA_EXCEEDED -> Icons.Default.DataUsage
    kind == DictateApiException.Kind.CONTENT_SIZE_LIMIT -> Icons.Default.WarningAmber
    kind == DictateApiException.Kind.TEXT_SIZE_LIMIT -> Icons.Default.WarningAmber
    kind == DictateApiException.Kind.FORMAT_NOT_SUPPORTED -> Icons.Default.GraphicEq
    kind == DictateApiException.Kind.TIMEOUT -> Icons.Default.Schedule
    kind == DictateApiException.Kind.NETWORK -> Icons.Default.CloudOff
    kind == DictateApiException.Kind.SERVER_ERROR -> Icons.Default.CloudOff
    else -> Icons.Default.ErrorOutline
}

/**
 * One-time Smartbar nudge: a tinted icon, a short message and accept (✓) / decline (✗) buttons.
 * Accepting opens the Play Store (rate, 9.7), PayPal (donate, 9.8) or the in-app "What's new" dialog
 * (changelog after an update, 11.9); both buttons mark the nudge as handled so it never reappears.
 * Shown only when idle, replacing the normal Smartbar.
 */
@Composable
private fun PromoContent(kind: DictateController.PromoKind, message: String? = null) {
    val context = LocalContext.current
    val prefs by FlorisPreferenceStore
    val rowStyle = rememberSnyggThemeQuery(FlorisImeUi.SmartbarSharedActionsRow.elementName)
    val accent by prefs.theme.accentColor.collectAsState() // follows the user's keyboard accent.
    val leadingIcon: Painter = when (kind) {
        DictateController.PromoKind.RATE -> rememberVectorPainter(Icons.Default.Star)
        DictateController.PromoKind.DONATE -> rememberVectorPainter(Icons.Default.Favorite)
        DictateController.PromoKind.CHANGELOG -> rememberVectorPainter(Icons.Default.NewReleases)
        DictateController.PromoKind.MILESTONE -> rememberVectorPainter(Icons.Default.EmojiEvents)
        // The mark of what is running low, not of the action — the accent pill beside it already
        // says "top up".
        DictateController.PromoKind.LOW_CREDIT -> painterResource(R.drawable.ic_dictate_cloud)
        // Another app's own icon, the orb its users see on their watch, so the nudge is recognisable as
        // that app rather than as one more of Dictate's glyphs.
        DictateController.PromoKind.SAYOVA -> painterResource(R.drawable.sayova_icon)
        DictateController.PromoKind.RETIRING_MODEL -> rememberVectorPainter(Icons.Default.EventBusy)
    }
    val iconTint = if (kind == DictateController.PromoKind.SAYOVA) Color.Unspecified else accent
    // Milestone text is dynamic (which milestone), so it arrives via [message]; the rest map to a res.
    val messageRes = when (kind) {
        DictateController.PromoKind.RATE -> R.string.dictate__promo_rate_message
        DictateController.PromoKind.DONATE -> R.string.dictate__promo_donate_message
        DictateController.PromoKind.CHANGELOG -> R.string.dictate__promo_changelog_message
        DictateController.PromoKind.MILESTONE -> R.string.dictate__stats_milestone_title
        DictateController.PromoKind.LOW_CREDIT -> R.string.dictate__promo_low_credit_message
        DictateController.PromoKind.SAYOVA -> R.string.dictate__promo_sayova_message
        // Names the provider, the model and the date, so it always arrives via [message].
        DictateController.PromoKind.RETIRING_MODEL -> R.string.dictate__model_retiring_action
    }
    val actionRes = when (kind) {
        DictateController.PromoKind.RATE -> R.string.dictate__promo_rate_action
        DictateController.PromoKind.DONATE -> R.string.dictate__promo_donate_action
        DictateController.PromoKind.CHANGELOG -> R.string.dictate__promo_changelog_action
        DictateController.PromoKind.MILESTONE -> R.string.dictate__promo_milestone_action
        DictateController.PromoKind.LOW_CREDIT -> R.string.dictate__promo_low_credit_action
        DictateController.PromoKind.SAYOVA -> R.string.dictate__promo_sayova_action
        DictateController.PromoKind.RETIRING_MODEL -> R.string.dictate__model_retiring_action
    }

    // Gentle pop-in (fade + slight scale) on top of the Smartbar's own slide transition.
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val appear by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = tween(220),
        label = "promoAppear",
    )

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxHeight()
            .padding(horizontal = 4.dp)
            .graphicsLayer {
                alpha = appear
                val s = 0.92f + 0.08f * appear
                scaleX = s
                scaleY = s
            },
    ) {
        // Tinted leading icon (star = rate, heart = donate, badge = update/changelog); SayOVA's in its own
        // colours.
        Icon(
            painter = leadingIcon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        // Weighted, so the accept and dismiss controls are measured first: a long localized message
        // must never push them off-screen, which would leave the nudge un-dismissable. It takes a second
        // line instead (see [BarMessage]). fill = false keeps the row compact and centered for short
        // locales.
        BarMessage(
            text = message ?: stringRes(messageRes),
            color = rowStyle.foreground(),
            modifier = Modifier.weight(1f, fill = false),
        )
        Spacer(modifier = Modifier.width(10.dp))
        // Filled accent pill = primary action (opens Play Store / PayPal / the in-app changelog).
        BarActionPill(text = stringRes(actionRes), onClick = { DictateController.acceptPromo(context) })
        Spacer(modifier = Modifier.width(2.dp))
        // Subtle dismiss.
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .clickable { DictateController.declinePromo() }
                .padding(6.dp),
        ) {
            SnyggIcon(
                imageVector = Icons.Default.Close,
                contentDescription = stringRes(R.string.dictate__action_no),
                modifier = Modifier.size(18.dp).alpha(0.6f),
            )
        }
    }
}

/**
 * A message on the bar — an error or notice, a nudge, the interrupted-recording chip — in at most two
 * lines. It stays on one line while it fits at [BAR_MESSAGE_ONE_LINE_RATIO] of [fontSize] and takes the
 * second line only below that, so a short message looks as it always did and a long one does not lose
 * its last word to the next line. These were single lines with an ellipsis, and on a Galaxy A55 the
 * German SayOVA nudge was cut off halfway, with nothing to tap to read the rest.
 *
 * The bar's height is part of the fit: where two lines do not fit at the font scale in use, the text
 * shrinks further, down to [BAR_MESSAGE_MIN_RATIO], before anything is cut.
 */
@Composable
private fun BarMessage(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 14.sp,
    fontWeight: FontWeight? = null,
) {
    val autoSize = remember(fontSize) {
        OneLineFirstAutoSize(
            maxFontSize = fontSize,
            oneLineMinFontSize = fontSize * BAR_MESSAGE_ONE_LINE_RATIO,
            minFontSize = fontSize * BAR_MESSAGE_MIN_RATIO,
        )
    }
    Text(
        text = text,
        color = color,
        fontWeight = fontWeight,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        autoSize = autoSize,
        modifier = modifier,
    )
}

private fun formatElapsed(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    return "%d:%02d".format(totalSec / 60L, totalSec % 60L)
}
