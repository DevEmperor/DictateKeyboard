/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.app.settings.dictate

import android.text.BidiFormatter
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import dev.patrickgold.florisboard.R
import dev.patrickgold.florisboard.dictate.DictateLanguages
import dev.patrickgold.florisboard.dictate.provider.LocalModelChoice
import dev.patrickgold.florisboard.dictate.provider.LocalModelLanguages
import dev.patrickgold.florisboard.dictate.provider.LocalModelSpec
import org.florisboard.lib.compose.pluralsRes
import org.florisboard.lib.compose.stringRes
import java.text.NumberFormat
import kotlin.math.roundToInt

/**
 * The line under a model's name, assembled from what the catalog knows instead of written out once per
 * model.
 *
 * Every entry used to carry a hand-written English sentence — "25 European languages · ~670 MB" — which
 * no locale ever translated, so the whole picker was English on a Japanese phone. Built from
 * [LocalModelSpec.languages] the language names come from the system in the reader's own language, the
 * size comes from the bytes that are actually downloaded, and adding a model costs no new string in any
 * of the twenty translated locales.
 */

/**
 * Up to this many languages are named one by one; past it the line says how many there are instead.
 *
 * Five rather than three: Canary speaks four and SenseVoice five, and both of those read perfectly as a
 * list today. Twenty-five and ninety-nine were never going to be spelled out.
 */
private const val NAMED_LANGUAGE_LIMIT = 5

/** "German", "English, German, French, Spanish", "99 languages". */
@Composable
fun modelLanguagesLabel(spec: LocalModelSpec): String =
    if (spec.languages.size <= NAMED_LANGUAGE_LIMIT) {
        spec.languages.joinToString(", ") { DictateLanguages.displayNameOf(it) }
    } else {
        pluralsRes(R.plurals.dictate__local_model_languages, spec.languages.size, "count" to spec.languages.size)
    }

/**
 * "137 MB" — whole megabytes of a million bytes each, the way a mobile plan is written, matching
 * `LanguageDataDownload.formatMegabytes` and its reasoning. Whole rather than one decimal because these
 * run from 20 to 780 MB and the tenth of a megabyte is noise at that scale.
 *
 * Wrapped for Arabic, where it is the one Latin part of its line: without that it read "MB 137", and a number
 * behind it ("137 MB · 25 languages") moved in between.
 */
fun modelSizeLabel(bytes: Long): String =
    BidiFormatter.getInstance().unicodeWrap("${(bytes / 1_000_000.0).roundToInt()} MB")

/** What a model weighs, knows and can do: "38 MB · French, German · Live text". A dot never begins a line. */
@Composable
internal fun modelFacts(spec: LocalModelSpec): String = listOfNotNull(
    modelSizeLabel(spec.totalBytes),
    modelLanguagesLabel(spec),
    stringRes(R.string.dictate__local_model_live).replace(' ', NO_BREAK).takeIf { spec.isStreaming },
).joinToString("$NO_BREAK· ")

private const val NO_BREAK = '\u00A0'

/** What a model costs to install, as the picker shows it before it is installed. */
@Composable
fun modelLanguagesAndSize(spec: LocalModelSpec): String =
    "${modelLanguagesLabel(spec)}$NO_BREAK· ${modelSizeLabel(spec.totalBytes)}"

/** "5 %", written the way the reader's language does; with [digits] decimals. */
fun percentLabel(percent: Double, digits: Int = 0): String = NumberFormat.getPercentInstance().apply {
    minimumFractionDigits = digits
    maximumFractionDigits = digits
}.format(percent / 100)

/** "About 5 of 100 words wrong": an error rate for somebody who has never heard of one. */
@Composable
fun errorRateSentence(percent: Double?, language: String): String {
    if (percent == null) return stringRes(R.string.dictate__local_model_error_unknown)
    val inCharacters = LocalModelLanguages.base(language) in LocalModelLanguages.COUNTED_IN_CHARACTERS
    return stringRes(
        if (inCharacters) R.string.dictate__local_model_error_characters else R.string.dictate__local_model_error_words,
        "n" to percent.roundToInt().coerceAtLeast(1),
    )
}

/** From here on a text takes some correcting. */
private const val FAIR_PERCENT = 10

/**
 * The colour an error rate is written in: the accent for a good one, and red for one that takes a lot of correcting.
 * It goes by the figure as it is shown, or one "10 %" would look better than the other.
 */
@Composable
fun errorRateColor(percent: Double?): Color {
    val scheme = MaterialTheme.colorScheme
    return when {
        percent == null -> scheme.onSurfaceVariant
        percent.roundToInt() < FAIR_PERCENT -> scheme.primary
        percent.roundToInt() < LocalModelChoice.WEAK_PERCENT -> scheme.onSurface
        else -> scheme.error
    }
}
