/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.dictate

import java.text.Collator
import java.util.Locale

/**
 * A dictation language the user can transcribe in. [code] is the language hint sent to the speech
 * provider (ISO-639-1, or a BCP-47 tag for regional variants such as `zh-CN`); the special value
 * [DictateLanguages.DETECT] means "let the model auto-detect" and is never sent to the API.
 */
data class DictateLanguage(val code: String, val englishName: String) {
    /** Short uppercase badge for the smartbar chip, e.g. `DE`, `EN`, `ZH`, `YUE`. */
    val shortCode: String
        get() = code.substringBefore('-').uppercase(Locale.ROOT)

    /**
     * Human-readable name, localized to [locale] (the device language unless a caller asks for another)
     * when possible and falling back to the bundled English name. [DictateLanguages.DETECT] is
     * special-cased by callers (globe icon), so this returns its English label.
     */
    fun displayName(locale: Locale = Locale.getDefault()): String {
        if (code == DictateLanguages.DETECT) return englishName
        val localized = Locale.forLanguageTag(code).getDisplayName(locale)
        // A code Android has no name for comes back as the code itself, which would put "Jw" or "Haw" in
        // the picker. Anything that short is the tag, not a language.
        val usable = localized.takeIf { it.isNotBlank() && !it.equals(code, ignoreCase = true) }
        return (usable ?: englishName).replaceFirstChar { it.uppercase(locale) }
    }
}

/**
 * Catalog of the dictation languages ported 1:1 from the legacy Dictate app's
 * `dictate_input_languages` arrays. Users pick a subset in settings (stored comma-separated in
 * `prefs.dictate.inputLanguages`) and cycle through it on the recording bar.
 */
object DictateLanguages {
    const val DETECT = "detect"

