/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.dictate.automation

import dev.patrickgold.florisboard.dictate.automation.AutomationCommand.CANCEL
import dev.patrickgold.florisboard.dictate.automation.AutomationCommand.START
import dev.patrickgold.florisboard.dictate.automation.AutomationCommand.STOP
import dev.patrickgold.florisboard.dictate.automation.AutomationCommand.TOGGLE
import dev.patrickgold.florisboard.dictate.automation.AutomationRoute.Dictation
import dev.patrickgold.florisboard.dictate.automation.AutomationRoute.Step
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Who may start a dictation from outside, and what comes of each command (issue #540). */
class AutomationTest {
    private val mouse = AutomationApps.newEntry("Key Mapper")
    private val tasker = AutomationApps.newEntry("Tasker")
    private val both = AutomationApps().with(mouse).with(tasker)

    private fun step(
        command: AutomationCommand,
        dictation: Dictation = Dictation.NONE,
        voiceInput: Boolean = false,
        keyboardShown: Boolean = false,
        buttonReady: Boolean = true,
        allowedInApp: Boolean = true,
        awake: Boolean = true,
        justStopped: Boolean = false,
    ) = AutomationRoute.of(
        command, dictation, voiceInput, keyboardShown, buttonReady, allowedInApp, awake, justStopped,
    )

    // --- Keys ------------------------------------------------------------------------------------

    @Test
    fun `without an entry no key is accepted`() {
        for (key in listOf(null, "", " ", "anything", mouse.key)) assertFalse(AutomationApps.Empty.accepts(key), "'$key'")
    }

    @Test
    fun `each entry's own key is accepted, and nothing near it`() {
        assertTrue(both.accepts(mouse.key))
        assertTrue(both.accepts(tasker.key))
        assertTrue(both.accepts(" ${mouse.key}\n"), "pasted with space around it")
        for (key in listOf(null, "", " ", mouse.key.dropLast(1), mouse.key + "x", mouse.key.swapCase(), mouse.id, mouse.name)) {
            assertFalse(both.accepts(key), "'$key'")
        }
    }

    @Test
    fun `an entry without a key opens nothing`() {
        val broken = AutomationApps(listOf(mouse.copy(key = "")))
        assertFalse(broken.accepts(""))
        assertFalse(broken.accepts(" "))
        assertFalse(broken.accepts(null))
    }

    @Test
    fun `a deleted entry's key stops working and the other one stays`() {
        val left = both.without(mouse.id)
        assertFalse(left.accepts(mouse.key))
        assertTrue(left.accepts(tasker.key))
    }

    @Test
    fun `renaming keeps the key and the place`() {
        val renamed = both.with(mouse.copy(name = "Mouse"))
        assertEquals(listOf("Mouse", "Tasker"), renamed.entries.map { it.name })
        assertTrue(renamed.accepts(mouse.key))
    }

    @Test
    fun `keys are long, different and safe to put behind Tasker's colon`() {
        val keys = List(200) { AutomationApps.newEntry("x").key }
        assertEquals(keys.size, keys.toSet().size)
        for (key in keys) assertTrue(key.matches(Regex("[A-Za-z0-9]{32}")), key)
        assertNotEquals(mouse.key, tasker.key)
    }

    @Test
    fun `entries survive being stored, and a file that cannot be read opens nothing`() {
        val odd = both.with(AutomationApps.newEntry("  Maus \"links\"\n\\ ; ä "))
        assertEquals("Maus \"links\" \\ ; ä", odd.entries.last().name)
        val stored = AutomationApps.Serializer.serialize(odd)
        assertFalse(stored.contains('\n'))
        assertEquals(odd, AutomationApps.Serializer.deserialize(stored))
        assertEquals(AutomationApps.Empty, AutomationApps.Serializer.deserialize("{not json"))
    }

    // --- Commands --------------------------------------------------------------------------------

    @Test
    fun `the manifest listens for exactly the commands there are`() {
        val manifest = File("src/main/AndroidManifest.xml").readText()
        val declared = Regex("net\\.devemperor\\.dictate\\.action\\.\\w+").findAll(manifest).map { it.value }.toList()
        assertEquals(AutomationCommand.entries.map { it.action }, declared)
        for (command in AutomationCommand.entries) assertEquals(command, AutomationCommand.of(command.action))
        assertNull(AutomationCommand.of("net.devemperor.dictate.action.SOMETHING"))
        assertNull(AutomationCommand.of(null))
    }

    @Test
    fun `a start goes to the open keyboard, otherwise to the button`() {
        for (command in listOf(TOGGLE, START)) {
            assertEquals(Step.KEYBOARD, step(command, keyboardShown = true))
            assertEquals(Step.KEYBOARD, step(command, keyboardShown = true, buttonReady = false, allowedInApp = false))
            assertEquals(Step.BUTTON, step(command))
        }
    }

    @Test
    fun `a start that cannot be shown does not record, and says why where someone can read it`() {
        for (command in listOf(TOGGLE, START)) {
            assertEquals(Step.BUTTON_OFF, step(command, buttonReady = false))
            assertEquals(Step.APP_EXCLUDED, step(command, allowedInApp = false))
            assertEquals(Step.NOTHING, step(command, awake = false))
            assertEquals(Step.NOTHING, step(command, awake = false, keyboardShown = true))
        }
    }

    @Test
    fun `a recording can always be ended, wherever the user is by now`() {
        for (dictation in listOf(Dictation.STARTING, Dictation.RECORDING)) {
            for (command in listOf(STOP, CANCEL)) {
                assertEquals(
                    if (command == STOP) Step.STOP else Step.CANCEL,
                    step(command, dictation, buttonReady = false, allowedInApp = false, awake = false),
                )
            }
        }
        assertEquals(Step.STOP, step(TOGGLE, Dictation.RECORDING, buttonReady = false, allowedInApp = false, awake = false))
    }

    @Test
    fun `start never ends a dictation, and stop never begins one or gives up a request`() {
        for (dictation in Dictation.entries - Dictation.NONE) assertEquals(Step.NOTHING, step(START, dictation), "$dictation")
        assertEquals(Step.NOTHING, step(STOP))
        assertEquals(Step.NOTHING, step(CANCEL))
        assertEquals(Step.NOTHING, step(STOP, Dictation.SENDING))
    }

    @Test
    fun `a key that bounces while the recording starts does not end it`() {
        assertEquals(Step.NOTHING, step(TOGGLE, Dictation.STARTING))
    }

    @Test
    fun `while a dictation is being sent the toggle is the stop button it is on the screen`() {
        assertEquals(Step.CANCEL, step(TOGGLE, Dictation.SENDING))
        assertEquals(Step.CANCEL, step(CANCEL, Dictation.SENDING))
    }

    @Test
    fun `a toggle that comes a moment after a pause has ended the recording was meant for the recording`() {
        for (dictation in Dictation.entries) assertEquals(Step.NOTHING, step(TOGGLE, dictation, justStopped = true))
        assertEquals(Step.CANCEL, step(CANCEL, Dictation.SENDING, justStopped = true))
        assertEquals(Step.BUTTON, step(START, justStopped = true))
    }

    @Test
    fun `another app's voice input is left alone`() {
        for (command in AutomationCommand.entries) {
            for (dictation in Dictation.entries) assertEquals(Step.NOTHING, step(command, dictation, voiceInput = true))
        }
    }

    private fun String.swapCase() = map { if (it.isUpperCase()) it.lowercaseChar() else it.uppercaseChar() }.joinToString("")
}
