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

class TinyAsrRulesTest {
    private val packs = bundledCatalog().models.filter { it.kind == LocalModelKind.TINY_ASR }
    private fun pack(language: String) = packs.first { it.speaks(language) }

    @Test
    fun `the packs are told their languages in their own codes`() {
        assertEquals("de", TinyAsrLanguages.codeFor("de"))
        assertEquals("pt", TinyAsrLanguages.codeFor("pt-BR"))
        assertEquals("zh-Hans", TinyAsrLanguages.codeFor("zh-CN"))
        assertEquals("zh-Hant", TinyAsrLanguages.codeFor("zh-TW"))
        assertEquals("ku-Sorani", TinyAsrLanguages.codeFor("ckb"))
        assertEquals("no-Bokmål", TinyAsrLanguages.codeFor("nb"))
    }

    @Test
    fun `a pack is never asked for a language it does not name`() {
        assertEquals("no-Nynorsk", TinyAsrLanguages.resolve("nn", listOf("nl", "no-Bokmål", "no-Nynorsk")))
        assertEquals("no-Written", TinyAsrLanguages.resolve("nn", listOf("nl", "no-Written")))
        assertEquals("nl", TinyAsrLanguages.resolve("de", listOf("nl", "sv")))
        assertEquals("de", TinyAsrLanguages.resolve("de", emptyList()))
    }

    @Test
    fun `only languages that are spoken and known are told apart`() {
        val installed = listOf(pack("de"), pack("pl"))
        assertEquals(listOf("pl", "de"), TinyAsrLanguages.candidates(listOf("pl", "ja", "de"), installed))
        assertEquals(listOf("de"), TinyAsrLanguages.candidates(listOf("de", "ja"), installed))
        assertEquals(installed.flatMap { it.languages }, TinyAsrLanguages.candidates(listOf("ja"), installed))
        // one language to the ear, two to write
        assertEquals(1, TinyAsrLanguages.candidates(listOf("no", "nn"), listOf(pack("no"))).size)
    }

    @Test
    fun `an answer is one of the candidates`() {
        assertEquals("zh-TW", TinyAsrLanguages.candidateFor("zh", listOf("de", "zh-TW")))
        assertEquals("nn", TinyAsrLanguages.candidateFor("no", listOf("nn", "de")))
        assertEquals("ckb", TinyAsrLanguages.candidateFor("ku-Sorani", listOf("ku", "ckb")))
        assertNull(TinyAsrLanguages.candidateFor("fr", listOf("de")))
    }

    @Test
    fun `the longer it has listened the sooner it is believed`() {
        assertFalse(TinyAsrLanguages.isSure(0.8f, 1f))
        assertTrue(TinyAsrLanguages.isSure(0.8f, 2f))
        assertTrue(TinyAsrLanguages.isSure(0.65f, 5f))
        assertFalse(TinyAsrLanguages.isSure(0.5f, 20f))
    }

    @Test
    fun `the text grows by what is settled and shows what is still open`() {
        val text = TinyAsrText()
        fun events(vararg events: String) = events.joinToString("") { it + "\u001E" }
        assertEquals("Hallo", text.apply(events("PHallo")))
        assertNull(text.apply(""))
        assertEquals("Hallo Welt", text.apply(events("PHallo Welt")))
        assertEquals("Hallo Welt. Und", text.apply(events("CHallo Welt.", "P Und")))
        assertEquals("Hallo Welt. Und jetzt.", text.apply(events("C Und jetzt.")))
        assertNull(text.apply(events("P")))
        assertEquals("Anders.", text.apply(events("RAnders.")))
        assertEquals("Anders.", text.text())
    }

    @Test
    fun `dots at the end of a whole sentence go`() {
        assertEquals("Ich komme", TinyAsrText.withoutTrail("Ich komme..."))
        assertEquals("Ich komme", TinyAsrText.withoutTrail("Ich komme … "))
        assertEquals("Ich komme.", TinyAsrText.withoutTrail("Ich komme."))
    }

    @Test
    fun `a long recording is cut in its pause`() {
        val rate = 1000
        // a tone with one pause from 8.0 to 8.5 s
        val audio = FloatArray(20 * rate) { i -> if (i in 8 * rate until 8 * rate + rate / 2) 0f else 0.5f }
        fun end(from: Int) = QuietCut.end(audio.size, from, 10 * rate, rate) { a, b -> audio.copyOfRange(a, b) }
        assertTrue(end(0) in 8 * rate + 100..8 * rate + 400, "cut at ${end(0)}")
        assertEquals(audio.size, end(10 * rate))
        // without any pause it still moves on, and by no more than it may
        val first = end(9 * rate)
        assertTrue(first in 15 * rate..19 * rate, "cut at $first")
    }
}
