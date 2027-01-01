/*
 * Copyright (C) 2022-2025 The FlorisBoard Contributors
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

package dev.patrickgold.florisboard.ime.smartbar.quickaction

import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.isOutOfBounds
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import dev.patrickgold.compose.tooltip.PlainTooltip
import dev.patrickgold.florisboard.R
import dev.patrickgold.florisboard.app.FlorisPreferenceStore
import dev.patrickgold.florisboard.dictate.DictateController
import dev.patrickgold.florisboard.dictate.ui.DictateHoldTargets
import dev.patrickgold.florisboard.dictate.ui.DictateHoldTouch
import dev.patrickgold.florisboard.dictate.ui.HoldCancelTravel
import dev.patrickgold.florisboard.dictate.ui.HoldLockTravel
import dev.patrickgold.florisboard.dictate.ui.StopCountdownRing
import dev.patrickgold.florisboard.ime.input.LocalInputFeedbackController
import dev.patrickgold.florisboard.ime.keyboard.ComputingEvaluator
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Deselect
import dev.patrickgold.florisboard.editorInstance
import dev.patrickgold.florisboard.ime.keyboard.computeImageVector
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import dev.patrickgold.florisboard.ime.keyboard.computeLabel
import dev.patrickgold.florisboard.ime.text.key.KeyCode
import dev.patrickgold.florisboard.ime.text.keyboard.TextKeyData
import dev.patrickgold.florisboard.ime.theme.FlorisImeUi
import org.florisboard.lib.snygg.SnyggQueryAttributes
import org.florisboard.lib.snygg.SnyggSelector
import org.florisboard.lib.snygg.ui.SnyggBox
import org.florisboard.lib.snygg.ui.SnyggIcon
import org.florisboard.lib.snygg.ui.rememberSnyggThemeQuery
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.florisboard.lib.snygg.ui.SnyggText
import org.florisboard.lib.compose.stringRes

/**
 * How long the mic must be held before it becomes push-to-talk rather than a tap (#235).
 *
 * It was 110 ms, and an ordinary deliberate tap runs 80–150: every slower tap became a hold, and its
 * release ended the recording it had just started (#422). 300 is the keyboard's own long-press default.
 */
private const val PUSH_TO_TALK_HOLD_MS = 300L

/**
 * How long, counted from the finger landing, a hold must last before its release sends (#422).
 *
 * A release between [PUSH_TO_TALK_HOLD_MS] and this is neither a tap nor a dictation — too slow for one,
 * too short to have said anything in — and is dropped without a trace, the way a voice-message button
 * drops a hold it cannot use.
 */
private const val PUSH_TO_TALK_MIN_SEND_MS = 1000L

/** How far the finger must move before it commits to an axis (#235). */
private val PUSH_TO_TALK_AXIS_COMMIT = 16.dp

/** How far back it must come before that commitment is released again (#235). */
private val PUSH_TO_TALK_AXIS_RELEASE = 6.dp

/**
 * How big the second-action badge is next to the action's own icon (#385).
 *
 * Measured against the key's icon rather than against the hint element the badge borrows its colour
 * from: `key-hint` is `12sp` in all 20 bundled stylesheets, and the old 1.35 factor on top of that came
 * out at 16.2 dp beside an 18 dp Smartbar icon — 90 % of it. That is not a badge, it is a second icon,
 * and in a 40 dp key the two boxes overlapped by 10 × 10 dp, straight across the main glyph. At 0.6 the
 * badge is unmistakably the subordinate of the pair while still being recognisable.
 */
private const val SECOND_ACTION_BADGE_FRACTION = 0.6f

/**
 * How far the badge sits in from the key's corner, again as a fraction of the key's icon so it follows
 * the theme. The old fixed 5 dp was meant to keep the glyph off the key's edge, but in a key that is
 * only twice as wide as its icon it did the opposite: it pushed the badge *into* the icon.
 */
private const val SECOND_ACTION_BADGE_INSET_FRACTION = 0.10f

