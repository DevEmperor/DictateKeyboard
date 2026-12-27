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

import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

/** All the text an app hands over for its field at one moment, and the selection within it. */
internal data class FieldReading(val text: String, val selection: EditorRange) {
    /** Whether [readParagraphField] is worth asking: the text ends in a line break, as paragraphs do. */
    val endsInLineBreak: Boolean
        get() = text.endsWith('\n') && text.isNotBlank()
}

/** What [readParagraphField] asks of a field; the app's own, or a stand-in in a test. */
internal interface ReadableField {
    fun read(): FieldReading?
    fun finishComposing()
    fun moveCursor(position: Int)
    fun selectAll()
}

/** How long a field gets to follow a cursor move or a select-all. */
private const val FollowTimeoutMs = 500L

/**
 * How long a reading has to stay the same to count. An editor that draws only a part of its text draws
 * the new part right after the selection has moved, and the reading in between still shows the old one.
 */
private const val SettleMs = 60L

/**
 * Selects the whole of a field that keeps its text in paragraphs, and returns that text, or null when the
 * field does not prove that it is all of it (issue #528).
 *
 * A web page's rich text field (`contenteditable`: most chat and mail composers) ends its last paragraph in
 * a line break that no select-all covers. [wholeFieldText] saw text behind the selection and refused every
 * one of them. The line break alone may not be waved through, though: CodeMirror hands over just the lines
 * it has drawn, the ones in view plus the first and the last selected one, and selects the whole document
 * all the same. Of 300 lines the keyboard was shown 31, and the rewording of those would have replaced 300.
 *
 * What gives such an editor away is that its text depends on where the selection is. So the field is read
 * three times, and all three have to agree: as it was, with the cursor at its far end, and with everything
 * selected. The far end is needed for a cursor on the last line of a text scrolled back to the top: there
 * the lines drawn before and after the select-all are the same ones, with the middle missing in both.
 *
 * The word being typed is finished first, because Lexical keeps a character of its own behind it for as
 * long as it is composed, and the first reading would have differed from the others by that.
 */
internal suspend fun readParagraphField(field: ReadableField): String? {
    field.finishComposing()
    val before = field.settledReading { it.endsInLineBreak } ?: return null
    val lastPosition = before.text.trimEnd('\n').length
    val farEnd = if (before.selection.start > lastPosition / 2) 0 else lastPosition
    field.moveCursor(farEnd)
    val atFarEnd = field.settledReading { it.selection == EditorRange.cursor(farEnd) }
    if (atFarEnd?.text != before.text) return null
    field.selectAll()
    val selected = field.settledReading { it.selection.isSelectionMode && it.selection.start == 0 }
    if (selected?.text != before.text) return null
    val end = selected.selection.end
    if (end > selected.text.length || selected.text.substring(end).any { it != '\n' }) return null
    return selected.text.substring(0, end)
}

/** The first reading that satisfies [followed] and is still the same [SettleMs] later, or null without one. */
private suspend fun ReadableField.settledReading(followed: (FieldReading) -> Boolean): FieldReading? =
    withTimeoutOrNull(FollowTimeoutMs) {
        var last: FieldReading? = null
        while (true) {
            val now = read()?.takeIf(followed)
            if (now != null && now == last) break
            last = now
            delay(SettleMs)
        }
        last
    }
