/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package dev.patrickgold.florisboard.ime.nlp.latin

import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** A fix is written the way the word it replaces was typed, caps lock included. */
class WordCasingTest {

    /** The case that wrote `Merci` over `MERCI`: a word in capitals is its own dictionary word, not a fix. */
    @Test
    fun `a word typed in capitals is the dictionary's word in capitals`() {
        assertEquals("MERCI", casedLikeTyped("MERCI", "merci"))
        assertEquals("BEAUCOUP", casedLikeTyped("BEAUCOUP", "beaucoup"))
        assertEquals("DOBRY", casedLikeTyped("DOBRY", "dobry"))
    }

    @Test
    fun `a restored accent keeps the capitals`() {
        assertEquals("ÉTAT", casedLikeTyped("ETAT", "état"))
        assertEquals("ÇA", casedLikeTyped("CA", "ça"))
        assertEquals("MÄDCHEN", casedLikeTyped("MADCHEN", "Mädchen"))
        assertEquals("CAN'T", casedLikeTyped("CANT", "can't"))
    }

    @Test
    fun `one capital is the start of a sentence`() {
        assertEquals("Merci", casedLikeTyped("Merci", "merci"))
        assertEquals("À", casedLikeTyped("A", "à"))
        assertEquals("Avoir", casedLikeTyped("A", "avoir"))
        assertFalse(isAllCaps("A"))
        assertFalse(isAllCaps("A1"))
        assertFalse(isAllCaps("L'"))
    }

    @Test
    fun `a small word stays as the dictionary has it`() {
        assertEquals("merci", casedLikeTyped("merci", "merci"))
        assertEquals("Haus", casedLikeTyped("haus", "Haus"))
        assertEquals("iPhone", casedLikeTyped("iphone", "iPhone"))
        // Mixed case is nobody's caps lock.
        assertEquals("Merci", casedLikeTyped("MErci", "merci"))
    }

    @Test
    fun `digits and apostrophes do not break a word in capitals`() {
        assertTrue(isAllCaps("L'ETAT"))
        assertTrue(isAllCaps("B2B"))
    }

    /** Arabic has no case, so nothing there is ever in capitals. */
    @Test
    fun `a script without case is left alone`() {
        assertFalse(isAllCaps("مرحبا"))
        assertEquals("أن", casedLikeTyped("ان", "أن"))
    }

    @Test
    fun `the language decides its capitals`() {
        val turkish = Locale.forLanguageTag("tr")
        assertEquals("GİT", casedLikeTyped("GİT", "git") { it.uppercase(turkish) })
        assertEquals("GIT", casedLikeTyped("GIT", "git"))
    }
}
