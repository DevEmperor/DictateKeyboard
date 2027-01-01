/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.dictate.overlay

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Noticing that a text field is gone when no event tells, without taking the button away from one that is there. */
@OptIn(ExperimentalCoroutinesApi::class)
class FieldWatchTest {

    private val looks = mutableListOf<Long>()
    private val gone = mutableListOf<Long>()

    /** Watches a field for [forMs], where [isThere] tells for each moment whether it is there. */
    private fun TestScope.watch(forMs: Long, answerTakesMs: Long = 0, isThere: (Long) -> Boolean) {
        val job = backgroundScope.launch {
            watchField(
                isThere = {
                    looks += currentTime
                    delay(answerTakesMs)
                    isThere(currentTime)
                },
                onGone = { gone += currentTime },
            )
        }
        advanceTimeBy(forMs)
        job.cancel()
    }

    @Test
    fun `a field that stays keeps the button`() = runTest {
        watch(forMs = 60_000) { true }
        assertEquals(emptyList(), gone)
    }

    @Test
    fun `a field that is gone is noticed within a second`() = runTest {
        for (leftAt in 1_000L..1_600L step 50) {
            gone.clear()
            val start = currentTime
            watch(forMs = 4_000) { it - start < leftAt }
            assertTrue(gone.isNotEmpty() && gone.first() - start - leftAt < 1_000, "left at $leftAt, noticed $gone")
        }
    }

    /** An app that builds its message field anew, say after sending, has no focus for a moment. */
    @Test
    fun `a field that is missing for a moment keeps the button`() = runTest {
        for (from in 1_000L..1_700L step 10) {
            val start = currentTime
            watch(forMs = 4_000) { it - start !in from until from + 100 }
        }
        assertEquals(emptyList(), gone)
    }

    /** A wrong alarm must not be the last word: the field may have been found again when [gone] was looked into. */
    @Test
    fun `the watch goes on after a field was taken for gone`() = runTest {
        watch(forMs = 10_000) { it !in 1_000L..2_000L && it < 5_000 }
        assertTrue(gone.any { it < 3_000 } && gone.any { it > 5_000 }, "$gone")
    }

    /** Every look is a question to the app on screen. */
    @Test
    fun `an app is not asked more than about twice a second`() = runTest {
        watch(forMs = 60_000) { true }
        assertTrue(looks.size in 60..130, "${looks.size} looks in a minute")
    }

    @Test
    fun `a slow app is not asked again before it has answered`() = runTest {
        watch(forMs = 60_000, answerTakesMs = 3_000) { true }
        assertTrue(looks.zipWithNext().all { (one, next) -> next - one > 3_000 }, "$looks")
    }
}
