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

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * When "Keep screen awake" holds the screen on: the one rule for every surface a dictation runs on.
 *
 * The screen must stay on while the user speaks, while the audio is transcribed and while the rewording
 * runs (issue #231). Everything else (idle, an error, a promo, kept audio) has no work in flight and must not
 * keep the device awake. Nor does a dictation that waits for a connection (#420): that can take minutes, and it is
 * sent when the phone is next in use.
 *
 * Each surface applies it to a window of its own, because the flag only works on a window that is on
 * screen: the keyboard to the IME window, the voice-input popup to its activity, the voice input method to
 * its input window, the floating button to its overlay. The rule used to be written out in the keyboard
 * alone. The floating button had its own copy that held the screen only while recording, and the popup and
 * the voice input method had none, so a dictation through SwiftKey's or HeliBoard's mic was lost to the
 * screen timeout (issue #512).
 *
 * Pure, so the decision is unit-testable without a window.
 */
object DictateScreenAwake {
    fun shouldKeepScreenOn(keepScreenAwake: Boolean, state: DictateController.UiState): Boolean =
        keepScreenAwake && when (state) {
            is DictateController.UiState.Transcribing -> !state.waitingForConnection
            is DictateController.UiState.Recording,
            is DictateController.UiState.Rewording,
            -> true
            else -> false
        }

    /** The rule over the controller's state and the setting, for a window that holds the flag. */
    fun flow(keepScreenAwake: Flow<Boolean>): Flow<Boolean> =
        combine(DictateController.state, keepScreenAwake) { state, keep -> shouldKeepScreenOn(keep, state) }
            .distinctUntilChanged()
}
