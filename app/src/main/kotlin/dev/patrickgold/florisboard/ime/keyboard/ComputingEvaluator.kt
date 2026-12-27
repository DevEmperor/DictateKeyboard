/*
 * Copyright (C) 2021-2025 The FlorisBoard Contributors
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

package dev.patrickgold.florisboard.ime.keyboard

import android.content.Context
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Numbers
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.Gif
import androidx.compose.material.icons.automirrored.filled.ArrowRightAlt
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.KeyboardReturn
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.automirrored.filled.WrapText
import androidx.compose.material.icons.automirrored.outlined.Assignment
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.ContentPasteGo
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.HighlightAlt
import androidx.compose.material.icons.filled.FontDownload
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.KeyboardCapslock
import androidx.compose.material.icons.filled.KeyboardAlt
import androidx.compose.material.icons.filled.KeyboardHide
import androidx.compose.material.icons.filled.KeyboardVoice
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.VerticalAlignBottom
import androidx.compose.material.icons.filled.VerticalAlignTop
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.SentimentSatisfiedAlt
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SettingsVoice
import androidx.compose.material.icons.filled.SpaceBar
import androidx.compose.material.icons.filled.VerticalSplit
import androidx.compose.material.icons.filled.Stop
import androidx.compose.ui.graphics.vector.ImageVector
import dev.patrickgold.florisboard.FlorisImeService
import dev.patrickgold.florisboard.R
import dev.patrickgold.florisboard.ime.core.DisplayLanguageNamesIn
import dev.patrickgold.florisboard.ime.core.Subtype
import dev.patrickgold.florisboard.ime.editor.FlorisEditorInfo
import dev.patrickgold.florisboard.ime.editor.ImeOptions
import dev.patrickgold.florisboard.ime.input.InputShiftState
import dev.patrickgold.florisboard.ime.text.key.KeyCode
import dev.patrickgold.florisboard.ime.text.key.KeyType
import dev.patrickgold.florisboard.ime.text.keyboard.DevanagariBase
import dev.patrickgold.florisboard.ime.window.ImeWindowMode
import dev.patrickgold.florisboard.lib.FlorisLocale
import dev.patrickgold.florisboard.lib.compose.vectorResource
import org.florisboard.lib.compose.icons.ForwardDelete
import org.florisboard.lib.compose.icons.Sticker

interface ComputingEvaluator {
    val version: Int

    val keyboard: Keyboard

    val editorInfo: FlorisEditorInfo

    val state: KeyboardState

    val subtype: Subtype

    /** True while a KLIPY GIF search is being typed, so the Enter key shows a search icon. */
    val isGifSearchActive: Boolean
        get() = false

    /**
     * The Devanagari consonant waiting for a vowel sign, or [DevanagariBase.NONE] (issue #315). Turns the
     * vowel row of an Indic layout into a matra row while a consonant is pending.
     *
     * A string rather than a code point, because a nukta belongs to the base: after क़ the keys have to
     * preview क़ा, not का.
     */
    val devanagariBase: String
        get() = DevanagariBase.NONE

    fun context(): Context?

    fun displayLanguageNamesIn(): DisplayLanguageNamesIn

    /** Whether Enter is a key press, which turns its long-press entry into the line break (see KeyboardManager). */
    fun enterSendsKeyPress(): Boolean = false

    fun evaluateEnabled(data: KeyData): Boolean

    fun evaluateVisible(data: KeyData): Boolean

    fun isSlot(data: KeyData): Boolean

    fun slotData(data: KeyData): KeyData?
}

object DefaultComputingEvaluator : ComputingEvaluator {
    override val version = -1

    override val keyboard = PlaceholderLoadingKeyboard

    override val editorInfo = FlorisEditorInfo.Unspecified

    override val state = KeyboardState.new()

    override val subtype = Subtype.DEFAULT

    override fun context(): Context? = null

    override fun displayLanguageNamesIn() = DisplayLanguageNamesIn.NATIVE_LOCALE

    override fun evaluateEnabled(data: KeyData): Boolean = true

    override fun evaluateVisible(data: KeyData): Boolean = true

    override fun isSlot(data: KeyData): Boolean = false

