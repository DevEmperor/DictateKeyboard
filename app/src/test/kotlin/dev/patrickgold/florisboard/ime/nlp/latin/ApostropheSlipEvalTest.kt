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

import java.io.File
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * A measuring stand for typos in words that are written with an apostrophe: `usnt` for *isn't*.
 *
 * `EvalKeyboard.typeable` drops every word with an apostrophe, so the other stands never saw these words, and
 * the corrector was unable to reach them without any number saying so. Here they are typed the way people
 * type them, without the apostrophe and with one slip.
 *
 * Reaching more words is only half of the question. The other half is what it costs everybody else, so the
 * same slips are made in ordinary words, and correctly typed words the dictionary does not know are run
 * through the silent swap — with and without [ApostropheForms], from the shipping [CorrectionReaders].
 *
 * The French half needs the generated corpora in `tools/glide-dict/dist/` and is skipped without them.
 */
class ApostropheSlipEvalTest {

    private companion object {
        const val SEED = 20261227L
        const val SAMPLE_SIZE = 500
        const val MAX = CorrectionReaders.MAX_CORRECTIONS
    }

    private val layout = EvalKeyboard.layout

    private val sqDistance: (Char, Char) -> Float? = { a, b ->
        val ia = layout.indexOf(a)
        val ib = layout.indexOf(b)
        if (a == b) 0f else if (ia < 0 || ib < 0) null else layout.sqDistanceBetween(ia, ib)
    }

    /** One language's word list, read with or without its apostrophe forms. */
    private inner class Reader(val freq: Map<String, Int>, val apostrophes: ApostropheForms) {
        private val alphabet = freq.keys.flatMapTo(HashSet()) { it.asIterable() } + '\''
        private val index = CorrectionReaders.prefixIndexOf(freq, apostrophes)

        fun read(typed: String, taps: FloatArray): Reading {
            val touch = CorrectionReaders.byTouch(
                points = taps, typed = typed, folded = typed, freq = freq, alphabet = alphabet, prefixIndex = index,
                layout = layout, maxCount = MAX, contextScore = { 0.0 }, apostrophes = apostrophes,
            )
            val text = CorrectionReaders.byString(
                typed, freq, alphabet, index, sqDistance, { 0.0 }, allowDistance2 = touch == null, apostrophes,
            )
            val words = CorrectionReaders.merge(touch?.words.orEmpty(), text.words, MAX)
            // What Space would do on its own, as the provider decides it from the taps.
            val lead = words.firstOrNull()
            val cost = touch?.topCost
            val swap = lead != null && cost != null && (freq[lead] ?: 0) >= AutoCommitGate.MIN_FREQ &&
                AutoCommitGate.allows(cost, typed.length, AutoCorrectStrength.BALANCED)
            return Reading(words, if (swap) lead else null)
        }
    }

    private class Reading(val words: List<String>, val swapped: String?)

    private class Tally {
        var n = 0
        var offered = 0
        var led = 0
        var right = 0
        var wrong = 0

        fun add(intended: String, r: Reading) {
            n++
            if (intended in r.words) offered++
            if (r.words.firstOrNull() == intended) led++
            if (r.swapped == intended) right++ else if (r.swapped != null) wrong++
        }

        fun print(name: String) = println(
            "%-34s %6d %8.1f%% %8.1f%% %10.1f%% %10.1f%%".format(
                name, n, offered * 100.0 / n, led * 100.0 / n, right * 100.0 / n, wrong * 100.0 / n,
            ),
        )
    }

    private fun slips(typedForm: String, rng: Random): List<Pair<String, FloatArray>> = listOfNotNull(
        EvalKeyboard.cleanNeighbourSlip(typedForm, rng, slips = 1),
        EvalKeyboard.noisySlip(typedForm, rng, sigma = 0.55f),
        EvalKeyboard.transposition(typedForm, rng),
        dropped(typedForm, rng),
        doubled(typedForm, rng),
    )

