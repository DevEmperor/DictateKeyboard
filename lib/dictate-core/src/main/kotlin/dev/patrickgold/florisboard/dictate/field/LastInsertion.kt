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
    /** The forms as they were written, then with any number of line breaks between their paragraphs. */
    private val patterns = forms.filter { it.isNotEmpty() }.distinct().let { written ->
        written.map { Regex.escape(it) } + written.map { form -> form.split(GAP).joinToString("\n+") { Regex.escape(it) } }
    }

    /**
     * Where the insertion stands in a field holding [text], or null when it is not there to be found, because
     * the user has changed it or is in another field.
     *
     * It is looked for in front of the [cursor], where it was written. With the cursor moved away it has to
     * stand in the field exactly once: of two places, one is the user's own text, and nothing says which.
     *
     * The line breaks between its paragraphs may have become more: a web editor makes a paragraph of each and
     * reports the gap between two as two line breaks (#528).
     */
    fun findIn(text: String, cursor: Int): IntRange? {
        val before = text.substring(0, cursor.coerceIn(0, text.length))
        patterns.firstNotNullOfOrNull { Regex("$it\\z").find(before) }?.let { return it.range }
        for (pattern in patterns.map(::Regex)) {
            val first = pattern.find(text) ?: continue
            return first.range.takeIf { pattern.find(text, it.first + 1) == null }
        }
        return null
    }

    private companion object {
        /** The line breaks between two paragraphs, not the ones an insertion starts or ends with. */
        val GAP = Regex("(?<=[^\n])\n+(?=[^\n])")
    }
}
