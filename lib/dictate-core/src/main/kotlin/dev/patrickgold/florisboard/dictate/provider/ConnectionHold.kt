/*
 * Copyright (C) 2027 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.dictate.provider

import kotlinx.coroutines.delay

/**
 * Lets a dictation that finds the phone without a network wait for one, and go out by itself when it is back (#420).
 * It used to fail after ten seconds of retries, and sending it again was left to the user.
 *
 * It is asked after a request has failed, never before one is sent. A server on the phone itself, or on a laptop that
 * uses the phone's hotspot, answers without any network the system knows of, and only trying tells. Where there is
 * none, trying costs nothing: looking up a name fails at once.
 *
 * One is made per dictation, and [limitMillis] is for all of its waiting together: a connection that keeps coming and
 * going does not start the time again.
 *
 * @param offline whether the phone has no network to send anything on.
 * @param ready whether to go on now. More than being online: the app also waits for a phone that is in use, because
 *   the text has a field to go into only then. At the limit being online is enough. A phone that sleeps through the
 *   limit looks once more when it wakes.
 * @param onHold called with true when a wait begins, and with false when it ends with a network. Not when the time is
 *   up or the dictation is stopped: what the user sees then is the error's or the stop button's to say.
 * @param clock milliseconds that also count while the phone sleeps.
 */
class ConnectionHold(
    private val limitMillis: Long,
    private val offline: () -> Boolean,
    private val ready: () -> Boolean,
    private val onHold: suspend (waiting: Boolean) -> Unit,
    private val pollMillis: Long = POLL_MS,
    private val clock: () -> Long = { System.nanoTime() / 1_000_000L },
) {
    private var waitedMillis = 0L

    /** Whether the time ran out without a network. Nothing is worth trying any more then, no other provider either. */
    var gaveUp = false
        private set

    /** Whether the phone has no network right now. */
    fun isOffline(): Boolean = offline()

    /** Waits while the phone is offline. True when a request can go out now, false when there is no use in waiting. */
    suspend fun waitOut(): Boolean {
        if (limitMillis <= 0L || gaveUp || !offline()) return false
        onHold(true)
        val startedAt = clock()
        while (!ready()) {
            val left = limitMillis - waitedMillis - (clock() - startedAt)
            if (left <= 0L) {
                // Back online, only nobody has unlocked the phone since. The network was what there was to wait for,
                // and a text without its field is better than an error.
                if (!offline()) break
                gaveUp = true
                return false
            }
            delay(minOf(pollMillis, left))
        }
        waitedMillis += clock() - startedAt
        onHold(false)
        return true
    }

    companion object {
        /** How often a waiting dictation looks for the network. Once a second is soon enough, and costs very little. */
        const val POLL_MS = 1_000L
    }
}
