/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.app.setup

import dev.patrickgold.florisboard.app.setup.SetupFlow.Network
import dev.patrickgold.florisboard.app.setup.SetupFlow.Obstacle
import dev.patrickgold.florisboard.app.setup.SetupFlow.Step
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The first dictation comes before the keyboard, and every step can be passed by whoever does not need it. */
class SetupFlowTest {

    private val fresh = SetupFlow.Progress(
        micGranted = false,
        withoutMic = false,
        canDictate = false,
        onPhoneChosen = false,
        triedOrSkipped = false,
        withoutKeyboard = false,
        keyboardEnabled = false,
        keyboardSelected = false,
    )

    @Test
    fun `microphone, the choice, first dictation, keyboard, done`() {
        assertEquals(Step.WELCOME, SetupFlow.stepDue(fresh))
        val mic = fresh.copy(micGranted = true)
        assertEquals(Step.CHOOSE, SetupFlow.stepDue(mic))
        val chosen = mic.copy(canDictate = true)
        assertEquals(Step.TRY_IT, SetupFlow.stepDue(chosen))
        val tried = chosen.copy(triedOrSkipped = true)
        assertEquals(Step.ENABLE_KEYBOARD, SetupFlow.stepDue(tried))
        val enabled = tried.copy(keyboardEnabled = true)
        assertEquals(Step.SELECT_KEYBOARD, SetupFlow.stepDue(enabled))
        assertEquals(Step.FINISH, SetupFlow.stepDue(enabled.copy(keyboardSelected = true)))
    }

    @Test
    fun `the phone is a choice before its model is there`() {
        assertEquals(Step.TRY_IT, SetupFlow.stepDue(fresh.copy(micGranted = true, onPhoneChosen = true)))
    }

    @Test
    fun `whoever sets speech up later goes on to the keyboard`() {
        assertEquals(Step.ENABLE_KEYBOARD, SetupFlow.stepDue(fresh.copy(micGranted = true, triedOrSkipped = true)))
    }

    @Test
    fun `without a microphone there is nothing to choose for`() {
        assertEquals(Step.ENABLE_KEYBOARD, SetupFlow.stepDue(fresh.copy(withoutMic = true)))
        // Granted after all, in the system settings: then the first dictation is worth having.
        assertEquals(Step.CHOOSE, SetupFlow.stepDue(fresh.copy(withoutMic = true, micGranted = true)))
    }

    @Test
    fun `whoever only wants the floating button never has to touch the keyboard settings`() {
        val done = fresh.copy(micGranted = true, triedOrSkipped = true, withoutKeyboard = true)
        assertEquals(Step.FINISH, SetupFlow.stepDue(done))
    }

    @Test
    fun `an upgrade with the keyboard in use only sees the first dictation`() {
        val upgrade =
            fresh.copy(micGranted = true, canDictate = true, keyboardEnabled = true, keyboardSelected = true)
        assertEquals(Step.TRY_IT, SetupFlow.stepDue(upgrade))
        assertEquals(Step.FINISH, SetupFlow.stepDue(upgrade.copy(triedOrSkipped = true)))
    }

    private fun byItself(
        onPhoneChosen: Boolean = true,
        canDictate: Boolean = false,
        downloading: Boolean = false,
        stopped: Boolean = false,
        obstacle: Obstacle? = null,
    ) = SetupFlow.downloadsByItself(onPhoneChosen, canDictate, downloading, stopped, obstacle)

    @Test
    fun `the model only downloads by itself with nothing in the way`() {
        assertTrue(byItself())
        Obstacle.entries.forEach { assertFalse(byItself(obstacle = it), "$it") }
    }

    @Test
    fun `and only for someone who picked the phone`() {
        assertFalse(byItself(onPhoneChosen = false))
    }

    @Test
    fun `and never against a decision or a setup that works`() {
        assertFalse(byItself(canDictate = true))
        assertFalse(byItself(stopped = true))
        assertFalse(byItself(downloading = true))
    }

    @Test
    fun `the cause is named before the symptom`() {
        val model = 130_000_000L
        val roomy = 4_000_000_000L
        assertNull(SetupFlow.obstacle(failed = false, Network.UNMETERED, roomy, model))
        assertEquals(Obstacle.FAILED, SetupFlow.obstacle(failed = true, Network.UNMETERED, roomy, model))
        assertEquals(Obstacle.OFFLINE, SetupFlow.obstacle(failed = true, Network.NONE, roomy, model))
        assertEquals(Obstacle.NO_SPACE, SetupFlow.obstacle(failed = true, Network.UNMETERED, model, model))
        assertEquals(Obstacle.COSTS_DATA, SetupFlow.obstacle(failed = false, Network.METERED, roomy, model))
    }
}
