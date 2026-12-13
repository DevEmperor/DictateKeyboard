/*
 * Licensed under the Apache License, Version 2.0 (the "License").
 * You may obtain a copy of the License at https://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.ime.nlp.latin

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class GlideContextTest {
    private val bi = NgramIndex.parse("the end\t5000\nthe world\t12\n")
    private val tri = NgramIndex.parse("in the world\t2000\n")
    private val candidates = listOf("end", "World", "wood")

    @Test
    fun `evidence from two words can outweigh a common pair even after a phantom space`() {
        val bonuses = GlideContext.bonuses("en", "IN the", candidates, bi, tri)
        assertTrue(bonuses.getValue("World") > bonuses.getValue("end"))
        assertEquals(bonuses, GlideContext.bonuses("en", "IN the ", candidates, bi, tri))
        assertEquals(setOf("end", "World"), bonuses.keys)
    }

    @Test
    fun `frequent phrases still distinguish the previous two words`() {
        // Counts sampled from en_bigrams.txt and en_trigrams.txt.
        val pairs = NgramIndex.parse("the end\t5152\nthe world\t5984\n")
        val triples = NgramIndex.parse("at the end\t2278\nat the world\t123\nin the end\t427\nin the world\t1462\n")
        val at = GlideContext.bonuses("en", "at the ", candidates, pairs, triples)
        val inside = GlideContext.bonuses("en", "in the ", candidates, pairs, triples)
        assertTrue(at.getValue("end") > at.getValue("World"))
        assertTrue(inside.getValue("World") > inside.getValue("end"))
    }

    @Test
    fun `punctuation and line breaks stop the history`() {
        val oneWord = GlideContext.bonuses("en", "the ", candidates, bi, tri)
        assertTrue(oneWord.getValue("end") > oneWord.getValue("World"))
        for (before in listOf("in. the ", "in\nthe ", "in, the ")) {
            assertEquals(oneWord, GlideContext.bonuses("en", before, candidates, bi, tri))
        }
        for (before in listOf("in the. ", "in the\n ", "", "   ")) {
            assertTrue(GlideContext.bonuses("en", before, candidates, bi, tri).isEmpty())
        }
    }

    @Test
    fun `no evidence means no change with either or both tables missing`() {
        val empty = NgramIndex.EMPTY
        assertTrue(GlideContext.bonuses("en", "in the ", candidates, empty, empty).isEmpty())
        assertTrue(GlideContext.bonuses("en", "all ", candidates, bi, empty).isEmpty())
        assertEquals(setOf("World"), GlideContext.bonuses("en", "in the ", candidates, empty, tri).keys)
    }

    @Test
    fun `both context and candidates use dictionary folding and retain original spelling`() {
        val pairs = NgramIndex.parse("cafe creme\t40\n")
        val bonuses = GlideContext.bonuses("fr", "Café ", listOf("crème", "crue"), pairs, NgramIndex.EMPTY)
        assertEquals(setOf("crème"), bonuses.keys)
    }

    @Test
    fun `even the strongest evidence cannot overturn a clear stroke`() {
        val huge = NgramIndex.parse("the world\t1000000\n")
        val bonuses = GlideContext.bonuses("en", "in the ", candidates, huge, tri)
        assertEquals(GlideContext.MAX_BONUS, bonuses.getValue("World"))
        assertTrue(GlideContext.MAX_BONUS < kotlin.math.ln(2.0))
    }
}
