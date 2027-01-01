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

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private val TEST = SpeechTest("FLEURS", "somebody")

/** A model of [megabytes] with these error rates, null for a language nobody measured it in. */
private fun model(id: String, megabytes: Int, vararg percent: Pair<String, Double?>, replacedBy: String? = null) = LocalModelSpec(
    id = id,
    displayName = id,
    languages = percent.map { it.first },
    files = listOf(LocalModelFile("https://example.org/$id", "model.onnx", megabytes * 1_000_000L, "a".repeat(64))),
    kind = LocalModelKind.SENSE_VOICE,
    errorRates = percent.mapNotNull { (language, rate) -> rate?.let { language to ErrorRate(it, TEST) } }.toMap(),
    supersededBy = replacedBy,
    credit = ModelCredit("Maker of $id", "MIT", "https://example.org"),
)

class LocalModelChoiceTest {
    private fun offer(language: String, vararg models: LocalModelSpec, setup: Map<String, List<String>> = emptyMap()) =
        LocalModelChoice.forSetup(OnDeviceCatalog(1, "", models.toList(), setup), language)

    private fun SetupModels.ids() = picks.map { it.id }

    @Test
    fun `a small model first, and the big one only where it is clearly better`() {
        val small = model("small", 40, "de" to 10.0)
        assertEquals(listOf("small", "big"), offer("de", model("big", 700, "de" to 5.0), small).ids())
        assertEquals(listOf("small"), offer("de", model("big", 700, "de" to 9.0), small).ids())
        assertEquals(listOf("big"), offer("de", model("big", 700, "de" to 5.0)).ids())
    }

    @Test
    fun `of two that are about as good it is the smaller small one and the big one with more languages`() {
        val models = arrayOf(
            model("small", 150, "de" to 10.0),
            model("smaller", 30, "de" to 10.5),
            model("best", 600, "de" to 5.0),
            model("many", 700, "de" to 5.5, "en" to 5.0),
        )
        assertEquals(listOf("smaller", "many"), offer("de", *models).ids())
    }

    @Test
    fun `a language that none does well is said to be weak`() {
        assertTrue(offer("ta", model("small", 40, "ta" to 30.0)).weak)
        assertFalse(offer("de", model("small", 40, "de" to 10.0)).weak)
        assertTrue(offer("de", model("unknown", 40, "de" to null)).weak)
        val better = offer("ta", model("small", 40, "ta" to 30.0), model("big", 700, "ta" to 12.0))
        assertEquals(listOf("big"), better.ids())
        assertFalse(better.weak)
    }

    @Test
    fun `a model that is wrong most of the time is only offered when there is nothing else`() {
        val useless = model("useless", 40, "ps" to 93.0)
        assertEquals(listOf("unknown"), offer("ps", useless, model("unknown", 100, "ps" to null)).ids())
        assertEquals(listOf("useless"), offer("ps", useless).ids())
    }

    @Test
    fun `a language nobody lists gets the model with the most languages`() {
        val offer = offer("eo", model("one", 40, "de" to 5.0), model("two", 90, "de" to 9.0, "en" to 9.0))
        assertEquals(listOf("two"), offer.ids())
        assertTrue(offer.weak)
    }

    @Test
    fun `the catalog's own word comes before the numbers, and a replaced model is never offered`() {
        val old = model("old", 40, "de" to 2.0, replacedBy = "new")
        val new = model("new", 40, "de" to 3.0)
        val other = model("other", 50, "de" to 9.0)
        assertEquals(listOf("new"), offer("de", old, new, other).ids())
        assertEquals(listOf("other"), offer("de-AT", old, new, other, setup = mapOf("de" to listOf("other", "gone"))).ids())
    }

