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

/**
 * Whether the voice-input popup should hold the screen on (issue #512).
 *
 * The keyboard path already does this at window level ([dev.patrickgold.florisboard.FlorisImeService]),
 * but the external voice-input interface (`RecognizerIntent.ACTION_RECOGNIZE_SPEECH`, used by SwiftKey's
 * microphone button and others) runs in [RecognitionActivity]. Without the flag the screen can time out
 * mid-recording and take the session with it.
 *
 * The states are the same three the keyboard holds the flag through: the screen must stay on while the
 * user speaks, while the audio is transcribed, and while the AI rewording runs. Everything else — idle,
 * an error, a promo, kept audio — has no work in flight and must not keep the device awake.
 *
 * Pure, so the decision is unit-testable without an Activity or a window.
 */
object RecognitionScreenAwake {
    fun shouldKeepScreenOn(keepScreenAwake: Boolean, state: DictateController.UiState): Boolean =
        keepScreenAwake && when (state) {
            is DictateController.UiState.Recording,
            is DictateController.UiState.Transcribing,
            is DictateController.UiState.Rewording,
            -> true
            else -> false
        }
}
