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

package dev.patrickgold.florisboard.app.settings.smartbar

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Reorder
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import dev.patrickgold.florisboard.R
import dev.patrickgold.florisboard.app.LocalNavController
import dev.patrickgold.florisboard.app.Routes
import dev.patrickgold.florisboard.app.settings.search.settingsSearchAnchor
import dev.patrickgold.florisboard.app.enumDisplayEntriesOf
import dev.patrickgold.florisboard.ime.smartbar.CandidatesDisplayMode
import dev.patrickgold.florisboard.ime.smartbar.ExtendedActionsPlacement
import dev.patrickgold.florisboard.ime.smartbar.SmartbarLayout
import dev.patrickgold.florisboard.keyboardManager
import dev.patrickgold.florisboard.lib.compose.FlorisScreen
import dev.patrickgold.florisboard.lib.compose.LocalPreviewFieldController
import dev.patrickgold.florisboard.lib.util.InputMethodUtils
import dev.patrickgold.jetpref.datastore.ui.ListPreference
import dev.patrickgold.jetpref.datastore.ui.Preference
import dev.patrickgold.jetpref.datastore.ui.PreferenceGroup
import dev.patrickgold.jetpref.datastore.ui.SwitchPreference
import org.florisboard.lib.compose.stringRes

@Composable
fun SmartbarScreen() = FlorisScreen {
    title = stringRes(R.string.settings__smartbar__title)
    previewFieldVisible = true

    content {
        val navController = LocalNavController.current
        val context = LocalContext.current
        val keyboardManager by context.keyboardManager()
        val previewField = LocalPreviewFieldController.current
        val softwareKeyboard = LocalSoftwareKeyboardController.current

        SwitchPreference(
            prefs.smartbar.enabled,
            modifier = Modifier.settingsSearchAnchor("pref__smartbar__enabled__label"),
            title = stringRes(R.string.pref__smartbar__enabled__label),
            summary = stringRes(R.string.pref__smartbar__enabled__summary),
        )
        ListPreference(
            listPref = prefs.smartbar.layout,
            modifier = Modifier.settingsSearchAnchor("pref__smartbar__layout__label"),
            title = stringRes(R.string.pref__smartbar__layout__label),
            entries = enumDisplayEntriesOf(SmartbarLayout::class),
            enabledIf = { prefs.smartbar.enabled isEqualTo true },
        )
        // Opens the editor on the keyboard itself, over the preview field, the way "Keyboard size" does.
        Preference(
            icon = Icons.Default.Reorder,
            modifier = Modifier.settingsSearchAnchor("quick_actions_overflow__customize_actions_button"),
            title = stringRes(R.string.quick_actions_overflow__customize_actions_button),
            enabledIf = { prefs.smartbar.enabled isEqualTo true },
            onClick = {
                if (InputMethodUtils.isFlorisboardSelected(context)) {
                    keyboardManager.requestActionsEditor()
                    previewField?.focusRequester?.requestFocus()
                    softwareKeyboard?.show()
                } else {
                    // Another keyboard would come up, and the editor is part of this one.
                    InputMethodUtils.showImePicker(context)
                }
            },
        )
        Preference(
            icon = Icons.Default.TouchApp,
            modifier = Modifier.settingsSearchAnchor("settings__smartbar__second_actions__title"),
            title = stringRes(R.string.settings__smartbar__second_actions__title),
            summary = stringRes(R.string.settings__smartbar__second_actions__summary),
            enabledIf = { prefs.smartbar.enabled isEqualTo true },
            onClick = { navController.navigate(Routes.Settings.SmartbarSecondActions) },
        )

        PreferenceGroup(title = stringRes(R.string.pref__smartbar__group_layout_specific__label)) {
            ListPreference(
                prefs.suggestion.displayMode,
                modifier = Modifier.settingsSearchAnchor("pref__suggestion__display_mode__label"),
                title = stringRes(R.string.pref__suggestion__display_mode__label),
                entries = enumDisplayEntriesOf(CandidatesDisplayMode::class),
                enabledIf = { prefs.smartbar.enabled isEqualTo true },
                visibleIf = { prefs.smartbar.layout isNotEqualTo SmartbarLayout.ACTIONS_ONLY },
            )
            // Shown in the suggestion strip, so it is offered exactly where that strip exists (issue #335).
            SwitchPreference(
                prefs.smartbar.selectionMetrics,
                modifier = Modifier.settingsSearchAnchor("pref__smartbar__selection_metrics__label"),
                title = stringRes(R.string.pref__smartbar__selection_metrics__label),
                summary = stringRes(R.string.pref__smartbar__selection_metrics__summary),
                enabledIf = { prefs.smartbar.enabled isEqualTo true },
                visibleIf = { prefs.smartbar.layout isNotEqualTo SmartbarLayout.ACTIONS_ONLY },
            )
            SwitchPreference(
                prefs.smartbar.flipToggles,
                modifier = Modifier.settingsSearchAnchor("pref__smartbar__flip_toggles__label"),
                title = stringRes(R.string.pref__smartbar__flip_toggles__label),
                summary = stringRes(R.string.pref__smartbar__flip_toggles__summary),
                enabledIf = { prefs.smartbar.enabled isEqualTo true },
                visibleIf = {
                    prefs.smartbar.layout isEqualTo SmartbarLayout.SUGGESTIONS_ACTIONS_SHARED ||
                        prefs.smartbar.layout isEqualTo SmartbarLayout.SUGGESTIONS_ACTIONS_EXTENDED
                },
            )
            // TODO: schedule to remove this preference in the future, but keep it for now so users
            //  know why the setting is not available anymore. Also force enable it for UI display.
            SideEffect {
                // prefs.smartbar.sharedActionsAutoExpandCollapse.set(true)
            }
            SwitchPreference(
                prefs.smartbar.sharedActionsAutoExpandCollapse,
                modifier = Modifier.settingsSearchAnchor("pref__smartbar__shared_actions_auto_expand_collapse__label"),
                title = stringRes(R.string.pref__smartbar__shared_actions_auto_expand_collapse__label),
                summary = "[Since v0.4.1] Always enabled due to UX issues",
                enabledIf = { false },
                visibleIf = { prefs.smartbar.layout isEqualTo SmartbarLayout.SUGGESTIONS_ACTIONS_SHARED },
            )
            ListPreference(
                listPref = prefs.smartbar.extendedActionsPlacement,
                modifier = Modifier.settingsSearchAnchor("pref__smartbar__extended_actions_placement__label"),
                title = stringRes(R.string.pref__smartbar__extended_actions_placement__label),
                entries = enumDisplayEntriesOf(ExtendedActionsPlacement::class),
                enabledIf = { prefs.smartbar.enabled isEqualTo true },
                visibleIf = { prefs.smartbar.layout isEqualTo SmartbarLayout.SUGGESTIONS_ACTIONS_EXTENDED },
            )
        }
    }
}
