// SPDX-License-Identifier: Apache-2.0

package dev.patrickgold.florisboard.ime.text.gestures

import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

class GlideRankerTest {
    private fun candidate(shape: Double, location: Double) =
        GlideRanker.Features(shape, location, -0.5, 0.3, 0.0, 0.0)

    private val betterShape = candidate(0.1, 0.9)
    private val betterLocation = candidate(0.9, 0.08)

    @Test
    fun onlyDistinctCorrectionsAdvanceWarmup() {
        var model = GlideRanker()
        repeat(5) {
            model = model.corrected(betterShape, betterLocation)
            assertEquals(0.0, model.bonus(betterShape))
        }
        assertSame(model, model.corrected(betterShape, candidate(0.1, 0.9)))
        assertSame(model, model.corrected(candidate(Double.NaN, 1.0), betterLocation))
        assertEquals(0.0, model.bonus(candidate(Double.NaN, 1.0)))
        val trained = model.corrected(betterShape, betterLocation)
        assertTrue(trained.bonus(betterShape) > trained.bonus(betterLocation))
        assertEquals(0.0, model.bonus(betterShape))
    }

    @Test
    fun syntheticHeldOutPairsRewardShapeWhenLocationIsNoisy() {
        // Simulate a user who cuts corners but keeps a consistent shape. Train on close mistakes.
        var model = GlideRanker()
        repeat(40) { i ->
            val small = 0.05 + 0.01 * (i % 8)
            val large = 0.8 + 0.06 * (i % 5)
            model = model.corrected(candidate(small, large), candidate(large, small - 0.02))
        }

        // Held-out costs, never trained on. Include easy positives and negatives as controls.
        fun hits(ranker: GlideRanker): Int = (0 until 30).count { i ->
            val small = 0.15 + i * 0.002
            val large = 1.2 + i * 0.015
            val (targetShape, targetLocation) = when (i % 3) {
                0 -> small to large
                1 -> small to small
                else -> large to small
            }
            val (otherShape, otherLocation) = when (i % 3) {
                0 -> large to (small - 0.025)
                1 -> large to large
                else -> small to (large + 0.45)
            }
            fun score(shape: Double, location: Double) = -shape - location + ranker.bonus(candidate(shape, location))
            score(targetShape, targetLocation) > score(otherShape, otherLocation)
        }

        assertEquals(20, hits(GlideRanker()))
        assertEquals(30, hits(model))
        assertEquals(30, hits(GlideRanker.decode(model.encode())))
    }

    @Test
    fun repeatedUpdatesStayBoundedAndCanReverse() {
        val a = GlideRanker.Features(0.0, 0.0, 0.0, 0.0, 1.0, 1.0)
        val b = GlideRanker.Features(99.0, 99.0, -5.0, 4.0, 0.0, -1.0)
        var model = GlideRanker()
        repeat(500) { model = model.corrected(a, b) }
        assertTrue(model.bonus(a) > model.bonus(b))
        assertTrue(abs(model.bonus(a)) <= 0.18 && abs(model.bonus(b)) <= 0.18)
        repeat(100) { model = model.corrected(b, a) }
        assertTrue(model.bonus(b) > model.bonus(a))
        assertEquals(0.0, model.bonus(candidate(Double.NaN, 1.0)))
        assertTrue(model.encode().length < 200)
    }

    @Test
    fun modelSurvivesRestartButRespectsLayoutAndReset() {
        val history = GlideLearningHistory()
        repeat(20) {
            history.update("en:qwerty", 0) { state ->
                state.withExtra("spatial", "unrelated").withRanker(state.ranker.corrected(betterShape, betterLocation))
            }
        }
        val buffer = ByteArrayOutputStream()
        DataOutputStream(buffer).use { history.write(it) }
        val restored = GlideLearningHistory.load(DataInputStream(buffer.toByteArray().inputStream()))
        val state = restored.read("en:qwerty")
        assertEquals("unrelated", state.extras["spatial"])
        assertTrue(state.ranker.bonus(betterShape) > state.ranker.bonus(betterLocation))
        assertEquals(GlideRanker().encode(), restored.read("de:qwertz").ranker.encode())
        restored.clear()
        assertEquals(false, restored.update("en:qwerty", state.generation) { state })
        assertEquals(GlideRanker().encode(), restored.read("en:qwerty").ranker.encode())
    }

    @Test
    fun corruptOrIncompatibleStateFallsBackToNeutral() {
        for (state in listOf(null, "", "v2,20,0,0,0,0,0,0", "v1,20,1", "v1,30,0,0,0,0,0,0",
            "v1,20,NaN,0,0,0,0,0", "v1,20,0,0,0,0,0,-0.8")) {
            assertEquals(GlideRanker().encode(), GlideRanker.decode(state).encode())
        }
    }

    @Test
    fun combinedRankingRespectsPrivacyAndCloseMatches() {
        fun match(word: String, score: Double) = GlideMatch(word, score, -score, 0.0, 0.0, 0.0)
        val matches = listOf(match("bill", -0.1), match("ball", -0.2), match("bull", -2.0))
        val state = GlideLearningState()
        val learned = state.copy(corrections = state.corrections.note("bill", "ball").note("bill", "ball"))
        fun first(history: GlideLearningState?, context: Map<String, Double> = emptyMap()) =
            rankGlideMatches(matches, context, history).first().word

        assertEquals("bill", first(state))
        assertEquals("ball", first(learned))
        assertEquals("bill", first(null))
        assertEquals("ball", first(null, mapOf("ball" to 0.2)))
        assertEquals("bill", first(null, mapOf("bull" to 0.65)))
        assertTrue(rankGlideMatches(emptyList(), emptyMap(), learned).isEmpty())
    }
}
