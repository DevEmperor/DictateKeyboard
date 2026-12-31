/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.dictate.report

import dev.patrickgold.florisboard.dictate.provider.DictateApiException
import java.net.ConnectException
import java.net.URLDecoder
import java.util.TimeZone
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What a problem report says, and above all what it does not (issue #541). */
class ProblemReportTest {
    private val utc = TimeZone.getTimeZone("UTC")

    @AfterTest
    fun reset() = ProblemLog.clear()

    @Test
    fun anErrorIsATimeAStepAndAKind() {
        val event = ProblemEvent(
            0L, "transcription", "SERVER_ERROR", httpStatus = 503, code = "overloaded",
            engine = "Groq, whisper-large-v3-turbo", outcome = "fallback took over",
        )
        assertEquals(
            "1970-01-01 00:00 transcription: SERVER_ERROR, HTTP 503, overloaded, Groq, whisper-large-v3-turbo" +
                " (fallback took over)",
            ProblemReport.line(event, utc),
        )
        assertEquals("1970-01-01 00:00 rewording: TIMEOUT", ProblemReport.line(ProblemEvent(0L, "rewording", "TIMEOUT"), utc))
    }

    @Test
    fun addressesAndKeysAreTakenOut() {
        val private = listOf(
            "https://whisper.example.org/v1", "whisper.example.org:8443", "192.168.178.20:8080", "fe80::1ff:fe23:4567:890a",
            "someone@example.org", "sk-proj-abcDEF123456", "gsk_abcDEF123456", "AIzaSyA1234567890abcdefghijklmnopqrstu",
        )
        for (secret in private) {
            val scrubbed = ProblemReport.scrub("Failed to reach $secret today")
            assertFalse(secret in scrubbed, scrubbed)
            assertEquals("Failed to reach [removed] today", scrubbed)
        }
    }

    @Test
    fun whatIsNoSecretStays() {
        for (text in listOf(
            "No speech detected", "gemini-3.5-transcribe-live", "whisper-large-v3-turbo", "gpt-5.6-luna",
            "parakeet-tdt-0.6b-v3-int8", "faster-whisper-small.en", "Recording failed: AudioRecord could not be started", "2026-12-31 14:03:22",
        )) {
            assertEquals(text, ProblemReport.scrub(text))
        }
    }

    @Test
    fun theNameOfAnOwnServerIsNotGivenAway() {
        assertEquals("own server, ggml-large-v3.bin", ProblemReport.engine("Attic Box", "/home/someone/models/ggml-large-v3.bin", true))
        assertEquals("own server, model.gguf", ProblemReport.engine("Attic Box", "C:\\Users\\someone\\model.gguf", true))
        assertEquals("own server", ProblemReport.engine("Attic Box", "", true))
        assertEquals("OpenRouter, openai/whisper-1", ProblemReport.engine("OpenRouter", "openai/whisper-1", false))
    }

    @Test
    fun onlyACodeIsACode() {
        assertEquals("insufficient_quota", ProblemReport.safeCode("insufficient_quota"))
        assertNull(ProblemReport.safeCode("Incorrect API key provided: sk-abc***def"))
        assertNull(ProblemReport.safeCode("whisper.example.org"))
        assertNull(ProblemReport.safeCode(null))
    }

    @Test
    fun theMailBeginsWithWhatTheUserWrote() {
        val device = ProblemReport.Part("Phone and app", listOf("Dictate 6.6.0", "Android 15"))
        assertEquals(
            "What went wrong:\nIt stops.\n\nWhat I said:\nhello\n\nPhone and app:\nDictate 6.6.0\nAndroid 15\n",
            ProblemReport.body(" It stops. ", "hello", "  ", listOf(device)),
        )
        // The question stays, to be answered in the email.
        assertEquals("What went wrong:\n\n", ProblemReport.body("", "", "", emptyList()))
    }

    @Test
    fun theLogKeepsTheLastFewNewestFirst() {
        repeat(20) { ProblemLog.add(ProblemEvent(it.toLong(), "transcription", "NETWORK")) }
        val recent = ProblemLog.recent()
        assertEquals(8, recent.size)
        assertEquals(19L, recent.first().atMillis)
        ProblemLog.clear()
        assertTrue(ProblemLog.recent().isEmpty())
    }

    @Test
    fun whatAProviderWroteIsNotKept() {
        ProblemLog.add(
            "transcription, keyboard",
            DictateApiException(
                DictateApiException.Kind.INVALID_API_KEY, "Incorrect API key provided: sk-abc***def at https://box.example.org",
                httpStatus = 401, code = "invalid_api_key",
            ),
        )
        ProblemLog.add("rewording, keyboard", IllegalStateException("please call Anna back"))
        ProblemLog.add(
            "transcription, watch",
            DictateApiException(
                DictateApiException.Kind.NETWORK, "Failed to connect to box.example.org/192.168.178.20:8080",
                cause = ConnectException("Failed to connect to box.example.org/192.168.178.20:8080"),
            ),
        )
        val lines = ProblemLog.recent().map { ProblemReport.line(it, utc).drop("1970-01-01 00:00 ".length) }
        assertEquals(
            listOf(
                "transcription, watch: NETWORK (ConnectException)",
                "rewording, keyboard: unexpected IllegalStateException",
                "transcription, keyboard: INVALID_API_KEY, HTTP 401, invalid_api_key",
            ),
            lines,
        )
    }

    @Test
    fun theMailLinkCarriesTheTextUnharmed() {
        val body = "What went wrong:\n50 % & more? Größe + 語\n"
        val link = ProblemReport.mailto("someone@example.org", "Dictate 6.6.0", body)
        assertFalse(' ' in link || '\n' in link)
        assertFalse('+' in link, "a plus stays a plus in a mailto link")
        assertEquals(body, URLDecoder.decode(link.substringAfter("&body="), "UTF-8"))
        assertTrue(link.startsWith("mailto:someone@example.org?subject=Dictate%206.6.0&body="), link)
    }
}
