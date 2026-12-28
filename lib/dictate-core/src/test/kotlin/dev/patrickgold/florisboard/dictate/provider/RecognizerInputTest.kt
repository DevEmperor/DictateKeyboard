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

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

class RecognizerInputTest {

    private fun peakOf(a: FloatArray) = a.maxOf { abs(it) }

    @Test
    fun `a recording that is loud enough passes through untouched`() {
        val loud = floatArrayOf(0.02f, -0.8f, 0.3f, -0.1f)
        assertSame(loud, RecognizerInput.raiseQuiet(loud), "a recording peaking at 80 % must not be altered")
        val atTarget = floatArrayOf(0f, RecognizerInput.TARGET, -0.05f)
        assertSame(atTarget, RecognizerInput.raiseQuiet(atTarget))
    }

    @Test
    fun `one that is only a little quiet is raised as well`() {
        // Two Polish recordings peaking at 18 and 20 % came back empty from Fluid Speech Pro, and in full once raised.
        val raised = RecognizerInput.raiseQuiet(floatArrayOf(0.05f, -0.2f, 0.1f))
        assertEquals(RecognizerInput.TARGET, peakOf(raised), 1e-6f)
    }

    @Test
    fun `a whisper-quiet recording is brought up to the target peak`() {
        // The quietest FLEURS file of #511 peaked at 0.003 and needed 166x.
        val quiet = floatArrayOf(0.001f, -0.003f, 0.002f, 0f)
        val raised = RecognizerInput.raiseQuiet(quiet)
        assertEquals(RecognizerInput.TARGET, peakOf(raised), 1e-6f)
        // One gain for the whole buffer: the shape of the waveform is kept, only its level changes.
        for (i in quiet.indices) assertEquals(quiet[i] * (RecognizerInput.TARGET / 0.003f), raised[i], 1e-5f)
        assertEquals(0.001f, quiet[0], "the caller's buffer is not modified")
    }

    @Test
    fun `near-silence is not blown up into loud noise`() {
        val hiss = floatArrayOf(1e-5f, -2e-5f, 1e-5f)
        val raised = RecognizerInput.raiseQuiet(hiss)
        assertEquals(2e-5f * RecognizerInput.MAX_GAIN, peakOf(raised), 1e-7f)
    }

    @Test
    fun `padding appends silence in proportion and keeps the speech as it was`() {
        val speech = floatArrayOf(0.2f, -0.3f, 0.1f, 0.4f)
        val padded = RecognizerInput.padWithSilence(speech, 0.5f)
        assertEquals(6, padded.size)
        for (i in speech.indices) assertEquals(speech[i], padded[i])
        assertEquals(0f, padded[4])
        assertEquals(0f, padded[5])
        assertSame(speech, RecognizerInput.padWithSilence(speech, 0f), "no factor, no copy")
    }

    @Test
    fun `silence stays silence`() {
        val silence = FloatArray(16)
        assertSame(silence, RecognizerInput.raiseQuiet(silence))
        val empty = FloatArray(0)
        assertSame(empty, RecognizerInput.raiseQuiet(empty))
    }
}
