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

/**
 * Stage of a hold-to-record gesture (issue #235), modelled on the voice-message interaction people
 * already know from messengers.
 *
 * While the finger is down nothing else on screen can be tapped — not the language chip, not pause,
 * not a prompt. That is what [LOCKED] is for: sliding up into the lock target latches the recording
 * so the ordinary recording bar takes over and everything becomes reachable again.
 *
 *  - [NONE]: no hold in progress (tap-toggle, or nothing recording).
 *  - [PRESSED]: the finger has just landed. The mic grows and the recording starts at once, but the
 *    press may still turn out to be a tap, which leaves the recording running on its own.
 *  - [HOLDING]: finger down long enough to be a hold, releasing will send.
 *  - [LOCKED]: slid up into the lock — the recording continues after release and is ended by the
 *    stop button.
 */
enum class PushToTalkPhase {
    NONE,
    PRESSED,
    HOLDING,
    LOCKED;

    /** True while a finger is on the button, whether or not the press has become a hold yet. */
    val fingerDown: Boolean get() = this == PRESSED || this == HOLDING
}
