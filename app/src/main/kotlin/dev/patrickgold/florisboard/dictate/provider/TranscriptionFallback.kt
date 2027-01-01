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
 * The provider that takes over a dictation the active transcription provider cannot handle: the on-device
 * engine when the phone is offline (#104), or since #455 any other set-up provider when the active one
 * cannot be reached — a server at home, seen from anywhere else.
 *
 * Answered here rather than in the controller so the rules can be tested without Android.
 */
object TranscriptionFallback {

    /** The stored value for "no fallback". */
    const val OFF = ""

    /**
     * The fallback that actually applies, or null.
     *
     * [stored] is what the user picked. It does not apply while it is the active provider ([activeId]) —
     * picking the fallback as the main provider later must not have it fall back onto itself — or while it
     * is no longer among the set-up providers ([setUpIds]): a deleted key or a removed model. Nor does
     * anything fall back from the on-device engine, which never fails for want of a connection.
     *
     * The choice is kept rather than cleared in those cases, so setting the key up again or switching the
     * main provider back brings it straight back.
     */
    fun effectiveId(stored: String, activeId: String, setUpIds: Collection<String>): String? = stored.takeIf {
        it != OFF && it in setUpIds && canStandIn(it, activeId)
    }

    /**
     * The same for several providers in use, one per language (issue #541): [stored] as soon as one of them
     * could hand over to it. It may still stand down for another of them, which is asked per dictation.
     */
    fun effectiveId(stored: String, inUse: Collection<String>, setUpIds: Collection<String>): String? =
        inUse.firstNotNullOfOrNull { effectiveId(stored, it, setUpIds) }

    /** Whether [fallbackId] is somebody else than [activeId], and [activeId] one that can need a stand-in. */
    fun canStandIn(fallbackId: String, activeId: String): Boolean =
        fallbackId != activeId && activeId != ProviderRegistry.LOCAL.id

    /**
     * Whether [error] from the active provider hands the dictation to [fallbackId].
     *
     * Either kind takes over from a provider that answered with a refusal ([DictateApiException.isRefusal]): a
     * used-up limit, a rejected key, a server error. That request is over, so nothing is paid for twice and no
     * answer is thrown away. It used to end in an error, whatever the fallback was: with a limit of a hundred
     * requests a day, the phone's own model sat there unused while every dictation after the hundredth failed
     * (#524).
     *
     * They differ where nobody knows what became of the request, a connection lost halfway or a timeout. The
     * on-device engine costs nothing, so it takes over then too, as it always has. Another provider only does
     * when the active one could not be reached at all ([DictateApiException.isConnectFailure]): one that was
     * reached has the audio, and sending it elsewhere would pay for the dictation twice and throw away an
     * answer that may still be coming, the "switch after N seconds" that #391 declined.
     *
     * That holds for a job the provider has accepted as well ([DictateApiException.jobRunning]), however asking for
     * its result failed: a refused connection or a server error says nothing about the recording then. Not for a
     * [part] of a long-form dictation. Nobody can send that again on its own, so without the other provider it is
     * uploaded to the same one a second time, or missing from the text.
     */
    fun takesOver(fallbackId: String, error: DictateApiException, part: Boolean = false): Boolean =
        if (fallbackId == ProviderRegistry.LOCAL.id) {
            error.isRefusal || error.kind == DictateApiException.Kind.NETWORK ||
                error.kind == DictateApiException.Kind.TIMEOUT
        } else {
            (part || !error.jobRunning) && (error.isRefusal || error.isConnectFailure)
        }
}
