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

/**
 * Decides when a recording has gone quiet for long enough to end by itself ("Stop after a pause", issue #541).
 *
 * Fed with the speech probability of one window of [WINDOW_SAMPLES] after the other. Nothing counts before something
 * has been said, so there is time to think first, and a cough or a tap on the table is not something said.
 *
 * The thresholds were measured on 2027-01-01 over 42 clips: two languages, each clean, quiet, whispered, in a car,
 * beside a fan and with voices in the background, and clips of taps, typing, a cough and music. With these, every
 * spoken clip ended after its last word and no other clip ended at all. Lower ones took background voices for the
 * speaker and never ended.
 */
class PauseStop(pauseMs: Int) {
    private val pauseWindows = windowsIn(pauseMs)
    private val countdownWindows = windowsIn(minOf(MAX_COUNTDOWN_MS, pauseMs / 2))

    private var somethingSaid = false
    private var talking = false
    private var speechRun = 0
    private var spokenWindows = 0
    private var gapWindows = 0
    private var silentWindows = 0

    /**
     * Takes in the next window and returns how far the stop has come: 0 while there is none in sight, rising over the
     * last second of the pause, and 1 when the recording is to end.
     */
    fun onWindow(speechProbability: Float): Float {
        talking = speechProbability >= if (talking) KEEPS_TALKING else STARTS_TALKING
        speechRun = if (talking) speechRun + 1 else 0
        when {
            !somethingSaid -> listenForFirstWords()
            // Two windows can be a click. The pause waits for them, and only the third takes it back.
            talking -> if (speechRun >= RESUMES_WINDOWS) silentWindows = 0
            else -> silentWindows++
        }
        val left = pauseWindows - silentWindows
        return if (left >= countdownWindows) 0f else 1f - left.coerceAtLeast(0) / countdownWindows.toFloat()
    }

    /** The pause begins anew, for example after the user paused the recording or chose a prompt. */
    fun restart() {
        silentWindows = 0
    }

    private fun listenForFirstWords() {
        if (talking) {
            spokenWindows++
            gapWindows = 0
            somethingSaid = spokenWindows >= SAID_WINDOWS
        } else if (++gapWindows > WORD_GAP_WINDOWS) {
            spokenWindows = 0
        }
    }

    companion object {
        /** What the speech detector takes in at a time: 32 ms at 16 kHz. */
        const val WINDOW_SAMPLES = 512
        private const val WINDOW_MS = 32

        private const val STARTS_TALKING = 0.5f
        private const val KEEPS_TALKING = 0.35f

        /** Just under a quarter of a second, about a short "yes". */
        private const val SAID_WINDOWS = 7
        private const val WORD_GAP_WINDOWS = 8
        private const val RESUMES_WINDOWS = 3

        /** How long the stop is announced, or half of a short pause: every breath would announce it otherwise. */
        private const val MAX_COUNTDOWN_MS = 1_000

        private fun windowsIn(ms: Int): Int = (ms / WINDOW_MS).coerceAtLeast(1)
    }
}
