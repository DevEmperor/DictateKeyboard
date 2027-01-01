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

import android.util.Log
import dev.patrickgold.florisboard.dictate.audio.AudioDecode
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.Executors

/**
 * Telegram's TinyASR (#549), an engine of its own beside sherpa-onnx, with one language pack in memory and the small
 * model that tells languages apart.
 *
 * It splits its work over the fastest cores of the phone, and mixing in slow ones makes it slower. Which cores it gets
 * is decided by the thread that calls it, so that has to be one that does nothing else: [onItsThread] for finished
 * recordings, and the thread of a [LocalRealtimeSession], which calls [prepareThread] first.
 */
internal object TinyAsr {
    private const val TAG = "TinyAsr"

    /** Where the kernel does not say which cores are the fast ones. */
    private const val DEFAULT_THREADS = 2

    /** A loaded language pack and the codes of the languages it writes. */
    class Pack(val handle: Long, val languages: List<String>) {
        fun transcribe(language: String, words: List<String>, samples: FloatArray): String = TinyAsrNative.transcribe(
            handle, code(language), lines(words), 0, samples, samples.size,
        ).decodeToString()

        fun startDictation(language: String, words: List<String>): Long =
            TinyAsrNative.session(handle, code(language), lines(words), false)

        private fun code(language: String) = TinyAsrLanguages.resolve(language, languages).encodeToByteArray()
    }

    private val packs = ModelCache<Pack> { TinyAsrNative.free(it.handle) }
    private val detectors = ModelCache<Long> { TinyAsrNative.lidFree(it) }

    private val dispatcher = Executors.newSingleThreadExecutor { r ->
        Thread(r, "tinyasr").apply { isDaemon = true }
    }.asCoroutineDispatcher()

    /** How many fast cores this phone has, once a thread has asked. */
    @Volatile private var threads = DEFAULT_THREADS

    /** The language last heard for certain, which the next dictation is taken for until it says otherwise. */
    @Volatile private var lastHeard: String? = null

    fun setIdleUnloadMillis(millis: Long) {
        packs.idleUnloadMillis = millis
        detectors.idleUnloadMillis = millis
    }

    fun unload() {
        packs.unload()
        detectors.unload()
    }

    suspend fun <T> onItsThread(body: () -> T): T = withContext(dispatcher) {
        prepareThread()
        body()
    }

    fun prepareThread() {
        TinyAsrNative.loaded.getOrThrow()
        val fast = TinyAsrNative.pinToFastCores()
        if (fast > 0) threads = fast
    }

    fun acquire(dir: File): ModelCache.Lease<Pack> = packs.acquire(dir.absolutePath, dir.name) {
        val handle = LongArray(1)
        val languages = TinyAsrNative.load(
            path(dir, LocalModelFiles.TINY_MODEL), path(dir, LocalModelFiles.TINY_VAD), threads, handle,
        ).decodeToString().lines()
        Pack(handle[0], languages)
    }

    fun giveBack(lease: ModelCache.Lease<Pack>) = packs.giveBack(lease)

    private fun <R> withDetector(dir: File, body: (Long) -> R): R = detectors.use(LocalModelFiles.TINY_LID, null, {
        TinyAsrNative.lidLoad(path(dir, LocalModelFiles.TINY_LID), path(dir, LocalModelFiles.TINY_VAD))
    }, body)

    private fun path(dir: File, name: String) = File(dir, name).absolutePath.encodeToByteArray()

    private fun lines(entries: List<String>) = entries.joinToString("\n").encodeToByteArray()

    /**
     * The language of one dictation: the one it was started in, or, where that is left open, the one that is heard.
     * With a pack per language installed this also says which of them has to write it. [picked] is the model of the
     * dictation, [spoken] the languages it is likely to be in ([TinyAsrLanguages.candidates]).
     */
    class SpokenLanguage(private val picked: File, language: String?, spoken: List<String>) {
        private val root = checkNotNull(picked.parentFile)
        private val packs = if (language != null) emptyList() else LocalModelCatalog.all.filter {
            it.kind == LocalModelKind.TINY_ASR && LocalTranscriptionProvider.isInstalled(File(root, it.id))
        }
        private val candidates = if (language != null) listOf(language) else TinyAsrLanguages.candidates(spoken, packs)

        /** Whether it has to be heard at all. */
        val isOpen: Boolean get() = candidates.size > 1

        /** What the dictation is taken for at the moment. */
        var current: String = lastHeard?.takeIf { it in candidates } ?: candidates.first()
            private set

        /** The pack that writes [current]. */
        val pack: File
            get() = LocalModelChoice.forLanguage(packs.firstOrNull { it.id == picked.name }, packs, current)
                ?.let { File(root, it.id) } ?: picked

        /**
         * Listens to [samples], a dictation from its start, and returns whether that was enough to be sure.
         * [finished] when no more is coming, and the likeliest language is good enough.
         */
        fun listen(samples: FloatArray, finished: Boolean): Boolean {
            val codes = candidates.map { TinyAsrLanguages.lidCode(it) }
            val answer = withDetector(picked) { TinyAsrNative.lidDetect(it, lines(codes), samples, samples.size) }
                ?.decodeToString() ?: return false
            val probability = answer.substringAfterLast(' ').toFloatOrNull() ?: return false
            val heard = TinyAsrLanguages.candidateFor(answer.substringBeforeLast(' '), candidates) ?: return false
            val seconds = samples.size / AudioDecode.TARGET_SAMPLE_RATE.toFloat()
            val sure = TinyAsrLanguages.isSure(probability, seconds)
            Log.d(TAG, "after $seconds s: $heard, $probability")
            if (sure) lastHeard = heard
            if (sure || finished && probability >= TinyAsrLanguages.LEAST_PROBABILITY) current = heard
            return sure
        }

        /** Loads what the dictation is going to need. */
        fun preload() {
            giveBack(acquire(pack))
            if (isOpen) withDetector(picked) { }
        }
    }
}
