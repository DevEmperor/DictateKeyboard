/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.dictate.provider

import dev.patrickgold.florisboard.dictate.DictateLanguages

/**
 * Which provider transcribes which language (issue #541): the active one ([mainId]), unless the language
 * being dictated in has a provider of its own, because no provider is the best at every language.
 *
 * [chosen] is what the user picked, language code to provider id. A pick applies while that provider is set
 * up ([setUpIds]) and stands down otherwise, like the fallback ([TranscriptionFallback.effectiveId]): a
 * removed key sends the language back to the active provider instead of into an error, and the pick is kept
 * for when the key returns. [DictateLanguages.DETECT] never has a provider of its own. What is being spoken
 * is not known before somebody has transcribed it.
 *
 * Every place that transcribes, or says who will, asks here, so the space bar cannot name one provider while
 * the recording goes to another.
 */
class LanguageProviders(
    private val chosen: Map<String, String>,
    val mainId: String,
    setUpIds: () -> Collection<String>,
) {
    /** Asked for only once a language has a pick, since it looks at the disk for the on-device models. */
    private val setUp by lazy(LazyThreadSafetyMode.PUBLICATION) { setUpIds() }

    /** The provider [language] has of its own right now, or null while the active one does it. */
    fun ownIdFor(language: String): String? = chosen[language]
        ?.takeIf { language != DictateLanguages.DETECT }
        ?.takeIf { it in setUp }

    /** The provider a dictation in [language] goes to. */
    fun idFor(language: String): String = ownIdFor(language) ?: mainId

    /** Every provider a dictation in one of [languages] can go to, the active one first. */
    fun idsInUse(languages: Collection<String>): List<String> =
        (listOf(mainId) + languages.mapNotNull { ownIdFor(it) }).distinct()

    /**
     * Who transcribes each of [languages], by name, for a list to pick a language from. Empty while none of
     * them has a provider of its own: one and the same name on every row would say nothing.
     */
    fun namesFor(languages: Collection<String>, accounts: ProviderAccounts): Map<String, String> =
        if (languages.none { ownIdFor(it) != null }) {
            emptyMap()
        } else {
            languages.associateWith { ProviderListing.displayNameOf(idFor(it), accounts) }
        }

    companion object {
        /** Reads the stored form, `de=groq,hi=custom:1234`. Anything that is not a pair is left out. */
        fun parse(raw: String): Map<String, String> = raw.split(',')
            .map { it.substringBefore('=').trim() to it.substringAfter('=', "").trim() }
            .filter { (language, id) -> language.isNotEmpty() && id.isNotEmpty() }
            .toMap()

        /** [raw] with [language] going to [id], or back to the active provider when [id] is null. */
        fun with(raw: String, language: String, id: String?): String {
            val chosen = parse(raw) - language
            return (if (id.isNullOrBlank()) chosen else chosen + (language to id))
                .entries.joinToString(",") { (code, provider) -> "$code=$provider" }
        }
    }
}
