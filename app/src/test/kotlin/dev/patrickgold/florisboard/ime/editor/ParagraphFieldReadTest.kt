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

import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * When a field that keeps its text in paragraphs counts as read in full (issue #528).
 *
 * The fields here answer the way the real ones did on the emulator: a page's `contenteditable` with `<div>`
 * or `<p>` paragraphs, and CodeMirror, which draws only the lines in view and the selected ends.
 */
class ParagraphFieldReadTest {

    private val short = listOf("First line here.", "Second line here.", "Third line here.")
    private val long = (1..300).map { "Sentence $it is here." }

    /**
     * An editor of [lines] that draws those in [view] and the ones the selection ends in, and hands over
     * only what it has drawn. [lineBreak] is what it puts behind each line, [cursorLine] where the cursor
     * was. [lagReads] is how many readings it stays behind after the selection has moved.
     */
    private class Editor(
        private val lines: List<String>,
        private val view: IntRange = lines.indices,
        cursorLine: Int = lines.lastIndex,
        private val lineBreak: String = "\n",
        private val lagReads: Int = 0,
        private val selects: Boolean = true,
        private val selectAllStopsAt: Int = lines.lastIndex,
        private var composing: Boolean = false,
    ) : ReadableField {
        private var drawn = view.toSortedSet().apply { add(cursorLine) }
        private var pending = drawn
        private var lag = 0
        private var whole = false
        private var cursor = startOf(cursorLine)

        private fun text() = drawn.joinToString("") { lines[it] + lineBreak }
        private fun startOf(line: Int) = drawn.takeWhile { it < line }.sumOf { lines[it].length + lineBreak.length }

        override fun read(): FieldReading {
            if (lag > 0) lag-- else drawn = pending
            // Lexical's character of its own behind the word being composed.
            val text = if (composing) text().replaceFirst(".", "\u200b.") else text()
            val selection = when {
                whole -> EditorRange(0, startOf(selectAllStopsAt) + lines[selectAllStopsAt].length)
                else -> EditorRange.cursor(cursor)
            }
            return FieldReading(text, selection)
        }

        private fun draw(vararg ends: Int) {
            pending = view.toSortedSet().apply { addAll(ends.toList()) }
            lag = lagReads
        }

        override fun finishComposing() {
            composing = false
        }

        override fun moveCursor(position: Int) {
            whole = false
            cursor = position
            draw(if (position == 0) drawn.first() else drawn.last())
        }

        override fun selectAll() {
            if (!selects) return
            whole = true
            draw(0, lines.lastIndex)
        }
    }

    private suspend fun Editor.readAll() = readParagraphField(this)

    @Test
    fun `one line with the line break its paragraph ends in is read in full`() = runTest {
        assertEquals("Only one line.", Editor(listOf("Only one line.")).readAll())
    }

    @Test
    fun `several paragraphs are read in full, whichever line break the page puts between them`() = runTest {
        assertEquals(short.joinToString("\n"), Editor(short).readAll())
        assertEquals(short.joinToString("\n\n"), Editor(short, lineBreak = "\n\n").readAll())
    }

    @Test
    fun `an empty last line belongs to the text, the editor's own line break does not`() = runTest {
        assertEquals("First line here.\n", Editor(listOf("First line here.", "")).readAll())
    }

    @Test
    fun `it is as good from a cursor at the start as from one at the end`() = runTest {
        assertEquals(short.joinToString("\n"), Editor(short, cursorLine = 0).readAll())
    }

    @Test
    fun `what the page adds to a word being composed is no difference in the text`() = runTest {
        assertEquals(short.joinToString("\n"), Editor(short, composing = true).readAll())
    }

    @Test
    fun `a text drawn only around the cursor is refused`() = runTest {
        // What waving the line break through would have replaced with the rewording of 31 lines of 300.
        assertNull(Editor(long, view = 270..299, cursorLine = 299).readAll())
        assertNull(Editor(long, view = 0..29, cursorLine = 4).readAll())
        assertNull(Editor(long, view = 100..130, cursorLine = 115).readAll())
    }

    @Test
    fun `a text scrolled away from the cursor at its end is refused`() = runTest {
        // The lines drawn before the select-all and after it are the same: the top ones and the last one.
        val scrolledUp = Editor(long, view = 0..29, cursorLine = 299)
        val before = scrolledUp.read()
        scrolledUp.selectAll()
        assertEquals(before.text, scrolledUp.read().text)
        assertNull(Editor(long, view = 0..29, cursorLine = 299).readAll())
        assertNull(Editor(long, view = 270..299, cursorLine = 0).readAll())
    }

    @Test
    fun `lines drawn a moment late are still noticed`() = runTest {
        assertNull(Editor(long, view = 0..29, cursorLine = 4, lagReads = 1).readAll())
        assertNull(Editor(long, view = 0..29, cursorLine = 299, lagReads = 1).readAll())
    }

    @Test
    fun `a select-all that stops short of the text is refused`() = runTest {
        assertNull(Editor(short, selectAllStopsAt = 1).readAll())
    }

    @Test
    fun `a field that ignores the select-all is refused, after a short wait`() = runTest {
        assertNull(Editor(short, selects = false).readAll())
        assertTrue(currentTime in 500..700, "took $currentTime ms")
    }

    @Test
    fun `a field that is not in paragraphs is left to the usual reading`() {
        assertFalse(FieldReading("One plain line.", EditorRange.cursor(3)).endsInLineBreak)
        assertFalse(FieldReading("\n", EditorRange.cursor(0)).endsInLineBreak)
        assertTrue(FieldReading("One paragraph.\n", EditorRange.cursor(3)).endsInLineBreak)
    }
}
