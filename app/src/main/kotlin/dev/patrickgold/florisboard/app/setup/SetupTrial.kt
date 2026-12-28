/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.app.setup

import android.content.Context
import android.speech.SpeechRecognizer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import dev.patrickgold.florisboard.dictate.DictateController
import dev.patrickgold.florisboard.dictate.recognition.RecognitionSession

/**
 * The first dictation, made inside the wizard before any keyboard exists.
 *
 * It goes through [RecognitionSession], the way another app's microphone button does, and therefore through
 * the very pipeline the keyboard uses, with whatever provider is active. A recorder and a recognizer of the
 * wizard's own would have been less to wire up and would have proved nothing: what works here works later.
 */
internal class SetupTrial(private val context: Context, heardBefore: String? = null) {

    sealed interface State {
        data object Ready : State
        data object Listening : State
        data object Working : State
        data class Heard(val text: String) : State

        /** [message] is the provider's own complaint, null when simply nothing was said. */
        data class Failed(val message: String?) : State
    }

    var state: State by mutableStateOf(heardBefore?.let { State.Heard(it) } ?: State.Ready)
        private set

    private var session: RecognitionSession? = null

    /** The one button: starts, and once it listens, sends. */
    fun onMicTap() {
        when (state) {
            State.Listening -> session?.stop()
            State.Working -> Unit
            else -> start()
        }
    }

    private fun start() {
        session?.cancel()
        state = State.Listening
        session = RecognitionSession(context.applicationContext, host).also { it.start() }
    }

    /** Leaves nothing recording behind when the page or the app goes away. */
    fun cancel() {
        session?.cancel()
        session = null
        if (state == State.Listening || state == State.Working) state = State.Ready
    }

    /** Back to the start: what was heard belongs to an engine that is no longer the one in use. */
    fun reset() {
        cancel()
        state = State.Ready
    }

    private val host = object : RecognitionSession.Host {
        override fun onEndOfSpeech() {
            state = State.Working
        }

        override fun onResults(text: String) {
            state = State.Heard(text)
        }

        override fun onError(code: Int) {
            state = when (code) {
                SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> State.Failed(null)
                else -> State.Failed((DictateController.state.value as? DictateController.UiState.Error)?.message.orEmpty())
            }
        }
    }

    companion object {
        /** Only a finished text survives a rotation; a recording does not outlive the page it was made on. */
        fun saver(context: Context) = Saver<SetupTrial, String>(
            save = { (it.state as? State.Heard)?.text.orEmpty() },
            restore = { SetupTrial(context, it.ifEmpty { null }) },
        )
    }
}

@Composable
internal fun rememberSetupTrial(): SetupTrial {
    val context = LocalContext.current.applicationContext
    val trial = rememberSaveable(saver = SetupTrial.saver(context)) { SetupTrial(context) }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { trial.cancel() }
    DisposableEffect(trial) { onDispose { trial.cancel() } }
    return trial
}
