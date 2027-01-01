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

/** The fixed names a model's files are stored under, so that the runtime does not depend on the variant. */
object LocalModelFiles {
    const val ENCODER = "encoder.onnx"
    const val DECODER = "decoder.onnx"
    const val TOKENS = "tokens.txt"

    /** The joiner of a transducer (Parakeet, GigaAM, Kroko). */
    const val JOINER = "joiner.onnx"

    /** The only model file of a recognizer without an encoder/decoder split (SenseVoice, Dolphin). */
    const val MODEL = "model.onnx"

    /** Silero VAD for sherpa-onnx, which cuts long recordings at speech pauses. Not needed to load a model. */
    const val VAD = "vad.onnx"

    /** A TinyASR language pack. */
    const val TINY_MODEL = "model.tzf"

    /** Silero VAD in the version TinyASR was built for, which is not [VAD]'s. */
    const val TINY_VAD = "tiny-vad.onnx"

    /** Tells the spoken language, for a dictation whose language is left to the model. */
    const val TINY_LID = "tinylid.bin"
}

/**
 * One file of an on-device model. [destName] is the name it is stored under ([LocalModelFiles]). [sizeBytes] and
 * [sha256] are those of the file as it is downloaded, which is packed when [gzipped].
 */
data class LocalModelFile(
    val url: String,
    val destName: String,
    val sizeBytes: Long,
    val sha256: String,
    /** Our own copy, for when [url] does not answer or no longer serves this very file. */
    val mirror: String? = null,
    val gzipped: Boolean = false,
)

/**
 * The engine a model needs, by the [key] the catalog names it with. Each model says it, because the files on disk
 * do not: Canary has Whisper's three files and a different configuration.
 *
 * A catalog entry with a key that is not here is skipped ([OnDeviceCatalog]). That is how a catalog can name a
 * model which only a newer app version can run.
 */
enum class LocalModelKind(val key: String, val requiredFiles: List<String>) {
    /** Whisper encoder/decoder. Detects the language when none is given. */
    WHISPER("whisper", listOf(LocalModelFiles.ENCODER, LocalModelFiles.DECODER, LocalModelFiles.TOKENS)),

    /** NeMo transducer: Parakeet, FastConformer, GigaAM. Takes no language. */
    NEMO_TRANSDUCER(
        "nemo-transducer",
        listOf(LocalModelFiles.ENCODER, LocalModelFiles.DECODER, LocalModelFiles.JOINER, LocalModelFiles.TOKENS),
    ),

    /** A streaming transducer, which transcribes while the user speaks: Kroko (#233). */
    ONLINE_TRANSDUCER(
        "online-transducer",
        listOf(LocalModelFiles.ENCODER, LocalModelFiles.DECODER, LocalModelFiles.JOINER, LocalModelFiles.TOKENS),
    ),

    /** NVIDIA Canary: an attention encoder/decoder that is *told* its language instead of detecting it. */
    CANARY("canary", listOf(LocalModelFiles.ENCODER, LocalModelFiles.DECODER, LocalModelFiles.TOKENS)),

    /** SenseVoice: one non-autoregressive model file. */
    SENSE_VOICE("sense-voice", listOf(LocalModelFiles.MODEL, LocalModelFiles.TOKENS)),

    /** Dolphin's CTC branch: [SENSE_VOICE]'s shape, without a language field. */
    DOLPHIN("dolphin", listOf(LocalModelFiles.MODEL, LocalModelFiles.TOKENS)),

    /** Cohere Transcribe (#511): told its language like [CANARY], through a recognizer of its own. */
    COHERE_TRANSCRIBE("cohere", listOf(LocalModelFiles.ENCODER, LocalModelFiles.DECODER, LocalModelFiles.TOKENS)),

    /**
     * Telegram's TinyASR (#549), by its own engine instead of sherpa-onnx. Live and one-shot. Takes exactly one
     * language, which tinylid finds when the user leaves it open.
     */
    TINY_ASR("tinyasr", listOf(LocalModelFiles.TINY_MODEL, LocalModelFiles.TINY_VAD, LocalModelFiles.TINY_LID)),
}

/** Who made a model's weights and under what terms: names and an address, so none of it is ever translated. */
data class ModelCredit(val author: String, val license: String, val url: String)