/**
 * The gap kept clear around the badge, punched out of the key's content by [secondActionGap].
 *
 * A corner badge on a centred icon always overlaps the icon's *bounding box* — what may not happen is
 * the two inks touching, because two line drawings that run into each other read as one
 * unrecognisable third shape. Most glyphs have empty corners and never come close; a box-filling one
 * (select-all, the GIF lettering) does, and loses a hair of its outline here instead.
 */
private const val SECOND_ACTION_BADGE_RING_FRACTION = 0.09f

/** Badge size for a theme that sizes the key's icon nowhere up the chain (18sp × 0.6, the stock value). */
private val SECOND_ACTION_BADGE_FALLBACK = 11.dp

/** The badge's glyph, plus how big it is and how much room it claims — all from the key's icon (#385). */
private data class SecondActionBadge(val icon: ImageVector, val size: Dp, val inset: Dp, val ring: Dp)

/**
 * The badge's geometry for the key currently being drawn.
 *
 * The size is read from the resolved style of the key's *icon* element, because that is the glyph the
 * badge has to stay subordinate to, and `font-size` is what Snygg sizes an icon from. It is asked for
 * here rather than at the call site so the query inherits from the key's own style — the same chain the
 * icon itself resolves through, which for every bundled theme ends at `smartbar`'s 18sp.
 */
@Composable
private fun rememberSecondActionBadge(
    icon: ImageVector,
    elementName: String,
    attributes: SnyggQueryAttributes,
    selector: SnyggSelector?,
): SecondActionBadge {
    val style = rememberSnyggThemeQuery("$elementName-icon", attributes, selector)
    val fontSize = style.fontSize(default = TextUnit.Unspecified)
    val iconSize = with(LocalDensity.current) {
        if (fontSize.isSp && fontSize >= 1.sp) fontSize.toDp() else null
    }
    val reference = iconSize ?: (SECOND_ACTION_BADGE_FALLBACK / SECOND_ACTION_BADGE_FRACTION)
    return SecondActionBadge(
        icon = icon,
        size = reference * SECOND_ACTION_BADGE_FRACTION,
        inset = reference * SECOND_ACTION_BADGE_INSET_FRACTION,
        ring = reference * SECOND_ACTION_BADGE_RING_FRACTION,
    )
}

/**
 * Clears a disc around the second-action badge out of everything drawn inside, so the key's own glyph
 * can never run into the badge and fuse with it into one unreadable shape.
 *
 * `BlendMode.Clear` rather than the disc in the container's colour that the settings tiles use, because
 * on the keyboard there is no colour to draw: `smartbar-action-key` is `transparent` in 16 of the 20
 * bundled stylesheets and `smartbar` never sets a background at all, so a key sits on the keyboard's own
 * background — a blurred image in the glass themes. Clearing needs no colour and is therefore right on
 * every theme.
 *
 * It belongs on a node that holds the action's own content and **nothing else**. The key's background
 * is painted by [SnyggBox] further out and is not in this layer, so the gap shows the key rather than a
 * hole in it — and the badge is drawn by a sibling, because the clear happens after everything in this
 * layer and would otherwise take the badge with it.
 */
private fun Modifier.secondActionGap(badge: SecondActionBadge): Modifier = this
    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
    .drawWithContent {
        drawContent()
        val half = badge.size.toPx() / 2f
        val fromEdge = badge.inset.toPx() + half
        drawCircle(
            color = Color.Black,
            radius = half + badge.ring.toPx(),
            // TopEnd, so which side that is depends on the layout direction.
            center = Offset(
                x = if (layoutDirection == LayoutDirection.Ltr) size.width - fromEdge else fromEdge,
                y = fromEdge,
            ),
            blendMode = BlendMode.Clear,
        )
    }

enum class QuickActionBarType {
    INTERACTIVE_BUTTON,
    INTERACTIVE_TILE,
    EDITOR_TILE;
}

