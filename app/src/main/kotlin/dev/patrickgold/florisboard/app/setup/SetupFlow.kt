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

/**
 * The order of the setup wizard, and what it does about the speech model.
 *
 * First the choice of what transcribes, the three ways next to each other in the same size. Fetching the phone's
 * model unasked and naming the others in a quiet line below would have saved a tap, but it decides for everyone,
 * and in a language the phone's models are weak in it decides badly.
 *
 * Then the first dictation, before the keyboard: enabling an input method means a system list with two entries
 * of ours in it and a warning about passwords, and nobody should have to get through that before they have heard
 * what they are doing it for.
 *
 * Kept free of Android so the rules can be tested.
 */
internal object SetupFlow {

    enum class Step(val id: Int) {
        /** What this is, and the microphone permission. */
        WELCOME(1),

        /** What transcribes: the phone itself, credit, or a provider of the user's own. */
        CHOOSE(2),

        /** The first dictation, right in the wizard, once the choice can transcribe. */
        TRY_IT(3),
        ENABLE_KEYBOARD(4),
        SELECT_KEYBOARD(5),
        FINISH(6),
    }

    /**
     * What the user has said or done so far. The two `without…` flags are the ways past a step for someone who
     * will not grant the microphone, or who wants the floating button next to the keyboard they have.
     *
     * [onPhoneChosen] is the one choice that can be made before it works, because its model still has to
     * arrive. The other two are made by [canDictate] turning true: a key was saved, credit was bought.
     */
    data class Progress(
        val micGranted: Boolean,
        val withoutMic: Boolean,
        val canDictate: Boolean,
        val onPhoneChosen: Boolean,
        val triedOrSkipped: Boolean,
        val withoutKeyboard: Boolean,
        val keyboardEnabled: Boolean,
        val keyboardSelected: Boolean,
    )

    /** The step that is due. Everything before it is done or was passed on purpose. */
    fun stepDue(progress: Progress): Step = when {
        !progress.micGranted && !progress.withoutMic -> Step.WELCOME
        // Without a microphone there is nothing to choose for and nothing to try out. Whoever can dictate already,
        // after an update or from a restored backup, has chosen before and is not asked again.
        progress.micGranted && !progress.triedOrSkipped ->
            if (progress.canDictate || progress.onPhoneChosen) Step.TRY_IT else Step.CHOOSE
        progress.withoutKeyboard -> Step.FINISH
        !progress.keyboardEnabled -> Step.ENABLE_KEYBOARD
        !progress.keyboardSelected -> Step.SELECT_KEYBOARD
        else -> Step.FINISH
    }

    enum class Network { NONE, METERED, UNMETERED }

    /**
     * Whether the speech model is downloaded without another tap: only for someone who picked the phone
     * ([onPhoneChosen]), on a card that named the model and its size. Never with an [obstacle] in the way, above
     * all not on a connection that may cost money, never when dictation already works, and never again after the
     * user stopped it.
     */
    fun downloadsByItself(
        onPhoneChosen: Boolean,
        canDictate: Boolean,
        downloading: Boolean,
        stoppedByUser: Boolean,
        obstacle: Obstacle?,
    ): Boolean = onPhoneChosen && !canDictate && !downloading && !stoppedByUser && obstacle == null

    /** What stands in the way of a download, or has just ended one. */
    enum class Obstacle { NO_SPACE, OFFLINE, COSTS_DATA, FAILED }

    /** Room beside the model itself: Android starts to fail in odd places on a phone filled to the last byte. */
    private const val SPARE_BYTES = 50_000_000L

    /**
     * The one thing to say about the download, the cause before the symptom: "download failed" tells nobody
     * that the phone is full or offline. Null when nothing is in the way.
     */
    fun obstacle(failed: Boolean, network: Network, freeBytes: Long, modelBytes: Long): Obstacle? = when {
        freeBytes < modelBytes + SPARE_BYTES -> Obstacle.NO_SPACE
        network == Network.NONE -> Obstacle.OFFLINE
        failed -> Obstacle.FAILED
        network == Network.METERED -> Obstacle.COSTS_DATA
        else -> null
    }
}
