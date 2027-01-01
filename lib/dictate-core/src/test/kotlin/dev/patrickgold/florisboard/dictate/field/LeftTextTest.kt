/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.dictate.field

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Finding the text an interrupted dictation left in the field, wherever in it the user has put the cursor. */
class LeftTextTest {

    private val left = " Buy tofu and milk."

    @Test
    fun itStandsInFrontOfTheCursor() {
        assertEquals(left.length, LeftText.beforeCursor(left, before = "Hello$left", after = ""))
        assertEquals(left.length, LeftText.beforeCursor(left, before = "Hello$left", after = " Bye."))
    }

    /** Tapping the field to open the keyboard again puts the cursor where the finger was. */
    @Test
    fun theCursorIsInTheMiddleOfIt() {
        assertEquals(9, LeftText.beforeCursor(left, before = "Hello Buy tofu", after = " and milk."))
        assertEquals(11, LeftText.beforeCursor(left, before = "Hello Buy tofu a", after = "nd milk. Bye."))
    }

    @Test
    fun theCursorIsInFrontOfIt() {
        assertEquals(0, LeftText.beforeCursor(left, before = "Hello", after = left))
    }

    @Test
    fun textThatWasEditedOrIsAnotherFieldsIsNotIt() {
        assertNull(LeftText.beforeCursor(left, before = "Hello Buy tofu", after = " and rice."))
        assertNull(LeftText.beforeCursor(left, before = "Hello Buy tofu and milk", after = ""))
        assertNull(LeftText.beforeCursor(left, before = "Hello$left Bye.", after = ""))
        assertNull(LeftText.beforeCursor(left, before = "", after = ""))
    }

    @Test
    fun nothingLeftIsNothingToFind() {
        assertNull(LeftText.beforeCursor("", before = "Hello", after = "there"))
    }
}
