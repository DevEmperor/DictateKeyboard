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

import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals

class SpokenLanguagesTest {
    private fun merge(selection: String, vararg locales: String) =
        SpokenLanguages.merge(selection, locales.map { Locale.forLanguageTag(it) })

    @Test
    fun `what was picked for dictation comes before the keyboard and the system`() {
        assertEquals(listOf("pl", "en", "de"), merge("detect,pl,en", "de-DE", "en-US"))
        assertEquals(listOf("de", "en"), merge("detect", "de-AT", "en-GB"))
    }

    @Test
    fun `a language is there once, in the variant that was picked`() {
        val picked = DictateLanguages.all.first { it.code.equals("zh-TW", ignoreCase = true) }.code
        assertEquals(listOf(picked), merge(picked, "zh-CN"))
    }

    @Test
    fun `nothing known is nothing`() {
        assertEquals(emptyList(), merge("detect"))
        assertEquals(emptyList(), merge("detect", "tlh"))
    }
}