    private fun dropped(word: String, rng: Random): Pair<String, FloatArray>? {
        if (word.length < 4) return null
        val at = rng.nextInt(word.length)
        val typed = word.removeRange(at, at + 1)
        return typed to EvalKeyboard.tapsFor(typed)
    }

    private fun doubled(word: String, rng: Random): Pair<String, FloatArray> {
        val at = rng.nextInt(word.length)
        val typed = word.substring(0, at + 1) + word.substring(at)
        return typed to EvalKeyboard.tapsFor(typed)
    }

    /** Picks words the way they are written: a word a hundred times as common comes up more often. */
    private fun sample(words: List<Pair<String, Int>>, rng: Random): List<String> {
        val weights = words.map { Math.exp((it.second - 128) / 127.0 * TouchScoring.LM_SPAN) }
        val total = weights.sum()
        return List(SAMPLE_SIZE) {
            var at = rng.nextDouble() * total
            var i = 0
            while (i < words.size - 1 && at > weights[i]) at -= weights[i++]
            words[i].first
        }
    }

    private class Result(
        val before: Tally, val after: Tally, val plainBefore: Tally, val plainAfter: Tally,
        val newHarm: Int, val foreign: Int, val harmedBefore: Int, val harmedAfter: Int,
    )

    private fun measure(name: String, freq: Map<String, Int>, forms: ApostropheForms, unknown: List<String>): Result {
        val old = Reader(freq, ApostropheForms.EMPTY)
        val new = Reader(freq, forms)
        val rng = Random(SEED)

        fun run(words: List<Pair<String, String>>): Triple<Tally, Tally, Int> {
            val before = Tally()
            val after = Tally()
            var newlyWrong = 0
            for ((intended, typedForm) in words) for ((typed, taps) in slips(typedForm, rng)) {
                // A slip that lands on a real word never reaches the corrector.
                if (typed.length < 3 || freq.containsKey(typed)) continue
                val a = old.read(typed, taps)
                val b = new.read(typed, taps)
                before.add(intended, a)
                after.add(intended, b)
                if (b.swapped != null && b.swapped != intended && b.swapped != a.swapped) newlyWrong++
            }
            return Triple(before, after, newlyWrong)
        }

        val withApostrophe = forms.typedForms.filter { EvalKeyboard.typeable(it) }
            .flatMap { typed -> forms.of(typed).filter { it.freq > (freq[typed] ?: 0) }.map { it.key to it.freq } }
            .sortedBy { it.first }
        val (before, after) = run(sample(withApostrophe, rng).map { it to ApostropheForms.typedFormOf(it) })
        val ordinary = freq.entries.filter { EvalKeyboard.typeable(it.key) && it.value >= 150 }
            // `isnt` is in the list as well, but nobody means it.
            .filter { (w, f) -> forms.of(w).none { it.freq > f + ApostropheForms.MARGIN } }
            .map { it.key to it.value }.sortedBy { it.first }
        val (plainBefore, plainAfter, newHarm) = run(sample(ordinary, rng).map { it to it })

        var harmedBefore = 0
        var harmedAfter = 0
        val rewritten = ArrayList<String>()
        for (word in unknown) {
            val taps = EvalKeyboard.tapsFor(word)
            if (old.read(word, taps).swapped != null) harmedBefore++
            new.read(word, taps).swapped?.let {
                harmedAfter++
                rewritten.add("$word→$it")
            }
        }

        println()
        println("=== $name · typos in words with an apostrophe ================")
        println("%-34s %6s %9s %9s %11s %11s".format("", "n", "offered", "first", "swap right", "swap wrong"))
        before.print("apostrophe words, before")
        after.print("apostrophe words, now")
        plainBefore.print("ordinary words, before")
        plainAfter.print("ordinary words, now")
        println("ordinary words newly swapped for a wrong word: $newHarm of ${plainAfter.n}")
        println("unknown words typed correctly and rewritten: $harmedBefore before, $harmedAfter now, of ${unknown.size}")
        println(rewritten.filter { "'" in it }.take(20).joinToString(" "))
        return Result(before, after, plainBefore, plainAfter, newHarm, unknown.size, harmedBefore, harmedAfter)
    }