    override fun slotData(data: KeyData): KeyData? = null
}

private var cachedDisplayNameState = Triple(FlorisLocale.ROOT, DisplayLanguageNamesIn.SYSTEM_LOCALE, "")

/**
 * Compute language name with a cache to prevent repetitive calling of `locale.displayName()`, which invokes the
 * underlying `LocaleNative.getLanguageName()` method and in turn uses the rather slow ICU data table to look up the
 * language name. This only caches the last display name, but that's more than enough, as a one-time re-computation when
 * the subtype changes does not hurt, the repetitive computation for the same language hurts.
 */
private fun computeLanguageDisplayName(locale: FlorisLocale, displayLanguageNamesIn: DisplayLanguageNamesIn): String {
    val (cachedLocale, cachedDisplayLanguageNamesIn, cachedDisplayName) = cachedDisplayNameState
    if (cachedLocale == locale && cachedDisplayLanguageNamesIn == displayLanguageNamesIn) {
        return cachedDisplayName
    }
    val displayName = when (displayLanguageNamesIn) {
        DisplayLanguageNamesIn.SYSTEM_LOCALE -> locale.displayName()
        DisplayLanguageNamesIn.NATIVE_LOCALE -> locale.displayName(locale)
    }
    cachedDisplayNameState = Triple(locale, displayLanguageNamesIn, displayName)
    return displayName
}

fun ComputingEvaluator.computeLabel(data: KeyData): String? {
    val evaluator = this
    return if (data.type == KeyType.CHARACTER && data.code != KeyCode.SPACE && data.code != KeyCode.CJK_SPACE
        && data.code != KeyCode.HALF_SPACE && data.code != KeyCode.KESHIDA || data.type == KeyType.NUMERIC
    ) {
        data.asString(isForDisplay = true)
    } else {
        when (data.code) {
            KeyCode.PHONE_PAUSE -> evaluator.context()?.getString(R.string.key__phone_pause)
            KeyCode.PHONE_WAIT -> evaluator.context()?.getString(R.string.key__phone_wait)
            KeyCode.SPACE, KeyCode.CJK_SPACE -> {
                when (evaluator.keyboard.mode) {
                    KeyboardMode.CHARACTERS -> evaluator.subtype.primaryLocale.let { locale ->
                        computeLanguageDisplayName(locale, evaluator.displayLanguageNamesIn())
                    }
                    else -> null
                }
            }
            KeyCode.IME_UI_MODE_TEXT,
            KeyCode.VIEW_CHARACTERS -> {
                evaluator.context()?.getString(R.string.key__view_characters)
            }
            KeyCode.VIEW_NUMERIC,
            KeyCode.VIEW_NUMERIC_ADVANCED -> {
                evaluator.context()?.getString(R.string.key__view_numeric)
            }
            KeyCode.VIEW_PHONE -> {
                evaluator.context()?.getString(R.string.key__view_phone)
            }
            KeyCode.VIEW_PHONE2 -> {
                evaluator.context()?.getString(R.string.key__view_phone2)
            }
            KeyCode.VIEW_SYMBOLS -> {
                evaluator.context()?.getString(R.string.key__view_symbols)
            }
            KeyCode.VIEW_SYMBOLS2 -> {
                evaluator.context()?.getString(R.string.key__view_symbols2)
            }
            KeyCode.HALF_SPACE -> {
                evaluator.context()?.getString(R.string.key__view_half_space)
            }
            KeyCode.KESHIDA -> {
                evaluator.context()?.getString(R.string.key__view_keshida)
            }
            else -> null
        }
    }
}

