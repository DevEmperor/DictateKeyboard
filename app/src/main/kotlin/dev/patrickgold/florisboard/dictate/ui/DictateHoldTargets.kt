/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.dictate.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect

/**
 * Where the on-screen ends of a hold-to-record gesture (issue #235) actually are.
 *
 * The swollen mic is drawn by [DictateHoldOverlay] over the whole keyboard, but it grows out of a key that
 * belongs to the Smartbar and is thrown into a bin that belongs to the recording bar. Guessing a direction
 * and a distance produced a throw that only roughly pointed at the bin; the measured positions let it land
 * in it.
 *
 * Snapshot state on purpose: all three live in the keyboard's one composition, so a key that is hidden and
 * the mic that replaces it change in the same frame.
 */
object DictateHoldTargets {
    /** The visible disc of the mic key in the window, without the key's margin. Null while none is on screen. */
    var micBounds by mutableStateOf<Rect?>(null)

    /** The discard button on the recording bar, in the window. */
    var binBounds by mutableStateOf<Rect?>(null)

    /** How visible the mic key itself is: 0 while the swollen mic stands in for it. */
    var micKeyAlpha by mutableFloatStateOf(1f)

    /** The whole Smartbar row the mic stands in, in the window. Only ever looked up, never drawn from. */
    var barBounds: Rect? = null

    /**
     * Which half of the bar the mic is in, or null while there is none to be seen. The bin is always at the
     * far end, so this is also the way the finger slides to discard: to the left as a rule, but to the right
     * where the mic is at the left edge, where there is no room for a finger on its other side.
     */
    val micInLeftHalf: Boolean?
        get() {
            val mic = micBounds ?: return null
            val bar = barBounds ?: return null
            return mic.center.x < bar.center.x
        }
}