/** Where error rates come from: the recordings they were counted on, and who counted. */
data class SpeechTest(
    /** "FLEURS", "Common Voice". The same recordings for every model measured on them, so those compare. */
    val name: String,
    /** Who ran it, usually whoever made the model. */
    val by: String,
    val url: String? = null,
) {
    /**
     * Whether it is the test that nearly all figures come from. Common Voice has harder voices and the Open ASR
     * Leaderboard other texts, so a figure of theirs says little next to one from here.
     */
    val isUsual: Boolean get() = name == "FLEURS"
}

/** [percent] of the words wrong, or of the characters where a language puts no spaces between words. */
data class ErrorRate(val percent: Double, val test: SpeechTest)

/**
 * An on-device model that can be downloaded (#104). [id] is the directory it is installed in and what is stored in
 * [ProviderAccount.transcriptionModel] for the on-device engine, so it never changes its meaning.
 */
data class LocalModelSpec(
    val id: String,
    val displayName: String,
    /**
     * The languages it transcribes, as bare ISO codes: `zh`, never `zh-CN`. Empty only for what is not a recognizer.
     */
    val languages: List<String> = emptyList(),
    /** Whether it writes punctuation and capitals of its own, read off the model and not its marketing. */
    val punctuates: Boolean = false,
    /**
     * The longest stretch of audio it may be handed in one decode, in seconds. Longer recordings are cut at speech
     * pauses, which costs punctuation at every seam. The default is Whisper's: sherpa-onnx drops what lies past 30 s.
     */
    val maxSegmentSeconds: Int = 28,
    val files: List<LocalModelFile>,
    val kind: LocalModelKind = LocalModelKind.WHISPER,
    /** A name that several models share (Whisper's sizes, Kroko's languages), to keep them together in a list. */
    val family: String? = null,
    val credit: ModelCredit? = null,
    /**
     * The model that replaced this one. Such a model is offered to nobody new and stays for everyone who has it: an
     * entry that vanished would leave them with hundreds of megabytes they can neither use nor delete.
     */
    val supersededBy: String? = null,
    /**
     * Whether quiet audio is raised to a normal level first ([RecognizerInput.raiseQuiet]): the whole recording
     * before the VAD cuts it, and each piece again. Measured per model, not a general cure.
     */
    val raisesQuietAudio: Boolean = false,
    /**
     * Silence appended to every piece, as a multiple of its length ([RecognizerInput.padWithSilence]), for a decoder
     * whose output the runtime budgets by the length of the audio.
     */
    val trailingSilence: Float = 0f,
    /** How often it is wrong, per language. */
    val errorRates: Map<String, ErrorRate> = emptyMap(),
) {
    /** What is downloaded to install it. */
    val totalBytes: Long get() = files.sumOf { it.sizeBytes }

    /** Whether it can write while the user is still speaking, and so drive a live dictation. */
    val isStreaming: Boolean
        get() = kind == LocalModelKind.ONLINE_TRANSDUCER || kind == LocalModelKind.TINY_ASR

    /** Whether a long recording is cut at speech pauses, which takes sherpa's [LocalModelFiles.VAD]. */
    val splitsLongAudio: Boolean
        get() = files.any { it.destName == LocalModelFiles.VAD }

    /**
     * False for a model that has to be *told* its language, Canary and Cohere Transcribe: left open, it hears
     * English. The setup makes the language it picked one of them for the active one.
     */
    val detectsLanguage: Boolean
        get() = kind != LocalModelKind.CANARY && kind != LocalModelKind.COHERE_TRANSCRIBE

    /** Whether it transcribes [language], a code from the app's own list. */
    fun speaks(language: String): Boolean = LocalModelLanguages.base(language) in languages

    /** How often it is wrong in [language], or null where nobody has published it. */
    fun errorRate(language: String): ErrorRate? = errorRates[LocalModelLanguages.base(language)]

    /** What an installed model is compared by to tell whether the catalog has a newer one. */
    val version: String get() = files.joinToString("\n") { "${it.destName} ${it.sha256}" }
}

object LocalModelLanguages {
    /** Android's and Whisper's codes for what the catalog lists under another. */
    private val ALIASES = mapOf("jw" to "jv", "iw" to "he", "in" to "id", "ji" to "yi", "nb" to "no", "tl" to "fil")

    /** The bare code the catalog lists [language] under: `zh` for `zh-CN`, `jv` for Whisper's `jw`. */
    fun base(language: String): String =
        language.lowercase().substringBefore('-').substringBefore('_').let { ALIASES[it] ?: it }

    /** Where errors are counted in characters, since these are written without spaces between words. */
    val COUNTED_IN_CHARACTERS = setOf("zh", "yue", "ja", "ko", "th", "lo", "my", "km")
}
