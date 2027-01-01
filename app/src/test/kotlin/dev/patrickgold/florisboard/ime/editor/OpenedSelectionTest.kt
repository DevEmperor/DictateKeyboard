/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.ime.editor

import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Where the cursor is when the keyboard opens. Android passes on what the app said when the field was focused, and
 * by the time the keyboard is opened again in the same field that is long out of date.
 */
class OpenedSelectionTest {

    private val max = 10

    private fun opened(
        claimed: EditorRange,
        before: String = "",
        after: String = "",
        selected: String = "",
        asked: () -> EditorRange? = { error("the field was asked for no reason") },
    ) = openedSelection(claimed, before, after, selected, max, asked)

    @Test
    fun `a claim that fits the text is believed`() {
        assertEquals(EditorRange.cursor(0), opened(EditorRange.cursor(0), after = "Hello"))
        assertEquals(EditorRange.cursor(5), opened(EditorRange.cursor(5), before = "Hello"))
        assertEquals(EditorRange.cursor(900), opened(EditorRange.cursor(900), before = "0123456789"))
        assertEquals(EditorRange(2, 5), opened(EditorRange(2, 5), before = "He", selected = "llo"))
    }

    @Test
    fun `a claim from before the text was written gives way to what the field says`() {
        assertEquals(EditorRange.cursor(5), opened(EditorRange.cursor(0), before = "Hello") { EditorRange.cursor(5) })
        assertEquals(EditorRange.cursor(900), opened(EditorRange.cursor(0), before = "0123456789") { EditorRange.cursor(900) })
        assertEquals(EditorRange(2, 5), opened(EditorRange(0, 3), before = "He", selected = "llo") { EditorRange(2, 5) })
    }

    /** An app may give the current line only. Its length says nothing about the position then. */
    @Test
    fun `a field that returned one line of many is believed about its position`() {
        assertEquals(EditorRange.cursor(900), opened(EditorRange.cursor(0), before = "Hello") { EditorRange.cursor(900) })
    }

    @Test
    fun `a field that does not answer is taken at the text it gave`() {
        assertEquals(EditorRange.cursor(5), opened(EditorRange.cursor(0), before = "Hello") { null })
        assertEquals(EditorRange.cursor(5), opened(EditorRange.cursor(2), before = "Hello", after = " there") { null })
    }

    /** Only the last [max] characters were read, so where they end is not known from them. */
    @Test
    fun `behind a long text nothing is guessed`() {
        assertEquals(EditorRange.cursor(0), opened(EditorRange.cursor(0), before = "0123456789") { null })
    }

    @Test
    fun `an answer that does not fit either changes nothing`() {
        assertEquals(EditorRange.cursor(0), opened(EditorRange.cursor(0), before = "Hello") { EditorRange.cursor(3) })
        assertEquals(EditorRange.cursor(0), opened(EditorRange.cursor(0), before = "0123456789") { EditorRange(900, 903) })
    }

    @Test
    fun `a selection the app did not tell of is looked up in the field`() {
        assertEquals(EditorRange(900, 903), opened(EditorRange.cursor(0), before = "0123456789", selected = "llo") { EditorRange(900, 903) })
    }

    @Test
    fun `a claim about a selection that is not there is corrected as before`() {
        assertEquals(EditorRange.cursor(5), opened(EditorRange(0, 5), before = "Hello") { null })
        assertEquals(EditorRange(2, 5), opened(EditorRange.cursor(0), before = "He", selected = "llo") { null })
        assertEquals(EditorRange(10, 13), opened(EditorRange.cursor(0), before = "0123456789", selected = "llo") { null })
        assertEquals(EditorRange.cursor(0), opened(EditorRange.cursor(7)))
        assertEquals(EditorRange.cursor(0), opened(EditorRange(0, 5)))
    }
}
