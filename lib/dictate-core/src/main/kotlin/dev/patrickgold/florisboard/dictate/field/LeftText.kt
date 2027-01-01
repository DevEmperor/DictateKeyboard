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

/** Finds the live text an interrupted dictation left in a field. */
object LeftText {

    /**
     * How much of [left] stands in front of the cursor, the rest of it right behind, or null if the cursor is
     * not at or in it. [before] and [after] are the field's text on either side of the cursor.
     *
     * The cursor is rarely where the dictation left it: the keyboard is opened again by tapping the field, and
     * that puts the cursor under the finger. All of [left] has to be there, character for character, or it is
     * no longer the dictation's but the user's.
     */
    fun beforeCursor(left: String, before: String, after: String): Int? {
        if (left.isEmpty()) return null
        return (left.length downTo 0).firstOrNull { cut ->
            before.regionMatches(before.length - cut, left, 0, cut) && after.startsWith(left.substring(cut))
        }
    }
}
