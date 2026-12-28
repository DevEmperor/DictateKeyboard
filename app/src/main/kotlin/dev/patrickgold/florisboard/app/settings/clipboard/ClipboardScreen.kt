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

package dev.patrickgold.florisboard.app.settings.clipboard

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AutoDelete
import androidx.compose.material.icons.filled.ClearAll
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.HideSource
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Numbers
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Timer
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.patrickgold.florisboard.R
import dev.patrickgold.florisboard.app.settings.search.settingsSearchAnchor
import dev.patrickgold.florisboard.app.enumDisplayEntriesOf
import dev.patrickgold.florisboard.ime.clipboard.CLIPBOARD_HISTORY_NUM_GRID_COLUMNS_AUTO
import dev.patrickgold.florisboard.ime.clipboard.ClipboardSyncBehavior
import dev.patrickgold.florisboard.lib.compose.FlorisScreen
import dev.patrickgold.jetpref.datastore.ui.DialogSliderPreference
import dev.patrickgold.jetpref.datastore.ui.ExperimentalJetPrefDatastoreUi
import dev.patrickgold.jetpref.datastore.ui.ListPreference
import dev.patrickgold.jetpref.datastore.ui.PreferenceGroup
import dev.patrickgold.jetpref.datastore.ui.SwitchPreference
import org.florisboard.lib.android.AndroidVersion
import org.florisboard.lib.compose.pluralsRes
import org.florisboard.lib.compose.stringRes

