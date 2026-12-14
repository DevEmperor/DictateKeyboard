/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.dictate.recognition

import dev.patrickgold.florisboard.dictate.DictateController
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Issue #512: the external voice-input interface has to honour "Keep screen awake" for the whole
 * dictation, not only while the keyboard window is in front. The decision is kept pure so it can be
 * checked without an Activity; the Activity applies it to its window and clears it on teardown.
 */
class RecognitionScreenAwakeTest {

    private val recording = DictateController.UiState.Recording(startedAtMs = 0L)
    private val transcribing = DictateController.UiState.Transcribing(startedAtMs = 0L)
    private val rewording = DictateController.UiState.Rewording("Formal")

    @Test
    fun `work in flight keeps the screen awake when the setting is on`() {
        assertTrue(RecognitionScreenAwake.shouldKeepScreenOn(true, recording))
        assertTrue(RecognitionScreenAwake.shouldKeepScreenOn(true, transcribing))
        assertTrue(RecognitionScreenAwake.shouldKeepScreenOn(true, rewording))
    }

    @Test
    fun `the setting off never keeps the screen awake`() {
        assertFalse(RecognitionScreenAwake.shouldKeepScreenOn(false, recording))
        assertFalse(RecognitionScreenAwake.shouldKeepScreenOn(false, transcribing))
        assertFalse(RecognitionScreenAwake.shouldKeepScreenOn(false, rewording))
    }

    @Test
    fun `idle and terminal states clear the flag`() {
        assertFalse(RecognitionScreenAwake.shouldKeepScreenOn(true, DictateController.UiState.Idle))
        assertFalse(
            RecognitionScreenAwake.shouldKeepScreenOn(
                true,
                DictateController.UiState.Error(message = "No internet connection"),
            ),
        )
        assertFalse(
            RecognitionScreenAwake.shouldKeepScreenOn(
                true,
                DictateController.UiState.Interrupted(seconds = 5L),
            ),
        )
        assertFalse(
            RecognitionScreenAwake.shouldKeepScreenOn(
                true,
                DictateController.UiState.Promo(DictateController.PromoKind.RATE),
            ),
        )
    }
}
