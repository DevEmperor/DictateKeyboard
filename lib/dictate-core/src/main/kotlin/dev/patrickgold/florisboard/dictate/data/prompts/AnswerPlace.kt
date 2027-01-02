/*
 * Copyright (C) 2027 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.dictate.data.prompts

/**
 * Where the answer to a prompt goes when it was made from selected text (issue #229): in its place, or beside
 * it, for a text the answer is *about* — a reply to a mail is no new version of that mail.
 */
enum class AnswerPlace {
    REPLACE,
    ABOVE,
    BELOW;

    companion object {
        /** The place stored as [name]; none, or one this version does not know, is [REPLACE]. */
        fun fromStored(name: String?): AnswerPlace = entries.firstOrNull { it.name == name } ?: REPLACE
    }
}

/**
 * Where the answer of a prompt goes, given what was stored for it. Only a prompt that works on selected text
 * has a choice: a snippet and a prompt without a text write at the cursor, and an automatic prompt works on
 * the dictation, which is not in the field yet.
 */
fun promptAnswerPlace(
    prompt: String?,
    answerPlace: AnswerPlace,
    requiresSelection: Boolean,
    autoApply: Boolean,
): AnswerPlace = when {
    autoApply || !promptRequiresSelection(prompt, requiresSelection, autoApply) -> AnswerPlace.REPLACE
    else -> answerPlace
}

/** The line breaks in front of an answer and behind it, see [answerGaps]. */
data class AnswerGaps(val lead: String, val trail: String) {
    companion object {
        val NONE = AnswerGaps("", "")
    }
}

/**
 * What sets [answer] off from the [selected] text it goes beside, and from what stands [before] and [after]
 * that: a blank line on each side that has text, counting the line breaks that are there already.
 */
fun answerGaps(place: AnswerPlace, answer: String, before: String, selected: String, after: String): AnswerGaps =
    when (place) {
        AnswerPlace.REPLACE -> AnswerGaps.NONE
        AnswerPlace.ABOVE -> AnswerGaps(blankLineBetween(before, answer), blankLineBetween(answer, selected))
        AnswerPlace.BELOW -> AnswerGaps(blankLineBetween(selected, answer), blankLineBetween(answer, after))
    }

private fun blankLineBetween(upper: String, lower: String): String {
    if (upper.isBlank() || lower.isBlank()) return ""
    val breaks = upper.takeLastWhile { it.isWhitespace() }.count { it == '\n' } +
        lower.takeWhile { it.isWhitespace() }.count { it == '\n' }
    return "\n".repeat((2 - breaks).coerceAtLeast(0))
}

/** What came of moving the cursor out of the selected text, so that an answer can be written beside it. */
sealed interface SelectionLeft {
    /** Nothing was selected: the answer goes in at the cursor. */
    data object NoSelection : SelectionLeft

    /** The cursor stands beside [selected] now, and [before] and [after] are what is around that text. */
    data class Beside(val before: String, val selected: String, val after: String) : SelectionLeft

    /** The text is still selected, or may be: a write would take its place. */
    data object Refused : SelectionLeft
}
