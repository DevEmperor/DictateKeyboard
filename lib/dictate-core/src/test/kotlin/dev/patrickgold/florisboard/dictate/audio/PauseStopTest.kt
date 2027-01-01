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

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PauseStopTest {
    private val stop = PauseStop(2_000)

    private fun PauseStop.hear(ms: Int, probability: Float): List<Float> =
        List(ms / 32) { onWindow(probability) }

    /** After how many milliseconds of [probability] the recording ends, or null if it runs on for a minute. */
    private fun PauseStop.endsAfter(probability: Float): Int? =
        (1..60_000 / 32).firstOrNull { onWindow(probability) >= 1f }?.times(32)

    @Test
    fun aPauseOfTheChosenLengthEndsTheRecording() {
        for (seconds in 1..5) {
            val stop = PauseStop(seconds * 1000)
            stop.hear(1_000, 0.9f)
            val end = stop.endsAfter(0.02f)!!
            assertTrue(end in seconds * 1000 - 32..seconds * 1000, "$seconds s ended after $end ms")
        }
    }

    @Test
    fun beforeTheFirstWordThereIsTimeToThink() {
        assertNull(stop.endsAfter(0.02f))
    }

    @Test
    fun aCoughOrATapIsNotSomethingSaid() {
        repeat(20) {
            stop.hear(64, 0.9f)
            stop.hear(700, 0.02f)
        }
        assertNull(stop.endsAfter(0.02f))
    }

    @Test
    fun aShortYesIsSomethingSaid() {
        stop.hear(256, 0.8f)
        assertTrue(stop.endsAfter(0.02f) != null)
    }

    @Test
    fun whoeverGoesOnTalkingTakesTheStopBack() {
        stop.hear(1_000, 0.9f)
        assertTrue(stop.hear(1_900, 0.02f).last() > 0.5f)
        assertEquals(0f, stop.hear(96, 0.9f).last())
        assertTrue(stop.endsAfter(0.02f)!! > 1_900)
    }

    @Test
    fun theStopWaitsForSomebodyWhoMayBeStartingToTalk() {
        stop.hear(1_000, 0.9f)
        val before = stop.hear(1_984 - 32, 0.02f).last()
        assertEquals(List(2) { before }, stop.hear(64, 0.9f))
    }

    @Test
    fun clicksInThePauseDoNotKeepTheRecordingGoing() {
        stop.hear(1_000, 0.9f)
        val windows = generateSequence(0) { it + 1 }.map { if (it % 10 == 0) 0.9f else 0.02f }
        assertTrue(windows.take(100).any { stop.onWindow(it) >= 1f })
    }

    @Test
    fun aWordThatFadesOutIsStillSpeech() {
        stop.hear(1_000, 0.9f)
        assertNull(stop.endsAfter(0.4f))
    }

    @Test
    fun theStopIsAnnouncedInTheLastSecondOfThePause() {
        stop.hear(1_000, 0.9f)
        assertEquals(0f, stop.hear(960, 0.02f).max())
        val announced = stop.hear(1_024, 0.02f)
        assertEquals(announced.sorted(), announced)
        assertTrue(announced.first() in 0f..0.1f)
        assertEquals(1f, announced.last())
    }

    @Test
    fun aShortPauseIsAnnouncedForHalfOfItSoThatNotEveryBreathIs() {
        val stop = PauseStop(1_000)
        stop.hear(1_000, 0.9f)
        assertEquals(0f, stop.hear(480, 0.02f).max())
        assertTrue(stop.hear(200, 0.02f).last() > 0f)
    }

    @Test
    fun afterARestartThePauseBeginsAnewButNothingHasToBeSaidAgain() {
        stop.hear(1_000, 0.9f)
        stop.hear(1_900, 0.02f)
        stop.restart()
        assertTrue(stop.endsAfter(0.02f)!! > 1_900)
    }
}