@Composable
fun QuickActionButton(
    action: QuickAction,
    evaluator: ComputingEvaluator,
    modifier: Modifier = Modifier,
    type: QuickActionBarType = QuickActionBarType.INTERACTIVE_BUTTON,
    /** What holding this button runs instead of tapping it (issue #385), or null for a plain tap. */
    secondAction: QuickAction? = null,
) {
    val context = LocalContext.current
    val prefs by FlorisPreferenceStore
    val inputFeedbackController = LocalInputFeedbackController.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val isEnabled = type == QuickActionBarType.EDITOR_TILE || evaluator.evaluateEnabled(action.keyData())
    // The hold has a state of its own (issue #436): a greyed-out Copy still has to reach the Paste it
    // carries, and a greyed-out second action must not run just because its host is live.
    val isSecondEnabled = secondAction != null && evaluator.evaluateEnabled(secondAction.keyData())
    // Read by the running gesture rather than keyed into it. A hold changes the very state these come
    // from — pasting over a selection greys out the Copy under the finger — and a restarted gesture
    // never releases the press it had begun, so the key stayed drawn as pressed.
    val tapEnabled by rememberUpdatedState(isEnabled)
    val holdEnabled by rememberUpdatedState(isSecondEnabled)
    // The editor shows the very tiles that are being sorted. It had a look of its own, small bare icons over
    // broken words, in which one had to find again what the menu a tap earlier had shown as a tile.
    val elementName = when (type) {
        QuickActionBarType.INTERACTIVE_BUTTON -> FlorisImeUi.SmartbarActionKey
        QuickActionBarType.INTERACTIVE_TILE,
        QuickActionBarType.EDITOR_TILE -> FlorisImeUi.SmartbarActionTile
    }.elementName
    val isTile = type != QuickActionBarType.INTERACTIVE_BUTTON
    // The themes put 8 dp under a tile's icon, which a flat tile has no room for. The margin belongs to the
    // box around the icon, so there the icon takes the themed size and colour itself and the box takes none.
    val iconElementName = "$elementName-icon"
    val iconBoxElementName = iconElementName.takeUnless { isTile }
    val bareIconElementName = iconElementName.takeIf { isTile }
    val attributes = mapOf(FlorisImeUi.Attr.Code to action.keyData().code)
    val selector = when {
        isPressed -> SnyggSelector.PRESSED
        !isEnabled -> SnyggSelector.DISABLED
        else -> null
    }

    // Need to manually cancel an action if this composable suddenly leaves the composition to prevent the key from
    // being stuck in the pressed state
    DisposableEffect(action, isEnabled) {
        onDispose {
            if (action is QuickAction.InsertKey) {
                action.onPointerCancel(context)
            }
        }
    }

    // The Dictate action has a dynamic icon (mic → send → hourglass) that depends on the recording state;
    // observed here so the icon recomputes on state changes (for all other actions it's a cheap, stable
    // subscription). Also drives tooltip suppression below.
    val dictateState by DictateController.state.collectAsState()
    // Suppress the tooltip while a long-press shortcut is armed on the Dictate mic, so holding it to run
    // the shortcut (pick a file when idle, or send-with-local-model while recording, #228) doesn't also
    // pop the tooltip text.
    val dictateLongPressArmed = action.keyData().code == KeyCode.IME_UI_MODE_DICTATE && (
        DictateController.canStartRecording() ||
            (prefs.dictate.longPressSendLocalModel.get() && DictateController.canLongPressLocal())
    )
    val ptt by DictateController.pushToTalkVisuals.collectAsState()
    val isDictateKey = action.keyData().code == KeyCode.IME_UI_MODE_DICTATE

    // What a screen reader reads for this button and runs on its double-tap (issue #159). The gesture
    // below is raw pointer input, which a screen reader cannot reach: without this the button was skipped
    // by swipe navigation and a double-tap on it did nothing — the mic included, which left a blind user
    // no way to dictate at all. The mic is named after what a tap on it does *now*, the way its icon
    // changes, rather than given a state description: TalkBack reads a focused node's state out the moment
    // it changes, which here is the moment the microphone opens — straight into the recording.
    val a11yName = when {
        isDictateKey && dictateState is DictateController.UiState.Recording ->
            stringRes(R.string.dictate__legacy_stop)
        isDictateKey && (dictateState is DictateController.UiState.Transcribing ||
            dictateState is DictateController.UiState.Rewording) -> stringRes(R.string.action__cancel)
        else -> action.computeDisplayName(evaluator)
    }
    // The hold, as the screen reader's long-press: the mic's own shortcuts where they apply, the same ones
    // a finger gets, and otherwise the second action this button carries. Push-to-talk has no counterpart
    // here — a recording that lasts as long as a finger stays down is not something a double-tap can hold.
    val micHoldFile = isDictateKey && DictateController.canStartRecording()
    val micHoldLocal = isDictateKey && !micHoldFile && prefs.dictate.longPressSendLocalModel.get() &&
        DictateController.canLongPressLocal()
    val a11yHoldName = when {
        micHoldFile -> stringRes(R.string.dictate__import_menu)
        micHoldLocal -> stringRes(R.string.dictate__a11y_mic_hold_local)
        secondAction != null && isSecondEnabled -> secondAction.computeDisplayName(evaluator)
        else -> null
    }
    val a11yModifier = Modifier.semantics(mergeDescendants = true) {
        contentDescription = a11yName
        // The actions editor's tiles are dragged, never tapped.
        if (type == QuickActionBarType.EDITOR_TILE) return@semantics
        role = Role.Button
        if (isEnabled) {
            onClick {
                action.performAsTap(context)
                true
            }
        }
        if (a11yHoldName != null) {
            onLongClick(a11yHoldName) {
                when {
                    micHoldFile -> DictateController.startFileTranscription(context)
                    micHoldLocal -> DictateController.holdForLocalModel(context)
                    else -> secondAction?.performAsSecondAction(context)
                }
                true
            }
        }
        // A greyed-out button that still carries a live second action stays reachable for that (#436).
        if (!isEnabled && a11yHoldName == null) disabled()
    }

    // Push-to-talk (#235): the mic swells while it is being held, the way a voice-message button does. That
    // is drawn by [DictateHoldOverlay] on top of the keyboard, which only needs to know where this key is.
    // The disc itself, so measured inside the key's margin.
    var micKeyBounds by remember { mutableStateOf<Rect?>(null) }
    val reportsMicBounds = isDictateKey && type != QuickActionBarType.EDITOR_TILE
    val micTileRadius = with(LocalDensity.current) { 16.dp.toPx() }
    DisposableEffect(reportsMicBounds) {
        onDispose {
            if (reportsMicBounds && DictateHoldTargets.micBounds == micKeyBounds) DictateHoldTargets.micBounds = null
        }
    }
    // A lock on the key for a moment after latching, dissolving into whatever it shows next. Appears
    // instantly and only the fade is animated, so the ordinary icon is never drawn first.
    // Read straight from the state while it is on, so the lock is already drawn in the very frame the
    // key becomes visible again. Even a snap() animation needs a frame to apply, and that frame was the
    // send icon everyone kept seeing.
    val lockFade = remember { Animatable(0f) }
    LaunchedEffect(ptt.lockFlash) {
        if (ptt.lockFlash) lockFade.snapTo(1f) else lockFade.animateTo(0f, tween(400))
    }
    val lockFlash = when {
        !isDictateKey -> 0f
        ptt.lockFlash -> 1f
        else -> lockFade.value
    }
    PlainTooltip(
        action.computeTooltip(evaluator),
        // A button with a second action has no tooltip: the tooltip owns the same hold, appears on
        // the system's own (longer) timeout and would pop up after the action it describes has
        // already run. The mic has answered this question the same way since #228.
        enabled = type == QuickActionBarType.INTERACTIVE_BUTTON && !dictateLongPressArmed &&
            secondAction == null,
    ) {
        SnyggBox(
            elementName = elementName,
            attributes = attributes,
            selector = selector,
            // Never transformed. Compose maps pointer positions through a layer transform, so scaling
            // this node moved the reported finger position by the very amount that reads as a
            // slide-to-cancel — measured at progress 1.009 every single time. The held-state swell is drawn
            // by an overlay instead (see DictateHoldOverlay), which cannot touch the gesture.
            // Hidden while the overlay stands in for it — seeing the small key peek out from under the
            // big one gives away that they are two different things. Alpha only: a transform here would
            // move the reported finger position and be read as a slide.
            modifier = if (reportsMicBounds) {
                modifier.graphicsLayer { alpha = DictateHoldTargets.micKeyAlpha }
            } else {
                modifier
            },
            clickAndSemanticsModifier = Modifier
                .then(
                    if (reportsMicBounds) {
                        Modifier.onGloballyPositioned {
                            val node = it.boundsInWindow()
                            // A tile of the overflow grid is no disc; the mic grows out of its middle.
                            val bounds = if (isTile) Rect(node.center, micTileRadius) else node
                            micKeyBounds = bounds
                            DictateHoldTargets.micBounds = bounds
                        }
                    } else {
                        Modifier
                    },
                )
                // A square, except in the two grids, which decide the height themselves.
                .then(if (isTile) Modifier.fillMaxSize() else Modifier.aspectRatio(1f))
                .then(a11yModifier)
                .indication(interactionSource, LocalIndication.current)
                // secondAction belongs in the keys: without it a pairing changed in settings would
                // only take hold once the keyboard is rebuilt, which reads as the feature not working.
                .pointerInput(action, secondAction) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        down.consume()
                        // Decided where the finger lands: a press that began on a greyed-out action
                        // does not become a tap because the action came alive while it was held.
                        val canTap = tapEnabled
                        if ((canTap || holdEnabled) && type != QuickActionBarType.EDITOR_TILE) {
                            val press = PressInteraction.Press(down.position)
                            inputFeedbackController.keyPress(TextKeyData.UNSPECIFIED)
                            interactionSource.tryEmit(press)
                            // The hold is timed by the dispatcher's own coroutine, not by this
                            // gesture — see DictateHoldTouch for why nothing here may outlive a press.
                            action.onPointerDown(context) onLongPress@{
                                val second = secondAction ?: return@onLongPress false
                                // A greyed-out second action still takes the hold, so the tap it
                                // stands for does not run in its place on release.
                                if (holdEnabled) {
                                    inputFeedbackController.keyLongPress(TextKeyData.UNSPECIFIED)
                                    second.performAsSecondAction(context)
                                }
                                true
                            }

                            // The Dictate mic supports two long-press shortcuts:
                            //  • idle: hold to pick an existing audio/video file to transcribe (#88).
                            //  • recording (opt-in, #228): hold the send button to transcribe this
                            //    recording with the on-device model instead of the cloud provider.
                            val isDictate = action.keyData().code == KeyCode.IME_UI_MODE_DICTATE
                            // Not "state is Idle": the interrupted-recording chip is also a state a hold
                            // has to work from, and a tap there already starts a recording.
                            val dictateIdle = isDictate && DictateController.canStartRecording()
                            // Holding runs the on-device model on this one dictation: while recording it
                            // sends there instead of to the cloud (#228), and while a cloud request is
                            // still running it takes the recording back from it (#270). Same preference,
                            // same button, one entry point that decides which of the two applies.
                            val dictateSendLocal = isDictate && !dictateIdle &&
                                prefs.dictate.longPressSendLocalModel.get() &&
                                DictateController.canLongPressLocal()
                            // The whole mic press is decided from the window's own touch stream, not from
                            // this coroutine: Compose ends it of its own accord part way into a press,
                            // sometimes by cancelling it outright, while the window goes on receiving the
                            // finger until the genuine release. For a hold that lost the recording (#235);
                            // for a plain tap it withdraws the key press instead of completing it, which is
                            // why the mic needed a second tap to start and a second one to stop (#261).
                            // Measured: sendDown, then waitForUpOrCancellation returning null 15 ms later
                            // with the finger still down, and no dispose in between.
                            val armed = when {
                                // Push-to-talk (#235) takes the whole gesture: hold to record, slide left
                                // to discard, slide up to latch. Opt-in, and it replaces the shortcuts.
                                dictateIdle && DictateController.isPushToTalkActive(context) -> {
                                    DictateHoldTouch.arm(
                                        context = context,
                                        action = action,
                                        feedback = inputFeedbackController,
                                        holdDelayMs = PUSH_TO_TALK_HOLD_MS,
                                        minSendMs = PUSH_TO_TALK_MIN_SEND_MS,
                                        cancelSlidePx = HoldCancelTravel.toPx(),
                                        lockSlidePx = HoldLockTravel.toPx(),
                                        commitPx = PUSH_TO_TALK_AXIS_COMMIT.toPx(),
                                        releasePx = PUSH_TO_TALK_AXIS_RELEASE.toPx(),
                                        onEnd = { interactionSource.tryEmit(PressInteraction.Release(press)) },
                                    )
                                }
                                // Otherwise a tap, with at most a long-press shortcut on it:
                                //  • idle: hold to pick an existing audio/video file to transcribe (#88).
                                //  • recording (opt-in, #228): hold the send button to transcribe with the
                                //    on-device model instead of the cloud provider.
                                isDictate -> DictateHoldTouch.armTap(
                                    context = context,
                                    action = action,
                                    feedback = inputFeedbackController,
                                    holdDelayMs = prefs.keyboard.longPressDelay.get().toLong(),
                                    onHold = when {
                                        dictateIdle -> { { DictateController.startFileTranscription(context) } }
                                        dictateSendLocal -> { { DictateController.holdForLocalModel(context) } }
                                        else -> null
                                    },
                                    onEnd = { interactionSource.tryEmit(PressInteraction.Release(press)) },
                                )
                                else -> false
                            }
                            if (!armed) {
                                // Either an ordinary action, or a mic press the window never saw land —
                                // handing that one over would leave the key held with nobody to release it.
                                handleUpOrCancel(
                                    waitForUpOrRealCancellation(), press, interactionSource, action, context,
                                    canTap,
                                )
                            }
                        }
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            // Asked before anything is drawn: a pairing whose child has no icon shows no badge, and
            // then nothing needs to make room for one either.
            val badge = secondAction
                ?.let { evaluator.computeImageVector(it.keyData()) }
                ?.let { rememberSecondActionBadge(it, elementName, attributes, selector) }
            // The action's own content, in a node of its own so the badge's gap can be cleared out of
            // it. It takes the key's whole content area — the key is sized from outside, never by this
            // content — which is also the area the badge is aligned in, so the two agree
            // on where the corner is without either having to measure the other.
            Box(
                modifier = badge?.let { Modifier.fillMaxSize().secondActionGap(it) } ?: Modifier,
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    // Render foreground
                    when (action) {
                        is QuickAction.InsertKey -> {
                            // Uses the hoisted [dictateState] above (dynamic mic → send → hourglass icon).
                            // Select-all is a toggle (issue #152): reflect the field's selection live so the
                            // icon shows "deselect" when text is selected. distinctUntilChanged keeps this
                            // cheap for every action button — it only recomposes when selection presence flips.
                            val editorInstance by context.editorInstance()
                            val hasSelection by remember(editorInstance) {
                                editorInstance.activeContentFlow
                                    .map { it.selection.isSelectionMode }
                                    .distinctUntilChanged()
                            }.collectAsState(initial = editorInstance.activeContent.selection.isSelectionMode)
                            // The bar outlives a discarded recording by a moment, but the mic is a mic again.
                            val discarding = isDictateKey && ptt.discarding
                            val (imageVector, label) = remember(
                                action, evaluator, dictateState, hasSelection, discarding,
                            ) {
                                val icon = when {
                                    discarding -> Icons.Default.Mic
                                    action.data.code == KeyCode.CLIPBOARD_SELECT_ALL && hasSelection ->
                                        Icons.Default.Deselect
                                    else -> evaluator.computeImageVector(action.data)
                                }
                                icon to evaluator.computeLabel(action.data)
                            }
                            if (imageVector != null) {
                                SnyggBox(
                                    elementName = iconBoxElementName,
                                    attributes = attributes,
                                    selector = selector,
                                ) {
                                    // Latching happens under the finger, on a target below the key, and then
                                    // the gesture simply ends. Showing the lock on the key itself for a beat
                                    // before it dissolves into the stop icon is the confirmation that the
                                    // recording is now running on its own.
                                    if (lockFlash > 0.01f) {
                                        // SnyggIcon, so it is exactly the size of the icon it replaces —
                                        // a fixed dp value made it noticeably larger than the mic.
                                        SnyggIcon(
                                            elementName = bareIconElementName,
                                            attributes = attributes,
                                            selector = selector,
                                            imageVector = Icons.Default.Lock,
                                            modifier = Modifier.alpha(lockFlash),
                                        )
                                    }
                                    // The Material "GIF" glyph draws small lettering inside a lot of padding;
                                    // scale it up so the "GIF" text is legible at the Smartbar icon size.
                                    val iconModifier = if (action.data.code == KeyCode.IME_UI_MODE_GIF) {
                                        Modifier.scale(1.45f)
                                    } else {
                                        Modifier
                                    }
                                    SnyggIcon(
                                        elementName = bareIconElementName,
                                        attributes = attributes,
                                        selector = selector,
                                        imageVector = imageVector,
                                        // Fades in underneath the lock as it fades out, so the two read as
                                        // one icon turning into the other.
                                        modifier = iconModifier.alpha(1f - lockFlash),
                                    )
                                }
                            } else if (label != null) {
                                SnyggText(
                                    elementName = "$elementName-text",
                                    attributes = attributes,
                                    selector = selector,
                                    text = label,
                                )
                            }
                        }

                        is QuickAction.InsertText -> {
                            SnyggText(
                                elementName = "$elementName-text",
                                attributes = attributes,
                                selector = selector,
                                text = action.data.firstOrNull().toString().ifBlank { "?" },
                            )
                        }
                    }

                    // Render additional info if this is a tile
                    if (isTile) {
                        SnyggText(
                            elementName = "$elementName-text",
                            attributes = attributes,
                            selector = selector,
                            fontSizeMultiplier = OverflowTileLabelScale,
                            // "Transcription provider" is wider than a column of the floating keyboard.
                            autoSizeMinRatio = 0.7f,
                            autoSizeWholeWords = true,
                            text = action.computeDisplayName(evaluator = evaluator),
                        )
                    }
                }
            }
            // What holding this button runs, small in the corner — the same place and the same element
            // the typing keyboard puts a key's hint glyph, so it is themed everywhere already and needs
            // no new Snygg element (which a bundled stylesheet could not name anyway: BundledThemesTest
            // allows only an element and its "-icon"/"-text" children). The hint rule is borrowed for
            // its *colour*; its size is meant for one character and says nothing about the icon this
            // badge has to stay smaller than, so the size is given here instead — an explicit size on
            // a SnyggIcon wins over the themed one.
            //
            // A sibling of the node above, never a child of it: [secondActionGap] clears its disc after
            // everything in that node has been drawn, so a badge inside it was wiped out together with
            // the overlap it was supposed to survive — the pairing simply stopped being visible.
            if (badge != null) {
                Box(modifier = Modifier.align(Alignment.TopEnd).padding(badge.inset)) {
                    SnyggIcon(
                        elementName = FlorisImeUi.KeyHint.elementName,
                        modifier = Modifier.size(badge.size),
                        imageVector = badge.icon,
                    )
                }
            }
            if (reportsMicBounds) {
                StopCountdownRing(
                    shape = rememberSnyggThemeQuery(elementName, attributes, selector).shape(),
                    color = rememberSnyggThemeQuery(iconElementName, attributes, selector).foreground(),
                    modifier = Modifier.matchParentSize(),
                )
            }
        }
    }
}

