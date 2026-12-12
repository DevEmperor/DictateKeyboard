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
 * The microphone switch's decisions as plain functions that can be asked without a phone: whether the
 * recorder has to be handed over, and what route to report once it has been. The sequence itself is in
 * the controller.
 */
object MicSwap {

    /**
     * Whether the recorder has to be handed over. A Bluetooth microphone that was asked for and not had
     * leaves the recording where it was (on the phone), and opening the same microphone again would only
     * cost a gap in the audio.
     */
    fun swapNeeded(from: MicRoute, to: MicRoute): Boolean = from.bluetoothActive != to.bluetoothActive

    /**
     * The route to report once [openedSource] is what the recorder runs on. `swapSource` falls back to the
     * source it was on when it cannot open the one asked for and still says it succeeded, so a route that
     * says Bluetooth while the phone's microphone records would make the button's label lie: it becomes
     * "Bluetooth unavailable". Leaving Bluetooth for the phone and falling back is not told apart here (the
     * old source is the same one the headset needs), so the requested route stands.
     */
    fun routeAfter(requested: MicRoute, requestedSource: Int, openedSource: Int): MicRoute =
        if (openedSource == requestedSource || !requested.bluetoothActive) {
            requested
        } else {
            requested.copy(bluetoothActive = false, deviceName = null)
        }
}
