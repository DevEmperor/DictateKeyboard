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

package dev.patrickgold.florisboard.ime.nlp

import dev.patrickgold.florisboard.ime.input.InputShiftState
import dev.patrickgold.florisboard.lib.FlorisLocale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** The strip shows, and a tap writes, the case the Shift key is set to. */
class ShiftedCandidatesTest {
    private val english = FlorisLocale.from("en")

    private fun strip(vararg words: String): List<SuggestionCandidate> = words.map { WordSuggestionCandidate(it) }

    private fun List<SuggestionCandidate>.shown(shift: InputShiftState, locale: FlorisLocale = english) =
        casedByShift(shift, locale).map { it.text.toString() }

    @Test
    fun `one Shift gives every word its capital`() {
        val offered = strip("wor", "world", "work")
        assertEquals(listOf("Wor", "World", "Work"), offered.shown(InputShiftState.SHIFTED_MANUAL))
        assertEquals(listOf("Wor", "World", "Work"), offered.shown(InputShiftState.SHIFTED_AUTOMATIC))
    }

    @Test
    fun `caps lock gives capitals throughout`() {
        assertEquals(listOf("WORLD", "DON'T"), strip("world", "don't").shown(InputShiftState.CAPS_LOCK))
    }

    @Test
    fun `without Shift the strip is the very list that was offered`() {
        val offered = strip("world", "Work")
        assertSame(offered, offered.casedByShift(InputShiftState.UNSHIFTED, english))
    }

    @Test
    fun `capitals a word already has are never made small`() {
        assertEquals(listOf("NASA", "McDonald"), strip("NASA", "McDonald").shown(InputShiftState.SHIFTED_MANUAL))
    }

    @Test
    fun `the vocabulary still gets the word as it was offered`() {
        val shouted = strip("world").casedByShift(InputShiftState.CAPS_LOCK, english).single()
        assertEquals("WORLD", shouted.text.toString())
        assertEquals("world", shouted.spelling.toString())
        // A learned word is offered in one case and stored in another, and it is the stored one that counts.
        val learned = WordSuggestionCandidate("Dictate", isLearned = true, spelling = "dictate")
        val shown = listOf(learned).casedByShift(InputShiftState.CAPS_LOCK, english).single()
        assertEquals("dictate", shown.spelling.toString())
        assertTrue(shown.isLearned)
    }

    /** Space corrects in the case the word was typed in, so a word in another case is not what it will write. */
    @Test
    fun `a word whose case changed is no longer marked as what Space writes`() {
        val offered = listOf(WordSuggestionCandidate("teh"), WordSuggestionCandidate("the", isEligibleForAutoCommit = true))
        assertTrue(offered.casedByShift(InputShiftState.SHIFTED_MANUAL, english).none { it.isEligibleForAutoCommit })
    }

    @Test
    fun `two spellings that Shift makes equal are shown once, with the mark that is still true`() {
        val offered = listOf(
            WordSuggestionCandidate("haus"),
            WordSuggestionCandidate("Haus", isEligibleForAutoCommit = true),
            WordSuggestionCandidate("Hausaufgaben"),
        )
        val shown = offered.casedByShift(InputShiftState.SHIFTED_MANUAL, FlorisLocale.from("de"))
        assertEquals(listOf("Haus", "Hausaufgaben"), shown.map { it.text.toString() })
        assertTrue(shown.first().isEligibleForAutoCommit)
        assertEquals(listOf("HAUS", "HAUSAUFGABEN"), offered.shown(InputShiftState.CAPS_LOCK))
    }

    @Test
    fun `an address is not a word to capitalise`() {
        val offered = strip("jane@example.com", "https://example.com/aB", "mail")
        assertEquals(
            listOf("jane@example.com", "https://example.com/aB", "MAIL"),
            offered.shown(InputShiftState.CAPS_LOCK),
        )
    }

    @Test
    fun `the language decides its capitals`() {
        val turkish = FlorisLocale.from("tr")
        assertEquals(listOf("İyi"), strip("iyi").shown(InputShiftState.SHIFTED_MANUAL, turkish))
        assertEquals(listOf("İYİ"), strip("iyi").shown(InputShiftState.CAPS_LOCK, turkish))
    }

    @Test
    fun `a script without case is the very list that was offered`() {
        val offered = strip("مرحبا", "你好")
        assertSame(offered, offered.casedByShift(InputShiftState.CAPS_LOCK, FlorisLocale.from("ar")))
    }
}
