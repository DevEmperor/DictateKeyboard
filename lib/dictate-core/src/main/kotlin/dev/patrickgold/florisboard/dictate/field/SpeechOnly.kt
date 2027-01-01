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

import java.text.Normalizer
import java.util.Locale
import java.util.regex.Matcher
import java.util.regex.Pattern

/**
 * Takes out of a transcript what nobody said as words: the label a model writes for a sound ("[Musik]",
 * "(upbeat music)", "* Musik *", "♫") and the sounds of thinking ("ähm", "uh", "euh"), issue #505.
 *
 * Where a provider can leave them out itself, the request asks it to. Whisper cannot be asked, on the phone
 * or behind an API, and a rewording prompt costs seconds and may change the words that were said.
 *
 * Where it is unsure it keeps the text: one "ähm" too many is what everybody had before, a word too few is
 * a dictation that says something else.
 *
 * - **Labels:** only brackets whose whole content is a known sound. "[TODO]", "[Musikschule]" and "(siehe
 *   oben)" are text. Round brackets and asterisks have to stand between sentences as well, because "Anna
 *   (Musik) und Ben (Kunst)" can be dictated. "[unverständlich]" stays: it marks words that are missing.
 * - **Hesitations:** only spellings that are no word in any language the app offers. So no "er" (German
 *   "he"), "em" (Portuguese "in"), "heu" (German "hay"), "mm" or "mh" (units), "eh" or "mhm" (an answer).
 *   One with a capital inside a sentence may be a name ("Guten Tag, Herr Ehm.") and stays.
 * - **Words elsewhere:** "um" goes only from English (German "at", Portuguese "one", Croatian "mind"), "э",
 *   "эм" and "ээ" only from Russian, Ukrainian and Belarusian (Mongolian "medicine" and "yes"). With
 *   detection on, the text itself has to show its language, and "um" needs a mark behind it.
 */
object SpeechOnly {

    /**
     * [text] from [from] on, without sound labels and hesitations; "" when nothing else was in it. What
     * stands before [from] is only looked at: the user has taken it over (#421), and the number in front of
     * "hm" may be in it. [language] is null when it was left to detection.
     */
    fun of(text: String, language: String? = null, from: Int = 0): String {
        val heard = text.substring(from)
        val head = text.substring(0, from)
        val languages = Languages(text, language)
        val unlabelled = strip(text, from, LABEL, isSound = false) { match, out ->
            isLabel(match, out, text, from)
        }
        val rest = head + unlabelled
        val spoken = strip(rest, from, HESITATION, isSound = true) { match, _ -> isHesitation(match, rest, languages) }
        return when {
            spoken == heard -> heard
            spoken.any { it.isLetterOrDigit() } -> spoken.trim()
            // "Hm." on its own is a reply, where "Ähm." is only the start of one.
            LONE_REPLY.matches(unlabelled.trim()) -> unlabelled.trim()
            else -> ""
        }
    }

    private fun strip(
        text: String,
        from: Int,
        candidates: Pattern,
        isSound: Boolean,
        goes: (Matcher, CharSequence) -> Boolean,
    ): String {
        val out = StringBuilder(text.length - from)
        var pos = from
        var capital = false
        fun keepUntil(end: Int) {
            if (end <= pos) return
            val start = out.length
            out.append(text, pos, end)
            pos = end
            if (!capital) return
            val first = (start until out.length).firstOrNull { out[it].isLetterOrDigit() } ?: return
            // "iPhone" keeps its spelling, by the rule of #476, which looks no further than the next space.
            val at = end - (out.length - first)
            val word = text.substring(at, text.indexFrom(at) { it.isWhitespace() })
            val cased = applySeamCase(word, SeamCase.SENTENCE_START) { false }
            out.setCharAt(first, cased[0])
            capital = false
        }
        // One matcher for the whole text: Android copies the input into every new one.
        val match = candidates.matcher(text)
        while (match.find()) {
            if (match.start() < pos) continue
            keepUntil(match.start())
            if (!goes(match, out)) continue
            val opens = startsSentence(out, out.length) || opensQuote(out)
            if (opens && text[match.start()].isUpperCase()) capital = true
            pos = closeGap(out, text, match.end(), isSound)
        }
        keepUntil(text.length)
        return out.toString()
    }

