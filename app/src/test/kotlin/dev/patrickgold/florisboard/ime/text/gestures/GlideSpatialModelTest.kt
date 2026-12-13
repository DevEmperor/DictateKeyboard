/*
 * Licensed under the Apache License, Version 2.0
 */
package dev.patrickgold.florisboard.ime.text.gestures

import dev.patrickgold.florisboard.ime.core.Subtype
import dev.patrickgold.florisboard.ime.text.gestures.StatisticalGlideTypingClassifier.Gesture
import dev.patrickgold.florisboard.ime.text.gestures.StatisticalGlideTypingClassifier.Pruner
import dev.patrickgold.florisboard.ime.text.gestures.StatisticalGlideTypingClassifier.Snapshot
import dev.patrickgold.florisboard.ime.text.key.KeyType
import dev.patrickgold.florisboard.ime.text.keyboard.TextKey
import dev.patrickgold.florisboard.ime.text.keyboard.TextKeyData
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

class GlideSpatialModelTest {
    private fun trace(scale: Float = 1f, backwards: Boolean = false): Snapshot {
        val keys = "abcde".mapIndexed { i, c ->
            TextKey(TextKeyData(type = KeyType.CHARACTER, code = c.code, label = c.toString())).apply {
                visibleBounds.apply {
                    left = i * 100f * scale
                    right = left + 100f * scale
                    top = 0f
                    bottom = 100f * scale
                }
            }
        }
        val map = GlideKeyMap(keys, Locale.ENGLISH)
        val gesture = Gesture().apply {
            addPoint((if (backwards) 410f else 80f) * scale, 40f * scale)
            addPoint(250f * scale, 50f * scale)
            addPoint((if (backwards) 80f else 410f) * scale, 70f * scale)
        }
        return Snapshot(gesture, map, keys, Pruner(8.42, listOf("ace"), map), Subtype.DEFAULT)
    }

    @Test
    fun correctionsAreBoundedAndDoNotDistortTurnsOrOtherRegions() {
        val original = trace()
        val sample = GlideSpatialModel.sample(original, "ace")
        var model = GlideSpatialModel()
        repeat(3) { model = model.learn(sample) }
        assertSame(original, model.adjust(original))
        repeat(100) { model = model.learn(sample) }
        val adjusted = model.adjust(original).gesture
        assertTrue(adjusted.getFirstX() in 58f..65f)
        assertTrue(adjusted.getFirstY() in 41f..50f)
        assertTrue(adjusted.getLastX() in 425f..432f)
        assertTrue(adjusted.getLastY() in 50f..65f)
        assertEquals(250f, adjusted.getX(1))
        assertEquals(50f, adjusted.getY(1))
        assertEquals(80f, original.gesture.getFirstX())
        val reverse = trace(backwards = true)
        assertSame(reverse, model.adjust(reverse))
        val larger = model.adjust(trace(scale = 2f)).gesture
        assertEquals(2f * adjusted.getLastX(), larger.getLastX(), 0.001f)
    }

    @Test
    fun outliersAndMalformedDataHaveNoEffect() {
        val original = trace()
        var model = GlideSpatialModel.decode("bad")
        repeat(10) { model = model.learn(GlideSpatialModel.sample(original, "eca")) }
        assertSame(original, model.adjust(original))
        assertSame(original, GlideSpatialModel.decode(List(6) { "10,NaN,0" }.joinToString(";")).adjust(original))
    }

    @Test
    fun persistsOnlyAggregateOffsetsPerLayoutAndResets() {
        val history = GlideLearningHistory()
        val original = trace()
        val sample = GlideSpatialModel.sample(original, "ace")
        repeat(6) {
            history.update("en/qwerty", 0L) { state -> state.withSpatial(state.spatial.learn(sample)) }
        }
        assertTrue(history.read("en/qwerty").spatial.adjust(original).gesture.getFirstX() < 80f)
        assertSame(original, history.read("en/dvorak").spatial.adjust(original))
        history.clear()
        assertSame(original, history.read("en/qwerty").spatial.adjust(original))
    }
}
