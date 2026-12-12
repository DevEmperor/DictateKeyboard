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

import android.media.AudioDeviceInfo

/**
 * When a recording on the phone's own microphone is reopened because a Bluetooth input appeared under
 * it, as plain functions that can be asked without a phone. The why is in the controller's handler.
 */
object RouteReopen {

    /** A device the platform just announced: only a Bluetooth SCO *input* can disturb the phone's microphone. */
    fun isBluetoothScoInput(isSource: Boolean, type: Int): Boolean =
        isSource && type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO

    /**
     * Whether to schedule a reopen. Every condition has to hold; any one of them failing means the
     * recording is either not at risk or not ours to touch right now.
     *
     * - [bluetoothActive]: a recording already on Bluetooth is not the case, a second Bluetooth device
     *   joining it changes nothing for the stream that is running.
     * - [swapInFlight]: a handover, a user's mic swap or an earlier reopen is under way and owns the recorder.
     */
    fun shouldReopen(
        recording: Boolean,
        hasRecorder: Boolean,
        bluetoothActive: Boolean,
        swapInFlight: Boolean,
    ): Boolean =
        recording && hasRecorder && !bluetoothActive && !swapInFlight
}
