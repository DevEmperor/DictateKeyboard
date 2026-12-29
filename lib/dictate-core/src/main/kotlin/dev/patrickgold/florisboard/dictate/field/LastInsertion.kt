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

/**
 * What Dictate last wrote into a field and the text it wrote over, so that the floating button's undo can put
 * the field back as it was (#133, #482). A prompt replaces what it rewords, and a dictation what was selected.
 *
 * [forms] are the shapes the text may stand in the field in, the most complete one first: a dictation with the
 * spaces put around it, and without them once the user has edited its surroundings.
 */
class LastInsertion(forms: List<String>, val replaced: String) {
    private val forms = forms.filter { it.isNotEmpty() }.distinct()

    /**
     * Where the insertion stands in a field holding [text], or null when it is not there to be found, because
     * the user has changed it or is in another field.
     *
     * It is looked for in front of the [cursor], where it was written. With the cursor moved away it has to
     * stand in the field exactly once: of two places, one is the user's own text, and nothing says which.
     */
    fun findIn(text: String, cursor: Int): IntRange? {
        val end = cursor.coerceIn(0, text.length)
        forms.firstOrNull { text.startsWith(it, end - it.length) }?.let { return end - it.length until end }
        val form = forms.firstOrNull { it in text } ?: return null
        val start = text.indexOf(form)
        return (start until start + form.length).takeIf { text.indexOf(form, start + 1) < 0 }
    }
}
