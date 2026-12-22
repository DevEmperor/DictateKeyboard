/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.ime.nlp

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Space may only swap in what was computed for the very word it ends (issue #451, and "time" that became "Tim"). */
class WordCandidatesTest {
    private val offered = WordSuggestionCandidate("tim")
    private val corrected = WordSuggestionCandidate("Tim", isEligibleForAutoCommit = true)

    @Test
    fun `the word it was computed for is corrected`() {
        assertEquals(corrected, WordCandidates("tim", listOf(offered, corrected)).autoCommitFor("tim"))
    }

    @Test
    fun `a word that has grown since is left as typed`() {
        assertNull(WordCandidates("tim", listOf(offered, corrected)).autoCommitFor("time"))
    }

    @Test
    fun `what belongs to no typed word may be taken by any`() {
        assertEquals(corrected, WordCandidates(null, listOf(corrected)).autoCommitFor("time"))
    }

    @Test
    fun `what is only offered is never swapped in`() {
        assertNull(WordCandidates("tim", listOf(offered)).autoCommitFor("tim"))
    }
}
