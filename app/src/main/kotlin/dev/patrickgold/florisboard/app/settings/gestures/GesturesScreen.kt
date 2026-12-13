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

package dev.patrickgold.florisboard.app.settings.gestures

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Switch
import androidx.compose.runtime.getValue
import androidx.compose.ui.semantics.Role
import dev.patrickgold.jetpref.datastore.model.collectAsState
import dev.patrickgold.jetpref.material.ui.JetPrefListItem
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import dev.patrickgold.florisboard.ime.text.gestures.GlideLearningStore
import dev.patrickgold.jetpref.datastore.ui.Preference
import kotlinx.coroutines.launch
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.patrickgold.florisboard.R
import dev.patrickgold.florisboard.app.settings.search.settingsSearchAnchor
import dev.patrickgold.florisboard.app.enumDisplayEntriesOf
import dev.patrickgold.florisboard.ime.text.gestures.SwipeAction
import dev.patrickgold.florisboard.lib.compose.FlorisScreen
import dev.patrickgold.jetpref.datastore.ui.DialogSliderPreference
import dev.patrickgold.jetpref.datastore.ui.ExperimentalJetPrefDatastoreUi
import dev.patrickgold.jetpref.datastore.ui.ListPreference
import dev.patrickgold.jetpref.datastore.ui.PreferenceGroup
import dev.patrickgold.jetpref.datastore.ui.SwitchPreference
import org.florisboard.lib.compose.FlorisInfoCard
import org.florisboard.lib.compose.stringRes

