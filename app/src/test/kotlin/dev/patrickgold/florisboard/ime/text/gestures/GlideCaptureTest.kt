package dev.patrickgold.florisboard.ime.text.gestures

import dev.patrickgold.florisboard.ime.core.Subtype
import dev.patrickgold.florisboard.ime.text.gestures.GlideTypingGesture.Detector.Position
import dev.patrickgold.florisboard.ime.text.gestures.StatisticalGlideTypingClassifier.Gesture
import dev.patrickgold.florisboard.ime.text.key.KeyType
import dev.patrickgold.florisboard.ime.text.keyboard.TextKey
import dev.patrickgold.florisboard.ime.text.keyboard.TextKeyData
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class GlideCaptureTest {
    private val key = TextKey(TextKeyData(type = KeyType.CHARACTER, code = 'a'.code, label = "a"))
    private val classifier = StatisticalGlideTypingClassifier(object : StatisticalGlideTypingClassifier.Vocabulary {
        override fun words(subtype: Subtype) = listOf("a")
        override fun frequency(subtype: Subtype, word: String) = 1.0
    }).apply { setLayout(listOf(key), Subtype.DEFAULT) }

    @Test
    fun `sample live width after layout and on subsequent resize`() {
        // The detector supplies far more than the old 500-point cap. A width of 100 needs
        // only about 40 samples to preserve this 1,000-pixel path.
        for (width in listOf(100f, 200f)) {
            key.visibleBounds.apply { right = width; bottom = 120f }
            for (x in 0..1000) classifier.addGesturePoint(Position(x.toFloat(), 50f))
            val stroke = requireNotNull(classifier.snapshot()).gesture
            assertTrue(stroke.pointCount in (3800f / width).toInt()..(4200f / width).toInt())
            assertTrue(stroke.getLastX() >= 1000f - width / 4)
            classifier.clear()
        }
    }

    @Test
    fun `preview and lift are independent of new input even below minimum spacing`() {
        key.visibleBounds.apply { right = 100f; bottom = 120f }
        classifier.addGesturePoint(Position(0f, 25f))
        classifier.addGesturePoint(Position(40f, 25f))
        val preview = requireNotNull(classifier.snapshot())
        classifier.addGesturePoint(Position(80f, 25f))
        val final = requireNotNull(classifier.snapshot(Position(90f, 30f)))
        classifier.clear()
        classifier.addGesturePoint(Position(120f, 50f))
        assertEquals(40f, preview.gesture.getLastX())
        assertEquals(90f, final.gesture.getLastX())
        assertEquals(30f, final.gesture.getLastY())
        assertEquals(120f, requireNotNull(classifier.snapshot()).gesture.getFirstX())
    }

    @Test
    fun `overflow keeps both ends`() {
        val stroke = Gesture()
        for (x in 0..4500) stroke.addPoint(x.toFloat(), 0f)
        assertEquals(0f, stroke.getFirstX())
        assertEquals(4500f, stroke.getLastX())
        assertTrue(stroke.pointCount <= 500)
    }

    @Test
    fun `resample interpolates on original segments and pins both endpoints`() {
        val stroke = Gesture().apply {
            addPoint(0f, 0f)
            addPoint(2.5f, 0f)
            addPoint(2.5f, 0f)
            addPoint(2.5f, 1.5f)
        }.resample(5)
        assertEquals(5, stroke.pointCount)
        assertEquals(listOf(0f, 1f, 2f, 2.5f, 2.5f), (0..4).map(stroke::getX))
        assertEquals(listOf(0f, 0f, 0f, 0.5f, 1.5f), (0..4).map(stroke::getY))
    }

    @Test
    fun `stationary stroke and stale storage do not corrupt sample count or hash`() {
        val stroke = Gesture().apply {
            addPoint(5f, 5f)
            addPoint(5f, 5f)
        }.resample(6)
        assertEquals(6, stroke.pointCount)
        assertEquals(5f, stroke.getLastX())
        stroke.clear()
        stroke.addPoint(-0f, 1f)
        val fresh = Gesture().apply { addPoint(0f, 1f) }
        assertEquals(fresh, stroke)
        assertEquals(fresh.hashCode(), stroke.hashCode())
    }
}
