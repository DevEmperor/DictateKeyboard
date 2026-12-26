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

package dev.patrickgold.florisboard.ime.nlp.latin

/**
 * Whether [typed] is written in capitals throughout, as caps lock writes it. One capital alone says nothing:
 * `À` and `I` start a sentence as often as they open a word in capitals.
 */
internal fun isAllCaps(typed: String): Boolean =
    typed.count { it.isUpperCase() } >= 2 && typed.none { it.isLowerCase() }

/**
 * [dictWord] in the casing [typed] was written in: capitals throughout for a word in capitals, a capital
 * first letter for one that starts with it, and as the dictionary has it otherwise.
 *
 * Only the first letter used to be looked at, so with caps lock on every fix came back as `Merci`. That was
 * worst where the fold makes a word its own candidate (French, Polish, Afrikaans): there `MERCI` was not
 * recognised as the dictionary's `merci`, counted as a spelling to restore, and Space wrote `Merci` over it.
 *
 * [upper] is the language's own uppercase, because Turkish and Greek have theirs.
 */
internal fun casedLikeTyped(typed: String, dictWord: String, upper: (String) -> String = String::uppercase): String =
    when {
        isAllCaps(typed) -> upper(dictWord)
        typed.firstOrNull()?.isUpperCase() == true && dictWord.firstOrNull()?.isLowerCase() == true ->
            dictWord.replaceFirstChar { it.uppercaseChar() }
        else -> dictWord
    }