    /**
     * Joins [out] to what follows the piece taken out at [end] of [text], and returns where that begins. A
     * sentence that is gone takes its own mark along. Inside a sentence the commas that set a hesitation off go
     * with it, while a label never brought any. The sentence's own mark stays, and so does a line break.
     */
    private fun closeGap(out: StringBuilder, text: String, end: Int, isSound: Boolean): Int {
        var next = end
        if (startsSentence(out, out.length)) {
            next = pastOwnMark(text, end)
        } else if (next < text.length) {
            val last = out.lastInk()
            val setOff = out[last] in COMMAS
            val pastDots = text.indexFrom(next) { it !in ".…" }
            when {
                text[next] in COMMAS -> if (isSound || setOff) next++
                // "Ich äh... komme" trails off at the sound, "Ich komme, äh..." at the sentence.
                pastDots > next && text.inkFrom(pastDots)?.isLowerCase() == true -> next = pastDots
            }
            val endsHere = next < text.length && text[next] in ENDS
            // "Um 5, äh, 6 Uhr" keeps one comma, or the two numbers read as one.
            val numbers = out.getOrNull(last - 1)?.isDigit() == true && text.inkFrom(next)?.isDigit() == true
            if (setOff && (endsHere || next > end && isSound && !numbers)) out.setLength(last)
        }
        val left = out.lastInk() + 1
        val right = text.indexFrom(next) { !it.isWhitespace() }
        val apart = left < out.length || right > next
        val breaks = maxOf(out.substring(left).count { it == '\n' }, text.substring(next, right).count { it == '\n' })
        out.setLength(left)
        when {
            left == 0 || right == text.length || opensQuote(out) || text[right] in COMMAS || text[right] in ENDS -> Unit
            breaks > 0 -> repeat(breaks.coerceAtMost(2)) { out.append('\n') }
            apart || isSpaced(out.last()) && isSpaced(text[right]) -> out.append(' ')
        }
        return right
    }

    /** Past the mark of a sentence of nothing but a sound: "Ähm.", "ähm ... gleich". Not the dot of ".NET". */
    private fun pastOwnMark(text: String, end: Int): Int {
        val mark = text.indexFrom(end) { it != ' ' && it != '\t' }
        val past = text.indexFrom(mark) { it !in COMMAS && it !in ".…。" }
        val isMark = past > mark && (past == text.length || text[past].isWhitespace() || text[past - 1] != '.')
        return if (isMark || past == text.length) past else end
    }

    private fun isSpaced(c: Char): Boolean = c !in "、，。！？" && !isWrittenWithoutSpaces(c)

    /** Where the last character that is not whitespace stands, -1 when there is none. */
    private fun CharSequence.lastInk(): Int = indexOfLast { !it.isWhitespace() }

    /** The first character from [start] on that is not whitespace. */
    private fun String.inkFrom(start: Int): Char? = getOrNull(indexFrom(start) { !it.isWhitespace() })

    /** The first place from [start] on that [matches], or the end. */
    private inline fun String.indexFrom(start: Int, matches: (Char) -> Boolean): Int {
        var i = start
        while (i < length && !matches(this[i])) i++
        return i
    }

    /** Whether a sentence or a line starts at [end] of [text], an opening quote aside. */
    private fun startsSentence(text: CharSequence, end: Int): Boolean {
        var i = end - 1
        if (i >= 0 && text[i] in OPENING) i--
        while (i >= 0 && text[i].isWhitespace()) if (text[i--] == '\n') return true
        while (i >= 0 && text[i] in CLOSING) i--
        return i < 0 || text[i] in ".!?…。！？"
    }

    private fun opensQuote(out: CharSequence): Boolean =
        out.isNotEmpty() && out.last() in OPENING && (out.length == 1 || out[out.length - 2].isWhitespace())

    private fun isLabel(match: Matcher, out: CharSequence, text: String, from: Int): Boolean {
        val label = match.group()
        if (label.first() in NOTES) return true
        val words = plain(label.substring(1, label.length - 1)).split(' ').filter { it.isNotEmpty() }
        val isMusic = words.any { it in MUSIC } && words.all { it in MUSIC || it in KINDS_OF_MUSIC }
        if (!isMusic && words.joinToString(" ") !in SOUNDS) return false
        if (label.first() in "[【") return true
        val after = text.getOrNull(text.indexFrom(match.end()) { it != ' ' && it !in ".," })
        // By what is left of the text in front of it: in "(laughter) (applause)" the first one is gone already.
        val opens = if (out.isEmpty()) startsSentence(text, from) else startsSentence(out, out.length)
        return opens && after?.isLowerCase() != true
    }

