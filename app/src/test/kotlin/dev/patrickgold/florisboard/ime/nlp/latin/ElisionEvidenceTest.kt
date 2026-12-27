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
 * The corpus rule behind French apostrophe restoration (issue #212, French follow-up).
 *
 * [FrenchElisionEvalTest] measures what the rule is worth against the shipped data; this one pins the
 * behaviour that measurement depends on, so it still fails on a checkout where the corpora are absent.
 */
class ElisionEvidenceTest {

    private fun fr(word: String) = DictFold.foldKey("fr", word)
    private fun key(word: String) = ElisionEvidence.key(fr(word))

    private val corpus = ElisionEvidence.parse(
        """
        |c'est un	600
        |cest un	5
        |qu’elle a	160
        |quelle est	80
        |de la	9000
        """.trimMargin(),
    ) { fr(it) }

    // --- the table -------------------------------------------------------------------------------

    @Test
    fun `only apostrophe forms and their bare spellings are kept`() {
        assertEquals(setOf("c'est", "cest", "qu'elle", "quelle"), corpus.keys)
    }

    @Test
    fun `a token is counted in every n-gram it appears in`() {
        assertEquals(600, corpus["c'est"])
        assertEquals(160, corpus["qu'elle"])
    }

    @Test
    fun `the typographic apostrophe is the same word as the straight one`() {
        // The corpus writes qu’elle and the reconstruction writes qu'elle; DictFold leaves both alone,
        // because an apostrophe is punctuation rather than a diacritic.
        assertEquals("qu'elle", key("qu’elle"))
        assertTrue(ElisionEvidence.isAttested(corpus, key("qu'elle")))
    }

    @Test
    fun `an accent is folded away on both sides, so the corpus spelling is found`() {
        assertEquals(key("l'année"), key("l'annee"))
    }

    // --- the rule --------------------------------------------------------------------------------

    @Test
    fun `a form the corpus never writes is not a word`() {
        // "on" is a word and `n'` is a prefix, so the reconstruction offers n'on — and running French
        // never contains it. This is the whole guard against inventing words.
        assertFalse(ElisionEvidence.isAttested(corpus, key("n'on")))
        assertTrue(("n" to "on") in LatinLanguageProvider.frenchElisionSplits("non"))
    }

    @Test
    fun `a lopsided pair is a slip and may be replaced`() {
        // cest appears 5 times against c'est 600 — 120x, well past the threshold.
        assertTrue(ElisionEvidence.mayReplace(corpus, key("cest"), key("c'est")))
    }

    @Test
    fun `a close pair is two real words and may only be offered`() {
        // quelle 80 against qu'elle 160 — twice as common is not evidence of a typo.
        assertFalse(ElisionEvidence.mayReplace(corpus, key("quelle"), key("qu'elle")))
    }

    @Test
    fun `a spelling nobody wrote is no obstacle, one that was written once in a while is`() {
        // 12 is the rarest pair the shipped table holds.
        val rare = ElisionEvidence.parse("l'or est\t12\n") { fr(it) }
        assertTrue(ElisionEvidence.mayReplace(rare, key("lor"), key("l'or")))
        val sometimes = ElisionEvidence.parse("l'or est\t${ElisionEvidence.DOMINANCE - 1}\nlor est\t1\n") { fr(it) }
        assertFalse(ElisionEvidence.mayReplace(sometimes, key("lor"), key("l'or")))
    }

    @Test
    fun `nothing is replaced when the corpus is missing`() {
        assertFalse(ElisionEvidence.mayReplace(emptyMap(), key("cest"), key("c'est")))
    }

    // --- a typed spelling that is a word itself (#536) -------------------------------------------

    // Half of all `aide` in this corpus stands behind an l', as in the real one; `était` mostly stands alone.
    private val news = ElisionEvidence.parse(
        """
        |l'aide de	300
        |l’aide aux	200
        |une aide	500
        |qu'il était	900
        |j'étais là	100
        """.trimMargin(),
    ) { fr(it) }

    @Test
    fun `the half behind the apostrophe is counted with and without a first half`() {
        assertEquals(0.5, news.shares["l'aide"])
        assertEquals(1.0, news.shares["qu'il"])
        assertEquals(setOf("l'aide", "qu'il", "j'etais"), news.shares.keys)
    }

    @Test
    fun `the subtitles fill in what the news does not print`() {
        val both = news.withSpoken("t'es\t3559\t3010\t10298\nt'inquiete\t362\t0\t594\nnot a row\nx'y\t1\t2\n")
        assertEquals(news.keys + setOf("t'es", "tes", "t'inquiete", "tinquiete"), both.keys)
        assertEquals(news["l'aide"], both["l'aide"])
        assertTrue(ElisionEvidence.isAttested(both, key("t'inquiète")))
        assertTrue(ElisionEvidence.mayReplace(both, key("tinquiete"), key("t'inquiète")))
        // Offered beside tes, never instead of it.
        assertFalse(ElisionEvidence.mayReplace(both, key("tes"), key("t'es")))
    }

    @Test
    fun `an elision is as common as its share of its second half`() {
        assertEquals(210.0 - 8, ElisionEvidence.frequency(news, key("l'aide"), 210)!!, 0.1)
        assertEquals(200.0, ElisionEvidence.frequency(news, key("qu'il"), 200)!!, 0.0)
        assertEquals(null, ElisionEvidence.frequency(news, key("m'aide"), 210))
    }

    @Test
    fun `a word people say stays although the news never print it`() {
        // laide is nowhere in the table, so the ratio alone lets l'aide replace it: 500 to nothing.
        assertTrue(ElisionEvidence.mayReplace(news, key("laide"), key("l'aide")))
        // The subtitles know better: fr.json has aide at 210 and laide at 167.
        assertFalse(ElisionEvidence.outweighsWord(news, key("l'aide"), halfFreq = 210, wordFreq = 167))
    }

    @Test
    fun `a spelling that is itself a slip of the subtitles gives way`() {
        assertTrue(ElisionEvidence.outweighsWord(news, key("j'étais"), halfFreq = 221, wordFreq = 152))
    }

    @Test
    fun `an elision the table does not know outweighs nothing`() {
        assertFalse(ElisionEvidence.outweighsWord(news, key("m'aide"), halfFreq = 255, wordFreq = 128))
        assertFalse(ElisionEvidence.outweighsWord(ElisionEvidence.Table.EMPTY, key("l'aide"), 255, 128))
    }

    @Test
    fun `the word in front calls for the elision only when the corpus is sure`() {
        val enough = ElisionEvidence.MIN_AFTER_PREVIOUS.toLong()
        assertTrue(ElisionEvidence.calledFor(elided = enough, bare = 0))
        assertFalse(ElisionEvidence.calledFor(elided = enough - 1, bare = 0))
        assertFalse(ElisionEvidence.calledFor(elided = enough, bare = enough / ElisionEvidence.DOMINANCE + 1))
    }

    @Test
    fun `a typed word stands for itself and for the spelling that only lacks accents`() {
        // The list's word is so common here that it keeps its place wherever it is what was typed.
        fun gives(word: String, vararg forms: String, start: Boolean = false) = LatinLanguageProvider
            .elisionOutweighs(news, key("l'aide"), 210, word, forms.map { it to 200 }, start)
        assertFalse(gives("larme", "larme"))
        assertFalse(gives("Larme", "larme", start = true))
        assertFalse(gives("delire", "délire", "déliré"))
        // The accent of jétais can only be the one of j'étais; the list's jetais has none.
        assertTrue(gives("jétais", "jetais"))
        assertTrue(gives("tinquiete"), "no word of the list at all")
    }

    @Test
    fun `a name has less of a claim where nobody wrote it as one`() {
        // l'aide stands at 202 here, so a name at 165 is 25 times rarer, like Jaime beside j'aime.
        fun gives(word: String, freq: Int, start: Boolean) = LatinLanguageProvider
            .elisionOutweighs(news, key("l'aide"), 210, word, listOf("Jaime" to freq), start)
        assertTrue(gives("jaime", 165, start = false))
        assertTrue(gives("Jaime", 165, start = true))
        assertFalse(gives("Jaime", 165, start = false))
        // Dali beside d'Ali: too close to call, however it was written.
        for (start in listOf(true, false)) assertFalse(gives("dali", 185, start))
        assertFalse(gives("Dali", 185, start = true))
    }

    // --- the splits the rule is asked about ------------------------------------------------------

    @Test
    fun `productive elisions are proposed`() {
        for ((word, split) in mapOf(
            "jaime" to ("j" to "aime"),
            "cest" to ("c" to "est"),
            "daccord" to ("d" to "accord"),
            "quon" to ("qu" to "on"),
            "quelquun" to ("quelqu" to "un"),
            "lhomme" to ("l" to "homme"),
        )) {
            assertTrue(split in LatinLanguageProvider.frenchElisionSplits(word), "$word")
        }
    }

    @Test
    fun `an accented suffix is recognised by its base letter`() {
        assertTrue(("l" to "état") in LatinLanguageProvider.frenchElisionSplits("létat"))
    }

    @Test
    fun `a consonant cannot start an elided suffix`() {
        assertTrue(LatinLanguageProvider.frenchElisionSplits("jchat").isEmpty())
        assertTrue(LatinLanguageProvider.frenchElisionSplits("ltrain").isEmpty())
    }

    @Test
    fun `a word shorter than its prefix is not a split of it`() {
        assertTrue(LatinLanguageProvider.frenchElisionSplits("qu").isEmpty())
    }
}
