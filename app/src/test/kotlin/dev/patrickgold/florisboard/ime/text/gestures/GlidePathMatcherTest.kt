// SPDX-License-Identifier: Apache-2.0
package dev.patrickgold.florisboard.ime.text.gestures

import dev.patrickgold.florisboard.ime.core.Subtype
import dev.patrickgold.florisboard.ime.text.gestures.StatisticalGlideTypingClassifier.Gesture
import dev.patrickgold.florisboard.ime.text.key.KeyType
import dev.patrickgold.florisboard.ime.text.keyboard.TextKey
import dev.patrickgold.florisboard.ime.text.keyboard.TextKeyData
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class GlidePathMatcherTest {
    private fun path(vararg xy: Int) = Gesture().apply {
        for (i in xy.indices step 2) addPoint(xy[i].toFloat(), xy[i + 1].toFloat())
    }

    @Test fun roundedTurnAndEarlyLiftBeatReversedTurn() {
        val trace = path(0, 0, 100, 95, 130, 88, 185, 15)
        val matcher = GlidePathMatcher(trace, 100f)
        val rounded = matcher.penalty(path(0, 0, 100, 100, 200, 0))
        val reversed = matcher.penalty(path(0, 0, 100, -100, 200, 0))
        assertTrue(rounded > 0.0 && rounded < reversed)
        assertEquals(0.0, matcher.penalty(trace))
    }

    @Test fun scaleAndStationaryPaths() {
        val a = GlidePathMatcher(path(0, 0, 90, 100), 100f)
        val b = GlidePathMatcher(path(0, 0, 180, 200), 200f)
        assertEquals(a.penalty(path(0, 0, 100, 100)), b.penalty(path(0, 0, 200, 200)), 1e-6)
        assertEquals(0.0, GlidePathMatcher(path(0, 0), 100f).penalty(path(0, 0, 0, 0)))
    }

    @Test fun enhancedModeRecoversFourthNearestEndKeyAndKeepsBestWordFirst() {
        val keys = "abcdef".mapIndexed { i, letter ->
            TextKey(TextKeyData(type = KeyType.CHARACTER, code = letter.code, label = letter.toString())).apply {
                visibleBounds.left = 100f * i
                visibleBounds.right = 100f * (i + 1)
                visibleBounds.bottom = 100f
            }
        }
        val classifier = StatisticalGlideTypingClassifier(object : StatisticalGlideTypingClassifier.Vocabulary {
            override fun words(subtype: Subtype) = listOf("ad", "af", "ac")
            override fun frequency(subtype: Subtype, word: String) = 0.5
        })
        classifier.setLayout(keys, Subtype.DEFAULT)
        classifier.addGesturePoint(GlideTypingGesture.Detector.Position(50f, 50f))
        classifier.addGesturePoint(GlideTypingGesture.Detector.Position(360f, 50f))
        val snapshot = requireNotNull(classifier.snapshot())
        assertEquals(listOf("ad"), classifier.getSuggestions(snapshot, 8))
        val matches = classifier.getMatches(snapshot, 8, enhanced = true)
        assertEquals(listOf("ad", "ac", "af"), matches.map { it.word })
        assertTrue(matches.all { it.logScore.isFinite() })
        assertEquals(listOf(matches.first()), classifier.getMatches(snapshot, 1, enhanced = true))
    }
}
