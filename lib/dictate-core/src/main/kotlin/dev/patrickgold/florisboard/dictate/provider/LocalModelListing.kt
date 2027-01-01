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

/** What the page of the on-device models shows, for what somebody is looking for. */
object LocalModelListing {
    /** As much as a download over a phone plan is to cost whoever asks for small models. */
    const val SMALL_BYTES = 100_000_000L

    enum class Filter(val accepts: (LocalModelSpec) -> Boolean) {
        LIVE({ it.isStreaming }),
        SMALL({ it.totalBytes <= SMALL_BYTES }),
    }

    /**
     * @property language the one the error rates are shown for, null for none.
     * @property recommended what the setup would offer for [language], not repeated in [others].
     * @property weak see [SetupModels.weak].
     */
    data class Listing(
        val language: String?,
        val recommended: List<LocalModelSpec>,
        val others: List<LocalModelSpec>,
        val weak: Boolean = false,
    ) {
        val isEmpty: Boolean get() = recommended.isEmpty() && others.isEmpty()
    }

    /**
     * The models of [catalog] for [chosen], a language or null for all of them. A [query] looks through everything
     * instead: for the language it names in the user's own words ([nameOf]), as if that had been chosen, and for
     * models and authors.
     */
    fun of(
        catalog: OnDeviceCatalog,
        chosen: String?,
        query: String = "",
        filters: Set<Filter> = emptySet(),
        nameOf: (String) -> String,
    ): Listing {
        val offered = catalog.models.filter { it.supersededBy == null }
        val words = query.trim()
        val language = if (words.isEmpty()) chosen else languageIn(words, catalog.languages, nameOf)
        val found = if (words.isEmpty()) {
            emptyList()
        } else {
            offered.filter { spec ->
                spec.displayName.contains(words, ignoreCase = true) ||
                    spec.credit?.author?.contains(words, ignoreCase = true) == true
            }
        }
        val models = when {
            language != null -> LocalModelChoice.bestFirst(offered, language) + found.filterNot { it.speaks(language) }
            words.isNotEmpty() -> found
            // Of all of them the ones that do for the most people come first.
            else -> offered.sortedByDescending { it.languages.size }
        }.filter { spec -> filters.all { it.accepts(spec) } }

        // A filter asks for something in particular, which the recommendation does not know about.
        val offer = language?.takeIf { filters.isEmpty() }?.let { LocalModelChoice.forSetup(catalog, it) }
        val recommended = offer?.picks.orEmpty().filter { it in models }
        return Listing(language, recommended, models - recommended.toSet(), offer?.weak == true)
    }

    /** The one of [languages] whose name begins with [words], the shortest if there are several. */
    private fun languageIn(words: String, languages: List<String>, nameOf: (String) -> String): String? {
        if (words.length < 2) return null
        return languages.filter { nameOf(it).startsWith(words, ignoreCase = true) }.minByOrNull { nameOf(it).length }
    }
}
