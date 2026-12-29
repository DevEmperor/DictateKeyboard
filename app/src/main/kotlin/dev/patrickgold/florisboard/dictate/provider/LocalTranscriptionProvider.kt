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

import android.content.Context
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineCanaryModelConfig
import com.k2fsa.sherpa.onnx.OfflineCohereTranscribeModelConfig
import com.k2fsa.sherpa.onnx.OfflineDolphinModelConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineSenseVoiceModelConfig
import com.k2fsa.sherpa.onnx.OfflineTransducerModelConfig
import com.k2fsa.sherpa.onnx.OfflineWhisperModelConfig
import com.k2fsa.sherpa.onnx.SileroVadModelConfig
import com.k2fsa.sherpa.onnx.Vad
import com.k2fsa.sherpa.onnx.VadModelConfig
import dev.patrickgold.florisboard.dictate.TranscriptJoin
import dev.patrickgold.florisboard.dictate.audio.AudioDecode
import dev.patrickgold.florisboard.dictate.audio.DecodedAudio
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

/**
 * On-device speech-to-text (issue #104), powered by a bundled Whisper model running through sherpa-onnx.
 * No audio ever leaves the device. This is the offline counterpart to [OpenAiCompatibleClient] and plugs
 * into the same [TranscriptionProvider] seam the dictation flow already uses.
 *
 * A model is a directory under [modelsRoot] holding fixed-name files, so this class stays agnostic of
 * the specific variant:
 *
 *   <filesDir>/dictate-models/<modelId>/encoder.onnx
 *                                       /decoder.onnx
 *                                       /tokens.txt
 *
 * Which of them a given model actually needs is the catalog entry's business, not this class's — a
 * transducer adds `joiner.onnx`, and SenseVoice has neither encoder nor decoder but a single
 * `model.onnx`. See [requiredFiles].
 *
 * The native [OfflineRecognizer] is expensive to construct (it loads the model into memory), so it is
 * cached process-wide in [RecognizerCache] and reused across transcriptions; switching models releases
 * the previous one. Decoding is CPU-bound and runs on [Dispatchers.Default].
 */
