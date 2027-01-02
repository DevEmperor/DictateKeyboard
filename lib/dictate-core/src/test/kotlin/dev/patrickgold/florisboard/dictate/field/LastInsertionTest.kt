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

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

/** The floating button's undo puts a field back as it was, or leaves it alone (#133, #482). */
class LastInsertionTest : FunSpec({

    /** The field after the undo, its cursor at the `|` before it; null when the undo declines. */
    fun LastInsertion.undoIn(field: String): String? {
        val text = field.replace("|", "")
        return findIn(text, cursor = field.indexOf('|'))?.let { text.replaceRange(it, replaced) }
    }

    test("a dictation goes, with the spaces that were put around it") {
        val dictation = LastInsertion(listOf(" Call Anna. ", " Call Anna.", "Call Anna."), replaced = "")
        dictation.undoIn("Buy milk. Call Anna. |") shouldBe "Buy milk."
        // The space behind it is gone, or the text in front was deleted: what is left of it still goes.
        dictation.undoIn("Buy milk. Call Anna.|") shouldBe "Buy milk."
        dictation.undoIn("Call Anna.|") shouldBe ""
    }

    test("a reworded field gets its original back") {
        LastInsertion(listOf("Buy milk today."), replaced = "buy milc today")
            .undoIn("Buy milk today.|") shouldBe "buy milc today"
    }

    test("a reworded word gets its original back, and the dictation behind it stays") {
        LastInsertion(listOf("MILK"), replaced = "milk")
            .undoIn("Buy MILK| today. Call Anna.") shouldBe "Buy milk today. Call Anna."
    }

    test("with the cursor moved away it is found where it stands") {
        LastInsertion(listOf("MILK"), replaced = "milk").undoIn("Buy MILK today.|") shouldBe "Buy milk today."
    }

    test("of two places the one in front of the cursor is meant") {
        LastInsertion(listOf("yes"), replaced = "no").undoIn("yes and yes|, yes") shouldBe "yes and no, yes"
    }

    test("of two places and the cursor at neither, nothing is touched") {
        LastInsertion(listOf("yes"), replaced = "no").undoIn("yes and yes, |") shouldBe null
        // Overlapping places are two as well.
        LastInsertion(listOf("aa"), replaced = "b").undoIn("|aaa") shouldBe null
    }

    test("paragraphs are found again in a web editor that puts more line breaks between them") {
        val rewrite = LastInsertion(listOf("ONE (1).\nTWO."), replaced = "one\ntwo")
        rewrite.undoIn("ONE (1).\n\n\nTWO.|\n\n") shouldBe "one\ntwo\n\n"
        rewrite.undoIn("|ONE (1).\n\nTWO.\n\n") shouldBe "one\ntwo\n\n"
        // The user's own line break in front of it, and a gap they closed.
        LastInsertion(listOf("\nTWO."), replaced = "").undoIn("ONE.\n\nTWO.|") shouldBe "ONE.\n"
        rewrite.undoIn("ONE (1). TWO.|") shouldBe null
    }

    test("a text the user has changed since, or another field, is left alone") {
        val rewrite = LastInsertion(listOf("Buy milk today."), replaced = "buy milc today")
        rewrite.undoIn("Buy oat milk today.|") shouldBe null
        rewrite.undoIn("|") shouldBe null
    }

    test("a cursor outside the text counts as its nearest end") {
        val rewrite = LastInsertion(listOf("MILK"), replaced = "milk")
        rewrite.findIn("Buy MILK", cursor = 99) shouldBe (4 until 8)
        rewrite.findIn("Buy MILK", cursor = -1) shouldBe (4 until 8)
    }

    test("an answer beside a text goes with its blank line, and not the same words in that text (#229)") {
        val text = "Thanks.\n\nHello Ann. Thanks."
        LastInsertion(listOf("Thanks.\n\n"), "").findIn(text, text.length) shouldBe 0..8
    }
})
