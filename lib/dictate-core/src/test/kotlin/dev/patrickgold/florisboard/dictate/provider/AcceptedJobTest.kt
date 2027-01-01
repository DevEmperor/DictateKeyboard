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

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.mockwebserver.SocketPolicy
import java.io.File
import kotlin.concurrent.thread
import kotlin.io.path.createTempFile

/**
 * Soniox and AssemblyAI take a recording as a job and are then asked for its result. From the moment the job is
 * accepted the recording is there and billed, so an error has to say on which side of that moment it came:
 * another provider may take over before it, and not after ([DictateApiException.jobRunning]).
 */
class AcceptedJobTest : FunSpec({

    fun audio(): File = createTempFile(suffix = ".wav").toFile().apply {
        writeBytes("RIFF-test-audio".encodeToByteArray())
        deleteOnExit()
    }

    fun ok(body: String) = MockResponse().setResponseCode(200).setBody(body)

    /** Recordings uploaded by the last [errorOf], and questions asked about the job. */
    var uploads = 0
    var questions = 0

    /** What a dictation ends with when the provider answers the upload, the new job and the question like this. */
    suspend fun errorOf(
        api: TranscriptionApi,
        upload: MockResponse = ok("""{"id":"f1","upload_url":"https://cdn/x"}"""),
        create: MockResponse = ok("""{"id":"t1","status":"queued"}"""),
        transcript: MockResponse = MockResponse().setResponseCode(500),
        vocabulary: List<String> = emptyList(),
        goneAfterFirstQuestion: Boolean = false,
        status: MockResponse,
    ): DictateApiException = MockWebServer().use { server ->
        uploads = 0
        questions = 0
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when {
                request.method == "DELETE" -> MockResponse().setResponseCode(204)
                request.path!!.endsWith("/upload") || request.path!!.endsWith("/files") -> upload.also { uploads++ }
                request.method == "POST" -> create
                request.path!!.endsWith("/transcript") -> transcript
                else -> status.also {
                    questions++
                    if (goneAfterFirstQuestion) thread { server.shutdown() }
                }
            }
        }
        shouldThrow<DictateApiException> {
            OpenAiCompatibleClient(
                // One second for a request, so that a failing one is asked for again once and not twice.
                ProviderConfig(
                    baseUrl = server.url("/").toString(), apiKey = "test-key", transcriptionApi = api,
                    fallbackWaiting = true, callTimeoutSeconds = 1,
                ),
            ).transcribe(TranscriptionRequest(audio(), "best", vocabulary = vocabulary))
        }
    }

    for (api in listOf(TranscriptionApi.ASSEMBLYAI_ASYNC, TranscriptionApi.SONIOX_ASYNC)) {
        test("$api: an error while asking for the result says that the job is running") {
            errorOf(api, status = MockResponse().setResponseCode(503)).let {
                it.jobRunning shouldBe true
                it.httpStatus shouldBe 503
                questions shouldBe 2
            }
        }

        test("$api: so does a server that is gone by then") {
            val broken = MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST)
            errorOf(api, goneAfterFirstQuestion = true, status = broken).let {
                it.jobRunning shouldBe true
                // By itself this error reads as if the provider had never been reached.
                it.isConnectFailure shouldBe true
            }
        }

        test("$api: so does a page that is no answer") {
            errorOf(api, status = ok("<html>Welcome to our Wi-Fi</html>")).jobRunning shouldBe true
        }

        test("$api: an accepted job is not uploaded again without the custom words") {
            val refusal = MockResponse().setResponseCode(400)
            errorOf(api, vocabulary = listOf("Siobhan"), status = refusal).jobRunning shouldBe true
            uploads shouldBe 1
            // A job that is refused may have been refused for the words, so that one still is.
            errorOf(api, vocabulary = listOf("Siobhan"), create = refusal, status = ok("{}")).jobRunning shouldBe false
            uploads shouldBe 2
        }

        test("$api: a job that failed is over, and one that was never accepted never ran") {
            errorOf(api, status = ok("""{"id":"t1","status":"error","error":"x"}""")).jobRunning shouldBe false
            errorOf(api, upload = MockResponse().setResponseCode(401), status = ok("{}")).jobRunning shouldBe false
            errorOf(api, create = MockResponse().setResponseCode(402), status = ok("{}")).jobRunning shouldBe false
        }
    }

    test("Soniox: a finished job whose text cannot be fetched is billed like a running one") {
        val done = ok("""{"id":"t1","status":"completed"}""")
        errorOf(TranscriptionApi.SONIOX_ASYNC, status = done, transcript = MockResponse().setResponseCode(503))
            .jobRunning shouldBe true
    }
})