    private fun check(r: Result) {
        assertTrue(r.after.offered >= r.after.n * 0.85, "a typo in an apostrophe word must reach the strip")
        assertTrue(r.plainBefore.offered - r.plainAfter.offered <= r.plainAfter.n * 0.005, "ordinary words lose offers")
        assertTrue(r.newHarm <= r.plainAfter.n * 0.005, "ordinary words are swapped for apostrophe words")
        assertTrue(r.harmedAfter - r.harmedBefore <= r.foreign * 0.0005, "correct words are rewritten")
    }

    @Test
    fun measureEnglish() {
        val en = EvalKeyboard.readDict("en.json")
        val forms = ApostropheForms.build(en)
        val unknown = EvalKeyboard.readDict("de.json").keys
            .filter { EvalKeyboard.typeable(it) && it !in en }.sorted().filterIndexed { i, _ -> i % 4 == 0 }
        check(measure("English", en, forms, unknown))

        val reader = Reader(en, forms)
        for ((typed, meant) in listOf(
            "usnt" to "isn't", "dpnt" to "don't", "wasmt" to "wasn't", "couldmt" to "couldn't", "yoyre" to "you're",
            "theyvr" to "they've", "whayd" to "what's", "didtn" to "didn't",
        )) {
            val words = reader.read(typed, EvalKeyboard.tapsFor(typed)).words
            println("%-10s %s".format(typed, words.joinToString(" · ") { if (it == meant) "[$it]" else it }))
        }
        assertEquals("isn't", reader.read("usnt", EvalKeyboard.tapsFor("usnt")).words.first())
        // One step apart in frequency: the plain plural stays the first reading.
        assertEquals("mothers", reader.read("mothets", EvalKeyboard.tapsFor("mothets")).words.first())
    }

    @Test
    fun measureFrench() {
        val dict = repoFile("tools/glide-dict/dist/fr.json")
        val table = repoFile("tools/glide-dict/dist/fr_bigrams_150k.txt")
        if (dict == null || table == null) return println("French: skipped, the generated corpora are not here")
        fun fold(word: String) = DictFold.foldKey("fr", word)
        val freq = HashMap<String, Int>(70_000)
        val canonical = HashMap<String, String>(70_000)
        for ((word, f) in EvalKeyboard.parseDict(dict.readText())) {
            val k = fold(word)
            if ((freq[k] ?: -1) < f) {
                freq[k] = f
                canonical[k] = word
            }
        }
        val attested = ElisionEvidence.parse(table.readText()) { fold(it) }
            .withSpoken(repoFile("app/src/main/assets/ime/dict/fr_elisions.txt")!!.readText())
        val forms = ApostropheForms.build(freq, LatinLanguageProvider.frenchElisionForms(attested, freq, canonical))
        println("French: ${forms.typedForms.size} typed forms")
        // A slip on a common word next to a common elision still means the word (#536).
        val reader = Reader(freq, forms)
        for ((typed, meant) in listOf("tew" to "tes", "tzs" to "t'as", "tinqyiete" to "t'inquiete")) {
            val words = reader.read(typed, EvalKeyboard.tapsFor(typed)).words
            println("%-10s %s".format(typed, words.joinToString(" · ") { if (it == meant) "[$it]" else it }))
        }
        val unknown = EvalKeyboard.readDict("de.json").keys
            .filter { EvalKeyboard.typeable(it) && it !in freq }.sorted().filterIndexed { i, _ -> i % 4 == 0 }
        check(measure("French", freq, forms, unknown))
        assertEquals("j'aime", forms.shown("j'aime"))
        assertEquals("l'été", forms.shown("l'ete"))
    }

    private fun repoFile(relative: String): File? {
        var dir = File(".").absoluteFile
        repeat(5) {
            val candidate = File(dir, relative)
            if (candidate.isFile) return candidate
            dir = dir.parentFile ?: return null
        }
        return null
    }
}
