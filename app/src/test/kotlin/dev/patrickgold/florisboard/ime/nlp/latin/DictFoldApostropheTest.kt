/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.ime.nlp.latin

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Issue #506: Ukrainian and Belarusian write one apostrophe three ways. All three have to reach the
 * same dictionary and learned-word key, or a word picked from the `ь` popup (`ʼ`) can never prefix-match
 * a dictionary entry written with `'`.
 */
class DictFoldApostropheTest {

    @Test
    fun `all apostrophe spellings fold to ascii in ukrainian`() {
        assertEquals("м'ясо", DictFold.foldKey("uk", "м'ясо"))
        assertEquals("м'ясо", DictFold.foldKey("uk", "м’ясо"))
        assertEquals("м'ясо", DictFold.foldKey("uk", "мʼясо"))
        // Case folds too, as for every language.
        assertEquals("м'ясо", DictFold.foldKey("uk", "М’ЯСО"))
        assertEquals("комп'ютер", DictFold.foldKey("uk", "компʼютер"))
    }

    @Test
    fun `belarusian folds the same way`() {
        assertEquals("з'явіцца", DictFold.foldKey("be", "з’явіцца"))
        assertEquals("з'явіцца", DictFold.foldKey("be", "зʼявіцца"))
    }

    @Test
    fun `other languages are untouched`() {
        // French folds accents but not the apostrophe; English is a plain lowercase.
        assertEquals("l’homme", DictFold.foldKey("fr", "l’homme"))
        assertEquals("don’t", DictFold.foldKey("en", "don’t"))
        assertEquals("donʼt", DictFold.foldKey("en", "donʼt"))
        assertFalse(DictFold.hasNonTrivialFold("en"))
        // French folds accents (a separate rule), but its apostrophe spelling is left alone.
        assertTrue(DictFold.hasNonTrivialFold("fr"))
    }

    /** Another apostrophe is not a misspelling, so nothing is restored on Space. */
    @Test
    fun `only letters are restored, never the apostrophe`() {
        assertFalse(DictFold.restoresSpellings("uk"))
        assertFalse(DictFold.restoresSpellings("be"))
        for (lang in listOf("fr", "pl", "af", "ar")) assertTrue(DictFold.restoresSpellings(lang), lang)
        assertFalse(DictFold.restoresSpellings("en"))
    }

    @Test
    fun `the apostrophe languages are folded indexes as well as keys`() {
        assertTrue(DictFold.hasNonTrivialFold("uk"))
        assertTrue(DictFold.hasNonTrivialFold("be"))
    }
}