/**
 * Waits for the finger to leave the key, and reports a finished tap even when the release arrives
 * already consumed.
 *
 * Compose's own `waitForUpOrCancellation` cannot, because `changedToUp()` is defined as
 * `!isConsumed && previousPressed && !pressed`: a consumed release is not recognised as a release at
 * all, so a completed tap comes back as a cancellation. That withdraws the key press instead of
 * finishing it, and then costs the *next* tap as well — the dispatcher still believes the key to be
 * held and drops the following down (#257, #261).
 *
 * The release genuinely does arrive consumed here, and the consumer is [PlainTooltip]. It wraps this
 * button, listens on [PointerEventPass.Initial] — parent before child — and while its tooltip is on
 * screen it consumes every change of the release event, so that dismissing a tooltip does not also
 * press the button underneath it. The tooltip lingers after a press, so the tap that follows one
 * lands inside that window and loses its release; the tooltip then hides and the tap after that
 * works. That is the cleanly alternating dead tap #257 measured, and why it was never reproducible
 * on an emulator, where a mouse drives the tooltip through hover instead. Read out of tooltip
 * 0.2.0-rc02's bytecode on 2026-09-14 — its single `consume()` sits in the Release branch behind an
 * `isTooltipShowing` guard. Nothing in this app consumes the release.
 *
 * So a consumed change is a cancellation only while the finger is still **down** — that is the real
 * "another handler took over the drag" case, and the only one worth abandoning a press for. A
 * consumed *release* is a finished tap.
 *
 * Sliding off a key still aborts it, which is an expectation people bring to every button, but with
 * one touch slop of margin so a thumb rolling a few pixels does not cost the press. That check runs
 * only while pressed too, so it can never turn a release near the edge back into a cancellation —
 * the very failure this function exists to remove.
 *
 * The mic does not come through here on its normal path (it is driven from the window's own touch
 * stream, see [DictateHoldTouch]) — but its fallback does, for a press the window never saw land.
 */
