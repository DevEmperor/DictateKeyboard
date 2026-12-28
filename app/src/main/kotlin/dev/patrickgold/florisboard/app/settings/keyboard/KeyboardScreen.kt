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

package dev.patrickgold.florisboard.app.settings.keyboard

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardReturn
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Abc
import androidx.compose.material.icons.filled.EmojiSymbols
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.Height
import androidx.compose.material.icons.filled.KeyboardCapslock
import androidx.compose.material.icons.filled.LooksOne
import androidx.compose.material.icons.filled.Merge
import androidx.compose.material.icons.filled.Pin
import androidx.compose.material.icons.filled.SmartButton
import androidx.compose.material.icons.filled.SpaceBar
import androidx.compose.material.icons.filled.StayCurrentLandscape
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.ViewComfy
import androidx.compose.material.icons.filled.ZoomOutMap
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.vectorResource
import dev.patrickgold.florisboard.FlorisImeService
import dev.patrickgold.florisboard.R
import dev.patrickgold.florisboard.app.settings.search.settingsSearchAnchor
import dev.patrickgold.florisboard.app.LocalNavController
import dev.patrickgold.florisboard.app.Routes
import dev.patrickgold.florisboard.app.enumDisplayEntriesOf
import dev.patrickgold.florisboard.ime.input.CapitalizationBehavior
import dev.patrickgold.florisboard.ime.keyboard.SpaceBarMode
import dev.patrickgold.florisboard.ime.landscapeinput.LandscapeInputUiMode
import dev.patrickgold.florisboard.ime.smartbar.IncognitoDisplayMode
import dev.patrickgold.florisboard.ime.text.key.KeyHintMode
import dev.patrickgold.florisboard.ime.text.key.UtilityKeyAction
import dev.patrickgold.florisboard.ime.window.ImeWindowController
import dev.patrickgold.florisboard.lib.compose.FlorisScreen
import dev.patrickgold.florisboard.lib.compose.LocalPreviewFieldController
import dev.patrickgold.florisboard.lib.util.InputMethodUtils
import dev.patrickgold.jetpref.datastore.ui.DialogSliderPreference
import dev.patrickgold.jetpref.datastore.ui.ExperimentalJetPrefDatastoreUi
import dev.patrickgold.jetpref.datastore.ui.ListPreference
import dev.patrickgold.jetpref.datastore.ui.Preference
import dev.patrickgold.jetpref.datastore.ui.PreferenceGroup
import dev.patrickgold.jetpref.datastore.ui.SwitchPreference
import org.florisboard.lib.compose.stringRes

