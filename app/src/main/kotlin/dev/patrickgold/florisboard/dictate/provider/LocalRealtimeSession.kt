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

import com.k2fsa.sherpa.onnx.EndpointConfig
import com.k2fsa.sherpa.onnx.EndpointRule
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineRecognizer
import com.k2fsa.sherpa.onnx.OnlineRecognizerConfig
import com.k2fsa.sherpa.onnx.OnlineStream
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig
import dev.patrickgold.florisboard.dictate.audio.AudioDecode
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

/**
 * On-device **live** speech-to-text (issue #233): the streaming counterpart to the one-shot
 * [LocalTranscriptionProvider]. Audio is pushed in as the microphone captures it and transcript pieces
 * come back while the user is still speaking, so the text types itself into the field — the same
 * experience the cloud realtime providers give (#128), except nothing leaves the device.
 *
 * This plugs into the very same [RealtimeSession] seam the WebSocket clients use, so the dictation
 * engine does not need to know whether it is talking to a socket or to a local neural network.
 *
 * Only models flagged [LocalModelSpec.isStreaming] work here: an offline model such as Whisper cannot
 * emit anything until it has seen the whole utterance. What runs them is a [LiveDecoder].
 *
 * **Threading.** [sendAudio] is called from the recorder's audio thread and must never block it, so the
 * PCM is only converted there and the neural network runs on a private worker thread. Model loading
 * (hundreds of milliseconds) happens on that worker too; audio captured meanwhile simply queues up and
 * is decoded once the model is ready — nothing is lost, the first partial just appears a little later.
 */
internal class LocalRealtimeSession(
    private val callbacks: RealtimeCallbacks,
    open: () -> LiveDecoder,
) : RealtimeSession {

    private val worker = Executors.newSingleThreadExecutor { r ->
        Thread(r, "stt-live").apply { isDaemon = true }
    }

    /** Worker thread only. */
    private var decoder: LiveDecoder? = null

    /** Samples queued but not yet decoded; lets [sendAudio] give up when decoding falls too far behind. */
    private val pending = AtomicInteger(0)

    /** Set once [finish] or [cancel] ran, so a second call (or a late frame) is ignored. */
    @Volatile private var ended = false

    /** Set by [cancel] only: makes every already-queued frame a no-op instead of decoding it. */
    @Volatile private var cancelled = false

    @Volatile private var failed = false

    init {
        worker.execute {
            try {
                decoder = open()
            } catch (t: Throwable) {
                fail(t)
            }
        }
    }

    override fun sendAudio(pcm16: ByteArray, len: Int) {
        if (ended || failed) return
        val samples = toFloatSamples(pcm16, len)
        if (samples.isEmpty()) return
        // Not without bound: if decoding falls behind realtime (a slow device, a big model), the queue would
        // keep growing for the whole recording and delay the final transcript by minutes. But never by leaving
        // a piece out either, which reads like a text with words missing in the middle. The session gives up
        // instead, and the engine transcribes the untouched WAV on stop.
        if (pending.get() >= MAX_PENDING_SAMPLES) {
            fail(IllegalStateException("on-device decoding fell behind the microphone"))
            return
        }
        pending.addAndGet(samples.size)
        try {
            worker.execute {
                pending.addAndGet(-samples.size)
                if (!cancelled && !failed) {
                    try {
                        decoder?.accept(samples)
                    } catch (t: Throwable) {
                        fail(t)
                    }
                }
            }
        } catch (t: Throwable) {
            pending.addAndGet(-samples.size) // executor already shut down (finish/cancel raced us)
        }
    }

    override fun finish() {
        if (ended) return
        ended = true
        // Queued frames still decode (the executor is FIFO and only `cancelled` short-circuits them),
        // so audio captured in the last moments before the stop button still makes it into the text.
        worker.execute {
            if (!failed) {
                try {
                    decoder?.finish()
                } catch (t: Throwable) {
                    fail(t)
                }
            }
            close()
        }
        worker.shutdown()
    }

    override fun cancel() {
        if (ended) return
        ended = true
        cancelled = true
        // Queued frames now short-circuit, so this returns quickly. The release still runs *on* the
        // worker so native objects are never freed underneath a decode that is already in flight.
        worker.execute { close() }
        worker.shutdown()
    }

    private fun fail(t: Throwable) {
        if (failed) return
        failed = true
        callbacks.onError(t)
    }

    private fun close() {
        runCatching { decoder?.close() }
        decoder = null
        callbacks.onClosed()
    }

    private fun toFloatSamples(pcm16: ByteArray, len: Int): FloatArray {
        val count = (len.coerceAtMost(pcm16.size)) / 2
        val out = FloatArray(count)
        var i = 0
        while (i < count) {
            val lo = pcm16[i * 2].toInt() and 0xFF
            val hi = pcm16[i * 2 + 1].toInt() // signed: carries the sign of the sample
            out[i] = ((hi shl 8) or lo) / 32768f
            i++
        }
        return out
    }

    companion object {
        /**
         * Half a minute of audio waiting for the decoder, which is what loading the model after a cold start
         * needs with room to spare. Counted in samples because the recorder's frames differ by device: this was
         * 60 frames, taken for 6 s, and with frames of 39 ms the first live dictation lost all it heard after
         * 2.4 s until the model stood ready.
         */
        private const val MAX_PENDING_SAMPLES = 30 * AudioDecode.TARGET_SAMPLE_RATE

        /**
         * A live dictation with the model in [modelDir]. [language], [spokenLanguages] and [customWords] are for a
         * model that takes them, which is TinyASR; the transducers write the one language they know.
         */
        fun start(
            modelDir: File,
            language: String?,
            spokenLanguages: List<String>,
            customWords: List<String>,
            callbacks: RealtimeCallbacks,
        ) = LocalRealtimeSession(callbacks) {
            if (LocalModelCatalog.kindOf(modelDir.name) == LocalModelKind.TINY_ASR) {
                TinyAsrLiveDecoder(modelDir, language, spokenLanguages, customWords, callbacks)
            } else {
                TransducerLiveDecoder(modelDir, callbacks)
            }
        }
    }
}

