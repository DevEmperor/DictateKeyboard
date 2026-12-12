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

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** When a swap under the recording hands the recorder over, and what route it reports afterwards. */
class MicSwapTest {

    private val onHeadset = MicRoute(wantsBluetooth = true, bluetoothActive = true, deviceName = "Nothing Ear")
    private val onPhone = MicRoute(wantsBluetooth = false, bluetoothActive = false, deviceName = null)
    private val bluetoothFailed = MicRoute(wantsBluetooth = true, bluetoothActive = false, deviceName = null)

    private val phoneSource = 6
    private val headsetSource = 7

    @Test
    fun swapNeededWhenTheRouteChanges() {
        assertTrue(MicSwap.swapNeeded(onPhone, onHeadset))
        assertTrue(MicSwap.swapNeeded(onHeadset, onPhone))
    }

    @Test
    fun noSwapWhenBluetoothWasAskedForAndNotHad() {
        assertFalse(MicSwap.swapNeeded(onPhone, bluetoothFailed))
        assertFalse(MicSwap.swapNeeded(bluetoothFailed, onPhone))
    }

    @Test
    fun requestedRouteStandsWhenTheRecorderOpenedTheRequestedSource() {
        assertEquals(onHeadset, MicSwap.routeAfter(onHeadset, headsetSource, headsetSource))
        assertEquals(onPhone, MicSwap.routeAfter(onPhone, phoneSource, phoneSource))
    }

    @Test
    fun fallbackToThePhoneSourceReadsAsBluetoothUnavailable() {
        val route = MicSwap.routeAfter(onHeadset, headsetSource, phoneSource)
        assertEquals(MicRoute(wantsBluetooth = true, bluetoothActive = false, deviceName = null), route)
    }

    @Test
    fun leavingBluetoothKeepsTheRequestedRouteWhateverTheRecorderFellBackTo() =
        assertEquals(onPhone, MicSwap.routeAfter(onPhone, phoneSource, headsetSource))
}
