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

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import dev.patrickgold.florisboard.R
import dev.patrickgold.florisboard.app.FlorisPreferenceStore
import dev.patrickgold.florisboard.dictate.DictateLanguage
import dev.patrickgold.florisboard.dictate.DictateLanguages
import dev.patrickgold.florisboard.dictate.rememberLanguageProviders
import dev.patrickgold.jetpref.datastore.model.collectAsState
import org.florisboard.lib.compose.stringRes

/**
 * The dictation languages as the rows of a drop-down, for the language chip of the Smartbar and the language
 * key of the classic layout, which list the same ones.
 *
 * Once a language has a provider of its own (issue #541), picking a language also picks who transcribes it,
 * so every row names the provider. Before that the name would be the same on all of them, and is left out.
 */
@Composable
fun LanguageMenuItems(languages: List<DictateLanguage>, onPick: (DictateLanguage) -> Unit) {
    val prefs by FlorisPreferenceStore
    val accounts by prefs.dictate.providerAccounts.collectAsState()
    val providers = rememberLanguageProviders()
    val providerNames = remember(languages, providers, accounts) {
        providers.namesFor(languages.map { it.code }, accounts)
    }
    languages.forEach { language ->
        DropdownMenuItem(
            text = {
                Column {
                    Text(
                        if (language.code == DictateLanguages.DETECT) {
                            stringRes(R.string.dictate__language_detect)
                        } else {
                            language.displayName()
                        },
                    )
                    providerNames[language.code]?.let { name ->
                        Text(
                            text = name,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
            onClick = { onPick(language) },
        )
    }
}
