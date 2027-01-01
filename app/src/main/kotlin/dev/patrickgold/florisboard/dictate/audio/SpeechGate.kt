/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.dictate.audio

import android.content.Context
import android.util.Log
import com.k2fsa.sherpa.onnx.SileroVadModelConfig
import com.k2fsa.sherpa.onnx.Vad
import com.k2fsa.sherpa.onnx.VadModelConfig
import dev.patrickgold.florisboard.dictate.provider.SpeechFound
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Local voice-activity gate that answers one question before a recording is sent for transcription:
 * *does this audio actually contain speech?* (issue #93).
 *
 * Generative STT models (Whisper, Groq) hallucinate on silence — emitting "ghost text" like
 * "Thanks for watching" — which wastes API credits and dumps garbage into the user's field. Running a
 * Silero VAD locally first lets us skip the upload entirely when the recording is just silence/noise.
 *
 * This reuses the sherpa-onnx runtime and the Silero VAD already bundled for on-device STT (issue #104);
 * the only addition is the ~640 KB `silero_vad.onnx` shipped in the APK assets so the gate works for
 * every provider even when no on-device model is installed. As a *gate* ([hasSpeech]) it never clips the
 * audio. As an optional *trimmer* ([analyze] + [writeTrimmedWav], issue #232) it can additionally cut long
 * internal pauses out of the recording before upload — keeping every speech segment plus a short pad, and
 * only collapsing silences longer than the threshold — so a dictation with big gaps uploads (and costs)
 * less without losing a word. Trimming is opt-in and only used outside long-form mode (which has its own
 * segment-cutting).
 *
 * Fails open on purpose: if the model can't be prepared or the VAD errors, [hasSpeech] returns true (and
 * [analyze] returns null → no trim) so a genuine recording is never silently dropped or mangled by a
 * gate malfunction.
 */
object SpeechGate {

    private const val ASSET_PATH = "dictate/silero_vad.onnx"
    private const val VAD_MODEL_BYTES = 643_854L
    /** Silero v5 processes fixed 512-sample windows at 16 kHz. */
    private const val WINDOW = 512
    /** The shortest sound the VAD reports as speech. At a quarter of a second it missed a brisk "¡Hola!". */
    private const val MIN_SEGMENT_SECONDS = 0.1f
    /** A quarter of a second of speech; sherpa's segments start two windows before it. */
    internal const val MIN_SPEECH_SAMPLES = 4_000 + 2 * WINDOW
    private const val LOG_TAG = "DictateLatency"
    private val vadMutex = Mutex()
    private var cachedVad: Vad? = null

    /**
     * Creates the native VAD session while the user is still speaking so stopping a recording does not
     * have to pay model/session setup latency. Safe to call repeatedly; only one session is retained.
     */
    suspend fun prewarm(context: Context) = withContext(Dispatchers.Default) {
        val startedNanos = System.nanoTime()
        val model = ensureVadModel(context.applicationContext) ?: return@withContext
        vadMutex.withLock {
            if (cachedVad == null) cachedVad = createVad(model)
        }
        Log.i(LOG_TAG, "speechGate prewarmMs=${elapsedMillis(startedNanos)} ready=${cachedVad != null}")
    }

    /**
     * Returns true if [audioFile] contains at least one speech segment (or if the check could not be run,
     * so a real recording is never dropped by a gate failure); false only when the VAD is confident there
     * is no speech at all. Decoding + VAD run on [Dispatchers.Default]; a short clip that begins with
     * speech exits as soon as the first segment closes.
     */
    suspend fun hasSpeech(context: Context, audioFile: File): Boolean =
        speechFound(context, audioFile) == SpeechFound.ENOUGH

    /** [hasSpeech] for a caller that has to tell a sound too short for a dictation from no sound at all (#542). */
    suspend fun speechFound(context: Context, audioFile: File): SpeechFound = withContext(Dispatchers.Default) {
        val totalStartedNanos = System.nanoTime()
        val model = ensureVadModel(context.applicationContext) ?: return@withContext SpeechFound.ENOUGH
        val decodeStartedNanos = System.nanoTime()
        val audio = runCatching { AudioDecode.decode(audioFile) { ensureActive() } }.getOrNull()
            ?: return@withContext SpeechFound.ENOUGH
        val decodeMs = elapsedMillis(decodeStartedNanos)
        audio.use {
            if (audio.size == 0) return@withContext SpeechFound.NONE
            withVad(model, audio) { vad, createMs ->
                val runStartedNanos = System.nanoTime()
                val segments = findSpeech(vad, audio) { countsAsSpeech(it) }
                val speech = speechFoundIn(segments)
                Log.i(
                    LOG_TAG,
                    "speechGate decodeMs=$decodeMs createMs=$createMs " +
                        "runMs=${elapsedMillis(runStartedNanos)} totalMs=${elapsedMillis(totalStartedNanos)} speech=$speech",
                )
                speech
            } ?: SpeechFound.ENOUGH // fail open
        }
    }

    /**
     * Runs [block] with a VAD session for [audio], or returns null if there is none or it faulted.
     *
     * Dictations share the one kept warm for them. A long recording gets a session of its own: going through
     * hours of audio takes a while, and a dictation in the meantime would have to wait for it.
     */
    private suspend fun <T> withVad(model: File, audio: DecodedAudio, block: (vad: Vad, createMs: Long) -> T): T? {
        val startedNanos = System.nanoTime()
        if (audio.isLong) {
            val vad = createVad(model) ?: return null
            return try {
                block(vad, elapsedMillis(startedNanos))
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                null
            } finally {
                runCatching { vad.release() }
            }
        }
        return vadMutex.withLock {
            val vad = cachedVad ?: createVad(model)?.also { cachedVad = it } ?: return@withLock null
            try {
                vad.reset()
                block(vad, elapsedMillis(startedNanos))
            } catch (e: CancellationException) {
                throw e // stopped by the user, not a fault of the session
            } catch (_: Throwable) {
                // A native session that faulted is not reused. The next recording gets a fresh one.
                cachedVad = null
                runCatching { vad.release() }
                null
            }
        }
    }

    /** The speech in [audio], in full, or as far as it takes for [enough] to be satisfied with it. */
    private fun findSpeech(vad: Vad, audio: DecodedAudio, enough: (List<IntRange>) -> Boolean): List<IntRange> {
        val segments = ArrayList<IntRange>()
        var i = 0
        while (i < audio.size) {
            val window = audio.slice(i, i + WINDOW)
            vad.acceptWaveform(window)
            i += window.size
            drainSegments(vad, segments)
            if (enough(segments)) return segments
        }
        // Speech that ran up to the very end hasn't closed a segment yet: flush, then collect it.
        vad.flush()
        drainSegments(vad, segments)
        return segments
    }

    /**
     * The result of a full VAD pass over a recording (issue #232): the decoded [audio] and the sample ranges
     * that contain speech ([segments], each `start until endExclusive`). Unlike [hasSpeech] this does not
     * early-exit — it collects every segment so the caller can both decide "is there speech?" ([hasSpeech])
     * and reconstruct a silence-trimmed clip ([writeTrimmedWav]). To be closed once the audio is done with.
     */
    internal class SpeechAnalysis(
        val audio: DecodedAudio,
        val segments: List<IntRange>,
    ) : Closeable {
        val hasSpeech: Boolean get() = countsAsSpeech(segments)

        override fun close() = audio.close()
    }

    /**
     * Whether [segments] are more than a click or a cough. The VAD reports everything from [MIN_SEGMENT_SECONDS]
     * on, so that trimming does not throw a short word away with the pause around it: a "Yes." said on its own,
     * or the "Hello!" the setup asks people to read. But a recording needs one stretch as long as the gate has
     * always asked for, or a tap on the table would be uploaded and come back as ghost text.
     */
    internal fun countsAsSpeech(segments: List<IntRange>): Boolean =
        segments.any { it.last - it.first + 1 >= MIN_SPEECH_SAMPLES }

    internal fun speechFoundIn(segments: List<IntRange>): SpeechFound = when {
        countsAsSpeech(segments) -> SpeechFound.ENOUGH
        segments.isNotEmpty() -> SpeechFound.BRIEF
        else -> SpeechFound.NONE
    }

    /**
     * Runs the local VAD over [audioFile] and returns its speech segments (issue #232), or null if the
     * check could not run (model unavailable, decode failure, or a native fault) — in which case the
     * caller should treat the audio as speech and leave it untrimmed. A successfully-analysed but
     * speechless clip returns an [SpeechAnalysis] with no segments. Runs on [Dispatchers.Default].
     */
    internal suspend fun analyze(context: Context, audioFile: File): SpeechAnalysis? = withContext(Dispatchers.Default) {
        val totalStartedNanos = System.nanoTime()
        val model = ensureVadModel(context.applicationContext) ?: return@withContext null
        val audio = runCatching { AudioDecode.decode(audioFile) { ensureActive() } }.getOrElse { error ->
            if (error is CancellationException) throw error
            Log.w(LOG_TAG, "speechGate decode failed: $error")
            return@withContext null
        }
        var analysis: SpeechAnalysis? = null
        try {
            val segments = if (audio.size == 0) {
                emptyList()
            } else {
                withVad(model, audio) { vad, _ ->
                    findSpeech(vad, audio) {
                        ensureActive()
                        false
                    }
                } ?: return@withContext null
            }
            Log.i(
                LOG_TAG,
                "speechGate analyze segments=${segments.size} totalMs=${elapsedMillis(totalStartedNanos)}",
            )
            analysis = SpeechAnalysis(audio, segments)
            analysis
        } finally {
            if (analysis == null) audio.close()
        }
    }

    /** Pulls every closed segment out of the VAD queue as `start until endExclusive` sample ranges. */
    private fun drainSegments(vad: Vad, out: MutableList<IntRange>) {
        while (!vad.empty()) {
            val seg = vad.front()
            val len = seg.samples.size
            if (len > 0 && seg.start >= 0) out.add(seg.start until (seg.start + len))
            vad.pop()
        }
    }

    /**
     * Writes a silence-trimmed copy of the analysed audio to [outFile] and returns it (issue #232), or null
     * if there was nothing worth trimming (in which case the caller keeps the untouched original, so a clip
     * without long pauses is never needlessly re-encoded down to 16 kHz). Every speech segment is kept in
     * full; a silence gap longer than [maxSilenceMs] is collapsed to [keepSilenceMs] (split as a short pad
     * on each side of the cut), while shorter, natural pauses are left intact. Output is 16 kHz mono PCM16.
     */
    internal suspend fun writeTrimmedWav(
        analysis: SpeechAnalysis,
        outFile: File,
        maxSilenceMs: Int,
        keepSilenceMs: Int,
    ): File? = withContext(Dispatchers.Default) {
        val total = analysis.audio.size
        val sr = AudioDecode.TARGET_SAMPLE_RATE
        if (analysis.segments.isEmpty() || total == 0) return@withContext null
        val maxSilence = (maxSilenceMs.toLong() * sr / 1000L).toInt()
        val keepSilence = (keepSilenceMs.toLong() * sr / 1000L).toInt()
        val pad = keepSilence / 2
        // Kept ranges as [startInclusive, endExclusive]; contiguous entries are fine (written back to back).
        val kept = ArrayList<IntArray>()
        fun keep(startIncl: Int, endExcl: Int) {
            val s = startIncl.coerceIn(0, total)
            val e = endExcl.coerceIn(0, total)
            if (e > s) kept.add(intArrayOf(s, e))
        }
        var cursor = 0
        for (seg in analysis.segments) {
            val segStart = seg.first
            val segEnd = seg.last + 1 // range is inclusive; convert back to exclusive end
            val gap = segStart - cursor
            if (gap > maxSilence) {
                keep(cursor, cursor + pad)         // short tail after the previous speech
                keep(segStart - pad, segStart)     // short lead-in before the next speech
            } else {
                keep(cursor, segStart)             // natural pause: keep it
            }
            keep(segStart, segEnd)                 // the speech itself, always in full
            cursor = maxOf(cursor, segEnd)
        }
        val trailing = total - cursor
        if (trailing > maxSilence) keep(cursor, cursor + pad) else keep(cursor, total)

        val keptCount = kept.sumOf { it[1] - it[0] }
        val removed = total - keptCount
        // Not worth re-encoding (and downsampling to 16 kHz) if we'd barely shave anything off.
        if (removed < (MIN_TRIM_MS.toLong() * sr / 1000L).toInt()) return@withContext null

        if (!AudioWav.write(analysis.audio, outFile, kept)) return@withContext null
        Log.i(
            LOG_TAG,
            "speechGate trim removedMs=${removed * 1000L / sr} keptMs=${keptCount * 1000L / sr}",
        )
        outFile
    }

    /** Below this much removed silence, trimming isn't worth the re-encode (issue #232). */
    private const val MIN_TRIM_MS = 500

    /** A detector of its own for a running recording, which the caller releases; null if there is none to be had. */
    internal fun createVad(context: Context, threads: Int): Vad? = ensureVadModel(context)?.let { createVad(it, threads) }

    private fun createVad(model: File, threads: Int = 2): Vad? = runCatching {
        Vad(
            config = VadModelConfig().apply {
                sileroVadModelConfig = SileroVadModelConfig(
                    model = model.absolutePath,
                    threshold = 0.5f,
                    minSilenceDuration = 0.25f,
                    minSpeechDuration = MIN_SEGMENT_SECONDS,
                    windowSize = WINDOW,
                    maxSpeechDuration = 20f,
                )
                sampleRate = AudioDecode.TARGET_SAMPLE_RATE
                numThreads = threads
            },
        )
    }.getOrNull()

    private fun elapsedMillis(startedNanos: Long): Long =
        TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedNanos)

    /** The fixed Silero window size (samples), reused by the live splitter (issue #170). */
    internal const val VAD_WINDOW = WINDOW

    /**
     * Extracts the bundled Silero VAD model to a stable file path (sherpa-onnx needs a filesystem path,
     * not an asset stream) and returns it, or null if extraction fails. Copied once; re-copied only if the
     * on-disk size doesn't match the expected model. Internal so the live splitter ([LiveSpeechSplitter])
     * can reuse the same bundled model.
     */
    internal fun ensureVadModel(appContext: Context): File? {
        val dest = File(File(appContext.filesDir, "vad").apply { mkdirs() }, "silero_vad.onnx")
        if (dest.isFile && dest.length() == VAD_MODEL_BYTES) return dest
        return runCatching {
            val tmp = File(dest.parentFile, "silero_vad.onnx.tmp")
            appContext.assets.open(ASSET_PATH).use { input ->
                tmp.outputStream().use { output -> input.copyTo(output) }
            }
            dest.delete()
            check(tmp.renameTo(dest)) { "could not move VAD model into place" }
            dest
        }.getOrNull()
    }
}