    private fun isHesitation(match: Matcher, text: String, languages: Languages): Boolean {
        val word = match.group()
        if (word.length > 1 && word.all { !it.isLetter() || it.isUpperCase() }) return false
        val start = match.start()
        val end = match.end()
        val next = text.getOrNull(end) ?: ' '
        val opens = startsSentence(text, start)
        if (opens && next in "!?") return false
        // „ähm“ in quotes is being talked about.
        val quoted = (text.getOrNull(start - 1) ?: ' ') in OPENING
        if (quoted && (text.getOrNull(if (next in ",.") end + 1 else end) ?: ' ') in CLOSING) return false
        var i = start - 1
        while (i >= 0 && text[i].isWhitespace()) i--
        val before = text.getOrNull(i) ?: ' '
        val marked = next in COMMAS || next in ".…"
        val lower = word.lowercase(Locale.ROOT)
        return when {
            word.first().isUpperCase() && !opens && !quoted -> false // "Guten Tag, Herr Ehm."
            lower.startsWith("um") -> languages.english &&
                (marked || !languages.detected && !(word.first().isUpperCase() && nameFollows(text, end)))
            lower == "э" || lower == "эм" -> languages.russian && marked && (opens || before in COMMAS)
            // "э-э" and "эээ" are no word anywhere.
            lower.first() == 'э' -> languages.russian || '-' in lower || lower.startsWith("эээ")
            lower.startsWith("h") -> !before.isDigit() // "800 hm" are metres of height
            else -> true
        }
    }

    /** "Umm Kulthum": a word with a capital that is not "I". */
    private fun nameFollows(text: String, end: Int): Boolean {
        val first = text.indexFrom(end) { !it.isWhitespace() }
        if (first == end || text.getOrNull(first)?.isUpperCase() != true) return false
        return text[first] != 'I' || text.getOrNull(first + 1)?.isLetter() == true
    }

    /** Which languages' hesitations may go from [text]: of the [chosen] language, or the one it is seen to be in. */
    private class Languages(text: String, chosen: String?) {
        val detected = chosen == null
        val english = chosen?.startsWith("en") ?: (hasTwo(ENGLISH, text) && !UM_IS_A_WORD.containsMatchIn(text))
        val russian = chosen?.let { it in EAST_SLAVIC }
            ?: (RUSSIAN.containsMatchIn(text) && text.none { it in "өүӨҮ" })

        /** One word can be a quote, or the same in another language. */
        private fun hasTwo(words: Regex, text: String): Boolean {
            val match = words.toPattern().matcher(text)
            var first: String? = null
            while (match.find()) {
                val word = match.group().lowercase(Locale.ROOT)
                if (first != null && first != word) return true
                first = word
            }
            return false
        }
    }

    /** Lower case without accents, so that "Música" and "müziği" need one spelling each. */
    private fun plain(text: String): String =
        Normalizer.normalize(text.lowercase(Locale.ROOT).replace('_', ' '), Normalizer.Form.NFKD)
            .replace(ACCENTS, "").trim().replace(SPACES, " ")

    private const val NOTES = "♩♪♫♬"
    private const val COMMAS = ",、，،"
    private const val ENDS = ".!?…;:。！？؟؛"
    private const val OPENING = "\"„“«‚‘(["
    private const val CLOSING = "\"“”»’)]"

    private val ACCENTS = Regex("\\p{Mn}+")
    private val SPACES = Regex("\\s+")
    private val LONE_REPLY = Regex("h+m+[.…]*", RegexOption.IGNORE_CASE)

    /** Brackets around letters and spaces; "[0]" and "(Seite 4)" are no candidates. */
    private val LABEL: Pattern = Pattern.compile(
        "[$NOTES]+|\\[[\\p{L}\\p{M}_ ]{1,40}\\]|【[\\p{L}\\p{M} ]{1,40}】|" +
            "\\([\\p{L}\\p{M}_ ]{1,40}\\)|(?<!\\*)\\*[\\p{L}\\p{M}_ ]{1,40}\\*(?!\\*)",
    )

    private val HESITATION: Pattern = Pattern.compile(
        "(?<![\\p{L}\\p{M}\\p{N}'’\\-_@/.])" +
            "(?:[äö]+h+m*|e+u+h+|u+h+m*|e+h+m+|h+m+|u+m+|э+(?:-э+){1,9}(?:-?м+)?|э{2,}м*|эм+|э)" +
            "(?![\\p{L}\\p{M}\\p{N}'’\\-_@/]|\\.\\p{L})",
        Pattern.CASE_INSENSITIVE or Pattern.UNICODE_CASE,
    )

