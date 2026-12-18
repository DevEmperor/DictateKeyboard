package dev.patrickgold.florisboard.tabletop

import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit.SECONDS
import java.util.zip.ZipFile
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.jupiter.api.io.TempDir

class PracticeRecorderTest {
    @TempDir
    lateinit var directory: File
    private val main = LinkedBlockingQueue<() -> Unit>()
    private var now = 0L
    private val jpeg = byteArrayOf(-1, -40, -1, -39)

    @Test
    fun pairsEachImageWithItsLandmarksAndPredictionEvenForEqualTimestamps() = recorder().use { recorder ->
        val prompt = "type \"as\"\nnext"
        recorder.start(prompt)
        recorder.append(HandsFrame(138, listOf(List(21) { Point3(0.1f, 0.2f, -0.3f) })), 'a') {
            it.write(jpeg)
            true
        }
        recorder.append(HandsFrame(138, emptyList()), null) {
            it.write(jpeg)
            true
        }
        val file = stop(recorder).getOrThrow()
        assertEquals(directory, file.parentFile)
        ZipFile(file).use { zip ->
            val capture = zip.capture()
            assertEquals(prompt, capture.getValue("prompt").jsonPrimitive.content)
            val frames = capture.getValue("frames").jsonArray.map { it.jsonObject }
            assertEquals(2, frames.size)
            assertEquals(listOf(138L, 138L), frames.map { it.getValue("timeMs").jsonPrimitive.long })
            assertEquals("a", frames[0].getValue("key").jsonPrimitive.content)
            assertEquals(JsonNull, frames[1].getValue("key"))
            val hand = frames[0].getValue("hands").jsonArray.single().jsonArray
            assertEquals(21, hand.size)
            assertEquals(listOf("0.1", "0.2", "-0.3"), hand.first().jsonArray.map { it.jsonPrimitive.content })
            val images = frames.map { it.getValue("image").jsonPrimitive.content }
            assertEquals(2, images.distinct().size)
            assertTrue(images.all { "138" in it })
            for (image in images) {
                assertContentEquals(jpeg, zip.getInputStream(zip.getEntry(image)).use { it.readBytes() })
            }
        }
    }

    @Test
    fun dropsFramesAtTheDurationLimitAndAfterStop() = recorder().use { recorder ->
        recorder.start("as")
        now = 14_999
        recorder.append(HandsFrame(7, emptyList()), 'a') { it.write(jpeg); true }
        now = 15_000
        recorder.append(HandsFrame(8, emptyList()), 's') { error("Duration limit did not reject frame") }
        var result: Result<File>? = null
        recorder.stop { result = it }
        recorder.append(HandsFrame(9, emptyList()), null) { error("Stop did not reject frame") }
        runMain()
        ZipFile(assertNotNull(result).getOrThrow()).use { zip ->
            val frames = zip.capture().getValue("frames").jsonArray
            assertEquals(7L, frames.single().jsonObject.getValue("timeMs").jsonPrimitive.long)
        }
    }

    @Test
    fun dropsExcessFramesWithoutWaitingForEncoderAndStillFinishes() = recorder().use { recorder ->
        val inEncoder = CountDownLatch(1)
        val unblock = CountDownLatch(1)
        recorder.start("as")
        recorder.append(HandsFrame(0, emptyList()), null) {
            inEncoder.countDown()
            check(unblock.await(5, SECONDS))
            it.write(jpeg)
            true
        }
        assertTrue(inEncoder.await(5, SECONDS))
        var result: Result<File>? = null
        try {
            repeat(100) { index ->
                recorder.append(HandsFrame(index.toLong() + 1, emptyList()), null) { it.write(jpeg); true }
            }
            recorder.stop { result = it }
            assertNull(result)
        } finally {
            unblock.countDown()
        }
        runMain()
        ZipFile(assertNotNull(result).getOrThrow()).use { zip ->
            val frames = zip.capture().getValue("frames").jsonArray
            assertEquals((0L..3L).toList(), frames.map { it.jsonObject.getValue("timeMs").jsonPrimitive.long })
        }
    }

    @Test
    fun closesWhileFinishingWithoutDeliveringOrLeavingAnArchive() = recorder().use { recorder ->
        val inEncoder = CountDownLatch(1)
        val unblock = CountDownLatch(1)
        recorder.start("as")
        recorder.append(HandsFrame(2, emptyList()), null) {
            inEncoder.countDown()
            check(unblock.await(5, SECONDS))
            it.write(jpeg)
            true
        }
        assertTrue(inEncoder.await(5, SECONDS))
        var delivered = false
        try {
            recorder.stop { delivered = true }
            recorder.close()
        } finally {
            unblock.countDown()
        }
        runMain()
        assertFalse(delivered)
        assertEquals(emptyList(), directory.list()?.toList())
    }

    @Test
    fun encoderFailureIsReportedAndItsPartialFileIsRemoved() = recorder().use { recorder ->
        recorder.start("as")
        recorder.append(HandsFrame(2, emptyList()), null) { false }
        assertTrue(stop(recorder).isFailure)
        assertEquals(emptyList(), directory.list()?.toList())
    }

    private fun recorder() = PracticeRecorder({ directory }, { main.add(it) }, { now })

    private fun stop(recorder: PracticeRecorder): Result<File> {
        var result: Result<File>? = null
        recorder.stop { result = it }
        runMain()
        return assertNotNull(result)
    }

    private fun runMain() = assertNotNull(main.poll(5, SECONDS), "Recorder did not post completion").invoke()

    private fun ZipFile.capture() = Json.parseToJsonElement(
        getInputStream(getEntry("capture.json")).bufferedReader().use { it.readText() },
    ).jsonObject
}
