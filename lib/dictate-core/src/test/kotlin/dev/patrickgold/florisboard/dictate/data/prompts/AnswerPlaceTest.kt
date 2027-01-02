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

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

/** An answer that stands beside the text it was made from (#229), and the blank line between the two. */
class AnswerPlaceTest : FunSpec({
    /** The field after [answer] went to [place] of [selected]. */
    fun field(place: AnswerPlace, answer: String, selected: String, before: String = "", after: String = ""): String {
        val gaps = answerGaps(place, answer, before, selected, after)
        val written = gaps.lead + answer + gaps.trail
        return if (place == AnswerPlace.ABOVE) before + written + selected + after else before + selected + written + after
    }

    test("an answer above a whole mail is set off from it by a blank line, and the mail is untouched") {
        field(AnswerPlace.ABOVE, "Yes, Tuesday works.", "Hi,\ndoes Tuesday work?") shouldBe
            "Yes, Tuesday works.\n\nHi,\ndoes Tuesday work?"
    }

    test("an answer below comes after a blank line, with nothing trailing it") {
        field(AnswerPlace.BELOW, "Yes, Tuesday works.", "Hi,\ndoes Tuesday work?") shouldBe
            "Hi,\ndoes Tuesday work?\n\nYes, Tuesday works."
    }

    test("line breaks that are there already count toward the blank line") {
        field(AnswerPlace.ABOVE, "Yes.", "\n\nHi") shouldBe "Yes.\n\nHi"
        field(AnswerPlace.ABOVE, "Yes.", "\nHi") shouldBe "Yes.\n\nHi"
        field(AnswerPlace.BELOW, "Yes.", "Hi\n") shouldBe "Hi\n\nYes."
        field(AnswerPlace.BELOW, "Yes.", "Hi\n\n\n") shouldBe "Hi\n\n\nYes."
    }

    test("blanks at the end of a line and a Windows line break do not hide the break") {
        field(AnswerPlace.BELOW, "Yes.", "Hi\n \n") shouldBe "Hi\n \nYes."
        field(AnswerPlace.BELOW, "Yes.", "Hi\r\n\r\n") shouldBe "Hi\r\n\r\nYes."
        field(AnswerPlace.ABOVE, "Yes.", " \n\nHi") shouldBe "Yes. \n\nHi"
    }

    test("a selection in the middle of a text keeps the answer apart on both sides") {
        field(AnswerPlace.ABOVE, "Yes.", "Hi", before = "Draft", after = " there") shouldBe "Draft\n\nYes.\n\nHi there"
        field(AnswerPlace.BELOW, "Yes.", "Hi", before = "Draft ", after = "Bye") shouldBe "Draft Hi\n\nYes.\n\nBye"
    }

    test("an answer in the place of the text, or none, gets no line breaks") {
        answerGaps(AnswerPlace.REPLACE, "Yes.", "Draft", "Hi", "Bye") shouldBe AnswerGaps.NONE
        answerGaps(AnswerPlace.ABOVE, "", "Draft", "Hi", "Bye") shouldBe AnswerGaps.NONE
    }

    test("a place this version does not know, or none stored, is the one it always was") {
        AnswerPlace.fromStored(null) shouldBe AnswerPlace.REPLACE
        AnswerPlace.fromStored("SIDEWAYS") shouldBe AnswerPlace.REPLACE
        AnswerPlace.fromStored("BELOW") shouldBe AnswerPlace.BELOW
    }

    test("only a prompt that works on selected text has a say in where its answer goes") {
        promptAnswerPlace("Answer this mail.", AnswerPlace.ABOVE, requiresSelection = true, autoApply = false) shouldBe
            AnswerPlace.ABOVE
        promptAnswerPlace("Share a fun fact.", AnswerPlace.ABOVE, requiresSelection = false, autoApply = false) shouldBe
            AnswerPlace.REPLACE
        promptAnswerPlace("Fix the grammar.", AnswerPlace.ABOVE, requiresSelection = true, autoApply = true) shouldBe
            AnswerPlace.REPLACE
        promptAnswerPlace("[Best regards,]", AnswerPlace.BELOW, requiresSelection = true, autoApply = false) shouldBe
            AnswerPlace.REPLACE
    }
})