@OptIn(ExperimentalJetPrefDatastoreUi::class)
@Composable
fun ClipboardScreen() = FlorisScreen {
    title = stringRes(R.string.settings__clipboard__title)
    previewFieldVisible = true

    content {
        // The history first: it is what nearly everybody opens this page for. Dictate's own clipboard, which
        // used to be the first thing here, is the one switch that can make copy and paste stop working with
        // other apps, so it comes last.
        PreferenceGroup(title = stringRes(R.string.pref__clipboard__group_clipboard_history__label)) {
            SwitchPreference(
                prefs.clipboard.historyEnabled,
                icon = Icons.Default.History,
                modifier = Modifier.settingsSearchAnchor("pref__clipboard__enable_clipboard_history__label"),
                title = stringRes(R.string.pref__clipboard__enable_clipboard_history__label),
                summary = stringRes(R.string.pref__clipboard__enable_clipboard_history__summary),
            )
            DialogSliderPreference(
                primaryPref = prefs.clipboard.historyNumGridColumnsPortrait,
                secondaryPref = prefs.clipboard.historyNumGridColumnsLandscape,
                icon = Icons.Default.GridView,
                modifier = Modifier.settingsSearchAnchor("pref__clipboard__num_history_grid_columns__label"),
                title = stringRes(R.string.pref__clipboard__num_history_grid_columns__label),
                primaryLabel = stringRes(R.string.screen_orientation__portrait),
                secondaryLabel = stringRes(R.string.screen_orientation__landscape),
                valueLabel = { numGridColumns ->
                    if (numGridColumns == CLIPBOARD_HISTORY_NUM_GRID_COLUMNS_AUTO) {
                        stringRes(R.string.general__auto)
                    } else {
                        numGridColumns.toString()
                    }
                },
                min = 0,
                max = 10,
                stepIncrement = 1,
                enabledIf = { prefs.clipboard.historyEnabled isEqualTo true },
            )
            SwitchPreference(
                prefs.clipboard.historyPinnedOnTop,
                icon = Icons.Default.PushPin,
                modifier = Modifier.settingsSearchAnchor("pref__clipboard__history_pinned_on_top__label"),
                title = stringRes(R.string.pref__clipboard__history_pinned_on_top__label),
                enabledIf = { prefs.clipboard.historyEnabled isEqualTo true },
            )
            SwitchPreference(
                prefs.clipboard.historyAutoCleanOldEnabled,
                icon = Icons.Default.AutoDelete,
                modifier = Modifier.settingsSearchAnchor("pref__clipboard__clean_up_old__label"),
                title = stringRes(R.string.pref__clipboard__clean_up_old__label),
                enabledIf = { prefs.clipboard.historyEnabled isEqualTo true },
            )
            DialogSliderPreference(
                prefs.clipboard.historyAutoCleanOldAfter,
                icon = Icons.Default.Timer,
                modifier = Modifier.settingsSearchAnchor("pref__clipboard__clean_up_after__label"),
                title = stringRes(R.string.pref__clipboard__clean_up_after__label),
                valueLabel = { pluralsRes(R.plurals.unit__minutes__written, it, "v" to it) },
                min = 0,
                max = 120,
                stepIncrement = 5,
                enabledIf = { prefs.clipboard.historyEnabled isEqualTo true && prefs.clipboard.historyAutoCleanOldEnabled isEqualTo true },
            )
            SwitchPreference(
                prefs.clipboard.historyAutoCleanSensitiveEnabled,
                icon = Icons.Default.PrivacyTip,
                modifier = Modifier.settingsSearchAnchor("pref__clipboard__auto_clean_sensitive__label"),
                title = stringRes(R.string.pref__clipboard__auto_clean_sensitive__label),
                enabledIf = { prefs.clipboard.historyEnabled isEqualTo true },
                visibleIf = { AndroidVersion.ATLEAST_API33_T },
            )
            DialogSliderPreference(
                prefs.clipboard.historyAutoCleanSensitiveAfter,
                icon = Icons.Default.HourglassEmpty,
                modifier = Modifier.settingsSearchAnchor("pref__clipboard__auto_clean_sensitive_after__label"),
                title = stringRes(R.string.pref__clipboard__auto_clean_sensitive_after__label),
                valueLabel = { pluralsRes(R.plurals.unit__seconds__written, it, "v" to it) },
                min = 0,
                max = 300,
                stepIncrement = 10,
                enabledIf = { prefs.clipboard.historyEnabled isEqualTo true && prefs.clipboard.historyAutoCleanSensitiveEnabled isEqualTo true },
                visibleIf = { AndroidVersion.ATLEAST_API33_T },
            )
            SwitchPreference(
                prefs.clipboard.historySizeLimitEnabled,
                icon = Icons.Default.FormatListNumbered,
                modifier = Modifier.settingsSearchAnchor("pref__clipboard__limit_history_size__label"),
                title = stringRes(R.string.pref__clipboard__limit_history_size__label),
                enabledIf = { prefs.clipboard.historyEnabled isEqualTo true },
            )
            DialogSliderPreference(
                prefs.clipboard.historySizeLimit,
                icon = Icons.Default.Numbers,
                modifier = Modifier.settingsSearchAnchor("pref__clipboard__max_history_size__label"),
                title = stringRes(R.string.pref__clipboard__max_history_size__label),
                valueLabel = { pluralsRes(R.plurals.unit__items__written, it, "v" to it) },
                min = 5,
                max = 100,
                stepIncrement = 5,
                enabledIf = { prefs.clipboard.historyEnabled isEqualTo true && prefs.clipboard.historySizeLimitEnabled isEqualTo true },
            )

            SwitchPreference(
                prefs.clipboard.historyHideOnPaste,
                icon = Icons.Default.HideSource,
                modifier = Modifier.settingsSearchAnchor("pref__clipboard__history_hide_on_paste__label"),
                title = stringRes(R.string.pref__clipboard__history_hide_on_paste__label),
                enabledIf = { prefs.clipboard.historyEnabled isEqualTo true }
            )
            SwitchPreference(
                prefs.clipboard.historyHideOnNextTextField,
                icon = Icons.Default.TextFields,
                modifier = Modifier.settingsSearchAnchor("pref__clipboard__history_hide_on_next_text_field__label"),
                title = stringRes(R.string.pref__clipboard__history_hide_on_next_text_field__label),
                enabledIf = { prefs.clipboard.historyEnabled isEqualTo true }
            )

            SwitchPreference(
                prefs.clipboard.clearPrimaryClipAffectsHistoryIfUnpinned,
                icon = Icons.Default.ClearAll,
                modifier = Modifier.settingsSearchAnchor("pref__clipboard__clear_primary_clip_affects_history_if_unpinned__label"),
                title = stringRes(R.string.pref__clipboard__clear_primary_clip_affects_history_if_unpinned__label),
                summary = stringRes(R.string.pref__clipboard__clear_primary_clip_affects_history_if_unpinned__summary),
                enabledIf = { prefs.clipboard.historyEnabled isEqualTo true },
            )
        }

        PreferenceGroup(title = stringRes(R.string.pref__clipboard__group_clipboard_suggestion__label)) {
            SwitchPreference(
                prefs.clipboard.suggestionEnabled,
                icon = Icons.Default.Lightbulb,
                modifier = Modifier.settingsSearchAnchor("pref__clipboard__suggestion_enabled__label"),
                title = stringRes(R.string.pref__clipboard__suggestion_enabled__label),
                summary = stringRes(R.string.pref__clipboard__suggestion_enabled__summary),
            )
            SwitchPreference(
                prefs.clipboard.suggestionShowExtracted,
                icon = Icons.Default.Link,
                modifier = Modifier.settingsSearchAnchor("pref__clipboard__suggestion_show_extracted__label"),
                title = stringRes(R.string.pref__clipboard__suggestion_show_extracted__label),
                enabledIf = { prefs.clipboard.suggestionEnabled isEqualTo true },
            )
            DialogSliderPreference(
                prefs.clipboard.suggestionTimeout,
                icon = Icons.Default.Timer,
                modifier = Modifier.settingsSearchAnchor("pref__clipboard__suggestion_timeout__label"),
                title = stringRes(R.string.pref__clipboard__suggestion_timeout__label),
                valueLabel = { stringRes(R.string.pref__clipboard__suggestion_timeout__summary, "v" to it) },
                min = 30,
                max = 300,
                stepIncrement = 5,
                enabledIf = { prefs.clipboard.suggestionEnabled isEqualTo true },
            )
        }

        PreferenceGroup(title = stringRes(R.string.pref__clipboard__group_copy_paste__label)) {
            // Applies to every way of pasting there is — the key, the panel and the suggestion chip (issue #329).
            SwitchPreference(
                prefs.clipboard.stripTrackingParams,
                icon = Icons.Default.LinkOff,
                modifier = Modifier.settingsSearchAnchor("pref__clipboard__strip_tracking_params__label"),
                title = stringRes(R.string.pref__clipboard__strip_tracking_params__label),
                summary = stringRes(R.string.pref__clipboard__strip_tracking_params__summary),
            )
            // The counterpart on the way out: cut and copy alike, whichever button was used (issue #335).
            SwitchPreference(
                prefs.clipboard.trimOnCopy,
                icon = Icons.Default.ContentCut,
                modifier = Modifier.settingsSearchAnchor("pref__clipboard__trim_on_copy__label"),
                title = stringRes(R.string.pref__clipboard__trim_on_copy__label),
                summary = stringRes(R.string.pref__clipboard__trim_on_copy__summary),
            )
        }

        PreferenceGroup(title = stringRes(R.string.pref__clipboard__group_internal__label)) {
            SwitchPreference(
                prefs.clipboard.useInternalClipboard,
                icon = Icons.Default.ContentPaste,
                modifier = Modifier.settingsSearchAnchor("pref__clipboard__use_internal_clipboard__label"),
                title = stringRes(R.string.pref__clipboard__use_internal_clipboard__label),
                summary = stringRes(R.string.pref__clipboard__use_internal_clipboard__summary),
            )
            ListPreference(
                prefs.clipboard.syncToFloris,
                icon = Icons.AutoMirrored.Filled.Login,
                modifier = Modifier.settingsSearchAnchor("pref__clipboard__sync_from_system_clipboard__label"),
                title = stringRes(R.string.pref__clipboard__sync_from_system_clipboard__label),
                entries = enumDisplayEntriesOf(ClipboardSyncBehavior::class),
                enabledIf = { prefs.clipboard.useInternalClipboard isEqualTo true },
            )
            ListPreference(
                prefs.clipboard.syncToSystem,
                icon = Icons.AutoMirrored.Filled.Logout,
                modifier = Modifier.settingsSearchAnchor("pref__clipboard__sync_to_system_clipboard__label"),
                title = stringRes(R.string.pref__clipboard__sync_to_system_clipboard__label),
                entries = enumDisplayEntriesOf(ClipboardSyncBehavior::class),
                enabledIf = { prefs.clipboard.useInternalClipboard isEqualTo true },
            )
        }
    }
}
