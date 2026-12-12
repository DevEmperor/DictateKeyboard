/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.dictate.overlay

import dev.patrickgold.florisboard.dictate.audio.MicRoute

/**
 * The floating button's microphone switch: when it is offered and what it says, as plain functions that
 * can be asked without a phone.
 */
object MicSwitch {

    /** Which microphone a recording is on, as the button's icon shows it. */
    enum class Source { BLUETOOTH, PHONE }

    /** What the short note beside the button says; the strings are the view's to pick. */
    sealed interface Label {
        /** Recording from a Bluetooth microphone; [deviceName] is null or blank when the system gave none. */
        data class Bluetooth(val deviceName: String?) : Label

        data object Phone : Label

        /** Bluetooth was asked for and could not be had, so the phone's microphone records. */
        data object BluetoothUnavailable : Label
    }

    /**
     * Whether the button is offered.
     *
     * Push-to-talk is excluded because the finger is on the bubble: a second button cannot be reached and
     * a swap would be asked of a recording whose end is already in the hand. Every other recording is
     * offered it, the long-form (#460) and the continued one included: the tap moves the running recording
     * to the other microphone, so nothing already captured is thrown away.
     */
    fun shouldShow(
        enabled: Boolean,
        recording: Boolean,
        bluetoothInputPresent: Boolean,
        pushToTalk: Boolean,
    ): Boolean = enabled && recording && bluetoothInputPresent && !pushToTalk

    /**
     * How many side buttons stand between the bubble and the switch: × when it is wanted, and pause when
     * it is. Asked of the preferences, not of the windows already up, so the switch does not hop outwards
     * when the others fade in a few frames after it (see `positionPause`). Next takes pause's place in a
     * long-form dictation whether pause is wanted or not, so there it counts as the pause slot.
     */
    fun slot(cancelWanted: Boolean, pauseWanted: Boolean, longForm: Boolean): Int =
        (if (cancelWanted) 1 else 0) + (if (pauseWanted || longForm) 1 else 0)

    /**
     * Where the note's top-left corner goes: centred under the button, or above it where the screen ends
     * before the note would, and kept inside the screen sideways.
     */
    fun noteOrigin(
        buttonX: Int,
        buttonY: Int,
        buttonSize: Int,
        noteWidth: Int,
        noteHeight: Int,
        gap: Int,
        screenWidth: Int,
        screenHeight: Int,
    ): Pair<Int, Int> {
        val centred = buttonX + (buttonSize - noteWidth) / 2
        val x = centred.coerceIn(0, (screenWidth - noteWidth).coerceAtLeast(0))
        val below = buttonY + buttonSize + gap
        val y = if (below + noteHeight <= screenHeight) below else buttonY - gap - noteHeight
        return x to y.coerceIn(0, (screenHeight - noteHeight).coerceAtLeast(0))
    }

    fun sourceOf(route: MicRoute): Source = if (route.bluetoothActive) Source.BLUETOOTH else Source.PHONE

    /**
     * The note as the button appears: the microphone recording right now. A failed Bluetooth attempt
     * reads as the phone here, since the button only shows once a headset is connected and "unavailable"
     * beside it would contradict what the user sees.
     */
    fun sourceLabelFor(route: MicRoute): Label =
        if (route.bluetoothActive) Label.Bluetooth(route.deviceName) else Label.Phone

    /** The note after a swap, which also tells a Bluetooth microphone that was asked for and not had. */
    fun labelFor(route: MicRoute): Label = when {
        route.bluetoothActive -> Label.Bluetooth(route.deviceName)
        route.wantsBluetooth -> Label.BluetoothUnavailable
        else -> Label.Phone
    }

    /**
     * Whether a note that was prepared for an earlier route still describes [route]. The note waits a few
     * seconds for the button to come up, and the route can change in between: "Bluetooth mic unavailable"
     * beside a recording that is on the headset now would say the opposite of what the icon shows.
     */
    fun fits(label: Label, route: MicRoute): Boolean = when (label) {
        is Label.Bluetooth -> route.bluetoothActive
        Label.Phone -> !route.bluetoothActive
        Label.BluetoothUnavailable -> route.wantsBluetooth && !route.bluetoothActive
    }

    /** The `to=` value of the `phase=micSwitch` log line; names no device. */
    fun logTarget(route: MicRoute): String = when {
        route.bluetoothActive -> "bt"
        route.wantsBluetooth -> "btUnavailable"
        else -> "phone"
    }

    /** The `from=` value of the `phase=micSwitch` log line. */
    fun logSource(route: MicRoute): String = if (route.bluetoothActive) "bt" else "phone"
}
