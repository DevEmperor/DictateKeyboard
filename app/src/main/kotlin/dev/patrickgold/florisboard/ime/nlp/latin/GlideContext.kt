/*
 * Licensed under the Apache License, Version 2.0 (the "License").
 * You may obtain a copy of the License at https://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.ime.nlp.latin

import kotlin.math.ln1p

/** Small, additive natural-log bonuses for a shortlist of geometrically plausible words. */
internal object GlideContext {
    // A common pair alone gets at most 0.22. A matching two-word history is more specific.
    // Combined odds multiplier stays below 2, even for the most frequent phrase in a corpus.
    private const val PAIR_CAP = 0.22
    private const val TRIPLE_CAP = 0.43
    const val MAX_BONUS = PAIR_CAP + TRIPLE_CAP

    fun bonuses(
        lang: String,
        before: String,
        words: List<String>,
        bigrams: NgramIndex,
        trigrams: NgramIndex,
    ): Map<String, Double> {
        if (bigrams.isEmpty && trigrams.isEmpty) return emptyMap()
        // A previous glide can still be marked composing while awaiting its phantom space.
        // The caller checked the boundary, so include that word. Stop at punctuation and newlines.
        val settled = before.trimEnd(' ', '\t')
        val last = settled.takeLastWhile(::wordChar)
        if (last.isEmpty()) return emptyMap()
        val previous = DictFold.foldKey(lang, last)
        val prefix = settled.dropLast(last.length).trimEnd(' ', '\t').takeLastWhile(::wordChar)
        val pair = if (prefix.isEmpty() || trigrams.isEmpty) null else "${DictFold.foldKey(lang, prefix)} $previous"
        return buildMap {
            for (word in words) {
                val key = DictFold.foldKey(lang, word)
                val bi = bigrams.countOf("$previous $key")
                val tri = if (pair == null) 0L else trigrams.countOf("$pair $key")
                // Caps start near the 99.9th percentile of the shipped English tables
                // (~4,200 pairs and ~1,360 triples by count), preserving differences below it.
                val bonus = (0.026 * ln1p(bi.coerceAtLeast(0L).toDouble())).coerceAtMost(PAIR_CAP) +
                    (0.06 * ln1p(tri.coerceAtLeast(0L).toDouble())).coerceAtMost(TRIPLE_CAP)
                if (bonus > 0.0) put(word, bonus)
            }
        }
    }

    private fun wordChar(ch: Char) = DictFold.isWordChar(ch) || ch == '\''
}
