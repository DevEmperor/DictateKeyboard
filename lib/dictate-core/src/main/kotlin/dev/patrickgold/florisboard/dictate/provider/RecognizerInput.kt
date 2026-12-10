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

import kotlin.math.abs

/**
 * What an on-device recognizer is handed, adjusted where a model as sherpa-onnx 1.13.3 runs it is known to
 * fail on the audio as recorded (#511). Both steps are opt-in per model in `LocalModelCatalog`, and each is
 * there because a measurement showed the failure and the fix.
 */
object RecognizerInput {
    /** Peaks below this count as quiet. Five times the 2 % where the port began to read correctly. */
    const val FLOOR = 0.1f

    /** Where a quiet recording's peak is moved to: −6 dBFS, the level every measurement used. */
    const val TARGET = 0.5f

    /** +54 dB. The quietest FLEURS file measured needed 166×. */
    const val MAX_GAIN = 500f

    /**
     * [samples] itself when it is loud enough or silent, otherwise a copy brought up to a normal level.
     *
     * Cohere Transcribe 2.0 Nano, as sherpa-onnx 1.13.3 runs it, does not fall silent on a whisper-quiet
     * recording, it makes things up. On FLEURS recordings peaking at 0.3–1.6 % of full scale it wrote "I'm a
     * man of my mind." over and over, or a line of "!!!!", where Cohere's own hosted model read the same files
     * correctly. Scaled up first, the port read them correctly too, from a peak of 2 % on (measured
     * 2026-12-09). The fault is in sherpa's feature extraction for this model, which is not ours to change,
     * so the input is changed instead.
     *
     * Only quiet input is touched: anything already peaking at [floor] or above passes through unchanged, so
     * ordinary dictation is never altered. Below it the audio is scaled so its peak lands on [target], by at
     * most [maxGain], so a recording of near-nothing is not blown up into loud noise. Silence stays silence.
     * The transducers return empty text on the same files rather than inventing any, and nothing has
     * measured what a gain would do to them, so they are not given one.
     */
    fun raiseQuiet(
        samples: FloatArray,
        floor: Float = FLOOR,
        target: Float = TARGET,
        maxGain: Float = MAX_GAIN,
    ): FloatArray {
        var peak = 0f
        for (s in samples) {
            val a = abs(s)
            if (a > peak) peak = a
        }
        if (peak <= 0f || peak >= floor) return samples
        val gain = minOf(target / peak, maxGain)
        return FloatArray(samples.size) { samples[it] * gain }
    }

    /**
     * [samples] followed by silence [factor] times as long, so a decoder whose output is budgeted by input
     * length gets room for dense speech.
     *
     * sherpa-onnx 1.13.3 stops Cohere Transcribe after six tokens per second of audio it was handed
     * (`offline-cohere-transcribe-greedy-search-decoder.cc`, "assume at most 6 tokens per second"). A piece the
     * VAD cut out of a long recording has the silence around it trimmed, and German compounds then run out of
     * tokens mid-word ("kein Leitungsw"). On FLEURS cut that way, half again as much silence took German from
     * 11.5 to 6.0 % WER, from 18 sentences cut short to one. Cohere writes nothing for silence, so the tail
     * costs only encoder time.
     */
    fun padWithSilence(samples: FloatArray, factor: Float): FloatArray {
        if (factor <= 0f || samples.isEmpty()) return samples
        return samples.copyOf(samples.size + (samples.size * factor).toInt())
    }
}
