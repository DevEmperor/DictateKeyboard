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
import android.content.res.Resources
import dev.patrickgold.florisboard.app.FlorisPreferenceModel
import dev.patrickgold.florisboard.dictate.provider.LocalModelLanguages
import dev.patrickgold.florisboard.dictate.provider.LocalModelSpec
import dev.patrickgold.florisboard.subtypeManager
import java.util.Locale

/**
 * The languages the owner of this phone is likely to dictate in, as codes of [DictateLanguages] with the likeliest
 * first: those picked for dictation, then those of the keyboard, then those of the system.
 *
 * For a list of models to begin with, and for TinyASR (#549), which makes fewer mistakes in telling languages apart
 * the fewer there are to choose from. Not for a recording somebody else may have made.
 */
object SpokenLanguages {
    fun of(context: Context, prefs: FlorisPreferenceModel): List<String> {
        val keyboard = runCatching {
            val manager = context.subtypeManager().value
            (listOf(manager.activeSubtype) + manager.subtypes).map { it.primaryLocale.base }
        }.getOrDefault(emptyList())
        val system = Resources.getSystem().configuration.locales.let { list -> List(list.size()) { list[it] } }
        return merge(prefs.dictate.inputLanguages.get(), keyboard + system)
    }

    /** The dictation language for [language], a bare code of the model catalog: in Taiwan `zh` is `zh-TW`. */
    fun codeOf(context: Context, prefs: FlorisPreferenceModel, language: String): String? =
        of(context, prefs).firstOrNull { LocalModelLanguages.base(it) == LocalModelLanguages.base(language) }
            ?: DictateLanguages.matchDevice(Locale.forLanguageTag(language))?.code

    /** Whether [language] is one of those picked for dictation, in whatever regional variant. */
    fun isPicked(prefs: FlorisPreferenceModel, language: String): Boolean =
        merge(prefs.dictate.inputLanguages.get(), emptyList())
            .any { LocalModelLanguages.base(it) == LocalModelLanguages.base(language) }

    /**
     * Puts [language] among those picked for dictation, for somebody who gets a model for it: without that no
     * dictation would ever be in it.
     */
    suspend fun add(prefs: FlorisPreferenceModel, language: String) {
        if (isPicked(prefs, language)) return
        val before = DictateLanguages.parseSelection(prefs.dictate.inputLanguages.get()).map { it.code }
        prefs.dictate.inputLanguages.set(
            DictateLanguages.serializeSelection(DictateLanguages.all.filter { it.code in before || it.code == language }),
        )
    }

    /**
     * [add], for the setup, where [spec] was picked to be spoken to in [language] from now on. A model that has to be
     * told its language gets it as the active one as well: on "detect automatically" it would take everything for
     * English. Any other one goes back to detecting when the active language is not the one that was just picked,
     * or the choice before this one would still be what an online service is told.
     */
    suspend fun speakTo(prefs: FlorisPreferenceModel, language: String, spec: LocalModelSpec) {
        add(prefs, language)
        if (!spec.detectsLanguage) {
            prefs.dictate.activeInputLanguage.set(language)
        } else if (prefs.dictate.activeInputLanguage.get() != language) {
            prefs.dictate.activeInputLanguage.set(DictateLanguages.DETECT)
        }
    }

    /** [selectionRaw] as stored in the settings, without "detect", followed by what [locales] stand for. */
    fun merge(selectionRaw: String, locales: List<Locale>): List<String> {
        val picked = DictateLanguages.parseSelection(selectionRaw).map { it.code }.filter { it != DictateLanguages.DETECT }
        val others = locales.mapNotNull { DictateLanguages.matchDevice(it)?.code }
        // A picked Mandarin (TW) is not joined by the (CN) some other list says: to a model they are one language.
        return (picked + others).distinctBy { LocalModelLanguages.base(it) }
    }
}
