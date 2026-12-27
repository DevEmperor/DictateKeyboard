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

/**
 * The words of a language that are written with an apostrophe, under the letters people actually type for
 * them: `isnt` for *isn't*, `theyve` for *they've*.
 *
 * The apostrophe is not on the letter layer, so whoever types quickly leaves it out. The corrector counted
 * that as a mistake like any other, and it has one mistake to spend: `isnt` was one edit from *isn't* and
 * found, `usnt` was two and was not — the slip on the `i` had used up the budget. The beam could not see
 * any of these words at all, because it reads one letter per tap and *isn't* has one more letter than
 * taps. That made every apostrophe word, 1,213 of them in English, unreachable from a typo, while the
 * strip offered the corpus misspelling `isnt` in its place.
 *
 * So a left-out apostrophe is no mistake here. Both readers in [CorrectionReaders] look for the typed
 * form, and a typed form stands for every word that is typed that way.
 */
internal class ApostropheForms private constructor(
    private val byTypedForm: Map<String, List<Form>>,
    private val shownByKey: Map<String, String>,
) {
    /** A word written with an apostrophe: its fold [key], and how common it is on the 128..255 scale. */
    class Form(val key: String, val freq: Int)

    val isEmpty: Boolean get() = byTypedForm.isEmpty()

    /** Every typed form there is, as fold keys without their apostrophe. */
    val typedForms: Set<String> get() = byTypedForm.keys

    /** The words typed as [typedForm], most frequent first; empty for a form no apostrophe word has. */
    fun of(typedForm: String): List<Form> = byTypedForm[typedForm].orEmpty()

    /** How to show the word behind [key], or null when the dictionary holds it and knows itself. */
    fun shown(key: String): String? = shownByKey[key]

    /** A word that is not in the dictionary under its own spelling, and how to show it. */
    class Extra(val key: String, val shown: String, val freq: Int)

    companion object {
        val EMPTY = ApostropheForms(emptyMap(), emptyMap())

        /**
         * How much more common than its plain twin a word with an apostrophe has to be, on the dictionary's
         * 128..255 scale, to be read before it.
         *
         * `mother's` and `mothers` are one step apart, which says nothing about which was meant, and between
         * two equally likely readings the one that adds nothing to what was typed is the better guess —
         * the first one may be swapped in by Space. *isn't* is 46 steps ahead of `isnt`, *let's* 19 ahead of
         * `lets`. Both are offered either way; this only decides the order.
         */
        const val MARGIN = 10

        fun isApostrophe(ch: Char): Boolean = ch == '\'' || ch == '’' || ch == 'ʼ'

        /** The letters of [key] as they are typed when the apostrophe is left out. */
        fun typedFormOf(key: String): String = key.filterNot { isApostrophe(it) }

        /**
         * The apostrophe words among the fold keys of [freq], plus the [extra] ones a language builds
         * rather than lists (French elisions, [ElisionEvidence]).
         */
        fun build(freq: Map<String, Int>, extra: List<Extra> = emptyList()): ApostropheForms {
            val forms = HashMap<String, MutableList<Form>>()
            fun add(key: String, f: Int) {
                val typed = typedFormOf(key)
                if (typed.isEmpty() || typed == key) return
                forms.getOrPut(typed) { ArrayList(1) }.add(Form(key, f))
            }
            for ((key, f) in freq) if (key.any { isApostrophe(it) }) add(key, f)
            val shown = HashMap<String, String>(extra.size)
            for (e in extra) {
                if (freq.containsKey(e.key) || shown.put(e.key, e.shown) != null) continue
                add(e.key, e.freq)
            }
            if (forms.isEmpty()) return EMPTY
            for (list in forms.values) list.sortWith(compareByDescending<Form> { it.freq }.thenBy { it.key })
            return ApostropheForms(forms, shown)
        }
    }
}
