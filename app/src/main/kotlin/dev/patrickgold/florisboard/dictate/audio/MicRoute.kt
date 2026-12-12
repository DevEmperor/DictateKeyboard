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
 * Which microphone the latest recording start settled on.
 *
 * [wantsBluetooth] is the preference as the start read it, [bluetoothActive] is whether the router then
 * actually routed capture to a Bluetooth microphone. The two differ exactly when Bluetooth was asked for
 * and could not be had, which is why the recording controller's own router field cannot stand in for
 * either: it is assigned before activation and so is non-null for a failed attempt too.
 *
 * [deviceName] is the platform's product name of that microphone, only when [bluetoothActive]. It names a
 * device the user owns, so it goes to the screen and never to the log.
 */
data class MicRoute(
    val wantsBluetooth: Boolean,
    val bluetoothActive: Boolean,
    val deviceName: String?,
) {
    companion object {
        /** Before the first recording of the process: nothing has been routed yet. */
        val None = MicRoute(wantsBluetooth = false, bluetoothActive = false, deviceName = null)
    }
}
