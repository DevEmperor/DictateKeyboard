/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.dictate

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import dev.patrickgold.florisboard.app.FlorisPreferenceModel
import dev.patrickgold.florisboard.app.FlorisPreferenceStore
import dev.patrickgold.florisboard.dictate.provider.LanguageProviders
import dev.patrickgold.florisboard.dictate.provider.LocalModelManager
import dev.patrickgold.florisboard.dictate.provider.ProviderAccount
import dev.patrickgold.florisboard.dictate.provider.ProviderListing
import dev.patrickgold.jetpref.datastore.model.collectAsState

/**
 * The account a transcription goes to, for everything that transcribes: the keyboard, the floating button, a
 * shared file, a dictation from the watch and the settings the watch is sent. Each of them names the
 * language first, because that can decide the provider (issue #541, [LanguageProviders]).
 */
object ActiveTranscription {

    fun providers(context: Context, prefs: FlorisPreferenceModel): LanguageProviders {
        val accounts = prefs.dictate.providerAccounts.get()
        return LanguageProviders(
            chosen = LanguageProviders.parse(prefs.dictate.languageProviders.get()),
            mainId = prefs.dictate.transcriptionProviderId.get(),
            setUpIds = { ProviderListing.setUpTranscriptionIds(accounts) { LocalModelManager.isInstalled(context, it) } },
        )
    }

    fun account(
        context: Context,
        prefs: FlorisPreferenceModel,
        language: String = prefs.dictate.activeInputLanguage.get(),
    ): ProviderAccount =
        prefs.dictate.providerAccounts.get().getOrEmpty(providers(context, prefs).idFor(language))

    /**
     * The account of the active provider, whatever language is being dictated in. Only for what belongs to
     * the provider and not to a dictation: a rewording server without a key of its own borrows the one of
     * this account, and must not lose it because the language at hand is transcribed elsewhere.
     */
    fun mainAccount(prefs: FlorisPreferenceModel): ProviderAccount =
        prefs.dictate.providerAccounts.get().getOrEmpty(prefs.dictate.transcriptionProviderId.get())
}

/** [ActiveTranscription.providers] for a screen that has to follow every change of it. */
@Composable
fun rememberLanguageProviders(): LanguageProviders {
    val context = LocalContext.current
    val prefs by FlorisPreferenceStore
    val chosen by prefs.dictate.languageProviders.collectAsState()
    val mainId by prefs.dictate.transcriptionProviderId.collectAsState()
    val accounts by prefs.dictate.providerAccounts.collectAsState()
    return remember(chosen, mainId, accounts) { ActiveTranscription.providers(context, prefs) }
}
