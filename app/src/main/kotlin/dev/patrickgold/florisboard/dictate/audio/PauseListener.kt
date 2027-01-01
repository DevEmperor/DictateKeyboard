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
import java.util.concurrent.LinkedBlockingQueue

/**
 * Listens to a running recording and says when it has gone quiet for [pauseMs] ("Stop after a pause", issue #541).
 * The rule is [PauseStop]; this runs the speech detector for it, on a thread of its own, so the microphone never waits.
 *
 * Not [LiveSpeechSplitter], which cuts long dictations: a cut in the wrong place costs nothing, because the recording
 * goes on, while a stop is final. So it asks the detector for every window instead of for finished stretches of
 * speech, and notices somebody going on within a tenth of a second instead of a quarter.
 *
 * If the detector cannot run, the recording simply does not end by itself.
 *
 * @param isHeld whether the pause is not to count right now, for example while a finger is on the microphone.
 * @param onCountdown how far the stop has come, 0 to 1, on every change; called on the worker thread.
 * @param onPause called once, on the worker thread, when the recording is to end.
 */
internal class PauseListener(
    context: Context,
    pauseMs: Int,
    private val isHeld: () -> Boolean,
    private val onCountdown: (Float) -> Unit,
    private val onPause: () -> Unit,
) {
    private val appContext = context.applicationContext
    private val rule = PauseStop(pauseMs)
    private val frames = LinkedBlockingQueue<ShortArray>()

    @Volatile private var running = true
    @Volatile private var restart = false
    private val worker = Thread(
        {
            try {
                listen()
            } finally {
                // However it ended: nobody takes the frames of the rest of the recording out of the queue any more.
                running = false
                frames.clear()
            }
        },
        "dictate-pause",
    ).apply {
        isDaemon = true
        start()
    }

    /** Called on the capture thread: copies the frame and hands it over. Must stay non-blocking. */
    fun feed(pcm16: ByteArray, len: Int) {
        if (running) frames.offer(pcm16ToShorts(pcm16, len))
    }

    /** The pause begins anew: the user did something with the recording. */
    fun restart() {
        restart = true
    }

    fun release() {
        running = false
        worker.interrupt()
    }

    private fun listen() {
        val vad = SpeechGate.createVad(appContext, threads = 1) ?: return
        val window = FloatArray(PauseStop.WINDOW_SAMPLES)
        var filled = 0
        var shown = 0f
        try {
            while (running) {
                for (sample in frames.take()) {
                    window[filled++] = sample / 32768f
                    if (filled < window.size) continue
                    filled = 0
                    val progress = rule.onWindow(vad.compute(window)).let {
                        if (!restart && !isHeld()) return@let it
                        restart = false
                        rule.restart()
                        0f
                    }
                    if (!running) return
                    if (progress != shown) {
                        shown = progress
                        onCountdown(progress)
                    }
                    if (progress >= 1f) {
                        onPause()
                        return
                    }
                }
            }
        } catch (_: Throwable) {
            // Released while waiting, or the detector failed: the recording is ended by hand, as without this.
            if (running && shown > 0f) onCountdown(0f)
        } finally {
            runCatching { vad.release() }
        }
    }
}