@OptIn(ExperimentalJetPrefDatastoreUi::class)
@Composable
fun GesturesScreen() = FlorisScreen {
    title = stringRes(R.string.settings__gestures__title)
    previewFieldVisible = true

    content {
        val context = LocalContext.current.applicationContext
        val scope = rememberCoroutineScope()
        val reset = remember { mutableStateOf(false) }
        if (reset.value) {
            AlertDialog(
                onDismissRequest = { reset.value = false },
                title = { Text(stringRes(R.string.glide_reset)) },
                text = { Text(stringRes(R.string.glide_reset_summary)) },
                confirmButton = {
                    TextButton(onClick = {
                        scope.launch {
                            GlideLearningStore.clear(context)
                            reset.value = false
                        }
                    }) { Text(stringRes(R.string.action__reset)) }
                },
                dismissButton = {
                    TextButton(onClick = { reset.value = false }) { Text(stringRes(R.string.action__cancel)) }
                },
            )
        }
        PreferenceGroup(title = stringRes(R.string.pref__glide__title)) {
            val adaptive by prefs.glide.adaptiveLearning.collectAsState()
            val independent by prefs.glide.independentLearning.collectAsState()
            val words by prefs.suggestion.learnTypedWords.collectAsState()
            val dictionary by prefs.dictionary.enableFlorisUserDictionary.collectAsState()
            val glideEnabled by prefs.glide.enabled.collectAsState()
            val enhanced by prefs.glide.enhanced.collectAsState()
            val learning = adaptive && (independent || (words && dictionary)) && glideEnabled && enhanced
            JetPrefListItem(
                modifier = Modifier.settingsSearchAnchor("glide_adaptiveLearning").toggleable(value = learning, role = Role.Switch) { on ->
                    scope.launch {
                        if (on) {
                            prefs.glide.enabled.set(true)
                            prefs.glide.enhanced.set(true)
                            prefs.smartbar.enabled.set(true)
                            prefs.glide.independentLearning.set(true)
                        }
                        prefs.glide.adaptiveLearning.set(on)
                    }
                },
                text = stringRes(R.string.glide_adaptiveLearning),
                secondaryText = stringRes(R.string.glide_adaptiveLearning_summary),
                trailing = { Switch(checked = learning, onCheckedChange = null) },
            )
            if (!learning) {
                SwitchPreference(
                    prefs.glide.enabled,
                    modifier = Modifier.settingsSearchAnchor("pref__glide__enabled__label"),
                    title = stringRes(R.string.pref__glide__enabled__label),
                    summary = stringRes(R.string.pref__glide__enabled__summary),
                )
                SwitchPreference(
                    prefs.glide.enhanced,
                    title = stringRes(R.string.glide_enhanced),
                    summary = stringRes(R.string.glide_enhanced_summary),
                    enabledIf = { prefs.glide.enabled isEqualTo true },
                )
            }
            SwitchPreference(
                prefs.glide.contextual,
                title = stringRes(R.string.glide_contextual),
                summary = stringRes(R.string.glide_contextual_summary),
                enabledIf = { prefs.glide.enabled isEqualTo true && prefs.glide.enhanced isEqualTo true },
            )
            GlideFileActions()
            Preference(
                title = stringRes(R.string.glide_reset),
                onClick = { reset.value = true },
            )
            SwitchPreference(
                prefs.glide.showTrail,
                modifier = Modifier.settingsSearchAnchor("pref__glide__show_trail__label"),
                title = stringRes(R.string.pref__glide__show_trail__label),
                summary = stringRes(R.string.pref__glide__show_trail__summary),
                enabledIf = { prefs.glide.enabled isEqualTo true },
            )
            DialogSliderPreference(
                prefs.glide.trailDuration,
                modifier = Modifier.settingsSearchAnchor("pref__glide_trail_fade_duration"),
                title = stringRes(R.string.pref__glide_trail_fade_duration),
                valueLabel = { stringRes(R.string.unit__milliseconds__symbol, "v" to it) },
                min = 0,
                max = 500,
                stepIncrement = 10,
                enabledIf = { prefs.glide.enabled isEqualTo true && prefs.glide.showTrail isEqualTo true },
            )
            SwitchPreference(
                prefs.glide.showPreview,
                modifier = Modifier.settingsSearchAnchor("pref__glide__show_preview"),
                title = stringRes(R.string.pref__glide__show_preview),
                summary = stringRes(R.string.pref__glide__show_preview__summary),
                enabledIf = { prefs.glide.enabled isEqualTo true },
            )
            DialogSliderPreference(
                prefs.glide.previewRefreshDelay,
                modifier = Modifier.settingsSearchAnchor("pref__glide_preview_refresh_delay"),
                title = stringRes(R.string.pref__glide_preview_refresh_delay),
                valueLabel = { stringRes(R.string.unit__milliseconds__symbol, "v" to it) },
                min = 50,
                max = 500,
                stepIncrement = 25,
                enabledIf = { prefs.glide.enabled isEqualTo true && prefs.glide.showPreview isEqualTo true },
            )
            SwitchPreference(
                prefs.glide.immediateBackspaceDeletesWord,
                modifier = Modifier.settingsSearchAnchor("pref__glide__immediate_backspace_deletes_word__label"),
                title = stringRes(R.string.pref__glide__immediate_backspace_deletes_word__label),
                summary = stringRes(R.string.pref__glide__immediate_backspace_deletes_word__summary),
                enabledIf = { prefs.glide.enabled isEqualTo true },
            )
        }

        PreferenceGroup(title = stringRes(R.string.pref__gestures__general_title)) {
            ListPreference(
                prefs.gestures.swipeUp,
                modifier = Modifier.settingsSearchAnchor("pref__gestures__swipe_up__label"),
                title = stringRes(R.string.pref__gestures__swipe_up__label),
                entries = enumDisplayEntriesOf(SwipeAction::class, "general"),
                enabledIf = { prefs.glide.enabled isEqualTo false },
            )
            ListPreference(
                prefs.gestures.swipeDown,
                modifier = Modifier.settingsSearchAnchor("pref__gestures__swipe_down__label"),
                title = stringRes(R.string.pref__gestures__swipe_down__label),
                entries = enumDisplayEntriesOf(SwipeAction::class, "general"),
                enabledIf = { prefs.glide.enabled isEqualTo false },
            )
            ListPreference(
                prefs.gestures.swipeLeft,
                modifier = Modifier.settingsSearchAnchor("pref__gestures__swipe_left__label"),
                title = stringRes(R.string.pref__gestures__swipe_left__label),
                entries = enumDisplayEntriesOf(SwipeAction::class, "general"),
                enabledIf = { prefs.glide.enabled isEqualTo false },
            )
            ListPreference(
                prefs.gestures.swipeRight,
                modifier = Modifier.settingsSearchAnchor("pref__gestures__swipe_right__label"),
                title = stringRes(R.string.pref__gestures__swipe_right__label),
                entries = enumDisplayEntriesOf(SwipeAction::class, "general"),
                enabledIf = { prefs.glide.enabled isEqualTo false },
            )
        }

        PreferenceGroup(title = stringRes(R.string.pref__gestures__space_bar_title)) {
            ListPreference(
                prefs.gestures.spaceBarSwipeUp,
                modifier = Modifier.settingsSearchAnchor("pref__gestures__space_bar_swipe_up__label"),
                title = stringRes(R.string.pref__gestures__space_bar_swipe_up__label),
                entries = enumDisplayEntriesOf(SwipeAction::class, "general"),
            )
            ListPreference(
                prefs.gestures.spaceBarSwipeDown,
                modifier = Modifier.settingsSearchAnchor("pref__gestures__space_bar_swipe_down__label"),
                title = stringRes(R.string.pref__gestures__space_bar_swipe_down__label),
                entries = enumDisplayEntriesOf(SwipeAction::class, "general"),
            )
            ListPreference(
                prefs.gestures.spaceBarSwipeLeft,
                modifier = Modifier.settingsSearchAnchor("pref__gestures__space_bar_swipe_left__label"),
                title = stringRes(R.string.pref__gestures__space_bar_swipe_left__label),
                entries = enumDisplayEntriesOf(SwipeAction::class, "general"),
            )
            ListPreference(
                prefs.gestures.spaceBarSwipeRight,
                modifier = Modifier.settingsSearchAnchor("pref__gestures__space_bar_swipe_right__label"),
                title = stringRes(R.string.pref__gestures__space_bar_swipe_right__label),
                entries = enumDisplayEntriesOf(SwipeAction::class, "general"),
            )
            ListPreference(
                prefs.gestures.spaceBarLongPress,
                modifier = Modifier.settingsSearchAnchor("pref__gestures__space_bar_long_press__label"),
                title = stringRes(R.string.pref__gestures__space_bar_long_press__label),
                entries = enumDisplayEntriesOf(SwipeAction::class, "general"),
            )
        }

        PreferenceGroup(title = stringRes(R.string.pref__gestures__other_title)) {
            SwitchPreference(
                prefs.gestures.momentaryLayer,
                modifier = Modifier.settingsSearchAnchor("pref__gestures__momentary_layer__label"),
                title = stringRes(R.string.pref__gestures__momentary_layer__label),
                summary = stringRes(R.string.pref__gestures__momentary_layer__summary),
            )
            ListPreference(
                prefs.gestures.deleteKeySwipeLeft,
                modifier = Modifier.settingsSearchAnchor("pref__gestures__delete_key_swipe_left__label"),
                title = stringRes(R.string.pref__gestures__delete_key_swipe_left__label),
                entries = enumDisplayEntriesOf(SwipeAction::class, "deleteSwipe"),
            )
            ListPreference(
                prefs.gestures.deleteKeyLongPress,
                modifier = Modifier.settingsSearchAnchor("pref__gestures__delete_key_long_press__label"),
                title = stringRes(R.string.pref__gestures__delete_key_long_press__label),
                entries = enumDisplayEntriesOf(SwipeAction::class, "deleteLongPress"),
            )
            DialogSliderPreference(
                prefs.gestures.swipeVelocityThreshold,
                modifier = Modifier.settingsSearchAnchor("pref__gestures__swipe_velocity_threshold__label"),
                title = stringRes(R.string.pref__gestures__swipe_velocity_threshold__label),
                valueLabel = { stringRes(R.string.unit__display_pixel_per_seconds__symbol, "v" to it) },
                min = 400,
                max = 4000,
                stepIncrement = 100,
            )
            DialogSliderPreference(
                prefs.gestures.swipeDistanceThreshold,
                modifier = Modifier.settingsSearchAnchor("pref__gestures__swipe_distance_threshold__label"),
                title = stringRes(R.string.pref__gestures__swipe_distance_threshold__label),
                valueLabel = { stringRes(R.string.unit__display_pixel__symbol, "v" to it) },
                min = 12,
                max = 72,
                stepIncrement = 1,
            )
        }
    }
}