    val all: List<DictateLanguage> = listOf(
        // Stays first: `of` and `parseSelection` fall back to `all.first()` meaning "let the model decide".
        DictateLanguage(DETECT, "Detect automatically"),
        DictateLanguage("af", "Afrikaans"),
        DictateLanguage("sq", "Albanian"),
        DictateLanguage("am", "Amharic"),
        DictateLanguage("ar", "Arabic"),
        DictateLanguage("hy", "Armenian"),
        DictateLanguage("as", "Assamese"),
        DictateLanguage("az", "Azerbaijani"),
        DictateLanguage("ba", "Bashkir"),
        DictateLanguage("eu", "Basque"),
        DictateLanguage("be", "Belarusian"),
        DictateLanguage("bn", "Bengali"),
        DictateLanguage("bs", "Bosnian"),
        DictateLanguage("br", "Breton"),
        DictateLanguage("bg", "Bulgarian"),
        DictateLanguage("my", "Burmese"),
        DictateLanguage("yue-CN", "Cantonese (CN)"),
        DictateLanguage("yue-HK", "Cantonese (HK)"),
        DictateLanguage("ca", "Catalan"),
        DictateLanguage("hr", "Croatian"),
        DictateLanguage("cs", "Czech"),
        DictateLanguage("da", "Danish"),
        DictateLanguage("nl", "Dutch"),
        DictateLanguage("en", "English"),
        DictateLanguage("et", "Estonian"),
        DictateLanguage("fo", "Faroese"),
        DictateLanguage("fi", "Finnish"),
        DictateLanguage("fr", "French"),
        DictateLanguage("gl", "Galician"),
        DictateLanguage("ka", "Georgian"),
        DictateLanguage("de", "German"),
        DictateLanguage("el", "Greek"),
        DictateLanguage("gu", "Gujarati"),
        DictateLanguage("ht", "Haitian Creole"),
        DictateLanguage("ha", "Hausa"),
        DictateLanguage("haw", "Hawaiian"),
        DictateLanguage("he", "Hebrew"),
        DictateLanguage("hi", "Hindi"),
        DictateLanguage("hu", "Hungarian"),
        DictateLanguage("is", "Icelandic"),
        DictateLanguage("id", "Indonesian"),
        DictateLanguage("it", "Italian"),
        DictateLanguage("ja", "Japanese"),
        DictateLanguage("jw", "Javanese"),
        DictateLanguage("kab", "Kabyle"),
        DictateLanguage("kn", "Kannada"),
        DictateLanguage("ks", "Kashmiri"),
        DictateLanguage("kk", "Kazakh"),
        DictateLanguage("km", "Khmer"),
        DictateLanguage("ko", "Korean"),
        DictateLanguage("ku", "Kurdish (Kurmanji)"),
        DictateLanguage("ckb", "Kurdish (Sorani)"),
        DictateLanguage("ky", "Kyrgyz"),
        DictateLanguage("lo", "Lao"),
        DictateLanguage("la", "Latin"),
        DictateLanguage("lv", "Latvian"),
        DictateLanguage("ln", "Lingala"),
        DictateLanguage("lt", "Lithuanian"),
        DictateLanguage("lb", "Luxembourgish"),
        DictateLanguage("mk", "Macedonian"),
        DictateLanguage("mg", "Malagasy"),
        DictateLanguage("ms", "Malay"),
        DictateLanguage("ml", "Malayalam"),
        DictateLanguage("mt", "Maltese"),
        DictateLanguage("zh-CN", "Mandarin (CN)"),
        DictateLanguage("zh-TW", "Mandarin (TW)"),
        DictateLanguage("mi", "Maori"),
        DictateLanguage("mr", "Marathi"),
        DictateLanguage("mn", "Mongolian"),
        DictateLanguage("ne", "Nepali"),
        DictateLanguage("no", "Norwegian"),
        DictateLanguage("nn", "Nynorsk"),
        DictateLanguage("oc", "Occitan"),
        DictateLanguage("or", "Odia"),
        DictateLanguage("ps", "Pashto"),
        DictateLanguage("fa", "Persian"),
        DictateLanguage("pl", "Polish"),
        DictateLanguage("pt", "Portuguese"),
        DictateLanguage("pa", "Punjabi"),
        DictateLanguage("ro", "Romanian"),
        DictateLanguage("ru", "Russian"),
        DictateLanguage("sa", "Sanskrit"),
        DictateLanguage("sr", "Serbian"),
        DictateLanguage("sn", "Shona"),
        DictateLanguage("sd", "Sindhi"),
        DictateLanguage("si", "Sinhala"),
        DictateLanguage("sk", "Slovak"),
        DictateLanguage("sl", "Slovenian"),
        DictateLanguage("so", "Somali"),
        DictateLanguage("es", "Spanish"),
        DictateLanguage("su", "Sundanese"),
        DictateLanguage("sw", "Swahili"),
        DictateLanguage("sv", "Swedish"),
        DictateLanguage("tl", "Tagalog"),
        DictateLanguage("tg", "Tajik"),
        DictateLanguage("ta", "Tamil"),
        DictateLanguage("tt", "Tatar"),
        DictateLanguage("te", "Telugu"),
        DictateLanguage("th", "Thai"),
        DictateLanguage("bo", "Tibetan"),
        DictateLanguage("tr", "Turkish"),
        DictateLanguage("tk", "Turkmen"),
        DictateLanguage("uk", "Ukrainian"),
        DictateLanguage("ur", "Urdu"),
        DictateLanguage("ug", "Uyghur"),
        DictateLanguage("uz", "Uzbek"),
        DictateLanguage("vi", "Vietnamese"),
        DictateLanguage("cy", "Welsh"),
        DictateLanguage("yi", "Yiddish"),
        DictateLanguage("yo", "Yoruba"),
    )

    private val byCode: Map<String, DictateLanguage> = all.associateBy { it.code }

    /** Resolves a code to its [DictateLanguage], falling back to "detect" for unknown codes. */
    fun of(code: String): DictateLanguage = byCode[code] ?: all.first()