fun ComputingEvaluator.computeImageVector(data: KeyData): ImageVector? {
    val evaluator = this
    return when (data.code) {
        KeyCode.ARROW_LEFT -> {
            Icons.AutoMirrored.Filled.KeyboardArrowLeft
        }
        KeyCode.ARROW_RIGHT -> {
            Icons.AutoMirrored.Filled.KeyboardArrowRight
        }
        KeyCode.ARROW_UP -> {
            Icons.Default.KeyboardArrowUp
        }
        KeyCode.ARROW_DOWN -> {
            Icons.Default.KeyboardArrowDown
        }
        // Jump to the very start or end of the field (issue #335). Vertical icons on purpose: the jump
        // is vertical too — it leaves the line — and unlike the horizontal pair these carry no
        // handedness, so they read the same in a right-to-left script.
        KeyCode.MOVE_START_OF_PAGE -> {
            Icons.Default.VerticalAlignTop
        }
        KeyCode.MOVE_END_OF_PAGE -> {
            Icons.Default.VerticalAlignBottom
        }
        KeyCode.CLIPBOARD_COPY -> {
            Icons.Default.ContentCopy
        }
        KeyCode.CLIPBOARD_CUT -> {
            Icons.Default.ContentCut
        }
        KeyCode.CLIPBOARD_PASTE -> {
            Icons.Default.ContentPasteGo
        }
        KeyCode.CLIPBOARD_SELECT_ALL -> {
            Icons.Default.SelectAll
        }
        // The "Select" toggle of the editing panel (issue #386): after it, the arrows drag a selection
        // instead of moving the cursor. A marquee with a pointer, because that is the gesture it stands
        // in for — deliberately not the filled SelectAll square next to it, which means *everything*.
        KeyCode.CLIPBOARD_SELECT -> {
            Icons.Default.HighlightAlt
        }
        KeyCode.CLIPBOARD_CLEAR_PRIMARY_CLIP -> {
            Icons.Default.DeleteSweep
        }
        KeyCode.COMPACT_LAYOUT_TO_LEFT,
        KeyCode.COMPACT_LAYOUT_TO_RIGHT,
        KeyCode.TOGGLE_COMPACT_LAYOUT -> {
            context()?.vectorResource(id = R.drawable.ic_accessibility_one_handed)
        }
        // One icon for both directions (issue #362), the way the one-handed toggle does it: the keyboard
        // right below the button is either split or it is not, and no icon says that better.
        KeyCode.SPLIT_LAYOUT -> {
            Icons.Default.VerticalSplit
        }
        // One icon for both states on purpose (issue #333), the way the one-handed toggle does it: the
        // digit row sits directly under this button, so whether it is there is the plainest feedback
        // available and an icon that also flips would only say it twice.
        KeyCode.TOGGLE_NUMBER_ROW -> {
            Icons.Default.Numbers
        }
        // The number pad, reachable from the Smartbar since issue #388. Only there: on the keyboard this
        // key has always worn a 2×2 block of digits as its label — "1 2 / 3 4", which is what the symbol
        // layer shows and what people recognise — and that label is two lines of tiny text inside a round
        // Smartbar button. A dial pad rather than the "#" of the number-row toggle right above, because
        // the two are easy to confuse and do very different things: one folds a row away, the other
        // replaces the whole keyboard.
        KeyCode.VIEW_NUMERIC_ADVANCED -> {
            Icons.Default.Dialpad.takeIf { evaluator.keyboard.mode == KeyboardMode.SMARTBAR_QUICK_ACTIONS }
        }
        KeyCode.TOGGLE_FLOATING_WINDOW -> {
            val enabledIcon = context()?.vectorResource(id = R.drawable.ic_floating_keyboard)
            val disabledIcon = context()?.vectorResource(id = R.drawable.ic_floating_keyboard_disable)
            val windowController = FlorisImeService.windowControllerOrNull() ?: return enabledIcon
            when (windowController.activeWindowConfig.value.mode) {
                ImeWindowMode.FIXED -> enabledIcon
                ImeWindowMode.FLOATING -> disabledIcon
            }
        }
        KeyCode.TOGGLE_RESIZE_MODE -> {
            context()?.vectorResource(id = R.drawable.ic_resize)
        }
        KeyCode.IME_HIDE_UI -> {
            Icons.Default.KeyboardHide
        }
        KeyCode.DELETE -> {
            Icons.AutoMirrored.Outlined.Backspace
        }
        KeyCode.ENTER -> {
            val imeOptions = evaluator.editorInfo.imeOptions
            val inputAttributes = evaluator.editorInfo.inputAttributes
            if (evaluator.isGifSearchActive) {
                // Enter runs the GIF search → show a magnifier instead of a return arrow.
                Icons.Default.Search
            } else if (imeOptions.flagNoEnterAction || inputAttributes.flagTextMultiLine) {
                Icons.AutoMirrored.Filled.KeyboardReturn
            } else {
                when (imeOptions.action) {
                    ImeOptions.Action.DONE -> Icons.Default.Done
                    ImeOptions.Action.GO -> Icons.AutoMirrored.Filled.ArrowRightAlt
                    ImeOptions.Action.NEXT -> Icons.AutoMirrored.Filled.ArrowRightAlt
                    ImeOptions.Action.NONE -> Icons.AutoMirrored.Filled.KeyboardReturn
                    ImeOptions.Action.PREVIOUS -> Icons.AutoMirrored.Filled.ArrowRightAlt
                    ImeOptions.Action.SEARCH -> Icons.Default.Search
                    ImeOptions.Action.SEND -> Icons.AutoMirrored.Filled.Send
                    ImeOptions.Action.UNSPECIFIED -> Icons.AutoMirrored.Filled.KeyboardReturn
                }
            }
        }
        // The return arrow, whatever the field's own action: this variant never sends, searches or moves on —
        // it presses Enter, which is what the arrow means on a keyboard. While Enter itself is the key press,
        // the entry types the line break instead, and shows the wrapping line.
        KeyCode.ENTER_KEY_PRESS -> {
            if (evaluator.enterSendsKeyPress()) {
                Icons.AutoMirrored.Filled.WrapText
            } else {
                Icons.AutoMirrored.Filled.KeyboardReturn
            }
        }
        KeyCode.FORWARD_DELETE -> {
            Icons.AutoMirrored.Default.ForwardDelete
        }
        KeyCode.IME_UI_MODE_MEDIA -> {
            Icons.Default.SentimentSatisfiedAlt
        }
        KeyCode.IME_UI_MODE_CLIPBOARD -> {
            Icons.AutoMirrored.Outlined.Assignment
        }
        KeyCode.IME_UI_MODE_GIF -> {
            Icons.Outlined.Gif
        }
        KeyCode.IME_UI_MODE_STICKER -> {
            Icons.Outlined.Sticker
        }
        KeyCode.IME_UI_MODE_EDITING -> {
            Icons.Default.EditNote
        }
        KeyCode.IME_UI_MODE_SCAN -> {
            Icons.Outlined.DocumentScanner
        }
        KeyCode.TRANSLATE -> {
            Icons.Outlined.Translate
        }
        KeyCode.IME_UI_MODE_DICTATE -> {
            when (dev.patrickgold.florisboard.dictate.DictateController.state.value) {
                // While recording: a "send" arrow for batch (tapping submits the recording), but a stop
                // button for real-time (#128) — the text is already being typed live, so tapping just ends
                // the stream (the last chunks + rewording still finish).
                is dev.patrickgold.florisboard.dictate.DictateController.UiState.Recording ->
                    if (dev.patrickgold.florisboard.dictate.DictateController.isRealtimeRecording()) {
                        Icons.Default.Stop
                    } else {
                        Icons.AutoMirrored.Filled.Send
                    }
                // While transcribing or rewording, show a stop button: tapping aborts the in-flight
                // request (e.g. an accidentally sent prompt, issue #192).
                is dev.patrickgold.florisboard.dictate.DictateController.UiState.Transcribing,
                is dev.patrickgold.florisboard.dictate.DictateController.UiState.Rewording -> Icons.Default.Stop
                else -> Icons.Default.Mic
            }
        }
        KeyCode.DICTATE_LIVE_PROMPT -> {
            // Live prompt: record a spoken instruction, then hand it to the rewording model. Sparkle
            // icon (AI) when idle; send arrow while recording; hourglass while the request is running.
            when (dev.patrickgold.florisboard.dictate.DictateController.state.value) {
                is dev.patrickgold.florisboard.dictate.DictateController.UiState.Recording -> Icons.AutoMirrored.Filled.Send
                is dev.patrickgold.florisboard.dictate.DictateController.UiState.Transcribing,
                is dev.patrickgold.florisboard.dictate.DictateController.UiState.Rewording -> Icons.Default.HourglassEmpty
                else -> Icons.Default.AutoAwesome
            }
        }
        KeyCode.DICTATE_PROMPTS -> {
            // Opens the AI rewording-prompt panel. Magic-wand glyph (distinct from the live-prompt
            // sparkle), hourglass while a rewording request is running.
            when (dev.patrickgold.florisboard.dictate.DictateController.state.value) {
                is dev.patrickgold.florisboard.dictate.DictateController.UiState.Rewording -> Icons.Default.HourglassEmpty
                else -> Icons.Default.AutoFixHigh
            }
        }
        KeyCode.DICTATE_REINSERT -> {
            // Re-inserts the last successful dictation; a history glyph signals "bring the last one back".
            Icons.Default.History
        }
        KeyCode.DICTATE_SWITCH_PROVIDER -> {
            // The transcription provider picker (issue #431): a cloud with the swap arrows, the glyph the
            // request itself sketched.
            Icons.Outlined.CloudSync
        }
        KeyCode.DICTATE_CLASSIC_LAYOUT -> {
            // A microphone over a row of keys, which is what that layout is. The plain microphone is the
            // recording itself.
            Icons.Default.SettingsVoice
        }
        KeyCode.LANGUAGE_SWITCH -> {
            Icons.Default.Language
        }
        KeyCode.SYSTEM_PREV_INPUT_METHOD -> {
            // One-tap switch back to the previously used keyboard/IME (issue #122).
            Icons.Default.SwapHoriz
        }
        KeyCode.SYSTEM_INPUT_METHOD_PICKER -> {
            // Opens the system IME picker to choose another keyboard (issue #122).
            Icons.Default.KeyboardAlt
        }
        KeyCode.SETTINGS -> {
            Icons.Default.Settings
        }
        KeyCode.SHIFT -> {
            when (evaluator.state.inputShiftState != InputShiftState.UNSHIFTED) {
                true -> Icons.Default.KeyboardCapslock
                else -> Icons.Default.KeyboardArrowUp
            }
        }
        KeyCode.SPACE, KeyCode.CJK_SPACE -> {
            when (evaluator.keyboard.mode) {
                KeyboardMode.NUMERIC,
                KeyboardMode.NUMERIC_ADVANCED,
                KeyboardMode.PHONE,
                KeyboardMode.PHONE2 -> {
                    Icons.Default.SpaceBar
                }
                else -> null
            }
        }
        KeyCode.UNDO -> {
            Icons.AutoMirrored.Filled.Undo
        }
        KeyCode.REDO -> {
            Icons.AutoMirrored.Filled.Redo
        }
        KeyCode.TOGGLE_ACTIONS_OVERFLOW -> {
            Icons.Default.MoreHoriz
        }
        KeyCode.TOGGLE_INCOGNITO_MODE -> {
            if (evaluator.state.isIncognitoMode) {
                this.context()?.vectorResource(id = R.drawable.ic_incognito)
            } else {
                this.context()?.vectorResource(id = R.drawable.ic_incognito_off)
            }
        }
        KeyCode.KANA_SWITCHER -> {
            if (evaluator.state.isKanaKata) {
                this.context()?.vectorResource(R.drawable.ic_keyboard_kana_switcher_kata)
            } else {
                this.context()?.vectorResource(R.drawable.ic_keyboard_kana_switcher_hira)
            }
        }
        KeyCode.CHAR_WIDTH_SWITCHER -> {
            if (evaluator.state.isCharHalfWidth) {
                this.context()?.vectorResource(R.drawable.ic_keyboard_char_width_switcher_full)
            } else {
                this.context()?.vectorResource(R.drawable.ic_keyboard_char_width_switcher_half)
            }
        }
        KeyCode.CHAR_WIDTH_FULL -> {
            this.context()?.vectorResource(R.drawable.ic_keyboard_char_width_switcher_full)
        }
        KeyCode.CHAR_WIDTH_HALF -> {
            this.context()?.vectorResource(R.drawable.ic_keyboard_char_width_switcher_half)
        }
        KeyCode.DRAG_MARKER -> {
            if (evaluator.state.debugShowDragAndDropHelpers) Icons.Default.Close else null
        }
        KeyCode.NOOP -> {
            Icons.Default.Close
        }
        else -> null
    }
}
