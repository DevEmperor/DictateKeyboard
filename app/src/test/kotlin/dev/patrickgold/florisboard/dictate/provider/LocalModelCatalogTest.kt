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
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * What must hold for the models the app is built with (`models/on-device-models.json`), beyond what reading the file
 * already demands of an entry. A mistake in here does not fail on the computer: it fails on a phone, after a
 * download of several hundred megabytes.
 */
class LocalModelCatalogTest {
    private val catalog = LocalModelCatalog.bundled
    private val models = catalog.models
    private val languages = DictateLanguages.all.map { it.code }.filter { it != DictateLanguages.DETECT }

    private fun byId(id: String) = assertNotNull(models.firstOrNull { it.id == id }, "$id is gone from the catalog")
    private fun names(spec: LocalModelSpec) = spec.files.map { it.destName }

    @Test
    fun `the default model of the preset is in the catalog`() {
        byId(ProviderRegistry.LOCAL.defaultTranscriptionModel!!)
    }

    /** Ids are stored in the settings of whoever has the model and name its directory, so none may ever vanish. */
    @Test
    fun `every model there ever was is still there`() {
        val ever = listOf(
            "parakeet-tdt-110m-en", "fastconformer-de", "fluid-speech-pro", "parakeet-ultra", "cohere-transcribe-2-nano",
            "gigaam-v4-ru-en", "sense-voice-small", "canary-180m-flash", "parakeet-primeline-de", "dolphin-base",
            "whisper-small", "whisper-base", "whisper-tiny", "whisper-small.en", "whisper-base.en", "whisper-tiny.en",
            "parakeet-tdt-0.6b-v3", "gigaam-v3-ru", "gigaam-v2-ru", "kroko-en", "kroko-de", "kroko-es", "kroko-fr",
            "kroko-it", "kroko-nl", "kroko-pt", "kroko-sv", "kroko-tr", "kroko-he",
        )
        ever.forEach { byId(it) }
    }

    @Test
    fun `sherpa's one-shot models bring the VAD and no other does`() {
        for (spec in models) {
            // Without it, anything past one model window is cut off. Live models find the pauses themselves.
            assertEquals(!spec.isStreaming, LocalModelFiles.VAD in names(spec), spec.id)
            assertEquals(LocalModelFiles.VAD in names(spec), spec.splitsLongAudio, spec.id)
        }
    }

    @Test
    fun `the chinese-capable model points at the original`() {
        // The 2025-09-09 export under a near-identical name is a Cantonese fine-tune, not a newer version (#262).
        assertEquals(
            "c71f0ce00bec95b07744e116345e33d8cbbe08cef896382cf907bf4b51a2cd51",
            byId("sense-voice-small").files.first { it.destName == LocalModelFiles.MODEL }.sha256,
        )
    }

    /** The wizard's offer (#273), for every language it can be asked about: whatever it is can be taken blindly. */
    @Test
    fun `the setup offers every language models that speak it`() {
        for (language in languages) {
            val offer = LocalModelChoice.forSetup(catalog, language)
            assertTrue(offer.picks.size in 1..2, "'$language' is offered ${offer.picks.size} models")
            assertEquals(offer.picks.distinct(), offer.picks, "'$language' offers the same model twice")
            for (spec in offer.picks) {
                assertTrue(spec.speaks(language), "${spec.id} does not speak '$language'")
                assertNull(spec.supersededBy, "${spec.id} was retired")
            }
            // "More accurate, but a much bigger download" stands below the second one.
            assertEquals(offer.picks.sortedBy { it.totalBytes }, offer.picks, "'$language' is offered the bigger model first")
            assertTrue(offer.weak || offer.picks.none { it.kind == LocalModelKind.DOLPHIN }, "'$language' is not told that it is weak")
        }
    }

    /** sherpa's Whisper loses whole consonants of these scripts, whatever its error rate says. */
    @Test
    fun `scripts Whisper loses letters of are not given to Whisper`() {
        for (language in listOf("hi", "bn", "ta", "th", "my", "fa", "ur", "ne", "ps")) {
            val picks = LocalModelChoice.forSetup(catalog, language).picks
            assertTrue(picks.none { it.kind == LocalModelKind.WHISPER }, "$language: ${picks.map { it.id }}")
        }
    }

    @Test
    fun `the setup knows a language by its bare code, with a region and in capitals`() {
        for (chinese in listOf("zh-CN", "zh-TW", "zh_CN", "ZH")) {
            assertEquals(LocalModelChoice.forSetup(catalog, "zh"), LocalModelChoice.forSetup(catalog, chinese))
        }
    }

    /** A language that is chosen on the models' page becomes one of the dictation languages, so it has to be one. */
    @Test
    fun `every language of a model has a name and can be dictated in`() {
        for (code in catalog.languages) {
            assertEquals(code, LocalModelLanguages.base(code), "'$code' is not how the catalog writes a language")
            val name = DictateLanguages.displayNameOf(code)
            assertTrue(!name.equals(code, ignoreCase = true), "'$code' has no language name")
            val language = assertNotNull(DictateLanguages.matchDevice(Locale.forLanguageTag(code)), "'$code' cannot be picked")
            assertEquals(code, LocalModelLanguages.base(language.code))
        }
    }