    @Test
    fun `the pick is kept for the languages it speaks and for one that is left open`() {
        val german = model("german", 100, "de" to 5.0)
        val polish = model("polish", 30, "pl" to 9.0)
        val bothWorse = model("both", 30, "pl" to 20.0, "de" to 20.0)
        val installed = listOf(bothWorse, german, polish)
        fun model(language: String?) = LocalModelChoice.forLanguage(german, installed, language)?.id
        assertEquals("german", model("de"))
        assertEquals("german", model(null))
        assertEquals("polish", model("pl"))
        assertEquals("german", model("fr"))
        assertNull(LocalModelChoice.forLanguage(null, emptyList(), "de"))
        assertEquals("both", LocalModelChoice.forLanguage(bothWorse, installed, "de-CH")?.id)
    }

    /** What the setup says today. A figure that is changed in the catalog may change it, and should then be seen here. */
    @Test
    fun `what the catalog of the repository recommends`() {
        val catalog = bundledCatalog()
        val expected = mapOf(
            "en" to "parakeet-tdt-110m-en fluid-speech-pro",
            "nl" to "tinyasr-nl-sv-no-nn-da-is-af fluid-speech-pro",
            "de" to "fastconformer-de fluid-speech-pro",
            "ja" to "tinyasr-ja cohere-transcribe-2-nano",
            "ko" to "tinyasr-ko cohere-transcribe-2-nano",
            "zh" to "tinyasr-zh sense-voice-small",
            "yue" to "tinyasr-yue sense-voice-small",
            "ar" to "tinyasr-ar",
            "hi" to "tinyasr-hi-mr-ur",
            "tr" to "tinyasr-tr-az",
        )
        val offered = expected.keys.associateWith { LocalModelChoice.forSetup(catalog, it).ids().joinToString(" ") }
        assertEquals(expected, offered)
        for (language in listOf("es", "fr", "it", "pt", "pl", "cs", "uk")) {
            assertEquals(LocalModelKind.TINY_ASR, LocalModelChoice.forSetup(catalog, language).picks.first().kind, language)
        }
    }
}

class LocalModelListingTest {
    private val german = model("German", 130, "de" to 5.0)
    private val european = model("European", 700, "de" to 6.0, "en" to 5.0, "pl" to 8.0)
    private val polish = model("Polish", 30, "pl" to 10.0)
    private val old = model("Old", 30, "pl" to 9.0, replacedBy = "Polish")
    private val catalog = OnDeviceCatalog(1, "", listOf(polish, old, german, european))
    private val names = mapOf("de" to "Deutsch", "en" to "Englisch", "pl" to "Polnisch")

    private fun of(chosen: String?, query: String = "", vararg filters: LocalModelListing.Filter) =
        LocalModelListing.of(catalog, chosen, query, filters.toSet()) { names.getValue(it) }

    @Test
    fun `for a language the recommended ones stand apart from the rest`() {
        val listing = of("pl")
        assertEquals(listOf(polish, european), listing.recommended)
        assertEquals(emptyList(), listing.others)
        assertEquals(listOf(german), of("de").recommended)
        assertEquals(listOf(european), of("de").others)
    }

    @Test
    fun `all of them, those with the most languages first, without what was replaced`() {
        assertEquals(listOf(european, polish, german), of(null).others)
        assertEquals(emptyList(), of(null).recommended)
    }

    @Test
    fun `a query for a language is as good as choosing it, one for a model finds the model`() {
        assertEquals(of("pl"), of("de", "polni"))
        assertEquals(listOf(german), of("pl", " german ").others)
        assertNull(of("pl", "german").language)
        assertEquals(3, of("pl", "maker").others.size)
        assertTrue(of("pl", "klingonisch").isEmpty)
    }

    @Test
    fun `a filter leaves no room for a recommendation`() {
        val listing = of("pl", "", LocalModelListing.Filter.SMALL)
        assertEquals(emptyList(), listing.recommended)
        assertEquals(listOf(polish), listing.others)
        assertTrue(of("pl", "", LocalModelListing.Filter.LIVE).isEmpty)
    }
}
