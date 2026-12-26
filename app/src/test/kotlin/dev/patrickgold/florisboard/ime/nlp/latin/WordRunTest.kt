/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.ime.nlp.latin

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Where a run of characters ends — the rule that lets an address be one word (issue #318, round 3).
 *
 * Two halves, and they are tested against each other on purpose. [WordRun.continuesRun] is what the
 * input path asks going forwards; [WordRun.runStart] is what the composing region asks going backwards.
 * A keyboard whose halves disagree about where a word ends hands one half's work to the other — that is
 * how `top10` became `top0` (issue #311) — so the last test here types a string one character at a time
 * and checks that the backward walk arrives at the same answer.
 *
 * The other thing under test is everything that must *not* change. Prose is the overwhelming majority of
 * what anyone types, and a rule that glues sentences together to catch an address is a bad trade.
 */
class WordRunTest {

    // ── Going forwards: may this character be written without ending the word? ───────────────────

    @Test
    fun `the at sign opens an address and never closes a word`() {
        assertTrue(WordRun.continuesRun("jannis", '@'))
        // Nothing to attach it to yet.
        assertFalse(WordRun.continuesRun("", '@'))
        assertFalse(WordRun.continuesRun("-", '@'))
        // One per address. A second is somebody's typo or a different construction entirely.
        assertFalse(WordRun.continuesRun("jannis@example.com", '@'))
    }

    @Test
    fun `a dot stays inside a run that carries an at sign`() {
        assertTrue(WordRun.continuesRun("jannis@example", '.'))
        assertTrue(WordRun.continuesRun("jannis@example.co", '.'))
        assertTrue(WordRun.continuesRun("jannis@my", '-'))
    }

    @Test
    fun `a dot between sentences still ends the word`() {
        // The whole point of conditioning every rule on the run's shape.
        assertFalse(WordRun.continuesRun("Satz", '.'))
        assertFalse(WordRun.continuesRun("hello", '.'))
        assertFalse(WordRun.continuesRun("3", '.'))
        assertFalse(WordRun.continuesRun("z", '.'))
        // And a hyphen outside an address is still a word boundary, so German compounds are untouched.
        assertFalse(WordRun.continuesRun("well", '-'))
    }

    @Test
    fun `the web prefixes carry their own dots and slashes`() {
        assertTrue(WordRun.continuesRun("www", '.'))
        assertTrue(WordRun.continuesRun("www.example", '.'))
        assertTrue(WordRun.continuesRun("http", ':'))
        assertTrue(WordRun.continuesRun("http:", '/'))
        assertTrue(WordRun.continuesRun("http://x.com", '/'))
        // …and only they do.
        assertFalse(WordRun.continuesRun("example", '/'))
        assertFalse(WordRun.continuesRun("example", ':'))
    }

    @Test
    fun `underscore and plus are connectors, because they arrive before the at sign`() {
        // user123+tag@gmail.com types its `+` while the run is still just `user123`. Nothing at that
        // moment can know an address is coming, so these two cannot be conditioned on the shape.
        assertTrue(WordRun.continuesRun("user123", '+'))
        assertTrue(WordRun.continuesRun("user", '_'))
        assertFalse(WordRun.continuesRun("", '+'))
    }

    @Test
    fun `everything else still ends the word`() {
        for (char in listOf(',', ';', '!', '?', '"', '(', ')', '=', '*', '&', '।')) {
            assertFalse(WordRun.continuesRun("wort", char), "$char must end a word")
        }
    }

    // ── Going backwards: how far left does the run at the cursor reach? ──────────────────────────

    @Test
    fun `the composing region widens across a whole address`() {
        val text = "schreib an jannis@example.com"
        // What the break iterator would have found: the last token, `com`.
        assertEquals(text.indexOf("jannis"), WordRun.runStart(text, text.length - 3))
    }

    @Test
    fun `a run is found even where the break iterator sees no word at all`() {
        // Text ending on `@` or on a domain dot: ICU reports WORD_NONE, and without this the composing
        // region would be cleared in the middle of an address and the word thrown away.
        val afterAt = "jannis@"
        assertEquals(0, WordRun.runStart(afterAt, afterAt.length))
        val afterDot = "jannis@example."
        assertEquals(0, WordRun.runStart(afterDot, afterDot.length))
    }

    // ── Apostrophes inside Ukrainian and Belarusian words (issue #506) ───────────────────────────

    @Test
    fun `all three apostrophe spellings continue a word in ukrainian and belarusian`() {
        for (lang in listOf("uk", "be")) {
            for (apostrophe in listOf('\'', '’', 'ʼ')) {
                assertTrue(
                    WordRun.continuesRun("м", apostrophe, lang),
                    "$lang: '$apostrophe' after a letter",
                )
            }
            // The run at the cursor reaches back over the apostrophe, exactly as the input path does.
            assertEquals(0, WordRun.runStart("м'я", 2, lang), lang)
            assertEquals(0, WordRun.runStart("м’я", 2, lang), lang)
            assertEquals(0, WordRun.runStart("мʼя", 2, lang), lang)
            assertTrue(WordRun.isOneRun("комп'ютер", lang))
        }
        // A blank or digit-ending run still has no word to join.
        assertFalse(WordRun.continuesRun("", '\'', "uk"))
        assertFalse(WordRun.continuesRun("3", '’', "uk"))
    }

    /** `'добрий день'`: the quote behind the word is held by the run, and must not become part of it. */
    @Test
    fun `a closing quote is neither corrected away nor learned`() {
        for (quote in listOf('\'', '’')) {
            assertFalse(WordRun.mayBeJudged("день$quote", "uk", listHasApostrophes = true))
            assertEquals("день", WordRun.trimTrailingPunctuation("день$quote", "uk"))
            assertEquals("м'ясо", WordRun.trimTrailingPunctuation("м'ясо$quote.", "uk"))
        }
        // Italian po' is a word; only the two languages take the apostrophe off.
        assertEquals("po'", WordRun.trimTrailingPunctuation("po'", "it"))
        // One apostrophe does not follow another, `ʼ` included, which Unicode calls a letter.
        assertFalse(WordRun.continuesRun("м'", '\'', "uk"))
        assertFalse(WordRun.continuesRun("мʼ", '\'', "uk"))
    }

    /** The published uk.json split every word at the apostrophe, so it cannot tell м'ясо from a typo. */
    @Test
    fun `a list without apostrophes has no say about a word with one`() {
        assertFalse(WordRun.mayBeJudged("м'ясо", "uk", listHasApostrophes = false))
        assertTrue(WordRun.mayBeJudged("м'ясо", "uk", listHasApostrophes = true))
        assertTrue(WordRun.mayBeJudged("масо", "uk", listHasApostrophes = false))
        assertTrue(WordRun.mayBeJudged("dont'", "en", listHasApostrophes = false))
    }

    @Test
    fun `a suggestion keeps the apostrophe that was typed`() {
        assertEquals("м’ясо", WordRun.withApostropheOf("м’я", "м'ясо", "uk"))
        assertEquals("мʼясо", WordRun.withApostropheOf("мʼ", "м'ясо", "uk"))
        assertEquals("м'ясо", WordRun.withApostropheOf("м", "м'ясо", "uk"))
        assertEquals("l'homme", WordRun.withApostropheOf("l’h", "l'homme", "fr"))
    }

    @Test
    fun `other languages keep their old apostrophe boundary`() {
        // ASCII and typographic apostrophes still end an English/French/German word.
        assertFalse(WordRun.continuesRun("don", '\'', "en"))
        assertFalse(WordRun.continuesRun("l", '’', "fr"))
        assertFalse(WordRun.continuesRun("Satz", '\'', "de"))
        // U+02BC is Unicode category Lm, so it was already a letter outside the apostrophe languages —
        // that behaviour is deliberately left alone.
        assertTrue(WordRun.continuesRun("don", 'ʼ', "en"))
        assertFalse(WordRun.isOneRun("м'я", "en"))
    }

    @Test
    fun `prose is left exactly where it was`() {
        val sentence = "Das war der Satz. Nächster"
        // `Satz.` is not a run, so the backward walk gives the break iterator's answer back unchanged.
        val nextStart = sentence.indexOf("Nächster")
        assertEquals(nextStart, WordRun.runStart(sentence, nextStart))
        // Cursor sitting right behind the full stop: still no run, so still no composing region.
        val ended = "Das war der Satz."
        assertEquals(ended.length, WordRun.runStart(ended, ended.length))
        // A domain without www or an at sign splits at the dot, exactly as before.
        val plain = "example.com"
        assertEquals(plain.length - 3, WordRun.runStart(plain, plain.length - 3))
        // Decimals and abbreviations too.
        assertEquals(2, WordRun.runStart("3.14", 2))
        assertEquals(2, WordRun.runStart("z.B", 2))
    }

    @Test
    fun `punctuation someone wrote on purpose keeps its own meaning`() {
        // A run starts on a letter or a digit. Otherwise the backward walk would swallow the markdown
        // underscore and the chat mention, and the engine would stop correcting the word behind them.
        val emphasis = "_wichtig"
        assertEquals(1, WordRun.runStart(emphasis, 1))
        val mention = "@jannis"
        assertEquals(1, WordRun.runStart(mention, 1))
        assertFalse(WordRun.isOneRun("_wichtig"))
        assertFalse(WordRun.isOneRun("@jannis"))
    }

    @Test
    fun `the walk stops at whitespace and at its own ceiling`() {
        val text = "mail an jannis@example.com"
        assertEquals(text.indexOf("jannis"), WordRun.runStart(text, text.length - 3))
        // Longer than anything that can be learned: left alone rather than scanned.
        val long = "a".repeat(WordRun.MAX_LENGTH + 10) + "@example.com"
        assertEquals(long.length - 3, WordRun.runStart(long, long.length - 3))
    }

    @Test
    fun `the two halves agree, character by character`() {
        // Typing the address forwards and asking the backward walk after every keystroke: the two must
        // describe the same word, or the keyboard corrects one half of an address while composing the
        // other (issue #311's failure mode, one issue later).
        for (address in listOf("jannis@example.com", "user123+tag@gmail.com", "www.example.com", "http://x.com/y")) {
            val typed = StringBuilder()
            for (char in address) {
                val continues = typed.isNotEmpty() && WordRun.continuesRun(typed.toString(), char)
                typed.append(char)
                if (typed.length > 1) {
                    assertTrue(continues, "$address broke apart at '$char' after \"$typed\"")
                }
                assertEquals(0, WordRun.runStart(typed, typed.length), "backward walk disagreed on \"$typed\"")
            }
        }
    }

    @Test
    fun `the local part's dots and hyphens join the address once the at sign follows`() {
        // Discussion #445: the commonest company address there is, and it used to fall apart at its dot.
        val text = "schreib an vorname.nachname@firma.de"
        assertEquals(text.indexOf("vorname"), WordRun.runStart(text, text.length - 2))
        assertEquals(0, WordRun.runStart("my-company@example.com", "my-company@example.com".length - 3))
        val afterAt = "vorname.nachname@"
        assertEquals(0, WordRun.runStart(afterAt, afterAt.length))
        assertTrue(WordRun.isOneRun("first.middle.last@example.co.uk"))
        assertTrue(WordRun.isAddressLike("vorname.nachname@firma.de"))
    }

    @Test
    fun `before the at sign the local part's dot still ends the word`() {
        // Nothing can know an address is coming, so the forward question answers as it always did…
        assertFalse(WordRun.continuesRun("vorname", '.'))
        assertFalse(WordRun.continuesRun("my", '-'))
        // …and without an `@` behind it the backward walk does not glue either: that is a sentence end.
        val noAt = "vorname.nachname"
        assertEquals(noAt.indexOf("nachname"), WordRun.runStart(noAt, noAt.indexOf("nachname")))
    }

    @Test
    fun `only a dot between two letters or digits belongs to the local part`() {
        // A full stop right before a mention, a doubled dot, a dot before the at sign: all stay apart.
        assertFalse(WordRun.isOneRun("Satz.@anna"))
        assertFalse(WordRun.isOneRun("a..b@example.com"))
        assertFalse(WordRun.isOneRun("name.@example.com"))
        assertFalse(WordRun.isOneRun("name-@example.com"))
        // Other punctuation never joins, whatever follows.
        assertFalse(WordRun.isOneRun("hallo,welt@example.com"))
    }

    @Test
    fun `typing a dotted address, the backward walk catches up at the at sign`() {
        val address = "vorname.nachname@firma.de"
        val dot = address.indexOf('.')
        val at = address.indexOf('@')
        for (end in dot + 1..address.length) {
            val typed = address.substring(0, end)
            if (end <= at) {
                // Still before the at sign: the word in front of the dot is over, and the walk leaves the
                // break iterator's answer — the letters after the dot, or nothing right behind it — alone.
                val iteratorStart = if (end == dot + 1) end else dot + 1
                assertEquals(iteratorStart, WordRun.runStart(typed, iteratorStart), "before the at sign on \"$typed\"")
            } else {
                // From the at sign on, the whole address, even where the iterator sees no word at all.
                assertEquals(0, WordRun.runStart(typed, end), "from the at sign on \"$typed\"")
            }
        }
    }

    @Test
    fun `a name with a dot inside it`() {
        // Discussion #445: kept whole by the break iterator, known to no dictionary.
        assertTrue(WordRun.isDottedName("my.company"))
        assertTrue(WordRun.isDottedName("internal.domain"))
        assertTrue(WordRun.isDottedName("v2.release"))
        assertTrue(WordRun.isDottedName("a.b.c"))
        // Numbers, loose dots and plain words are not.
        assertFalse(WordRun.isDottedName("3.14"))
        assertFalse(WordRun.isDottedName("my..company"))
        assertFalse(WordRun.isDottedName(".company"))
        assertFalse(WordRun.isDottedName("company."))
        assertFalse(WordRun.isDottedName("company"))
        assertFalse(WordRun.isDottedName("a."))
    }

    // ── The shape that may be learned verbatim ───────────────────────────────────────────────────

    @Test
    fun `an address needs a local part and a real domain`() {
        assertTrue(WordRun.isAddressLike("jannis@example.com"))
        assertTrue(WordRun.isAddressLike("user123+tag@gmail.com"))
        assertTrue(WordRun.isAddressLike("name+work@corp.co"))
        assertTrue(WordRun.isAddressLike("www.example.com"))
        assertTrue(WordRun.isAddressLike("http://x.com/y"))
    }

    @Test
    fun `a fragment is not an address`() {
        assertFalse(WordRun.isAddressLike("jannis@"))     // still being typed
        assertFalse(WordRun.isAddressLike("@example.com")) // no local part
        assertFalse(WordRun.isAddressLike("a@b"))          // no domain suffix
        assertFalse(WordRun.isAddressLike("a@b.c"))        // suffix too short to be one
        assertFalse(WordRun.isAddressLike("a@@b.com"))     // two at signs
        assertFalse(WordRun.isAddressLike("hallo"))
        assertFalse(WordRun.isAddressLike("www"))
    }

    @Test
    fun `the punctuation a sentence leaves behind comes off`() {
        assertEquals("jannis@example.com", WordRun.trimTrailingPunctuation("jannis@example.com."))
        assertEquals("jannis@example.com", WordRun.trimTrailingPunctuation("jannis@example.com!?"))
        // The dots that belong to the address are not at the end, so they stay.
        assertEquals("jannis@example.co.uk", WordRun.trimTrailingPunctuation("jannis@example.co.uk,"))
        assertEquals("hallo", WordRun.trimTrailingPunctuation("hallo"))
    }
}