    /**
     * [languages] in the order someone reading [locale] looks for them: by the name the list shows, not by
     * the English one this catalog is kept in. Sorted by the English name, a German list files "Deutsch"
     * between Georgisch and Griechisch, and a Hindi one is in no recognisable order at all. [DETECT] stays
     * on top, since it is not a language but leaving the choice to the model.
     *
     * For showing a list only. A stored selection keeps catalog order, which is the order the recording
     * bar cycles through, so it does not change with the language the phone happens to be set to.
     */
    fun sortedForDisplay(languages: List<DictateLanguage>, locale: Locale = Locale.getDefault()): List<DictateLanguage> {
        val (detect, rest) = languages.partition { it.code == DETECT }
        return detect + sortedByName(rest.map { it to it.displayName(locale) }, locale).map { it.first }
    }

    /** Anything with a name, in the order of the alphabet of [locale]. */
    fun <T> sortedByName(named: List<Pair<T, String>>, locale: Locale = Locale.getDefault()): List<Pair<T, String>> {
        val collator = Collator.getInstance(locale)
        return named.sortedWith { a, b -> collator.compare(a.second, b.second) }
    }

    /**
     * Finds the dictation language matching a device [locale] (e.g. the system language), or `null`
     * when none of the supported languages correspond to it. Language and region are tried first so
     * regional variants such as `zh-CN` / `zh-TW` resolve correctly, then the base language is used
     * as a fallback. [DETECT] is never returned.
     *
     * The script in between is skipped: a phone in Taiwan says `zh-Hant-TW`, and used to be given Mandarin
     * (CN). The language comes from the tag for the reason named at [forKeyboard]: asked for its language, a
     * phone in Indonesian or Hebrew answered with a code that is not in this catalog, and was given none.
     */
    fun matchDevice(locale: Locale): DictateLanguage? {
        val base = locale.toLanguageTag().lowercase(Locale.ROOT).substringBefore('-')
            .let { ANDROID_ALIASES[it] ?: it }
        if (base == "und") return null
        val regional = "$base-${locale.country}"
        return all.firstOrNull { it.code.equals(regional, ignoreCase = true) }
            ?: all.firstOrNull { it.code != DETECT && it.code.substringBefore('-') == base }
    }

    /**
     * Android's codes that this catalog spells differently: Norwegian is Bokmål (`nb`) where the catalog
     * says `no`, Filipino (`fil`) is its Tagalog, and the catalog keeps Whisper's `jw` for Javanese rather
     * than ISO's `jv`.
     */
    private val ANDROID_ALIASES = mapOf("nb" to "no", "fil" to "tl", "jv" to "jw")

    /**
     * The dictation language to switch to now that the keyboard's language is [locale] (issue #431), or
     * `null` to leave the active one where it is.
     *
     * Only ever one of the user's own languages ([selectionRaw]). The active language always is one of
     * them — the settings and the recording bar both hold to that — and a keyboard language outside the
     * list says nothing about what is being spoken: a German layout kept for umlauts, say. Picking from
     * the list also means turning this on never edits the list itself, which is the half of #347 that
     * would have tied two lists the user curates to each other.
     *
     * The full tag wins first, so `zh-TW` finds Mandarin (TW) even with (CN) selected too; then the bare
     * language, so an `en-GB` keyboard finds English and a Hindi transliteration layout finds Hindi.
     * [DETECT] is never the answer: no keyboard language means "work it out".
     */
    fun forKeyboard(locale: Locale, selectionRaw: String): DictateLanguage? {
        val selected = parseSelection(selectionRaw).filter { it.code != DETECT }
        // toLanguageTag, not language: Android's Locale still answers "iw" and "in" for Hebrew and
        // Indonesian there, where the tag has the modern codes this catalog uses.
        val tag = locale.toLanguageTag().lowercase(Locale.ROOT)
        selected.firstOrNull { it.code.lowercase(Locale.ROOT) == tag }?.let { return it }
        val base = tag.substringBefore('-').let { ANDROID_ALIASES[it] ?: it }
        if (base.isEmpty() || base == "und") return null
        return selected.firstOrNull { it.code.substringBefore('-').lowercase(Locale.ROOT) == base }
    }

