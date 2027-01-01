/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.dictate

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Issue #512: every voice surface has to honour "Keep screen awake" for the whole dictation, not only the
 * keyboard window. The keyboard, the voice-input popup, the voice input method and the floating button all
 * ask [DictateScreenAwake], so this is the one place the rule is checked.
 */
class DictateScreenAwakeTest {

    private val recording = DictateController.UiState.Recording(startedAtMs = 0L)
    private val transcribing = DictateController.UiState.Transcribing(startedAtMs = 0L)
    private val rewording = DictateController.UiState.Rewording("Formal")

    @Test
    fun `work in flight keeps the screen awake when the setting is on`() {
        assertTrue(DictateScreenAwake.shouldKeepScreenOn(true, recording))
        assertTrue(DictateScreenAwake.shouldKeepScreenOn(true, transcribing))
        assertTrue(DictateScreenAwake.shouldKeepScreenOn(true, rewording))
    }

    @Test
    fun `a dictation that waits for a connection lets the screen go dark`() {
        // It can take minutes, and is sent when the phone is next in use (#420).
        assertFalse(DictateScreenAwake.shouldKeepScreenOn(true, transcribing.copy(waitingForConnection = true)))
    }

    @Test
    fun `the setting off never keeps the screen awake`() {
        assertFalse(DictateScreenAwake.shouldKeepScreenOn(false, recording))
        assertFalse(DictateScreenAwake.shouldKeepScreenOn(false, transcribing))
        assertFalse(DictateScreenAwake.shouldKeepScreenOn(false, rewording))
    }

    @Test
    fun `idle and terminal states clear the flag`() {
        assertFalse(DictateScreenAwake.shouldKeepScreenOn(true, DictateController.UiState.Idle))
        assertFalse(
            DictateScreenAwake.shouldKeepScreenOn(
                true,
                DictateController.UiState.Error(message = "No internet connection"),
            ),
        )
        assertFalse(
            DictateScreenAwake.shouldKeepScreenOn(
                true,
                DictateController.UiState.Interrupted(seconds = 5L),
            ),
        )
        assertFalse(
            DictateScreenAwake.shouldKeepScreenOn(
                true,
                DictateController.UiState.Promo(DictateController.PromoKind.RATE),
            ),
        )
    }
}
