/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.dictate.automation

/**
 * What another app can ask for (issue #540). The actions are typed into other apps by hand and stay there, so they
 * never change; they carry the name of the release app in the debug build too, which the package tells apart.
 */
enum class AutomationCommand(val action: String) {
    /** Exactly a tap on the microphone. The one a single key needs. */
    TOGGLE("net.devemperor.dictate.action.TOGGLE_DICTATION"),
    START("net.devemperor.dictate.action.START_DICTATION"),
    STOP("net.devemperor.dictate.action.STOP_DICTATION"),
    CANCEL("net.devemperor.dictate.action.CANCEL_DICTATION"),
    ;

    companion object {
        /** The string extra that carries the entry's key; see [AutomationApps]. */
        const val EXTRA_KEY = "net.devemperor.dictate.extra.KEY"

        fun of(action: String?): AutomationCommand? = entries.find { it.action == action }
    }
}

/**
 * What a command comes down to at the moment it arrives.
 *
 * Kept apart from the receiver because this is where the promises are: that nothing records on a locked phone or in
 * an app the user has taken the button out of, and that a start never ends a dictation nor a stop begins one.
 */
object AutomationRoute {
    /** How far the current dictation is, whoever started it. */
    enum class Dictation { NONE, STARTING, RECORDING, SENDING }

    enum class Step {
        /** Start in the Dictate keyboard, which is open. */
        KEYBOARD,

        /** Start with the floating button, which need not be on screen. */
        BUTTON,

        /** End the recording and transcribe it. */
        STOP,

        /** Drop the recording, or give up the request that is out. */
        CANCEL,

        /** Nothing can record here: the keyboard is closed and the floating button is not set up. Say so. */
        BUTTON_OFF,

        /** The user has taken the button out of this app. Say so. */
        APP_EXCLUDED,

        NOTHING,
    }

    /**
     * [voiceInput] is another app's voice input in progress, which ends itself and belongs to that app. [buttonReady]
     * is the floating button switched on with its service running, [allowedInApp] its app visibility for the app in
     * front, and [awake] the screen being on and unlocked. The last one is about starting alone: a recording that
     * exists must always be possible to end. [justStopped] is a recording that a pause has ended this very moment
     * (#541), which the toggle was still meant for.
     */
    fun of(
        command: AutomationCommand,
        dictation: Dictation,
        voiceInput: Boolean,
        keyboardShown: Boolean,
        buttonReady: Boolean,
        allowedInApp: Boolean,
        awake: Boolean,
        justStopped: Boolean,
    ): Step {
        if (voiceInput) return Step.NOTHING
        if (justStopped && command == AutomationCommand.TOGGLE) return Step.NOTHING
        return when (dictation) {
            Dictation.NONE -> when {
                command != AutomationCommand.TOGGLE && command != AutomationCommand.START -> Step.NOTHING
                !awake -> Step.NOTHING
                keyboardShown -> Step.KEYBOARD
                !buttonReady -> Step.BUTTON_OFF
                !allowedInApp -> Step.APP_EXCLUDED
                else -> Step.BUTTON
            }
            // A second press this early is the key bouncing or an impatient finger, and a tap is ignored here as well.
            // Stop and cancel are not: they can only mean the recording that is about to begin.
            Dictation.STARTING -> when (command) {
                AutomationCommand.STOP -> Step.STOP
                AutomationCommand.CANCEL -> Step.CANCEL
                else -> Step.NOTHING
            }
            Dictation.RECORDING -> when (command) {
                AutomationCommand.TOGGLE, AutomationCommand.STOP -> Step.STOP
                AutomationCommand.CANCEL -> Step.CANCEL
                AutomationCommand.START -> Step.NOTHING
            }
            // The button is a stop button now, and the toggle is that button.
            Dictation.SENDING -> when (command) {
                AutomationCommand.TOGGLE, AutomationCommand.CANCEL -> Step.CANCEL
                else -> Step.NOTHING
            }
        }
    }
}
