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
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Which fields can carry a live preview (issue #525): the ones that show their text. A terminal takes the
 * words and reads as empty ever after, which looked as if the user deleted each word right after it came.
 */
class ShowsItsTextTest {

    private fun field(raw: Boolean = false, before: String? = "", after: String? = "", selected: String? = null, extracted: String? = null) =
        showsItsText(raw, { before }, { after }, { selected }, { extracted })

    @Test
    fun `an empty text field answers for its content`() {
        assertTrue(field(extracted = "field"))
    }

    @Test
    fun `a field with text around the cursor needs no such answer`() {
        assertTrue(field(before = "a"))
        assertTrue(field(after = "b"))
        assertTrue(field(selected = "c"))
    }

    @Test
    fun `a terminal set up as a text field shows nothing`() {
        assertFalse(field())
        assertFalse(field(before = null, after = null))
    }

    @Test
    fun `a raw editor is not believed whatever it answers`() {
        assertFalse(field(raw = true, before = "left over", extracted = "field"))
    }

    @Test
    fun `the field is asked no more than needed`() {
        var asked = 0
        fun sign(text: String?): () -> CharSequence? = { asked++; text }
        assertTrue(showsItsText(false, sign("a"), sign("b"), sign("c")))
        assertEquals(1, asked)
        assertFalse(showsItsText(true, sign("a")))
        assertEquals(1, asked)
    }
}
