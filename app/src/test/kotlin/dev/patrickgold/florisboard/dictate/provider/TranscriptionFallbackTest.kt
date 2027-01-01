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

import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TranscriptionFallbackTest {

    private val local = ProviderRegistry.LOCAL.id
    private val home = "custom:home"
    private val setUp = listOf(local, "openai", home)

    private val refused = DictateApiException.fromIo(ConnectException("Failed to connect to /192.168.1.20:8000"))
    private val readTimeout = DictateApiException.fromIo(SocketTimeoutException("timeout"))
    private val badGateway = DictateApiException.fromHttp(502, "Bad gateway")

    @Test
    fun theStoredChoiceAppliesWhileItIsSetUpAndNotTheActiveProvider() {
        assertEquals("openai", TranscriptionFallback.effectiveId("openai", home, setUp))
        assertEquals(local, TranscriptionFallback.effectiveId(local, home, setUp))
    }

    @Test
    fun nothingAppliesWhenOffOrNoLongerSetUp() {
        assertNull(TranscriptionFallback.effectiveId(TranscriptionFallback.OFF, home, setUp))
        // The key was removed: the choice stays stored but stands down.
        assertNull(TranscriptionFallback.effectiveId("groq", home, setUp))
    }

    @Test
    fun aProviderNeverFallsBackOntoItself() {
        assertNull(TranscriptionFallback.effectiveId("openai", "openai", setUp))
    }

    @Test
    fun theOnDeviceEngineHasNothingToFallBackFrom() {
        assertNull(TranscriptionFallback.effectiveId("openai", local, setUp))
    }

    @Test
    fun itAppliesAsSoonAsOneOfTheProvidersInUseCouldNeedIt() {
        // #541: the phone transcribes, and one language goes to OpenAI. The phone can stand in for that one.
        assertEquals(local, TranscriptionFallback.effectiveId(local, listOf(local, "openai"), setUp))
        assertEquals("openai", TranscriptionFallback.effectiveId("openai", listOf("openai", home), setUp))
        assertNull(TranscriptionFallback.effectiveId("openai", listOf("openai"), setUp))
        assertNull(TranscriptionFallback.effectiveId("openai", listOf(local), setUp))
        assertNull(TranscriptionFallback.effectiveId("groq", listOf(local, "openai"), setUp))
    }

    @Test
    fun anotherProviderTakesOverFromAServerThatWasNeverReached() {
        assertTrue(TranscriptionFallback.takesOver("openai", refused))
    }

    @Test
    fun anotherProviderLeavesARequestAloneThatMayStillBeAnswered() {
        // Reached, and then slow or cut off: that provider has the audio.
        assertFalse(TranscriptionFallback.takesOver("openai", readTimeout))
        assertFalse(TranscriptionFallback.takesOver("openai", DictateApiException.fromIo(IOException("Connection reset"))))
    }

    @Test
    fun eitherKindTakesOverFromAProviderThatAnswersWithAnError() {
        // #524: Groq's limit of a hundred requests a day, a revoked key, no credit, a server that is down.
        val answers = listOf(
            DictateApiException.fromHttp(429, "Rate limit reached for model `whisper-large-v3`", "rate_limit_exceeded"),
            DictateApiException.fromHttp(401, "Invalid API Key", "invalid_api_key"),
            DictateApiException.fromHttp(403, "Forbidden"),
            DictateApiException.fromHttp(402, "Payment required"),
            DictateApiException.fromHttp(413, "Request Entity Too Large"),
            DictateApiException.fromHttp(500, "Internal server error"),
            badGateway,
        )
        for (answer in answers) {
            assertTrue(TranscriptionFallback.takesOver(local, answer), "local, ${answer.httpStatus}")
            assertTrue(TranscriptionFallback.takesOver("openai", answer), "openai, ${answer.httpStatus}")
        }
    }

    @Test
    fun anotherProviderLeavesAnAcceptedJobAloneHoweverAskingForItsResultFailed() {
        // The recording is there and billed. The engine on the phone costs nothing, so it still takes over.
        val whileAsking = listOf(
            DictateApiException.fromIo(ConnectException()).whileJobRuns(),
            DictateApiException.fromHttp(503, "Service unavailable").whileJobRuns(),
            DictateApiException.fromHttp(429, "Too many requests").whileJobRuns(),
        )
        for (error in whileAsking) {
            assertFalse(TranscriptionFallback.takesOver("openai", error), "openai, ${error.kind}")
            assertTrue(TranscriptionFallback.takesOver(local, error), "local, ${error.kind}")
            // A part of a long-form dictation cannot be sent again on its own, and would be missing.
            assertTrue(TranscriptionFallback.takesOver("openai", error, part = true), "a part, ${error.kind}")
        }
        // A part is no exception to the rest of the rule.
        assertFalse(TranscriptionFallback.takesOver("openai", readTimeout, part = true))
    }

    @Test
    fun theOnDeviceEngineTakesOverOnAnyLostConnectionAsBefore() {
        assertTrue(TranscriptionFallback.takesOver(local, refused))
        assertTrue(TranscriptionFallback.takesOver(local, readTimeout))
    }
}