    /** Read from a decode, or from the marks present in the model's own tokens, not from its marketing. */
    @Test
    fun `the punctuation flag matches what the model really writes`() {
        assertEquals(listOf("gigaam-v2-ru"), models.filter { !it.punctuates }.map { it.id })
    }

    /**
     * Each of these is a number somebody documented, and the cost of getting one wrong is silent: too high and the
     * model drops or garbles the tail, too low and every long dictation loses punctuation at seams it never needed.
     */
    @Test
    fun `no model is handed more audio in one pass than it says it can take`() {
        for (spec in models) {
            val range = when (spec.kind) {
                // sherpa-onnx crops a Whisper decode at 30 s and logs that it discarded the rest.
                LocalModelKind.WHISPER -> 20..28
                // Canary: "designed to handle input audio smaller than 40 seconds".
                LocalModelKind.CANARY -> 20..35
                // GigaAM: "applicable for audio only up to 25 seconds". The app used to feed it 29.
                LocalModelKind.NEMO_TRANSDUCER -> when {
                    spec.id.startsWith("gigaam") -> 20..23
                    spec.id == "parakeet-primeline-de" -> 28..28 // never tried with more
                    else -> 60..300
                }
                LocalModelKind.TINY_ASR -> 60..300
                else -> 20..120
            }
            assertTrue(spec.maxSegmentSeconds in range, "${spec.id} is cut at ${spec.maxSegmentSeconds} s")
        }
    }

    @Test
    fun `only Canary and Cohere Transcribe have to be told their language`() {
        assertEquals(
            setOf("canary-180m-flash", "cohere-transcribe-2-nano"),
            models.filter { !it.detectsLanguage }.map { it.id }.toSet(),
        )
    }

    /**
     * #511: the model speaks fourteen languages, but the vendored sherpa-onnx cuts Greek, Arabic and Polish off
     * mid-sentence and drops Chinese characters. Dolphin has a token for English and answers it in Urdu script.
     */
    @Test
    fun `no model is offered for a language it garbles in this app`() {
        val cohere = byId("cohere-transcribe-2-nano").languages
        for (garbled in listOf("zh", "ar", "el", "pl")) assertTrue(garbled !in cohere, garbled)
        assertEquals(10, cohere.size)
        assertTrue("en" !in byId("dolphin-base").languages)
    }

    /** Only where it was seen to fail: Cohere invents text on quiet input, the big Parakeets and TinyASR return none. */
    @Test
    fun `quiet audio is raised for the models that need it`() {
        assertEquals(
            setOf(
                "cohere-transcribe-2-nano", "fluid-speech-pro", "parakeet-ultra", "parakeet-tdt-0.6b-v3",
                "parakeet-primeline-de",
            ),
            models.filter { it.raisesQuietAudio && it.kind != LocalModelKind.TINY_ASR }.map { it.id }.toSet(),
        )
        assertTrue(models.filter { it.kind == LocalModelKind.TINY_ASR }.all { it.raisesQuietAudio })
    }

    /**
     * Only for the decoder sherpa budgets by input length. Enough to lift six tokens per second to nine, not so much
     * that a full piece outgrows the decoder's 384 positions: 31 s of speech plus half again is 46.5 s, or 279.
     */
    @Test
    fun `trailing silence is appended for Cohere Transcribe alone`() {
        val spec = models.single { it.trailingSilence > 0f }
        assertEquals("cohere-transcribe-2-nano", spec.id)
        assertTrue(spec.trailingSilence in 0.25f..1f)
        val budget = ((spec.maxSegmentSeconds + 1) * (1 + spec.trailingSilence) * 6).toInt()
        assertTrue(budget < 384, "a full piece would ask for $budget tokens")
    }

    /** The credits and the file the attributions screen renders are two copies of the same obligation. */
    @Test
    fun `every credit also stands in the attributions the app shows`() {
        val attributions = java.io.File("src/main/assets/license/data_attributions.txt")
        assertTrue(attributions.isFile, "attributions file not found at ${attributions.absolutePath}")
        val text = attributions.readText()
        // Compared with punctuation and spacing removed, so "CC-BY-4.0" here matches "CC BY 4.0" there.
        fun flatten(s: String) = s.lowercase().filter { it.isLetterOrDigit() }
        val flatText = flatten(text)
        for (spec in models) {
            val credit = assertNotNull(spec.credit, "${spec.id} names nobody")
            assertTrue(text.contains(credit.url), "${spec.id}: ${credit.url} is not in the attributions")
            assertTrue(flatText.contains(flatten(credit.author)), "${spec.id}: '${credit.author}' is not credited")
            assertTrue(flatText.contains(flatten(credit.license)), "${spec.id}: '${credit.license}' is not stated")
        }
    }

    @Test
    fun `Smart Turn is verified like the rest but is no model to pick`() {
        assertNull(models.firstOrNull { it.id == LocalModelCatalog.SMART_TURN_ID })
        val file = LocalModelCatalog.SMART_TURN.files.single()
        assertEquals(64, file.sha256.length)
        assertTrue(file.sizeBytes > 0 && file.url.startsWith("https://"))
    }
}
