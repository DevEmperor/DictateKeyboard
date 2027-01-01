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

/**
 * What somebody is offered for a language: a small model first and, where one is clearly better, a big one.
 *
 * @property weak nothing on a phone does this language well, which the setup says before hundreds of megabytes are
 *  on their way.
 */
data class SetupModels(
    val picks: List<LocalModelSpec>,
    val weak: Boolean = false,
)

/**
 * Which on-device model for which language, worked out from the error rates and sizes in the catalog. A new model is
 * therefore recommended by being listed, and [OnDeviceCatalog.setup] only speaks where the numbers cannot: for a
 * model measured on other recordings than the rest.
 */
object LocalModelChoice {
    /** As far as somebody is asked to download before they have dictated a word. */
    const val SMALL_BYTES = 160_000_000L

    /** More than one word in five wrong: text that has to be corrected more than it helps. */
    const val WEAK_PERCENT = 20.0

    /** From here on a model does not speak the language, whatever its list says. */
    private const val UNUSABLE_PERCENT = 60.0

    /** How much fewer errors the big model has to make to be worth its download. */
    private const val CLEARLY_BETTER = 0.85

    /** Error rates this close do not decide between two models; size and languages do. */
    private const val NEARLY_SMALL = 1.1
    private const val NEARLY_BIG = 1.2

    /** Models of [models] for [language], the best first; those without a figure come last, in the catalog's order. */
    fun bestFirst(models: List<LocalModelSpec>, language: String): List<LocalModelSpec> =
        models.filter { it.speaks(language) }.sortedBy { it.percent(language) ?: Double.MAX_VALUE }

    fun forSetup(catalog: OnDeviceCatalog, language: String): SetupModels {
        val offered = catalog.models.filter { it.supersededBy == null }
        fun result(picks: List<LocalModelSpec>) =
            SetupModels(picks, weak = (picks.first().percent(language) ?: WEAK_PERCENT) >= WEAK_PERCENT)

        val named = catalog.setup[LocalModelLanguages.base(language)].orEmpty()
            .mapNotNull { id -> offered.firstOrNull { it.id == id } }
        if (named.isNotEmpty()) return SetupModels(named)

        val speaking = bestFirst(offered, language)
        // Somebody whose language no model lists gets the one that knows the most of them.
        if (speaking.isEmpty()) return SetupModels(listOf(offered.maxBy { it.languages.size }), weak = true)
        val usable = speaking.filter { (it.percent(language) ?: 0.0) < UNUSABLE_PERCENT }.ifEmpty { speaking }
        val measured = usable.filter { it.percent(language) != null }
        if (measured.isEmpty()) return result(usable.take(1))

        fun List<LocalModelSpec>.closeTo(best: LocalModelSpec, factor: Double) =
            filter { it.percent(language)!! <= best.percent(language)!! * factor }

        val small = measured.filter { it.totalBytes <= SMALL_BYTES }.let { all ->
            all.firstOrNull()?.let { best -> all.closeTo(best, NEARLY_SMALL).minBy { it.totalBytes } }
        }
        // Between big ones it is the languages that somebody gets along with theirs, then the catalog's order.
        val big = offered.filter { it in measured.closeTo(measured.first(), NEARLY_BIG) }.maxBy { it.languages.size }
        if (small == null) return result(listOf(big))
        val smallPercent = small.percent(language)!!
        return when {
            big.id == small.id || big.percent(language)!! > smallPercent * CLEARLY_BETTER -> result(listOf(small))
            smallPercent >= WEAK_PERCENT -> result(listOf(big))
            else -> result(listOf(small, big))
        }
    }

    /**
     * The model that takes a dictation in [language], null for one whose language is left to the model: [picked], as
     * long as it speaks the language, and otherwise the best one in [installed] that does. Somebody with a German and
     * a Polish model thus dictates in both without going to the settings in between.
     */
    fun forLanguage(picked: LocalModelSpec?, installed: List<LocalModelSpec>, language: String?): LocalModelSpec? {
        if (language == null || picked?.speaks(language) == true) return picked
        return bestFirst(installed, language).firstOrNull() ?: picked
    }

    private fun LocalModelSpec.percent(language: String): Double? = errorRate(language)?.percent
}