private suspend fun AwaitPointerEventScope.waitForUpOrRealCancellation(): PointerInputChange? {
    val slop = viewConfiguration.touchSlop
    val bounds = Size(extendedTouchPadding.width + slop, extendedTouchPadding.height + slop)
    while (true) {
        val event = awaitPointerEvent()
        if (event.changes.all { it.changedToUpIgnoreConsumed() }) {
            return event.changes[0]
        }
        if (event.changes.any { it.pressed && (it.isConsumed || it.isOutOfBounds(size, bounds)) }) {
            return null
        }
        // The Final pass of this same event, so a handler further out that takes the drag after us is
        // still seen. Again only while the finger is down: this is Compose's own check, narrowed.
        val afterOthers = awaitPointerEvent(PointerEventPass.Final)
        if (afterOthers.changes.any { it.pressed && it.isConsumed }) {
            return null
        }
    }
}

/**
 * Finishes a pointer gesture: a non-null [up] is a normal release (click), null is a cancellation.
 * Without [canTap] the press was taken only for its second action (issue #436), so even a normal
 * release withdraws the key instead of running it.
 */
private fun handleUpOrCancel(
    up: PointerInputChange?,
    press: PressInteraction.Press,
    interactionSource: MutableInteractionSource,
    action: QuickAction,
    context: Context,
    canTap: Boolean,
) {
    if (up != null) {
        up.consume()
        interactionSource.tryEmit(PressInteraction.Release(press))
        if (canTap) action.onPointerUp(context) else action.onPointerCancel(context)
    } else {
        interactionSource.tryEmit(PressInteraction.Cancel(press))
        action.onPointerCancel(context)
    }
}