@OptIn(ExperimentalJetPrefDatastoreUi::class)
@Composable
fun KeyboardScreen() = FlorisScreen {
    title = stringRes(R.string.settings__keyboard__title)
    previewFieldVisible = true

    val navController = LocalNavController.current

    content {
        PreferenceGroup(title = stringRes(R.string.pref__keyboard__group_keys__label)) {
            SwitchPreference(
                prefs.keyboard.numberRow,
                icon = Icons.Default.LooksOne,
                modifier = Modifier.settingsSearchAnchor("pref__keyboard__number_row__label"),
                title = stringRes(R.string.pref__keyboard__number_row__label),
                summary = stringRes(R.string.pref__keyboard__number_row__summary),
            )
            ListPreference(
                listPref = prefs.keyboard.hintedNumberRowMode,
                switchPref = prefs.keyboard.hintedNumberRowEnabled,
                icon = Icons.Default.Pin,
                modifier = Modifier.settingsSearchAnchor("pref__keyboard__hinted_number_row_mode__label"),
                title = stringRes(R.string.pref__keyboard__hinted_number_row_mode__label),
                summarySwitchDisabled = stringRes(R.string.state__disabled),
                entries = enumDisplayEntriesOf(KeyHintMode::class),
                enabledIf = { prefs.keyboard.numberRow.isFalse() }
            )
            ListPreference(
                listPref = prefs.keyboard.hintedSymbolsMode,
                switchPref = prefs.keyboard.hintedSymbolsEnabled,
                icon = Icons.Default.Tag,
                modifier = Modifier.settingsSearchAnchor("pref__keyboard__hinted_symbols_mode__label"),
                title = stringRes(R.string.pref__keyboard__hinted_symbols_mode__label),
                summarySwitchDisabled = stringRes(R.string.state__disabled),
                entries = enumDisplayEntriesOf(KeyHintMode::class),
            )
            // Next to the symbol hints, which page 1 feeds when it is the user's own (issue #342).
            Preference(
                icon = Icons.Default.EmojiSymbols,
                modifier = Modifier.settingsSearchAnchor("settings__custom_symbols__title"),
                title = stringRes(R.string.settings__custom_symbols__title),
                summary = customSymbolsSummary(),
                onClick = { navController.navigate(Routes.Settings.CustomSymbols) },
            )
            SwitchPreference(
                prefs.keyboard.utilityKeyEnabled,
                icon = Icons.Default.SmartButton,
                modifier = Modifier.settingsSearchAnchor("pref__keyboard__utility_key_enabled__label"),
                title = stringRes(R.string.pref__keyboard__utility_key_enabled__label),
                summary = stringRes(R.string.pref__keyboard__utility_key_enabled__summary),
            )
            ListPreference(
                prefs.keyboard.utilityKeyAction,
                icon = Icons.Default.TouchApp,
                modifier = Modifier.settingsSearchAnchor("pref__keyboard__utility_key_action__label"),
                title = stringRes(R.string.pref__keyboard__utility_key_action__label),
                entries = enumDisplayEntriesOf(UtilityKeyAction::class),
                visibleIf = { prefs.keyboard.utilityKeyEnabled isEqualTo true },
            )
            ListPreference(
                prefs.keyboard.spaceBarMode,
                icon = Icons.Default.SpaceBar,
                modifier = Modifier.settingsSearchAnchor("pref__keyboard__space_bar_mode__label"),
                title = stringRes(R.string.pref__keyboard__space_bar_mode__label),
                entries = enumDisplayEntriesOf(SpaceBarMode::class),
            )
            ListPreference(
                prefs.keyboard.capitalizationBehavior,
                icon = Icons.Default.KeyboardCapslock,
                modifier = Modifier.settingsSearchAnchor("pref__keyboard__capitalization_behavior__label"),
                title = stringRes(R.string.pref__keyboard__capitalization_behavior__label),
                entries = enumDisplayEntriesOf(CapitalizationBehavior::class),
            )
            ListPreference(
                listPref = prefs.keyboard.incognitoDisplayMode,
                icon = ImageVector.vectorResource(id = R.drawable.ic_incognito),
                modifier = Modifier.settingsSearchAnchor("pref__keyboard__incognito_indicator__label"),
                title = stringRes(R.string.pref__keyboard__incognito_indicator__label),
                entries = enumDisplayEntriesOf(IncognitoDisplayMode::class),
            )
        }

        PreferenceGroup(title = stringRes(R.string.pref__keyboard__group_layout__label)) {
            ListPreference(
                prefs.keyboard.landscapeInputUiMode,
                icon = Icons.Default.StayCurrentLandscape,
                modifier = Modifier.settingsSearchAnchor("pref__keyboard__landscape_input_ui_mode__label"),
                title = stringRes(R.string.pref__keyboard__landscape_input_ui_mode__label),
                entries = enumDisplayEntriesOf(LandscapeInputUiMode::class),
            )
            // Sits next to the key gap on purpose: the two get confused for each other (issue #365),
            // and this is the one that actually makes the letters smaller.
            DialogSliderPreference(
                primaryPref = prefs.keyboard.fontSizeMultiplierPortrait,
                secondaryPref = prefs.keyboard.fontSizeMultiplierLandscape,
                icon = Icons.Default.FormatSize,
                modifier = Modifier.settingsSearchAnchor("pref__keyboard__font_size_multiplier__label"),
                title = stringRes(R.string.pref__keyboard__font_size_multiplier__label),
                primaryLabel = stringRes(R.string.screen_orientation__portrait),
                secondaryLabel = stringRes(R.string.screen_orientation__landscape),
                valueLabel = { stringRes(R.string.unit__percent__symbol, "v" to it) },
                min = 50,
                max = 150,
                stepIncrement = 5,
            )
            // The keyboard's height is set by dragging, on the keyboard itself. This row used to be missing,
            // so the gap below was taken for it, and it never changes the height (#365). Tapping it opens the
            // keyboard on the preview field with its size handles out, saved per language as always (#418).
            val context = LocalContext.current
            val previewField = LocalPreviewFieldController.current
            val softwareKeyboard = LocalSoftwareKeyboardController.current
            Preference(
                icon = Icons.Default.Height,
                modifier = Modifier.settingsSearchAnchor("pref__keyboard__keyboard_size__label"),
                title = stringRes(R.string.pref__keyboard__keyboard_size__label),
                onClick = {
                    if (InputMethodUtils.isFlorisboardSelected(context)) {
                        ImeWindowController.requestEditor(FlorisImeService.windowControllerOrNull())
                        previewField?.focusRequester?.requestFocus()
                        softwareKeyboard?.show()
                    } else {
                        // Another keyboard would come up without any handles to drag.
                        InputMethodUtils.showImePicker(context)
                    }
                },
            )
            // The factor scales a 2dp horizontal / 5dp vertical base, so the old 50-150 % moved the gap
            // by a single dp and read as doing nothing at all (issue #365). 0-300 % spans no gap to a
            // clearly wide one; the margin is capped against the key cell in ImeWindowSpec.
            DialogSliderPreference(
                primaryPref = prefs.keyboard.keySpacingVertical,
                secondaryPref = prefs.keyboard.keySpacingHorizontal,
                icon = Icons.Default.ViewComfy,
                modifier = Modifier.settingsSearchAnchor("pref__keyboard__key_spacing__label"),
                title = stringRes(R.string.pref__keyboard__key_spacing__label),
                primaryLabel = stringRes(R.string.screen_orientation__vertical),
                secondaryLabel = stringRes(R.string.screen_orientation__horizontal),
                valueLabel = { stringRes(R.string.unit__percent__symbol, "v" to it) },
                summary = { vertical, horizontal ->
                    stringRes(
                        R.string.pref__keyboard__key_spacing__summary,
                        "v" to vertical, "h" to horizontal,
                    )
                },
                min = 0,
                max = 300,
                stepIncrement = 5,
            )
        }

        PreferenceGroup(title = stringRes(R.string.pref__keyboard__group_keypress__label)) {
            Preference(
                icon = Icons.AutoMirrored.Filled.VolumeUp,
                modifier = Modifier.settingsSearchAnchor("settings__input_feedback__title"),
                title = stringRes(R.string.settings__input_feedback__title),
                onClick = { navController.navigate(Routes.Settings.InputFeedback) },
            )
            SwitchPreference(
                prefs.keyboard.popupEnabled,
                icon = Icons.Default.ZoomOutMap,
                modifier = Modifier.settingsSearchAnchor("pref__keyboard__popup_enabled__label"),
                title = stringRes(R.string.pref__keyboard__popup_enabled__label),
                summary = stringRes(R.string.pref__keyboard__popup_enabled__summary),
            )
            SwitchPreference(
                prefs.keyboard.mergeHintPopupsEnabled,
                icon = Icons.Default.Merge,
                modifier = Modifier.settingsSearchAnchor("pref__keyboard__merge_hint_popups_enabled__label"),
                title = stringRes(R.string.pref__keyboard__merge_hint_popups_enabled__label),
                summary = stringRes(R.string.pref__keyboard__merge_hint_popups_enabled__summary),
            )
            DialogSliderPreference(
                prefs.keyboard.longPressDelay,
                icon = Icons.Default.Timer,
                modifier = Modifier.settingsSearchAnchor("pref__keyboard__long_press_delay__label"),
                title = stringRes(R.string.pref__keyboard__long_press_delay__label),
                valueLabel = { stringRes(R.string.unit__milliseconds__symbol, "v" to it) },
                min = 100,
                max = 700,
                stepIncrement = 10,
            )
            SwitchPreference(
                prefs.keyboard.spaceBarSwitchesToCharacters,
                icon = Icons.Default.Abc,
                modifier = Modifier.settingsSearchAnchor("pref__keyboard__space_bar_switches_to_characters__label"),
                title = stringRes(R.string.pref__keyboard__space_bar_switches_to_characters__label),
                summary = stringRes(R.string.pref__keyboard__space_bar_switches_to_characters__summary),
            )
            SwitchPreference(
                prefs.keyboard.enterSendsKeyPress,
                icon = Icons.AutoMirrored.Filled.KeyboardReturn,
                modifier = Modifier.settingsSearchAnchor("pref__keyboard__enter_sends_key_press__label"),
                title = stringRes(R.string.pref__keyboard__enter_sends_key_press__label),
                summary = stringRes(R.string.pref__keyboard__enter_sends_key_press__summary),
            )
        }
    }
}