    /**
     * The language a shared file starts out in (issue #461): the one last picked on the share screen
     * ([importCode]), or the active dictation language ([activeCode]) while none has been picked there.
     * A code this catalog no longer knows becomes [DETECT], as everywhere [of] is asked.
     */
    fun forImport(importCode: String, activeCode: String): String = of(importCode.ifBlank { activeCode }).code

    /**
     * The user's own name for a bare language [code], for a place that names a *model's* coverage
     * rather than a dictation pick — "Deutsch", "Chinesisch", "Hawaiianisch".
     *
     * Deliberately not `of(code).displayName()`. [of] answers with "Detect automatically" for anything
     * it does not know, and a model's language list carries bare codes (`zh`, `yue`) where this catalog
     * carries regional tags (`zh-CN`, `yue-HK`), so half of them would come back as the globe. It also
     * asks Android for the *language* name rather than the locale's, so `zh` reads "Chinese" instead of
     * "Chinese (China)" — a model speaks a language, not a region.
     */
    fun displayNameOf(code: String): String {
        val localized = Locale.forLanguageTag(code).getDisplayLanguage(Locale.getDefault())
        // Android hands back the tag itself for a code it has no name for, which would put "Jw" or "Haw"
        // in front of the user. The bundled English names cover several of those.
        localized.takeIf { it.isNotBlank() && !it.equals(code, ignoreCase = true) }?.let { name ->
            return name.replaceFirstChar { it.uppercase(Locale.getDefault()) }
        }
        val bundled = byCode[code]?.englishName
            ?: all.firstOrNull { it.code != DETECT && it.code.substringBefore('-') == code }?.englishName
        return bundled ?: code.uppercase(Locale.ROOT)
    }

    /**
     * English language name for [code] (e.g. `"German"`), used as the auto-formatting *language hint*.
     * Returns `null` for [DETECT], blank, or unknown codes so the caller can substitute "unknown" – a
     * readable name guides the model far better than the bare ISO code.
     */
    fun englishNameFor(code: String?): String? {
        if (code.isNullOrEmpty() || code == DETECT) return null
        return byCode[code]?.englishName
    }

    /** Parses the comma-separated [prefs.dictate.inputLanguages] value into a sanitized subset. */
    fun parseSelection(raw: String): List<DictateLanguage> {
        val parsed = raw.split(',')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .mapNotNull { byCode[it] }
            .distinct()
        return parsed.ifEmpty { listOf(all.first()) }
    }

    /** Serializes a subset back into the comma-separated pref format. */
    fun serializeSelection(languages: List<DictateLanguage>): String =
        languages.joinToString(",") { it.code }

    /**
     * How many languages are still an *expectation* a model can work with (#99). Six covers anyone who
     * really switches languages mid-dictation; a longer list is a wish list, and free detection serves
     * that better than a wall of hints.
     */
    private const val MAX_EXPECTED = 6

    /**
     * The codes to give a provider whose language field takes a *list* — OpenAI's gpt-transcribe
     * generation, Soniox, Gemini — given the active language [activeCode] and the raw selection
     * [selectionRaw]. Only auto-detect spends the selection: on those providers "detect automatically"
     * then means "detect among the languages I dictate in", instead of against every language there is
     * (issue #99). A picked language is a decision and never widened, and one language on its own is
     * already covered by the ordinary single-language hint, so both return empty.
     */
    fun expectedLanguages(activeCode: String, selectionRaw: String): List<String> {
        if (activeCode != DETECT) return emptyList()
        val selected = parseSelection(selectionRaw)
            .map { it.code }
            .filter { it != DETECT }
            // Regions are dropped here, and only here. A pinned language still goes out exactly as the
            // user picked it, but a *set* is assembled by us, and four of the catalog's codes carry a
            // region (`zh-CN`, `zh-TW`, `yue-CN`, `yue-HK`) that the plain ISO-639-1 field may not know.
            // A rejected code fails the whole request, so what used to be free detection would become a
            // failed dictation — too high a price for a distinction no language *hint* can act on.
            .map { it.substringBefore('-') }
            .distinct()
        return if (selected.size in 2..MAX_EXPECTED) selected else emptyList()
    }
}
