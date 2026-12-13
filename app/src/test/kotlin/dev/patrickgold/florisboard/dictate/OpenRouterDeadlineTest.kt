package dev.patrickgold.florisboard.dictate

import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout

/** Shared black-box checks for each trial's helper, independent of the Android controller. */
@OptIn(ExperimentalCoroutinesApi::class)
class OpenRouterDeadlineTest {
    @Test
    fun fastCloudResultIsReturnedOnce() = runTest {
        var calls = 0
        val result = withOpenRouterDeadline(4) {
            calls++
            delay(3_999)
            "transcript"
        }
        assertEquals("transcript", result)
        assertEquals(1, calls)
        assertEquals(3_999L, currentTime)
    }

    @Test
    fun nonPositiveDelaysDisableTheDeadline() = runTest {
        for (seconds in listOf(0, -1)) {
            val result = withOpenRouterDeadline(seconds) {
                delay(60_000)
                "transcript"
            }
            assertEquals("transcript", result)
        }
    }

    @Test
    fun configuredDeadlineCancelsCloudBeforeReturning() = runTest {
        for (seconds in listOf(2, 4, 8)) {
            val start = currentTime
            val events = mutableListOf<String>()
            val result = withOpenRouterDeadline(seconds) {
                events.add("start")
                try {
                    delay(60_000)
                    "late"
                } finally {
                    events.add("cleanup")
                }
            }
            assertNull(result)
            assertEquals(listOf("start", "cleanup"), events)
            assertEquals(seconds * 1_000L, currentTime - start)
        }
    }

    @Test
    fun fourSecondsIncludesTimeSpentInRetryDelays() = runTest {
        var attempts = 0
        val result = withOpenRouterDeadline(4) {
            attempts++
            delay(2_300)
            attempts++
            delay(3_000)
            "too late"
        }
        assertNull(result)
        assertEquals(2, attempts)
        assertEquals(4_000L, currentTime)
    }

    @Test
    fun cloudErrorsRemainAvailableForFailureFallback() = runTest {
        val error = IOException("offline")
        val thrown = assertFailsWith<IOException> {
            withOpenRouterDeadline<String>(4) { throw error }
        }
        assertEquals(error.message, thrown.message)
    }

    @Test
    fun callerCancellationDoesNotReturnAFallbackSignal() = runTest {
        val events = mutableListOf<String>()
        val job = launch(start = CoroutineStart.UNDISPATCHED) {
            withOpenRouterDeadline<String>(4) {
                events.add("start")
                try {
                    awaitCancellation()
                } finally {
                    events.add("cleanup")
                }
            }
            events.add("returned")
        }
        delay(100)
        job.cancelAndJoin()
        assertEquals(listOf("start", "cleanup"), events)
        assertEquals(100L, currentTime)
    }

    @Test
    fun shorterCallerTimeoutPropagates() = runTest {
        assertFailsWith<TimeoutCancellationException> {
            withTimeout(100L) {
                withOpenRouterDeadline<String>(4) { awaitCancellation() }
            }
        }
        assertEquals(100L, currentTime)
    }

    @Test
    fun nestedCloudTimeoutIsNotTheFallbackDeadline() = runTest {
        assertFailsWith<TimeoutCancellationException> {
            withOpenRouterDeadline<String>(4) {
                withTimeout(100L) { awaitCancellation() }
            }
        }
        assertEquals(100L, currentTime)
    }
}
