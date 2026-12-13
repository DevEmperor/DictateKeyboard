package dev.patrickgold.florisboard.ime.text.gestures

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GlideLearningStateTest {
    @Test
    fun repeatedPicksAreDirectionalBoundedAndReversible() {
        var c = GlideCorrections().note("form", "from")
        assertEquals(0.0, c.bonus("form", "from"))
        val previous = c
        c = c.note("Form", "FROM")
        assertEquals(0.15, c.bonus("form", "from"))
        assertEquals(0.0, previous.bonus("form", "from"))
        assertEquals(0.0, c.bonus("from", "form"))
        assertEquals(0.0, c.bonus("farm", "from"))
        assertEquals(0.0, c.note("from", "form").bonus("form", "from"))
        repeat(12) { c = c.note("form", "from") }
        assertEquals(0.6, c.bonus("form", "from"))
    }

    @Test
    fun roundTripStoresFingerprintsAndScopesModelsByLayout() {
        val history = GlideLearningHistory()
        repeat(2) {
            history.update("en/qwerty", 0) { state ->
                state.copy(corrections = state.corrections.note("rejected", "preferred"))
                    .withExtra("ranker", "1,2,3")
            }
        }
        val bytes = ByteArrayOutputStream().also { history.write(DataOutputStream(it)) }.toByteArray()
        assertFalse("preferred" in bytes.decodeToString() || "rejected" in bytes.decodeToString())
        val loaded = GlideLearningHistory.load(DataInputStream(ByteArrayInputStream(bytes)))
        val en = loaded.read("en/qwerty")
        assertEquals(0.15, en.corrections.bonus("rejected", "preferred"))
        assertEquals("1,2,3", en.extras["ranker"])
        assertEquals(0.0, loaded.read("de/qwertz").corrections.bonus("rejected", "preferred"))
        assertFails { GlideLearningHistory.load(DataInputStream(ByteArrayInputStream(bytes.copyOf(7)))) }
    }

    @Test
    fun resetRejectsQueuedUpdatesAndOldStripCallbacks() {
        val history = GlideLearningHistory()
        val generation = history.read("en").generation
        assertTrue(history.update("en", generation) { it.withExtra("offset", "0.3") })
        history.clear()
        assertFalse(history.update("en", generation) { error("must not run") })
        assertTrue(history.read("en").extras.isEmpty())
        assertTrue(history.update("en", history.read("en").generation) { it.withExtra("offset", "0.2") })
    }

    @Test
    fun forgetsLeastRecentlyCorrectedPairs() {
        var c = GlideCorrections()
        repeat(257) { i -> repeat(2) { c = c.note("old", "chosen$i") } }
        assertEquals(0.0, c.bonus("old", "chosen0"))
        assertEquals(0.15, c.bonus("old", "chosen256"))
    }
}
