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

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.ints.shouldBeLessThan
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.TimeUnit
import kotlin.io.path.createTempFile

/**
 * A dictation that finds no network waits for one instead of failing (#420).
 *
 * The phone's network is a variable here; the connections that fail are real ones, to a port nobody listens on or to
 * a server that hangs up.
 */
class ConnectionHoldTest : FunSpec({
    /** The phone: whether it is offline, whether it is in use, and what the user was told. */
    class Phone(@Volatile var offline: Boolean, @Volatile var inUse: Boolean = true) {
        val told = mutableListOf<Boolean>()

        fun hold(limitMillis: Long = 20_000L) = ConnectionHold(
            limitMillis = limitMillis,
            offline = { offline },
            ready = { !offline && inUse },
            onHold = { waiting -> told += waiting },
            pollMillis = 20L,
        )
    }

    suspend fun withAudio(block: suspend (File) -> Unit) {
        val audio = createTempFile(suffix = ".wav").toFile().apply { writeBytes("RIFF-test-audio".encodeToByteArray()) }
        try {
            block(audio)
        } finally {
            audio.delete()
        }
    }

    fun client(
        baseUrl: String,
        hold: ConnectionHold?,
        fallbackWaiting: Boolean = false,
        api: TranscriptionApi = TranscriptionApi.OPENAI_MULTIPART,
    ) = OpenAiCompatibleClient(
        ProviderConfig(
            baseUrl = baseUrl, apiKey = "test", transcriptionApi = api,
            fallbackWaiting = fallbackWaiting, connectionHold = hold,
        ),
    )

    fun freePort() = ServerSocket(0).use { it.localPort }

    fun answer(text: String) = MockResponse().setResponseCode(200).setBody("""{"text":"$text"}""")

    fun millisSince(startedNanos: Long) = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedNanos).toInt()

    val loopback: InetAddress = InetAddress.getByName("127.0.0.1")

    test("a dictation without a network goes out by itself once there is one") {
        withAudio { audio ->
            val port = freePort()
            val phone = Phone(offline = true)
            val retries = mutableListOf<Int>()
            val sending = CoroutineScope(Dispatchers.IO).async {
                client("http://127.0.0.1:$port/v1/", phone.hold())
                    .transcribe(TranscriptionRequest(audio, "whisper-1")) { retries += it }
            }
            delay(300)
            phone.told.toList() shouldBe listOf(true)
            MockWebServer().use { server ->
                server.enqueue(answer("Hallo Welt"))
                server.start(loopback, port)
                phone.offline = false

                withTimeout(5_000) { sending.await() }.text shouldBe "Hallo Welt"

                server.requestCount shouldBe 1
                // It said that it waits and that the wait is over, and never counted it as a retry.
                phone.told shouldBe listOf(true, false)
                retries.shouldBeEmpty()
            }
        }
    }

    test("a server that answers without a network is not waited for") {
        // One on the phone itself, or on a laptop that uses the phone's hotspot.
        withAudio { audio ->
            MockWebServer().use { server ->
                server.enqueue(answer("Hallo Welt"))
                val phone = Phone(offline = true)

                client(server.url("/v1/").toString(), phone.hold())
                    .transcribe(TranscriptionRequest(audio, "whisper-1")).text shouldBe "Hallo Welt"

                phone.told.shouldBeEmpty()
            }
        }
    }

    test("without a network the connection of the dictation before is not used again") {
        // It is dead, and nobody says so: a request sent on it is missed only when its timeout is over.
        withAudio { audio ->
            MockWebServer().use { server ->
                repeat(3) { server.enqueue(answer("Hallo Welt")) }
                for (offline in listOf(false, false, true)) {
                    client(server.url("/v1/").toString(), Phone(offline).hold())
                        .transcribe(TranscriptionRequest(audio, "whisper-1"))
                }
                // Which request on its connection each one was.
                List(3) { server.takeRequest().sequenceNumber } shouldBe listOf(0, 1, 0)
            }
        }
    }

    test("a server that answers with an error is not waited for either") {
        withAudio { audio ->
            for (status in listOf(401, 503)) {
                MockWebServer().use { server ->
                    repeat(2) { server.enqueue(MockResponse().setResponseCode(status).setBody("{}")) }
                    val phone = Phone(offline = true)
                    // A fallback, so that an answer worth a second try gets one and not three.
                    shouldThrow<DictateApiException> {
                        client(server.url("/v1/").toString(), phone.hold(limitMillis = 200L), fallbackWaiting = true)
                            .transcribe(TranscriptionRequest(audio, "whisper-1"))
                    }.httpStatus shouldBe status

                    phone.told.shouldBeEmpty()
                }
            }
        }
    }

    test("an unreachable server is no reason to wait while the phone is online") {
        withAudio { audio ->
            val phone = Phone(offline = false)
            shouldThrow<DictateApiException> {
                client("http://127.0.0.1:${freePort()}/v1/", phone.hold(), fallbackWaiting = true)
                    .transcribe(TranscriptionRequest(audio, "whisper-1"))
            }.isConnectFailure shouldBe true
            phone.told.shouldBeEmpty()
        }
    }

    test("the wait ends at its limit, with the error of the missing connection and no further retries") {
        withAudio { audio ->
            val hold = Phone(offline = true).hold(limitMillis = 200L)
            val retries = mutableListOf<Int>()
            val started = System.nanoTime()

            shouldThrow<DictateApiException> {
                client("http://127.0.0.1:${freePort()}/v1/", hold)
                    .transcribe(TranscriptionRequest(audio, "whisper-1")) { retries += it }
            }.isConnectFailure shouldBe true

            hold.gaveUp shouldBe true
            retries.shouldBeEmpty()
            millisSince(started) shouldBeLessThan 2_500
        }
    }

    test("after a wait the attempts are counted from the start") {
        withAudio { audio ->
            val phone = Phone(offline = false)
            val retries = Channel<Int>(Channel.UNLIMITED)
            // A server nobody reaches: first online, then the network goes before the second attempt.
            val sending = CoroutineScope(Dispatchers.IO).launch {
                client("http://127.0.0.1:${freePort()}/v1/", phone.hold())
                    .transcribe(TranscriptionRequest(audio, "whisper-1")) { retries.trySend(it) }
            }
            withTimeout(2_000) { retries.receive() } shouldBe 2
            phone.offline = true
            withTimeout(6_000) { while (phone.told.isEmpty()) delay(20) }
            phone.offline = false

            withTimeout(2_000) { retries.receive() } shouldBe 2
            sending.cancelAndJoin()
        }
    }

    test("a phone in a pocket is waited for too, so that the text finds its field") {
        withAudio { audio ->
            val port = freePort()
            val phone = Phone(offline = true, inUse = false)
            val sending = CoroutineScope(Dispatchers.IO).async {
                client("http://127.0.0.1:$port/v1/", phone.hold()).transcribe(TranscriptionRequest(audio, "whisper-1"))
            }
            delay(200)
            MockWebServer().use { server ->
                server.enqueue(answer("Hallo Welt"))
                server.start(loopback, port)
                phone.offline = false
                delay(300)
                server.requestCount shouldBe 0

                phone.inUse = true

                withTimeout(5_000) { sending.await() }.text shouldBe "Hallo Welt"
            }
        }
    }

    test("a network that came back in time is used, also when nobody has looked at the phone since") {
        withAudio { audio ->
            MockWebServer().use { server ->
                server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START))
                server.enqueue(answer("Hallo Welt"))
                val phone = Phone(offline = true, inUse = false)
                val hold = phone.hold(limitMillis = 600L)
                val sending = CoroutineScope(Dispatchers.IO).async {
                    client(server.url("/v1/").toString(), hold).transcribe(TranscriptionRequest(audio, "whisper-1"))
                }
                delay(200)
                phone.offline = false

                withTimeout(5_000) { sending.await() }.text shouldBe "Hallo Welt"

                hold.gaveUp shouldBe false
                phone.told shouldBe listOf(true, false)
            }
        }
    }

    test("a connection lost during the upload sends the dictation once more, and only once") {
        withAudio { audio ->
            MockWebServer().use { server ->
                repeat(6) { server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST)) }
                val phone = Phone(offline = true)
                // The network comes back during every wait, and every upload is lost again.
                val hold = ConnectionHold(
                    limitMillis = 20_000L, offline = { true }, ready = { true },
                    onHold = { phone.told += it }, pollMillis = 20L,
                )

                shouldThrow<DictateApiException> {
                    client(server.url("/v1/").toString(), hold).transcribe(TranscriptionRequest(audio, "whisper-1"))
                }.isConnectFailure shouldBe false

                server.requestCount shouldBe 2
            }
        }
    }

    test("a server error after that is no reason to send it a third time") {
        withAudio { audio ->
            MockWebServer().use { server ->
                server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST))
                repeat(4) { server.enqueue(MockResponse().setResponseCode(504)) }
                val hold = ConnectionHold(
                    limitMillis = 20_000L, offline = { true }, ready = { true }, onHold = {}, pollMillis = 20L,
                )

                shouldThrow<DictateApiException> {
                    client(server.url("/v1/").toString(), hold).transcribe(TranscriptionRequest(audio, "whisper-1"))
                }.httpStatus shouldBe 504

                server.requestCount shouldBe 2
            }
        }
    }

    test("OpenRouter's billable upload is not repeated after a wait either, only one that never got out") {
        withAudio { audio ->
            MockWebServer().use { server ->
                repeat(3) { server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST)) }
                val phone = Phone(offline = true)
                shouldThrow<DictateApiException> {
                    client(server.url("/v1/").toString(), phone.hold(), api = TranscriptionApi.OPENROUTER_MULTIPART)
                        .transcribe(TranscriptionRequest(audio, "microsoft/mai-transcribe-1.5"))
                }
                server.requestCount shouldBe 1
                phone.told.shouldBeEmpty()
            }

            val port = freePort()
            val phone = Phone(offline = true)
            val sending = CoroutineScope(Dispatchers.IO).async {
                client("http://127.0.0.1:$port/v1/", phone.hold(), api = TranscriptionApi.OPENROUTER_MULTIPART)
                    .transcribe(TranscriptionRequest(audio, "microsoft/mai-transcribe-1.5"))
            }
            delay(200)
            MockWebServer().use { server ->
                server.enqueue(answer("Hallo Welt"))
                server.start(loopback, port)
                phone.offline = false
                withTimeout(5_000) { sending.await() }.text shouldBe "Hallo Welt"
            }
        }
    }

    test("a job the provider has accepted is asked for again, not uploaded again") {
        withAudio { audio ->
            MockWebServer().use { server ->
                server.enqueue(MockResponse().setResponseCode(200).setBody("""{"id":"file-1"}"""))
                server.enqueue(MockResponse().setResponseCode(200).setBody("""{"id":"job-1","status":"queued"}"""))
                // The network goes again and again while the job is running, more often than a status is retried.
                repeat(9) { server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST)) }
                server.enqueue(MockResponse().setResponseCode(200).setBody("""{"id":"job-1","status":"completed"}"""))
                server.enqueue(MockResponse().setResponseCode(200).setBody("""{"id":"job-1","text":"Hallo Welt"}"""))
                repeat(4) { server.enqueue(MockResponse().setResponseCode(200).setBody("{}")) }
                val hold = ConnectionHold(
                    limitMillis = 20_000L, offline = { true }, ready = { true }, onHold = {}, pollMillis = 20L,
                )

                client(server.url("/v1/").toString(), hold, api = TranscriptionApi.SONIOX_ASYNC)
                    .transcribe(TranscriptionRequest(audio, "stt-async-v5")).text shouldBe "Hallo Welt"

                val paths = List(server.requestCount) { server.takeRequest().let { r -> "${r.method} ${r.path}" } }
                paths.count { it.startsWith("POST /v1/files") } shouldBe 1
                paths.count { it.startsWith("POST /v1/transcriptions") } shouldBe 1
            }
        }
    }

    test("another provider waits as well: without a network it is just as unreachable") {
        withAudio { audio ->
            val port = freePort()
            val phone = Phone(offline = true)
            val sending = CoroutineScope(Dispatchers.IO).async {
                client("http://127.0.0.1:$port/v1/", phone.hold(), fallbackWaiting = true)
                    .transcribe(TranscriptionRequest(audio, "whisper-1"))
            }
            delay(200)
            MockWebServer().use { server ->
                server.enqueue(answer("Hallo Welt"))
                server.start(loopback, port)
                phone.offline = false
                withTimeout(5_000) { sending.await() }.text shouldBe "Hallo Welt"
            }
        }
    }

    test("the limit counts all the waiting of a dictation together") {
        var now = 0L
        val told = mutableListOf<Boolean>()
        val hold = ConnectionHold(
            limitMillis = 1_000L, offline = { true }, ready = { now += 600L; now % 1_200L == 0L },
            onHold = { told += it }, pollMillis = 1L, clock = { now },
        )
        hold.waitOut() shouldBe true // after 1200 ms by this clock: the network was there when it looked
        hold.waitOut() shouldBe false
        hold.gaveUp shouldBe true

        // Nothing is waited for again after that, and nothing said.
        hold.waitOut() shouldBe false
        told shouldBe listOf(true, false, true)
    }

    test("a stop during the wait says nothing more") {
        val phone = Phone(offline = true)
        val job = CoroutineScope(Dispatchers.IO).launch { phone.hold().waitOut() }
        delay(200)
        job.cancelAndJoin()
        // The stop button has already put its own state on the bar; a late word from here would take it off.
        phone.told shouldBe listOf(true)
    }

    test("a limit of nothing never waits") {
        val phone = Phone(offline = true)
        phone.hold(limitMillis = 0L).waitOut() shouldBe false
        phone.told.shouldBeEmpty()
    }
})
