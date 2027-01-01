package dev.patrickgold.florisboard.dictate.typing

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CzechSuggestionsTest {
    private val words = CzechSuggestions(mapOf(
        "byt" to 186, "být" to 225, "musím" to 216, "koupit" to 189,
        "rada" to 180, "řada" to 175, "ráda" to 207, "pošli" to 178,
        "příliš" to 202, "potřeba" to 185, "potřebuji" to 198,
        "potřebuju" to 204, "potřeb" to 151, "potřebujeme" to 200,
    ))

    private fun offer(w: String, prev: String? = null, limit: Int = 3) =
        words.suggest(w, prev, limit) { if (it == "musím být") 51L else 0L }

    @Test
    fun keepsRealSpellingsUnlessContextFavoursAnotherForm() {
        assertEquals("byt", offer("byt").first())
        assertEquals("byt", offer("byt", "koupit").first())
        assertEquals("být", offer("byt", "musím").first())
        assertEquals("být", offer("byt", "musim").first())
        assertEquals(listOf("rada", "ráda", "řada"), offer("rada"))
        assertEquals("byt", words.suggest("byt", "x", 3) { if (it == "x být") 1L else 0L }.first())
    }

    @Test
    fun findsAccentedPrefixesWithoutDiscardingExplicitMarks() {
        val suggestions = offer("potreb")
        assertTrue("potřebuji" in suggestions && "potřeba" in suggestions)
        assertEquals(listOf("pošli"), offer("Posli"))
        assertEquals("příliš", offer("přili").first())
        assertTrue(offer("ráda").isEmpty())
        assertTrue(offer("rádá").isEmpty())
    }

    @Test
    fun respectsBoundsAndLeavesAcronymsAndMixedCaseAlone() {
        for (x in listOf("USA", "EU", "follow-up", "eMail", "a@b", "a1b", "a", "", "a".repeat(90))) {
            assertFalse(CzechSuggestions.accepts(x))
        }
        assertEquals(listOf("rada"), offer("rada", limit = 1))
        assertTrue(offer("rada", limit = 0).isEmpty())
        assertTrue(CzechSuggestions(emptyMap()).suggest("byt", null, 3) { 0L }.isEmpty())
    }
}