class LocalTranscriptionProvider(
    private val modelDir: File,
    private val numThreads: Int = 2,
    /**
     * How long the whole decode may take before it counts as failed, in milliseconds; 0 means no limit
     * (issue #354). Fed from the same "Request timeout" setting the cloud providers use, so the user has
     * one number for "how long am I willing to wait" whichever engine happens to be doing the work.
     *
     * Enforced cooperatively rather than with [kotlinx.coroutines.withTimeout]: a sherpa-onnx decode is a
     * blocking native call with no suspension point inside it, so a coroutine timeout would only land
     * once the pass it was meant to interrupt had finished anyway — and its
     * [kotlinx.coroutines.TimeoutCancellationException] is a `CancellationException`, which the dictation
     * flow deliberately reads as "the user pressed stop, discard quietly". A checked deadline instead
     * ends in a [DictateApiException] the existing failure handling already understands: the error chip,
     * the kept recording, the resend button, the history entry that still holds the audio.
     */
    private val timeoutMillis: Long = 0L,
    /**
     * The marks that bind to the word in front of them, used when a multi-pass decode joins its pieces
     * back together (issue #356). Handed in rather than looked up: which marks those are belongs to the
     * active punctuation rule, and a provider has no keyboard to ask. The default is the conservative
     * one, which is what the callers with no field in sight (Wear, tests) want anyway.
     */
    private val tighteningSymbols: String = TranscriptJoin.DEFAULT_TIGHTENING_SYMBOLS,
) : TranscriptionProvider {

    /** When the current decode started, as a [System.nanoTime] stamp. Set once per [transcribe] call. */
    private var startedNanos: Long = 0L

    /** The coroutine the current decode runs in, for [checkDeadline]. */
    private var job: Job? = null

    /**
     * How long a stretch this model may be given in one decode — see [LocalModelSpec.maxSegmentSeconds].
     *
     * This used to be 28 s for everything, which is Whisper's ceiling and nobody else's: Parakeet
     * documents twenty minutes in a single pass, Canary forty seconds, GigaAM twenty-five. Cutting them
     * all at Whisper's number cost punctuation at every seam for no reason, and in GigaAM's case was
     * *above* what it says it handles.
     *
     * Unknown id (a leftover pref) falls back to the conservative default, like [kindOf] does.
     */
    private val maxSegmentSeconds: Int by lazy {
        LocalModelCatalog.byId(modelDir.name)?.maxSegmentSeconds ?: DEFAULT_MAX_SEGMENT_SECONDS
    }

    /**
     * Whether this model gets very quiet audio raised before it hears it — see [LocalModelSpec.raisesQuietAudio]
     * and [RecognizerInput.raiseQuiet]. Applied to the whole recording before the VAD sees it, and again to
     * every piece handed to the recognizer.
     */
    private val raisesQuietAudio: Boolean by lazy {
        LocalModelCatalog.byId(modelDir.name)?.raisesQuietAudio == true
    }

    /** Silence appended to every piece, as a multiple of its length — see [LocalModelSpec.trailingSilence]. */
    private val trailingSilence: Float by lazy {
        LocalModelCatalog.byId(modelDir.name)?.trailingSilence ?: 0f
    }

    /** Audio below this goes through in one piece, with no VAD and no seams. */
    private val singlePassSamples: Int get() = maxSegmentSeconds * AudioDecode.TARGET_SAMPLE_RATE

    /**
     * Hard ceiling per decode. One second above [maxSegmentSeconds] so a segment the VAD cut at its
     * limit still passes whole, and only gap-less speech past that gets chopped mid-sentence.
     */
    private val maxSegmentSamples: Int
        get() = (maxSegmentSeconds + 1) * AudioDecode.TARGET_SAMPLE_RATE

    /**
     * Throws once the budget is spent. Called between decode passes — never inside one, because a native
     * pass cannot be interrupted — so the effective granularity is a single piece of at most
     * [maxSegmentSamples], which is the unit this engine works in regardless.
     *
     * Compares elapsed time rather than a precomputed deadline: `nanoTime`'s origin is arbitrary, so
     * adding to it is the one form of this that can overflow.
     *
     * Also where a job that was cancelled in the meantime ends. For a dictation that hardly matters, but a
     * shared recording can be hours long and would go on using the processor for minutes (#537).
     */
    private fun checkDeadline() {
        job?.ensureActive()
        if (timeoutMillis <= 0L) return
        if (System.nanoTime() - startedNanos < timeoutMillis * 1_000_000L) return
        throw DictateApiException(
            DictateApiException.Kind.TIMEOUT,
            "On-device transcription exceeded the ${timeoutMillis / 1000} s budget",
        )
    }

    override suspend fun transcribe(request: TranscriptionRequest): TranscriptionResult =
        withContext(Dispatchers.Default) {
            startedNanos = System.nanoTime()
            job = coroutineContext[Job]
            // What "installed" means depends on the model: Whisper wants an encoder/decoder pair, a
            // transducer adds a joiner, SenseVoice has a single model file. The catalog entry says which.
            val missing = requiredFiles(modelDir.name).filterNot { File(modelDir, it).exists() }
            if (missing.isNotEmpty()) {
                throw DictateApiException(
                    DictateApiException.Kind.UNKNOWN,
                    "On-device model '${modelDir.name}' is not installed (missing ${missing.joinToString()})",
                )
            }
            // A streaming model (#233) is normally driven live by [LocalRealtimeSession], but it must
            // also work in plain batch mode — real-time turned off, long-form, the floating button, the
            // offline fallback. Otherwise picking one would silently break every non-live path.
            val streaming = LocalModelCatalog.isStreaming(modelDir.name)

            val decoded = try {
                AudioDecode.decode(request.audioFile) { checkDeadline() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: DictateApiException) {
                throw e
            } catch (t: Throwable) {
                throw DictateApiException(
                    DictateApiException.Kind.FORMAT_NOT_SUPPORTED,
                    "Could not decode the recorded audio for on-device transcription",
                    t,
                )
            }
            decoded.use {
                // Before the VAD sees it, for the models that need it: in a whisper-quiet recording the VAD
                // finds too little speech to cut it properly. See [LocalModelSpec.raisesQuietAudio].
                val gain = if (raisesQuietAudio) RecognizerInput.gainFor(decoded.peak()) else 1f
                val input = Input(decoded, gain)
                val text = if (streaming) {
                    transcribeStreaming(input)
                } else {
                    transcribeOffline(input, recognizerLanguage(request.language))
                }
                TranscriptionResult(tightened(text))
            }
        }

    /** The recording as the recognizer is to hear it, read piece by piece: it may be hours long (#537). */
    private class Input(private val audio: DecodedAudio, private val gain: Float) {
        val size: Int get() = audio.size
        val isLong: Boolean get() = audio.isLong

        fun slice(from: Int, to: Int): FloatArray {
            val samples = audio.slice(from, to)
            if (gain != 1f) for (i in samples.indices) samples[i] *= gain
            return samples
        }

        fun all(): FloatArray = slice(0, size)
    }

    private fun transcribeOffline(input: Input, language: String): String = try {
        val recognizer = RecognizerCache.acquire(modelDir, numThreads, language)
        // Return the recognizer to the cache when done so a memory-pressure / idle unload can free
        // it safely (never mid-decode) — see [RecognizerCache].
        try {
            val vadFile = File(modelDir, VAD)
            // Past what this model takes in one go, segment at speech pauses (VAD) so the tail
            // isn't dropped. Anything shorter takes the single-pass path — no VAD overhead, and
            // no seam for punctuation to fall through. See [maxSegmentSeconds].
            if (vadFile.exists() && input.size > singlePassSamples) {
                transcribeSegmented(recognizer, vadFile, input)
            } else {
                decodeOnce(recognizer, input.all())
            }
        } finally {
            RecognizerCache.endUse()
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: DictateApiException) {
        throw e
    } catch (t: Throwable) {
        throw DictateApiException(
            DictateApiException.Kind.UNKNOWN,
            "On-device transcription failed",
            t,
        )
    }

    /**
     * Loads this model into the recognizer cache and hands it straight back, so the next [transcribe] finds
     * it in memory (#449). Meant for the moment a recording starts: the idle unload frees the model after a
     * few minutes, and the first dictation after a pause used to pay the whole load after the stop —
     * seconds for a 670 MB Parakeet, spent watching a spinner. [language] must be what the transcription
     * will be asked for, since it is part of the cache key for the models that take one; a [transcribe]
     * that arrives while this is still loading waits on the cache for the rest of it instead of loading a
     * second copy. Never throws: a model that cannot be loaded here is loaded, and reported, by the
     * transcription as before.
     */
    suspend fun preload(language: String?) = withContext(Dispatchers.Default) {
        if (requiredFiles(modelDir.name).any { !File(modelDir, it).exists() }) return@withContext
        runCatching {
            if (LocalModelCatalog.isStreaming(modelDir.name)) {
                OnlineRecognizerCache.acquire(modelDir, numThreads)
                OnlineRecognizerCache.endUse()
            } else {
                RecognizerCache.acquire(modelDir, numThreads, recognizerLanguage(language))
                RecognizerCache.endUse()
            }
        }
    }

    /**
     * Honours the user's chosen input language like the cloud providers do; null/blank means Whisper's
     * auto-detect. Whisper expects the base ISO code (e.g. "de"), so any region suffix is dropped. Shared by
     * [transcribe] and [preload] so both ask the cache for the same entry.
     */
    private fun recognizerLanguage(language: String?): String =
        language?.substringBefore('-')?.takeIf { it.isNotBlank() }.orEmpty()

    /**
     * The last thing every on-device transcript passes through: trimmed, and with the space taken back
     * out from in front of a mark that binds backwards.
     *
     * A no-op for most of the catalog — Whisper, Parakeet English and GigaAM write their marks against
     * the word already. It exists for the models whose vocabulary spells a mark as "space plus mark",
     * which NVIDIA's German FastConformer does, and it is applied here rather than per model so the next
     * export with the same habit needs no code at all. Which marks bind backwards is the caller's
     * [tighteningSymbols] to say, so a French keyboard keeps the space it wants before `?` and `!`.
     */
    private fun tightened(text: String): String =
        TranscriptJoin.tighten(text, tighteningSymbols).trim()

    /**
     * Batch decode with a *streaming* model (#233): the whole recording is pushed through the online
     * recognizer in chunks, and every speech pause it reports settles one piece of text. There is no
     * 30 s window to work around here, so this needs neither the VAD nor a length cap — the recognizer
     * consumes audio incrementally by construction.
     */
    private fun transcribeStreaming(input: Input): String {
        val recognizer = OnlineRecognizerCache.acquire(modelDir, numThreads)
        try {
            val stream = recognizer.createStream()
            val parts = StringBuilder()
            fun collect() {
                TranscriptJoin.appendPiece(parts, recognizer.getResult(stream).text, tighteningSymbols)
            }
            try {
                var offset = 0
                while (offset < input.size) {
                    checkDeadline()
                    val chunk = input.slice(offset, offset + STREAM_CHUNK)
                    stream.acceptWaveform(chunk, AudioDecode.TARGET_SAMPLE_RATE)
                    offset += chunk.size
                    while (recognizer.isReady(stream)) recognizer.decode(stream)
                    if (recognizer.isEndpoint(stream)) {
                        collect()
                        recognizer.reset(stream)
                    }
                }
                // Same tail padding as the live session: without it the encoder never releases the last
                // word, so every batch transcription would lose its ending.
                stream.acceptWaveform(
                    FloatArray(OnlineRecognizerCache.TAIL_PAD_SAMPLES),
                    AudioDecode.TARGET_SAMPLE_RATE,
                )
                stream.inputFinished()
                while (recognizer.isReady(stream)) recognizer.decode(stream)
                collect()
            } finally {
                stream.release()
            }
            return parts.toString()
        } finally {
            OnlineRecognizerCache.endUse()
        }
    }

    /** Single whole-buffer Whisper pass (fine for clips up to ~30 s). */
    private fun decodeOnce(recognizer: OfflineRecognizer, samples: FloatArray): String {
        val stream = recognizer.createStream()
        return try {
            // A quiet piece of a recording that is loud overall is raised on its own; then the tail of
            // silence that gives a length-budgeted decoder room. Both are no-ops for most models.
            val raised = if (raisesQuietAudio) RecognizerInput.raiseQuiet(samples) else samples
            val input = RecognizerInput.padWithSilence(raised, trailingSilence)
            stream.acceptWaveform(input, AudioDecode.TARGET_SAMPLE_RATE)
            recognizer.decode(stream)
            recognizer.getResult(stream).text
        } finally {
            stream.release()
        }
    }

    /**
     * Long-audio path: a Silero VAD splits the waveform into speech segments (each capped well under
     * Whisper's 30 s window), every segment is transcribed and the texts are joined in order. Falls back
     * to a single pass if the VAD detects no speech at all, except in a recording too long for one.
     */
    private fun transcribeSegmented(
        recognizer: OfflineRecognizer,
        vadFile: File,
        input: Input,
    ): String {
        val vad = Vad(
            config = VadModelConfig().apply {
                sileroVadModelConfig = SileroVadModelConfig(
                    model = vadFile.absolutePath,
                    threshold = 0.5f,
                    minSilenceDuration = 0.25f,
                    minSpeechDuration = 0.25f,
                    windowSize = VAD_WINDOW,
                    // Keep every segment inside what this model actually takes, not inside Whisper's.
                    maxSpeechDuration = maxSegmentSeconds.toFloat(),
                )
                sampleRate = AudioDecode.TARGET_SAMPLE_RATE
                numThreads = 1
            },
        )
        val parts = StringBuilder()
        try {
            var i = 0
            while (i < input.size) {
                checkDeadline()
                val window = input.slice(i, i + VAD_WINDOW)
                vad.acceptWaveform(window)
                i += window.size
                drainSegments(vad, recognizer, parts)
            }
            vad.flush()
            drainSegments(vad, recognizer, parts)
        } finally {
            vad.release()
        }
        val text = parts.toString().trim()
        return if (text.isBlank() && !input.isLong) decodeOnce(recognizer, input.all()) else text
    }

    private fun drainSegments(vad: Vad, recognizer: OfflineRecognizer, out: StringBuilder) {
        while (!vad.empty()) {
            appendDecoded(recognizer, vad.front().samples, out)
            vad.pop()
        }
    }

    /**
     * Decodes [samples], hard-capping each piece at [maxSegmentSamples]. The VAD normally keeps segments
     * short, but gap-less continuous speech can still produce one past the limit — and without this cap
     * sherpa-onnx silently drops everything beyond a Whisper decode's 30 s (the original bug).
     */
    private fun appendDecoded(recognizer: OfflineRecognizer, samples: FloatArray, out: StringBuilder) {
        var offset = 0
        while (offset < samples.size) {
            checkDeadline()
            val end = minOf(offset + maxSegmentSamples, samples.size)
            val piece = if (offset == 0 && end == samples.size) samples else samples.copyOfRange(offset, end)
            TranscriptJoin.appendPiece(out, decodeOnce(recognizer, piece), tighteningSymbols)
            offset = end
        }
    }

    companion object {
        /** Audio longer than this (~28 s at 16 kHz) is VAD-segmented; shorter takes the single pass. */
        /** Whisper's ceiling, and the fallback for an id the catalog no longer knows. */
        private const val DEFAULT_MAX_SEGMENT_SECONDS = 28
        private const val VAD_WINDOW = 512


        /** Feed size for the streaming batch path (~100 ms), matching what the live session sees. */
        private const val STREAM_CHUNK = AudioDecode.TARGET_SAMPLE_RATE / 10

        const val MODELS_SUBDIR = "dictate-models"
        const val ENCODER = "encoder.onnx"
        const val DECODER = "decoder.onnx"
        const val TOKENS = "tokens.txt"

        /**
         * The single model file of a one-piece recognizer (SenseVoice, issue #262), which has no
         * encoder/decoder split at all.
         */
        const val MODEL = "model.onnx"

        /**
         * Optional joiner for transducer models (e.g. NeMo Parakeet, issue #154). Its presence in a model
         * directory is what makes [RecognizerCache] build a transducer recognizer instead of a Whisper one.
         */
        const val JOINER = "joiner.onnx"

        /** Optional Silero VAD model, downloaded alongside each model; enables long-audio segmenting. */
        const val VAD = "vad.onnx"

        /** Root directory that holds all installed on-device models. */
        fun modelsRoot(context: Context): File = File(context.filesDir, MODELS_SUBDIR)

        /** Directory for a single model id (its `encoder.onnx`/`decoder.onnx`/`tokens.txt` live here). */
        fun modelDir(context: Context, modelId: String): File = File(modelsRoot(context), modelId)

        /**
         * The file names [modelId] must have on disk, taken from its own catalog entry rather than
         * assumed. A hardcoded encoder/decoder/tokens triple was only ever right for Whisper: it let a
         * transducer missing its joiner pass as installed and then fail natively at load time, and it
         * cannot describe SenseVoice at all, which has one model file and no decoder (issue #262).
         *
         * The VAD is excluded on purpose — it only enables segmenting of long audio, and the code
         * already checks for it where it is used. An id with no catalog entry (a leftover preference)
         * falls back to the Whisper shape.
         */
        private fun requiredFiles(modelId: String): List<String> =
            LocalModelCatalog.byId(modelId)?.files
                ?.map { it.destName }?.filter { it != VAD }?.distinct()
                ?: listOf(ENCODER, DECODER, TOKENS)

        /** True if [modelId] has all required files present on disk. */
        fun isInstalled(context: Context, modelId: String): Boolean {
            val dir = modelDir(context, modelId)
            return requiredFiles(modelId).all { File(dir, it).exists() }
        }

        /**
         * Frees the cached on-device recognizer from RAM now (models range from ~100 MB up to ~700 MB, so
         * keeping one loaded while the user isn't dictating is wasteful). Called on Android memory-pressure
         * signals (`onTrimMemory`). Safe anytime: if a transcription is in flight it frees right after it
         * finishes, never mid-decode. The next on-device transcription rebuilds the recognizer (~1 s).
         */
        fun unloadCachedModel() {
            RecognizerCache.unload()
            OnlineRecognizerCache.unload() // the live streaming model (#233) is just as big
        }

        private val resident = MutableStateFlow<Set<String>>(emptySet())

        /**
         * The models whose recognizer is in RAM and ready to decode, by id: at most one batch model and one
         * live one. A model is not in here while it is being loaded, only once the load is done, so the
         * Smartbar's phone icon can tell "loading the model" from "decoding" during *Transcribing…*.
         */
        val residentModels: StateFlow<Set<String>> = resident.asStateFlow()

        internal fun markResident(modelId: String, loaded: Boolean) {
            resident.update { if (loaded) it + modelId else it - modelId }
        }

        /**
         * How long the recognizer may sit idle before it is unloaded from RAM; 0 disables the idle timer
         * (it is then freed only on memory pressure). Applied after the current/next transcription.
         */
        fun setIdleUnloadMillis(millis: Long) {
            RecognizerCache.idleUnloadMillis = millis
            OnlineRecognizerCache.idleUnloadMillis = millis
        }
    }
}

/**
 * Process-wide cache of the single most-recently-used [OfflineRecognizer]. Building one loads the model
 * into native memory (~1s+ for Whisper tiny), so we keep it alive between transcriptions and only rebuild
 * when the model directory changes. Access is serialized; the app transcribes one clip at a time.
 */
private object RecognizerCache {
    private var key: String? = null
    private var recognizer: OfflineRecognizer? = null
    /** The id of the model [recognizer] was built from, as reported in [LocalTranscriptionProvider.residentModels]. */
    private var modelId: String? = null

    // A borrowed recognizer must never be freed mid-decode: [acquire]/[endUse] track active users, and an
    // [unload] request while in use is deferred until the last user returns.
    private var activeUsers = 0
    private var releasePending = false

    /** Idle-unload timeout (ms); 0 disables the timer (freed only via [unload] on memory pressure). */
    @Volatile
    var idleUnloadMillis: Long = 0L
    private val scheduler = Executors.newSingleThreadScheduledExecutor { r ->
        Thread(r, "stt-idle-unload").apply { isDaemon = true }
    }
    private var idleFuture: ScheduledFuture<*>? = null

    @Synchronized
    fun acquire(modelDir: File, numThreads: Int, language: String): OfflineRecognizer {
        // In use again → cancel any pending idle unload.
        idleFuture?.cancel(false)
        idleFuture = null

        val encoder = File(modelDir, LocalTranscriptionProvider.ENCODER)
        val decoder = File(modelDir, LocalTranscriptionProvider.DECODER)
        val tokens = File(modelDir, LocalTranscriptionProvider.TOKENS)
        val joiner = File(modelDir, LocalTranscriptionProvider.JOINER)
        val model = File(modelDir, LocalTranscriptionProvider.MODEL)
        // The model says which recognizer it needs (#255). A joiner used to be the tell, but Canary has
        // Whisper's file shape and neither config; the directory name is the model id.
        val kind = LocalModelCatalog.kindOf(modelDir.name)

        // Language is baked into the Whisper and Canary configs at build time, so it is part of the cache
        // key (switching the input language rebuilds the recognizer; ~1s). A transducer decodes the audio
        // as-is and ignores the language, and Dolphin's config has no language field at all, so it stays
        // out of the key for those — otherwise switching languages would throw the model away for nothing.
        val languageless = kind == LocalModelKind.NEMO_TRANSDUCER || kind == LocalModelKind.DOLPHIN
        val cacheKey = modelDir.absolutePath + "|" + (if (languageless) "" else language)
        val existing = recognizer
        val rec = if (existing != null && cacheKey == key) {
            existing
        } else {
            freeNow()
            buildRecognizer(encoder, decoder, tokens, joiner, model, kind, numThreads, language).also {
                recognizer = it
                key = cacheKey
                modelId = modelDir.name
                LocalTranscriptionProvider.markResident(modelDir.name, loaded = true)
            }
        }
        // A fresh use cancels any pending unload for the now-current model and marks it in use.
        releasePending = false
        activeUsers++
        return rec
    }

    /** Returns a recognizer borrowed via [acquire]; frees now if an unload was requested while in use,
     *  otherwise (re)arms the idle-unload timer. */
    @Synchronized
    fun endUse() {
        if (activeUsers > 0) activeUsers--
        if (activeUsers == 0) {
            if (releasePending) freeNow() else armIdle()
        }
    }

    /** Requests freeing the model from RAM. Deferred until the last active user returns if one is in flight. */
    @Synchronized
    fun unload() {
        if (activeUsers > 0) {
            releasePending = true
            return
        }
        freeNow()
    }

    private fun freeNow() {
        idleFuture?.cancel(false)
        idleFuture = null
        recognizer?.release()
        recognizer = null
        key = null
        modelId?.let { LocalTranscriptionProvider.markResident(it, loaded = false) }
        modelId = null
        releasePending = false
    }

    private fun armIdle() {
        idleFuture?.cancel(false)
        idleFuture = null
        val delay = idleUnloadMillis
        if (delay > 0 && recognizer != null) {
            idleFuture = scheduler.schedule({ unload() }, delay, TimeUnit.MILLISECONDS)
        }
    }

    private fun buildRecognizer(
        encoder: File,
        decoder: File,
        tokens: File,
        joiner: File,
        model: File,
        kind: LocalModelKind,
        numThreads: Int,
        language: String,
    ): OfflineRecognizer {
        val modelConfig = when (kind) {
            // NeMo Parakeet TDT (issue #154) and GigaAM (#255): encoder/decoder/joiner transducer.
            LocalModelKind.NEMO_TRANSDUCER -> OfflineModelConfig(
                transducer = OfflineTransducerModelConfig(
                    encoder = encoder.absolutePath,
                    decoder = decoder.absolutePath,
                    joiner = joiner.absolutePath,
                ),
                tokens = tokens.absolutePath,
                numThreads = numThreads,
                modelType = "nemo_transducer",
            )
            // Canary (issue #255) is an attention encoder/decoder: it does not sniff the language, it is
            // handed one, and it will happily transcribe French as though it were the language it was
            // told. So an unset or unsupported input language falls back to English rather than passing
            // through something the model has never seen — see [canaryLanguage].
            LocalModelKind.CANARY -> {
                val lang = canaryLanguage(language)
                OfflineModelConfig(
                    canary = OfflineCanaryModelConfig(
                        encoder = encoder.absolutePath,
                        decoder = decoder.absolutePath,
                        srcLang = lang,
                        // Same language in and out: translating is a thing this model can do, and not a
                        // thing a dictation keyboard should do behind the user's back.
                        tgtLang = lang,
                        usePnc = true,
                    ),
                    tokens = tokens.absolutePath,
                    numThreads = numThreads,
                    modelType = "canary",
                )
            }
            // Cohere Transcribe 2.0 Nano (#511): an encoder/decoder that, like Canary, is told its language
            // and has no way to detect one through this runtime, so it takes the same fallback — see
            // [cohereLanguage]. use_itn selects Cohere's "clean" transcript, which drops "um", "uh", stutters
            // and false starts as every cloud provider here does by default; without it the model writes them
            // down. use_punct does nothing for it (the model always punctuates) and is passed for clarity.
            LocalModelKind.COHERE_TRANSCRIBE -> OfflineModelConfig(
                cohereTranscribe = OfflineCohereTranscribeModelConfig(
                    encoder = encoder.absolutePath,
                    decoder = decoder.absolutePath,
                    language = cohereLanguage(language),
                    useItn = true,
                    usePunct = true,
                ),
                tokens = tokens.absolutePath,
                numThreads = numThreads,
            )
            // SenseVoice (issue #262): one non-autoregressive model file, no encoder/decoder pair. Like
            // Canary it is told its language, but unlike Canary it accepts "auto" and detects — so an
            // unset or unsupported input language stays on detection rather than being forced to a guess.
            LocalModelKind.SENSE_VOICE -> OfflineModelConfig(
                senseVoice = OfflineSenseVoiceModelConfig(
                    model = model.absolutePath,
                    language = senseVoiceLanguage(language),
                    // Writes numbers and dates as digits instead of spelled-out words, which is what a
                    // keyboard should paste into a text field.
                    useInverseTextNormalization = true,
                ),
                tokens = tokens.absolutePath,
                numThreads = numThreads,
            )
            // Dolphin (issue #406): the same single-file shape as SenseVoice, but its config has no
            // language field at all — it neither detects on request nor can be told, it simply decodes.
            // So unlike Canary there is no way to hand it the wrong language, and unlike SenseVoice
            // there is nothing to pass through; the input language is irrelevant here.
            LocalModelKind.DOLPHIN -> OfflineModelConfig(
                dolphin = OfflineDolphinModelConfig(model = model.absolutePath),
                tokens = tokens.absolutePath,
                numThreads = numThreads,
            )
            LocalModelKind.WHISPER -> OfflineModelConfig(
                whisper = OfflineWhisperModelConfig(
                    encoder = encoder.absolutePath,
                    decoder = decoder.absolutePath,
                    // "" lets Whisper auto-detect; a base ISO code forces that language.
                    language = language,
                    task = "transcribe",
                ),
                tokens = tokens.absolutePath,
                numThreads = numThreads,
                modelType = "whisper",
            )
        }
        val config = OfflineRecognizerConfig(
            featConfig = FeatureConfig(sampleRate = AudioDecode.TARGET_SAMPLE_RATE, featureDim = 80),
            modelConfig = modelConfig,
        )
        // assetManager defaults to null → the model is read from the absolute file paths above.
        return OfflineRecognizer(config = config)
    }

    /**
     * The language tag to hand Canary. It speaks four, and anything else — including the app's
     * auto-detect, which has no tag at all — becomes English: a wrong-but-known language degrades to
     * poor transcription, while an unknown tag is a native failure at load time.
     */
    private fun canaryLanguage(language: String): String =
        language.lowercase().takeIf { it in CANARY_LANGUAGES } ?: "en"

    private val CANARY_LANGUAGES = setOf("en", "de", "fr", "es")

    /**
     * The language tag to hand Cohere Transcribe, by Canary's rule: one of the languages its catalog entry
     * lists, otherwise English. The list is the entry's own rather than a copy, so the four the model knows
     * but this runtime garbles (Chinese, Arabic, Greek, Polish, see the entry) are never asked for either.
     */
    private fun cohereLanguage(language: String): String =
        language.lowercase().takeIf { it in LocalModelCatalog.COHERE_TRANSCRIBE_2_NANO.languages } ?: "en"

    /**
     * The language tag to hand SenseVoice. It speaks five and, unlike Canary, has a real "auto" mode, so
     * anything it does not know falls back to detection instead of to a wrong-but-known language.
     *
     * Cantonese is `yue` to sherpa-onnx. The app can also carry it as `zh-HK` / `zh-yue`, but the region
     * is already stripped by the caller, so only the tag itself is mapped here.
     */
    private fun senseVoiceLanguage(language: String): String = when (val lang = language.lowercase()) {
        in SENSE_VOICE_LANGUAGES -> lang
        "yue", "zh_yue", "cantonese" -> "yue"
        else -> "auto"
    }

    private val SENSE_VOICE_LANGUAGES = setOf("zh", "en", "ja", "ko", "yue")
}
