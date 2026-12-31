/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.dictate.audio

import dev.patrickgold.florisboard.dictate.provider.SpeechFound
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The rule on top of the VAD: what it reports is kept, but not everything it reports is a dictation. */
class SpeechGateTest {

    private val click = 1_000 until 1_000 + SpeechGate.MIN_SPEECH_SAMPLES - 1
    private val word = 20_000 until 20_000 + SpeechGate.MIN_SPEECH_SAMPLES

    @Test
    fun `silence and short noises are no dictation, however many`() {
        assertFalse(SpeechGate.countsAsSpeech(emptyList()))
        assertFalse(SpeechGate.countsAsSpeech(listOf(click)))
        assertFalse(SpeechGate.countsAsSpeech(listOf(click, click, click)))
    }

    @Test
    fun `a quarter of a second of speech is, wherever it stands`() {
        assertTrue(SpeechGate.countsAsSpeech(listOf(word)))
        assertTrue(SpeechGate.countsAsSpeech(listOf(click, word)))
    }

    @Test
    fun `a sound too short for a dictation is still told from silence`() {
        assertEquals(SpeechFound.NONE, SpeechGate.speechFoundIn(emptyList()))
        assertEquals(SpeechFound.BRIEF, SpeechGate.speechFoundIn(listOf(click, click)))
        assertEquals(SpeechFound.ENOUGH, SpeechGate.speechFoundIn(listOf(click, word)))
    }
}