/** What turns the audio of a live dictation into text. Made, used and closed by a single thread. */
internal interface LiveDecoder {
    fun accept(samples: FloatArray)

    /** Gives out what is left, as no more audio comes. */
    fun finish()

    fun close()
}

/**
 * A streaming transducer of sherpa-onnx. Its encoder consumes audio in fixed chunks, which is why partial results
 * arrive in steps rather than continuously.
 */
private class TransducerLiveDecoder(modelDir: File, private val callbacks: RealtimeCallbacks) : LiveDecoder {
    private val lease = OnlineRecognizerCache.acquire(modelDir)
    private val recognizer = lease.model
    private val stream: OnlineStream = try {
        recognizer.createStream()
    } catch (t: Throwable) {
        OnlineRecognizerCache.giveBack(lease)
        throw t
    }

    /** Text of the segment currently being decoded; only a change is worth reporting upwards. */
    private var lastPartial = ""

    /** Samples fed into the current segment — drives the [MAX_SEGMENT_SAMPLES] safety cut. */
    private var segmentSamples = 0L

    /** Decodes everything the encoder has enough audio for, then reports what changed. */
    override fun accept(samples: FloatArray) {
        stream.acceptWaveform(samples, AudioDecode.TARGET_SAMPLE_RATE)
        segmentSamples += samples.size
        while (recognizer.isReady(stream)) recognizer.decode(stream)
        val text = recognizer.getResult(stream).text
        // A speech pause ends the segment: settle the text so the engine can append it and let the
        // decoder start fresh, which also keeps its internal context (and CPU cost) bounded.
        // Continuous speech never triggers this, hence the length cut as a backstop.
        if (recognizer.isEndpoint(stream) || segmentSamples >= MAX_SEGMENT_SAMPLES) {
            recognizer.reset(stream)
            segmentSamples = 0
            lastPartial = ""
            if (text.isNotBlank()) callbacks.onFinalSegment(text)
        } else if (text != lastPartial) {
            lastPartial = text
            if (text.isNotBlank()) callbacks.onPartial(text)
        }
    }

    override fun finish() {
        // Tail padding: the encoder needs a little audio past the last word before it will
        // emit it, so without this the final word of the dictation is regularly swallowed.
        stream.acceptWaveform(FloatArray(OnlineRecognizerCache.TAIL_PAD_SAMPLES), AudioDecode.TARGET_SAMPLE_RATE)
        stream.inputFinished()
        while (recognizer.isReady(stream)) recognizer.decode(stream)
        val text = recognizer.getResult(stream).text
        if (text.isNotBlank()) callbacks.onFinalSegment(text)
    }

    override fun close() {
        stream.release()
        OnlineRecognizerCache.giveBack(lease)
    }

    private companion object {
        /**
         * Hard cut for a segment that never hits a speech pause (reading aloud, dictating without
         * breathing room). Without it the decoder would accumulate one ever-growing partial for the
         * whole recording.
         */
        const val MAX_SEGMENT_SAMPLES = 45L * AudioDecode.TARGET_SAMPLE_RATE
    }
}

/**
 * A TinyASR pack (#549). It goes back over the sentence it is in as more of it arrives, so what it reports is the whole
 * text each time.
 *
 * Where the language is left open the dictation begins in the one of the last, and is listened to a few times over its
 * first 20 s. Once it sounds like another one for certain, it is read again from the start in that.
 */
