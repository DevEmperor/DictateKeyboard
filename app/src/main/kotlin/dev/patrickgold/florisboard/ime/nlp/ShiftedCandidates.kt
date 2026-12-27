/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package dev.patrickgold.florisboard.ime.nlp

import dev.patrickgold.florisboard.ime.input.InputShiftState
import dev.patrickgold.florisboard.ime.nlp.latin.WordRun
import dev.patrickgold.florisboard.lib.FlorisLocale
import dev.patrickgold.florisboard.lib.titlecase
import dev.patrickgold.florisboard.lib.uppercase

/**
 * [word] the way the Shift key asks for it: capitals throughout under caps lock, a capital first letter
 * under a single Shift, untouched without one. Nothing is ever made small.
 */
internal fun casedByShift(word: String, shift: InputShiftState, locale: FlorisLocale): String = when (shift) {
    InputShiftState.UNSHIFTED -> word
    InputShiftState.SHIFTED_MANUAL, InputShiftState.SHIFTED_AUTOMATIC -> word.titlecase(locale)
    InputShiftState.CAPS_LOCK -> word.uppercase(locale)
}

/**
 * These candidates as the strip shows them while [shift] is on, and as a tap on them writes them.
 *
 * The provider only knows how the word was typed, so Shift pressed in the middle of a word, or before a
 * suggested next word, used to change the keys and leave the suggestions as they were.
 *
 * Only words follow Shift; an emoji, a clip or the answer to a sum has no case to change, and an address
 * reads the same whatever the key says. [WordSuggestionCandidate.spelling] keeps the provider's own
 * spelling, which is what the vocabulary learns.
 *
 * A word whose case changed here loses its auto-commit mark: Space goes on correcting the spelling in the
 * case the word was typed in. It has to, because Shift for the next word often lands before the finger has
 * left Space, and `udn` in front of a German noun must not become `Und`.
 */
internal fun List<SuggestionCandidate>.casedByShift(
    shift: InputShiftState,
    locale: FlorisLocale,
): List<SuggestionCandidate> {
    if (shift == InputShiftState.UNSHIFTED) return this
    var changed = false
    val cased = map { candidate ->
        if (candidate !is WordSuggestionCandidate) return@map candidate
        val text = candidate.text.toString()
        val shown = if (WordRun.isAddressLike(text)) text else casedByShift(text, shift, locale)
        if (shown == text) return@map candidate
        changed = true
        candidate.copy(text = shown, isEligibleForAutoCommit = false)
    }
    if (!changed) return this
    // `haus` and `Haus` stand side by side until Shift makes them the same word. The one that kept its
    // auto-commit mark stays, so the strip still says what Space will write.
    val shown = ArrayList<SuggestionCandidate>(cased.size)
    for (candidate in cased) {
        val twin = if (candidate is WordSuggestionCandidate) {
            shown.indexOfFirst { it is WordSuggestionCandidate && it.text.toString() == candidate.text.toString() }
        } else {
            -1
        }
        when {
            twin < 0 -> shown.add(candidate)
            candidate.isEligibleForAutoCommit -> shown[twin] = candidate
        }
    }
    return shown
}
