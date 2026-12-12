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
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * When the microphone switch is offered, and what the note beside it says after a swap.
 *
 * The visibility tests turn one condition off at a time from the all-true case, so a condition that
 * stops mattering fails exactly one test and names itself.
 */
class MicSwitchTest {

    private fun shown(
        enabled: Boolean = true,
        recording: Boolean = true,
        bluetoothInputPresent: Boolean = true,
        pushToTalk: Boolean = false,
    ) = MicSwitch.shouldShow(enabled, recording, bluetoothInputPresent, pushToTalk)

    @Test
    fun offeredWhenEveryConditionHolds() = assertTrue(shown())

    @Test
    fun hiddenWhenTheSettingIsOff() = assertFalse(shown(enabled = false))

    @Test
    fun hiddenOutsideARecording() = assertFalse(shown(recording = false))

    @Test
    fun hiddenWithoutABluetoothInput() = assertFalse(shown(bluetoothInputPresent = false))

    @Test
    fun hiddenWhilePushToTalkIsInUse() = assertFalse(shown(pushToTalk = true))

    @Test
    fun slotIsZeroWithNoOtherSideButton() = assertEquals(0, MicSwitch.slot(false, false, longForm = false))

    @Test
    fun slotCountsTheCancelButton() = assertEquals(1, MicSwitch.slot(true, false, longForm = false))

    @Test
    fun slotCountsPause() = assertEquals(1, MicSwitch.slot(false, true, longForm = false))

    @Test
    fun slotCountsBothCancelAndPause() = assertEquals(2, MicSwitch.slot(true, true, longForm = false))

    @Test
    fun slotCountsNextInALongFormDictationEvenWithoutPause() {
        assertEquals(1, MicSwitch.slot(false, false, longForm = true))
        assertEquals(2, MicSwitch.slot(true, false, longForm = true))
    }

    @Test
    fun slotCountsNextAndPauseOnce() = assertEquals(2, MicSwitch.slot(true, true, longForm = true))

    // A 100 x 40 note under a 34 px button at (200, 300) on a 400 x 800 screen, 8 px apart.
    private fun note(x: Int = 200, y: Int = 300, w: Int = 100, screenW: Int = 400, screenH: Int = 800) =
        MicSwitch.noteOrigin(x, y, 34, w, 40, 8, screenW, screenH)

    @Test
    fun noteSitsUnderTheButtonCentredOnIt() = assertEquals(167 to 342, note())

    @Test
    fun noteIsPulledBackInsideTheScreenEdge() {
        assertEquals(0, note(x = 10).first)
        assertEquals(300, note(x = 370).first)
    }

    @Test
    fun noteGoesAboveWhenThereIsNoRoomBelow() = assertEquals(692, note(y = 740).second)

    @Test
    fun noteWiderThanTheScreenStartsAtTheLeftEdge() = assertEquals(0, note(w = 500).first)

    @Test
    fun noteWiderThanTheScreenStillGoesBelowTheButton() = assertEquals(342, note(w = 500).second)

    @Test
    fun noteWithNoRoomAboveOrBelowIsPulledInsideTheScreen() {
        // A 100 px high window: below would end at 72 + 40 > 100, above would start at 30 - 8 - 40 < 0.
        val (_, y) = MicSwitch.noteOrigin(200, 30, 34, 100, 40, 8, 400, 100)
        assertEquals(0, y)
    }

    @Test
    fun noteTallerThanTheScreenIsPinnedToTheTop() {
        val (_, y) = MicSwitch.noteOrigin(200, 10, 34, 100, 150, 8, 400, 100)
        assertEquals(0, y)
    }

    private val onHeadset = MicRoute(wantsBluetooth = true, bluetoothActive = true, deviceName = "Nothing Ear")
    private val onPhone = MicRoute(wantsBluetooth = false, bluetoothActive = false, deviceName = null)
    private val bluetoothFailed = MicRoute(wantsBluetooth = true, bluetoothActive = false, deviceName = null)

    @Test
    fun labelNamesTheBluetoothDevice() =
        assertEquals(MicSwitch.Label.Bluetooth("Nothing Ear"), MicSwitch.labelFor(onHeadset))

    @Test
    fun labelForABluetoothDeviceWithoutANameCarriesNoName() {
        val unnamed = onHeadset.copy(deviceName = null)
        assertEquals(MicSwitch.Label.Bluetooth(null), MicSwitch.labelFor(unnamed))
    }

    @Test
    fun labelSaysPhoneWhenBluetoothWasNotAsked() =
        assertEquals(MicSwitch.Label.Phone, MicSwitch.labelFor(onPhone))

    @Test
    fun labelSaysUnavailableWhenBluetoothWasAskedForAndFailed() =
        assertEquals(MicSwitch.Label.BluetoothUnavailable, MicSwitch.labelFor(bluetoothFailed))

    @Test
    fun sourceLabelNamesTheBluetoothDevice() =
        assertEquals(MicSwitch.Label.Bluetooth("Nothing Ear"), MicSwitch.sourceLabelFor(onHeadset))

    @Test
    fun sourceLabelSaysPhoneWhenBluetoothWasNotAsked() =
        assertEquals(MicSwitch.Label.Phone, MicSwitch.sourceLabelFor(onPhone))

    @Test
    fun sourceLabelSaysPhoneWhenBluetoothWasAskedForAndFailed() =
        assertEquals(MicSwitch.Label.Phone, MicSwitch.sourceLabelFor(bluetoothFailed))

    @Test
    fun iconFollowsTheRouteThatIsActuallyBluetooth() {
        assertEquals(MicSwitch.Source.BLUETOOTH, MicSwitch.sourceOf(onHeadset))
        assertEquals(MicSwitch.Source.PHONE, MicSwitch.sourceOf(onPhone))
        // Asked for, not had: the recording is on the phone, and the icon has to say so.
        assertEquals(MicSwitch.Source.PHONE, MicSwitch.sourceOf(bluetoothFailed))
    }

    @Test
    fun logValuesNameNoDevice() {
        assertEquals("bt", MicSwitch.logSource(onHeadset))
        assertEquals("phone", MicSwitch.logSource(onPhone))
        assertEquals("phone", MicSwitch.logSource(bluetoothFailed))
        assertEquals("bt", MicSwitch.logTarget(onHeadset))
        assertEquals("phone", MicSwitch.logTarget(onPhone))
        assertEquals("btUnavailable", MicSwitch.logTarget(bluetoothFailed))
    }

    @Test
    fun staleUnavailableNoteDoesNotFitABluetoothRoute() {
        assertFalse(MicSwitch.fits(MicSwitch.Label.BluetoothUnavailable, onHeadset))
        assertTrue(MicSwitch.fits(MicSwitch.Label.BluetoothUnavailable, bluetoothFailed))
        assertFalse(MicSwitch.fits(MicSwitch.Label.BluetoothUnavailable, onPhone))
    }

    @Test
    fun noteFitsTheRouteItWasMadeFor() {
        assertTrue(MicSwitch.fits(MicSwitch.Label.Bluetooth("Nothing Ear"), onHeadset))
        assertFalse(MicSwitch.fits(MicSwitch.Label.Bluetooth("Nothing Ear"), onPhone))
        assertTrue(MicSwitch.fits(MicSwitch.Label.Phone, onPhone))
        assertFalse(MicSwitch.fits(MicSwitch.Label.Phone, onHeadset))
    }
}
