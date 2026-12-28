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
 * How a discarded recording takes its leave of the bar. Capture has ended the moment one of these is set;
 * the bar only stays for [barMs] so the user sees where the recording went.
 */
enum class DiscardMotion {
    NONE,

    /** Slid off the held mic: the mic itself flies into the bin, which closes over it. */
    THROWN,

    /** Tapped on the bin: what stands on the bar is swept into it. */
    SWEPT;

    val barMs: Long
        get() = when (this) {
            NONE -> 0L
            THROWN -> FLIGHT_MS + BIN_CLOSE_MS
            SWEPT -> SWEEP_MS + BIN_CLOSE_MS
        }

    companion object {
        /** From leaving the finger to landing in the bin. */
        const val FLIGHT_MS = 500L

        /** From the tap on the bin until the bar's content has disappeared in it. */
        const val SWEEP_MS = 260L

        /** The lid falling shut and the bin settling. */
        const val BIN_CLOSE_MS = 340L
    }
}

/**
 * Everything the hold-to-record visuals (issue #235) need, in one value.
 *
 * Deliberately a single state rather than a flow per concern. The phase, the lock confirmation and the
 * discard all change at the same instant, but as separate flows they reached the UI in separate
 * frames — and each of those in-between frames was visible: the key flashing its ordinary icon before
 * the lock appeared, and the thrown mic snapping back to the key for a frame before setting off. One
 * value cannot be observed half-updated.
 */
data class PushToTalkVisuals(
    val phase: PushToTalkPhase = PushToTalkPhase.NONE,
    /** True for a moment after latching, while the key shows a lock instead of its usual icon. */
    val lockFlash: Boolean = false,
    /** Set from the instant a recording is thrown away until the bar has shown it. */
    val discard: DiscardMotion = DiscardMotion.NONE,
) {
    val discarding: Boolean get() = discard != DiscardMotion.NONE

    /** True while the bar belongs to the gesture: nothing on it can be tapped, or nothing is recorded any more. */
    val barBusy: Boolean get() = phase.fingerDown || discarding
}
