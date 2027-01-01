/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.dictate.provider

/**
 * The languages of TinyASR (#549), which are told apart finer than the app does: a pack writes `zh-Hant` or `zh-Hans`
 * and has to be told which. It is also told exactly one language, so a dictation whose language is left open goes
 * through tinylid first, the small model that names the one it hears.
 */
object TinyAsrLanguages {
    private val CODES = mapOf(
        "zh" to "zh-Hans",
        "zh-tw" to "zh-Hant",
        "zh-hk" to "zh-Hant",
        "no" to "no-Bokmål",
        "nn" to "no-Nynorsk",
        "ku" to "ku-Kurmanji",
        "ckb" to "ku-Sorani",
        "uz" to "uz-Latn",
    )

    /** What a pack calls [language], a code from the app's list. */
    fun codeFor(language: String): String =
        CODES[language.lowercase()] ?: LocalModelLanguages.base(language).let { CODES[it] ?: it }

    /**
     * [codeFor], as long as the pack [offered] it. A later version of a pack may name a variant differently, which
     * must not end a dictation, so then it is one of the same language, or the pack's first.
     */
    fun resolve(language: String, offered: List<String>): String {
        val code = codeFor(language)
        return offered.firstOrNull { it.equals(code, ignoreCase = true) }
            ?: offered.firstOrNull { it.substringBefore('-') == code.substringBefore('-') }
            ?: offered.firstOrNull()
            ?: code
    }

    /**
     * What tinylid has to choose from: of the languages somebody is likely to speak ([spoken], the likeliest first)
     * those that one of [packs] knows. The fewer there are, the fewer mistakes it makes, and with a single one it is
     * not needed. Where the packs know none of them, it chooses among everything they know.
     */
    fun candidates(spoken: List<String>, packs: List<LocalModelSpec>): List<String> {
        val known = spoken.filter { language -> packs.any { it.speaks(language) } }
        return known.ifEmpty { packs.flatMap { it.languages } }.distinctBy { lidCode(it) }
    }

    /**
     * The code tinylid is asked with. It hears languages and not ways of writing them, so Bokmål and Nynorsk are one
     * to it, but it does tell the two kinds of Kurdish apart and answers a plain `ku` with the one it heard.
     */
    fun lidCode(language: String): String = codeFor(language).substringBefore('-')

    /** The one of [candidates] that tinylid's [answer] stands for. */
    fun candidateFor(answer: String, candidates: List<String>): String? = when (answer) {
        "ku-Sorani" -> candidates.firstOrNull { it == "ckb" } ?: "ckb"
        "ku-Kurmanji" -> candidates.firstOrNull { it == "ku" } ?: "ku"
        else -> candidates.firstOrNull { lidCode(it).equals(answer, ignoreCase = true) }
    }

    /** How sure tinylid has to be after [seconds] of a dictation that goes on, where it always names somebody. */
    fun isSure(probability: Float, seconds: Float): Boolean = probability >= when {
        seconds < 2f -> 0.85f
        seconds < 5f -> 0.75f
        else -> 0.6f
    }

    /** Below this, a finished recording is taken for the language of the dictation before. */
    const val LEAST_PROBABILITY = 0.4f

    /**
     * When a dictation that goes on is listened to for its language, in seconds. Later answers are better and may
     * correct an earlier one. These times and the probabilities above are those of Telegram's own demo.
     */
    val LISTEN_AT = listOf(1f, 2f, 5f, 10f, 20f)
}

/**
 * The text of a live TinyASR dictation, put together from the events its library reports (`tools/tinyasr`). Every
 * piece brings the space that belongs in front of it, which in Chinese is none, so the pieces are joined here and not
 * by whoever shows them.
 */
class TinyAsrText {
    private val settled = StringBuilder()
    private var open = ""

    /** Takes the [events] of one call and returns the whole text as it reads now, or null where it stayed the same. */
    fun apply(events: String): String? {
        val before = text()
        for (event in events.split(EVENT_END)) {
            if (event.isEmpty()) continue
            val text = event.substring(1)
            when (event[0]) {
                'C' -> {
                    settled.append(text)
                    open = ""
                }
                'R' -> {
                    settled.setLength(0)
                    settled.append(text)
                    open = ""
                }
                'P' -> open = text
            }
        }
        return text().takeIf { it != before }
    }

    fun text(): String = (settled.toString() + open).trim()

    companion object {
        private const val EVENT_END = '\u001E'

        /**
         * [text] without the three dots TinyASR ends a sentence with when it takes it for broken off. Whoever stops
         * right behind the last word gets them under a sentence that is complete.
         */
        fun withoutTrail(text: String): String {
            val trimmed = text.trimEnd()
            return when {
                trimmed.endsWith("...") -> trimmed.trimEnd('.').trimEnd()
                trimmed.endsWith('…') -> trimmed.trimEnd('…').trimEnd()
                else -> trimmed
            }
        }
    }
}

/**
 * Cuts a long recording for a model that takes only so much at once, where it is quietest: between two sentences if
 * there is a pause in reach, and hardly ever inside a word.
 */
object QuietCut {
    private const val FRAME_SECONDS = 0.02f
    private const val PAUSE_FRAMES = 15

    /**
     * Where the piece that starts at [from] ends, in samples of [rate]: the middle of the quietest 0.3 s of the
     * last third of the [longest] samples it may have, or the end of the recording if that is in reach.
     */
    fun end(size: Int, from: Int, longest: Int, rate: Int, slice: (from: Int, to: Int) -> FloatArray): Int {
        if (size - from <= longest) return size
        val start = from + longest / 3 * 2
        val window = slice(start, from + longest)
        val frame = (rate * FRAME_SECONDS).toInt()
        val energy = FloatArray(window.size / frame) { i ->
            var sum = 0f
            for (j in i * frame until (i + 1) * frame) sum += window[j] * window[j]
            sum
        }
        if (energy.size <= PAUSE_FRAMES) return from + longest
        var sum = energy.take(PAUSE_FRAMES).sum()
        var quietest = sum
        var at = 0
        for (i in 1..energy.size - PAUSE_FRAMES) {
            sum += energy[i + PAUSE_FRAMES - 1] - energy[i - 1]
            // the later one of two that are as quiet, for the longer piece
            if (sum <= quietest) {
                quietest = sum
                at = i
            }
        }
        return start + (at + PAUSE_FRAMES / 2) * frame
    }
}