    private val EAST_SLAVIC = setOf("ru", "uk", "be")

    private val ENGLISH = anyOf(
        "the", "and", "you", "that", "this", "with", "what", "have", "we", "I", "it", "is", "are", "was", "to", "of",
        "so", "can", "for", "not", "think", "just", "they", "be", "my", "but", "know", "don", "yes", "will", "would",
    )

    /** German, Portuguese, Croatian and Slovenian give themselves away by these; an English quote changes nothing. */
    private val UM_IS_A_WORD = anyOf(
        "ich", "und", "der", "das", "ist", "nicht", "sie", "wir", "que", "uma", "não", "com", "em", "de", "é", "dois",
        "je", "sam", "se", "na", "za", "ga", "da", "su", "ne",
    )

    private val RUSSIAN =
        anyOf("я", "и", "не", "что", "это", "мы", "ты", "вы", "он", "в", "с", "как", "так", "нет", "но")

    private fun anyOf(vararg words: String): Regex {
        val either = words.joinToString("|") { "[${it[0].uppercaseChar()}${it[0]}]${it.drop(1)}" }
        return Regex("(?<!\\p{L})(?:$either)(?!\\p{L})")
    }

    private fun listed(vararg lines: String): Set<String> = lines.flatMap { it.split(", ") }.mapTo(HashSet(), ::plain)

    /** The word for music, as it stands alone in a label. */
    private val MUSIC = listed(
        "music, Musik, Hintergrundmusik, musique, música, musica, muziek, achtergrondmuziek, muzyka, hudba",
        "zene, glazba, glasba, muzika, mūzika, muzică, müzik, müziği, musiikki, musiikkia, muusika, musikk, музыка",
        "музика, μουσική, موسيقى, موسیقی, מוזיקה, 音楽, 音乐, 音樂, 음악",
    )

    /** What may stand beside it: "upbeat music", "sanfte Musik", "music playing in the background". */
    private val KINDS_OF_MUSIC = listed(
        "playing, plays, continues, starts, stops, ends, fades, in, the, background, upbeat, soft, gentle, dramatic",
        "tense, suspenseful, sad, happy, slow, loud, quiet, eerie, uplifting, light, calm, cheerful, ominous, epic",
        "rock, classical, piano, guitar, orchestral, instrumental, electronic, jazz, intro, outro, theme, spielt, sanfte",
        "leise, ruhige, dramatische, fröhliche, traurige, spannende, klassische, im, hintergrund, de, fond, douce",
        "dramatique, entraînante, fondo, suave, dramática, alegre, di, sottofondo, dolce, drammatica, allegra, gerilim",
        "hareketli, spokojna, dramatyczna, w, tle, играет, спокойная, тихая, драматическая, весёлая, фоновая, на, фоне",
    )

    /** The other sounds, as the models name them. */
    private val SOUNDS = listed(
        "applause, laughter, laughs, laughing, chuckles, chuckling, sighs, sighing, coughs, coughing, clears throat",
        "clearing throat, throat clearing, sniffs, sneezes, breathing, inhales, exhales, silence, noise",
        "background noise, blank audio, no audio, no speech",
        "applaus, beifall, gelächter, lachen, lacht, räuspern, räuspert sich, husten, hustet, seufzen, seufzt",
        "atmen, atmet, stille, geräusch, geräusche, hintergrundgeräusche, rauschen, niesen, niest",
        "applaudissements, rires, rire, toux, soupir, soupire, bruit, bruit de fond, raclement de gorge",
        "aplausos, risas, risa, tos, suspiro, suspira, silencio, ruido, ruido de fondo, carraspeo",
        "risos, risada, tosse, silêncio, ruído, applausi, risate, risata, sospiro, silenzio, rumore, rumore di fondo",
        "gelach, gehoest, zucht, stilte, oklaski, śmiech, kaszel, westchnienie, cisza, szum",
        "potlesk, smích, kašel, ticho, taps, nevetés, köhögés, csend, alkış, kahkaha, gülme, öksürük, sessizlik",
        "аплодисменты, смех, смеётся, кашель, кашляет, вздох, вздыхает, тишина, шум, оплески, сміх, зітхання, тиша",
        "拍手, 笑い, 笑, 咳, 掌声, 掌聲, 笑声, 笑聲, 박수, 웃음",
    )
}
