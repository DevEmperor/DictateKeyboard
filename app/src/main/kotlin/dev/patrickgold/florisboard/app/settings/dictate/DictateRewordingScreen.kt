/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.app.settings.dictate

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.HorizontalSplit
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.ListAlt
import androidx.compose.material.icons.filled.ModelTraining
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import dev.patrickgold.florisboard.R
import dev.patrickgold.florisboard.app.settings.search.settingsSearchAnchor
import dev.patrickgold.florisboard.app.FlorisPreferenceStore
import dev.patrickgold.florisboard.app.LocalNavController
import dev.patrickgold.florisboard.app.Routes
import dev.patrickgold.florisboard.dictate.DictatePromptsLayout
import dev.patrickgold.florisboard.dictate.data.prompts.AnswerPlace
import dev.patrickgold.florisboard.dictate.data.prompts.DictatePromptDefaults
import dev.patrickgold.florisboard.dictate.data.prompts.PromptsDatabaseHelper
import dev.patrickgold.florisboard.lib.compose.FlorisScreen
import dev.patrickgold.jetpref.datastore.model.collectAsState
import dev.patrickgold.jetpref.datastore.ui.ListPreference
import dev.patrickgold.jetpref.datastore.ui.Preference
import dev.patrickgold.jetpref.datastore.ui.SwitchPreference
import dev.patrickgold.jetpref.datastore.ui.listPrefEntries
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.florisboard.lib.compose.stringRes

/**
 * Rewording (AI) settings: the master toggle, the dedicated chat provider/key/model, prompt
 * management and the system/auto-formatting options. The transcription provider is configured on the
 * main Dictate screen; this screen is purely about the rewording (GPT) side (roadmap section 4, P2).
 */
@Composable
fun DictateRewordingScreen() = FlorisScreen {
    title = stringRes(R.string.dictate__rewording_title)
    previewFieldVisible = true
    iconSpaceReserved = true

    val prefs by FlorisPreferenceStore

    content {
        val navController = LocalNavController.current
        val context = LocalContext.current

        SwitchPreference(
            prefs.dictate.rewordingEnabled,
            icon = Icons.Default.AutoFixHigh,
            modifier = Modifier.settingsSearchAnchor("dictate__rewording_enabled_title"),
            title = stringRes(R.string.dictate__rewording_enabled_title),
            summary = stringRes(R.string.dictate__rewording_enabled_summary),
        )

        ListPreference(
            prefs.dictate.promptsLayout,
            icon = Icons.Default.ViewAgenda,
            modifier = Modifier.settingsSearchAnchor("dictate__prompts_layout_title"),
            title = stringRes(R.string.dictate__prompts_layout_title),
            entries = listPrefEntries {
                entry(
                    key = DictatePromptsLayout.PANEL,
                    label = stringRes(R.string.dictate__prompts_layout_panel_label),
                    description = stringRes(R.string.dictate__prompts_layout_panel_description),
                )
                entry(
                    key = DictatePromptsLayout.ROW,
                    label = stringRes(R.string.dictate__prompts_layout_row_label),
                    description = stringRes(R.string.dictate__prompts_layout_row_description),
                )
            },
            enabledIf = { prefs.dictate.rewordingEnabled isEqualTo true },
        )

        val promptCount by produceState(initialValue = -1) {
            value = withContext(Dispatchers.IO) {
                PromptsDatabaseHelper.getInstance(context).count()
            }
        }
        Preference(
            icon = Icons.Default.ListAlt,
            modifier = Modifier.settingsSearchAnchor("dictate__manage_prompts_title"),
            title = stringRes(R.string.dictate__manage_prompts_title),
            summary = if (promptCount < 0) {
                stringRes(R.string.dictate__manage_prompts_summary_loading)
            } else {
                stringRes(R.string.dictate__manage_prompts_summary, "count" to promptCount)
            },
            onClick = { navController.navigate(Routes.Settings.DictatePrompts()) },
        )

        // The spoken command word (#139): the live-prompt chip, reached by saying its name instead of
        // tapping it. Blank switches the recognition off, and that is the default — no word is rare
        // enough in everyone's speech to be safe unasked, so the user names their own.
        val commandWord by prefs.dictate.commandTriggerWord.collectAsState()
        val commandWordOff = stringRes(R.string.dictate__command_word_off)
        val commandWordSummary = stringRes(R.string.dictate__command_word_summary, "word" to commandWord)
        TextInputPreference(
            pref = prefs.dictate.commandTriggerWord,
            icon = Icons.Default.RecordVoiceOver,
            modifier = Modifier.settingsSearchAnchor("dictate__command_word_title"),
            title = stringRes(R.string.dictate__command_word_title),
            placeholder = stringRes(R.string.dictate__command_word_placeholder),
            keyboardType = KeyboardType.Text,
            summaryProvider = { value -> if (value.isBlank()) commandWordOff else commandWordSummary },
            enabledIf = { prefs.dictate.rewordingEnabled isEqualTo true },
            infoTitle = stringRes(R.string.dictate__command_word_info_title),
            infoText = stringRes(R.string.dictate__command_word_info_description),
        )

        // A saved prompt says itself where its answer goes; a live prompt is a different instruction every
        // time, so this one place holds for all of them (#229).
        ListPreference(
            prefs.dictate.livePromptAnswerPlace,
            icon = Icons.Default.HorizontalSplit,
            modifier = Modifier.settingsSearchAnchor("dictate__live_prompt_answer_place_title"),
            title = stringRes(R.string.dictate__live_prompt_answer_place_title),
            entries = listPrefEntries {
                entry(
                    key = AnswerPlace.REPLACE,
                    label = answerPlaceLabel(AnswerPlace.REPLACE),
                    description = stringRes(R.string.dictate__answer_place_replace_description),
                )
                entry(
                    key = AnswerPlace.ABOVE,
                    label = answerPlaceLabel(AnswerPlace.ABOVE),
                    description = stringRes(R.string.dictate__answer_place_above_description),
                )
                entry(
                    key = AnswerPlace.BELOW,
                    label = answerPlaceLabel(AnswerPlace.BELOW),
                    description = stringRes(R.string.dictate__answer_place_below_description),
                )
            },
            enabledIf = { prefs.dictate.rewordingEnabled isEqualTo true },
        )

        SwitchPreference(
            prefs.dictate.autoFormattingEnabled,
            icon = Icons.Default.AutoFixHigh,
            modifier = Modifier.settingsSearchAnchor("dictate__auto_formatting_title"),
            title = stringRes(R.string.dictate__auto_formatting_title),
            summary = stringRes(R.string.dictate__auto_formatting_summary),
        )

        // Reasoning effort used to be set here, once for every provider. Its words belong to the model, so
        // since 2026-11-04 it is set in each provider account, beside the rewording model.

        PromptSelectionPreference(
            pref = prefs.dictate.systemPromptSelection,
            icon = Icons.Default.Psychology,
            title = stringRes(R.string.dictate__system_prompt_title),
            entries = promptSelectionEntries(),
            infoTitle = stringRes(R.string.dictate__system_prompt_info_title),
            infoDescription = stringRes(R.string.dictate__system_prompt_info_description),
            infoPromptText = DictatePromptDefaults.REWORDING_BE_PRECISE,
            customPref = prefs.dictate.systemPromptCustom,
            customPlaceholder = stringRes(R.string.dictate__system_prompt_custom_placeholder),
        )
    }
}