private class TinyAsrLiveDecoder(
    modelDir: File,
    language: String?,
    spokenLanguages: List<String>,
    private val customWords: List<String>,
    private val callbacks: RealtimeCallbacks,
) : LiveDecoder {
    private val spoken: TinyAsr.SpokenLanguage
    private var lease: ModelCache.Lease<TinyAsr.Pack>? = null
    private var session = 0L
    private var text = TinyAsrText()

    /** The dictation so far, as long as it is listened to for its language. */
    private var heard: FloatArray? = null
    private var checks = 0
    private var sure = false

    init {
        TinyAsr.prepareThread()
        spoken = TinyAsr.SpokenLanguage(modelDir, language, spokenLanguages)
        if (spoken.isOpen) heard = FloatArray(0) else begin()
    }

    override fun accept(samples: FloatArray) {
        val before = heard ?: return push(samples)
        val all = before + samples
        heard = all
        if (all.size < TinyAsrLanguages.LISTEN_AT[checks] * AudioDecode.TARGET_SAMPLE_RATE) {
            if (session != 0L) push(samples)
            return
        }
        checks++
        listen(all, samples, finished = false)
        if (checks == TinyAsrLanguages.LISTEN_AT.size) heard = null
    }

    /** Checks the language of [all] the audio, whose last piece is [latest], and has it read in the right one. */
    private fun listen(all: FloatArray, latest: FloatArray, finished: Boolean) {
        val language = spoken.current
        if (spoken.listen(all, finished)) sure = true
        if (session == 0L || spoken.current != language) {
            begin()
            push(all)
        } else {
            push(latest)
        }
    }

    /** Starts to write in [spoken]'s language, from nothing. */
    private fun begin() {
        close()
        text = TinyAsrText()
        val pack = TinyAsr.acquire(spoken.pack).also { lease = it }
        session = pack.model.startDictation(spoken.current, customWords)
    }

    private fun push(samples: FloatArray) {
        text.apply(TinyAsrNative.sessionPush(session, samples, samples.size).decodeToString())
            ?.let(callbacks::onTranscriptReplaced)
    }

    override fun finish() {
        heard?.let { all -> if (session == 0L || !sure) listen(all, FloatArray(0), finished = true) }
        text.apply(TinyAsrNative.sessionFinish(session).decodeToString())
        callbacks.onTranscriptReplaced(TinyAsrText.withoutTrail(text.text()))
    }

    override fun close() {
        if (session != 0L) TinyAsrNative.sessionFree(session)
        session = 0L
        lease?.let(TinyAsr::giveBack)
        lease = null
    }
}

/** The streaming [OnlineRecognizer], which a live dictation and a finished recording read by the same model share. */
internal object OnlineRecognizerCache {
    /**
     * The silence that goes in after the last sample, in the live session and for a finished recording alike.
     *
     * The encoder takes its audio in whole windows, and sherpa leaves the rest at the end unread. Kroko's window
     * is 141 frames of 10 ms, so it takes more than 1.41 s of padding for every length of recording to have its
     * last word read. With 0.4 s a sentence that stopped right after "sin escribir" came back as "sin", "sin
     * escribi" or whole, depending on nothing but its length.
     */
    const val TAIL_PAD_SAMPLES = (1.5 * AudioDecode.TARGET_SAMPLE_RATE).toInt()

    private val cache = ModelCache<OnlineRecognizer> { it.release() }

    fun setIdleUnloadMillis(millis: Long) {
        cache.idleUnloadMillis = millis
    }

    fun unload() = cache.unload()

    fun acquire(modelDir: File): ModelCache.Lease<OnlineRecognizer> =
        cache.acquire(modelDir.absolutePath, modelDir.name) { build(modelDir) }

    fun giveBack(lease: ModelCache.Lease<OnlineRecognizer>) = cache.giveBack(lease)

    private fun build(modelDir: File): OnlineRecognizer {
        fun path(name: String) = File(modelDir, name).also {
            if (!it.exists()) {
                throw DictateApiException(
                    DictateApiException.Kind.UNKNOWN,
                    "On-device live model '${modelDir.name}' is not installed",
                )
            }
        }.absolutePath
        val config = OnlineRecognizerConfig(
            featConfig = FeatureConfig(sampleRate = AudioDecode.TARGET_SAMPLE_RATE, featureDim = 80),
            modelConfig = OnlineModelConfig(
                transducer = OnlineTransducerModelConfig(
                    encoder = path(LocalModelFiles.ENCODER),
                    decoder = path(LocalModelFiles.DECODER),
                    joiner = path(LocalModelFiles.JOINER),
                ),
                tokens = path(LocalModelFiles.TOKENS),
                numThreads = LocalTranscriptionProvider.NUM_THREADS,
                // Left empty on purpose: sherpa-onnx reads the architecture ("zipformer2") out of the
                // encoder's ONNX metadata. Hard-coding it here would break the moment a model of a
                // different streaming family is added to the catalog.
                modelType = "",
            ),
            // Endpointing turns a speech pause into a settled segment (see TransducerLiveDecoder.accept).
            // rule1 = silence with nothing decoded yet, rule2 = silence after speech, rule3 = utterance
            // length cap; the values match sherpa-onnx's defaults for dictation-style input.
            endpointConfig = EndpointConfig(
                rule1 = EndpointRule(false, 2.4f, 0.0f),
                rule2 = EndpointRule(true, 1.2f, 0.0f),
                rule3 = EndpointRule(false, 0.0f, 300f),
            ),
            enableEndpoint = true,
            decodingMethod = "greedy_search",
        )
        return OnlineRecognizer(config = config)
    }
}
