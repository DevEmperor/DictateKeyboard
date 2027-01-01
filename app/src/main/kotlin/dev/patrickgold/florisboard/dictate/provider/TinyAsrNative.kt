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

/**
 * JNI surface of `libdictate_tinyasr.so`: Telegram's TinyASR behind our own bridge (issue #549; built by
 * `tools/tinyasr/build-android.sh`). [TinyAsr] is what the rest of the app uses.
 *
 * Handles are raw native pointers. Text crosses as UTF-8 bytes, lists with one entry per line. Every call can throw a
 * [RuntimeException] with the reason TinyASR gave.
 */
internal object TinyAsrNative {
    /** Loads the library once; the failure is kept, so a missing ABI is reported instead of retried. */
    val loaded: Result<Unit> by lazy { runCatching { System.loadLibrary("dictate_tinyasr") } }

    /** Puts the calling thread on the fastest cores and returns how many there are; 0 where that is unknown. */
    @JvmStatic external fun pinToFastCores(): Int

    /** Loads a pack, puts its handle into [out] and returns the languages it writes. */
    @JvmStatic external fun load(model: ByteArray, vad: ByteArray, threads: Int, out: LongArray): ByteArray

    @JvmStatic external fun free(models: Long)

    /** Reads a finished recording of [n] samples. [beam]: 0 for TinyASR's own choice. */
    @JvmStatic external fun transcribe(
        models: Long, language: ByteArray, words: ByteArray, beam: Int, samples: FloatArray, n: Int,
    ): ByteArray

    /** Starts a live dictation, whose calls return the events [TinyAsrText] reads. */
    @JvmStatic external fun session(models: Long, language: ByteArray, words: ByteArray, lowCpu: Boolean): Long

    @JvmStatic external fun sessionPush(session: Long, samples: FloatArray, n: Int): ByteArray

    @JvmStatic external fun sessionFinish(session: Long): ByteArray

    @JvmStatic external fun sessionFree(session: Long)

    @JvmStatic external fun lidLoad(model: ByteArray, vad: ByteArray): Long

    /** The likeliest of [candidates] as "code probability", or null where no speech was heard. */
    @JvmStatic external fun lidDetect(lid: Long, candidates: ByteArray, samples: FloatArray, n: Int): ByteArray?

    @JvmStatic external fun lidFree(lid: Long)
}
