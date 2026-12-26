/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.ime.text.gestures

import dev.patrickgold.florisboard.ime.core.Subtype
import dev.patrickgold.florisboard.ime.text.key.KeyType
import dev.patrickgold.florisboard.ime.text.keyboard.TextKey
import dev.patrickgold.florisboard.ime.text.keyboard.TextKeyData
import dev.patrickgold.florisboard.lib.FlorisLocale
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * The spacing between kept gesture points (issue #458).
 *
 * On the device the classifier gets its keys while the keyboard is composed, before they are laid out, so
 * every width it can see then is 0. The spacing used to be computed from that and stayed 0: every touch
 * sample was kept, and a long or slow swipe filled the gesture's 500 points and lost its end. These tests
 * hand over the keys in that order — unsized first, laid out afterwards — and swipe with a sample every
 * pixel, about what a slow finger at a 240 Hz touch rate delivers.
 */
class GlidePointSpacingTest {

    private companion object {
        const val KEY_WIDTH = 98f
        const val ROW_HEIGHT = 140f

        /** `Gesture.MAX_SIZE`: points past it are dropped. */
        const val GESTURE_CAPACITY = 500
        val ROWS = listOf("qwertzuiopü", "asdfghjklöä", "yxcvbnm")
    }

    private class Board(val keys: List<TextKey>, val subtype: Subtype) {
        fun key(letter: Char): TextKey = keys.first { it.glideCode() == letter.code }

        /** Sizes the keys the way the keyboard does after composition, a German QWERTZ on a 1080 px screen. */
        fun layOut(keyWidth: Float = KEY_WIDTH) {
            ROWS.forEachIndexed { r, row ->
                val indent = if (r == 2) 1.5f * keyWidth else 0f
                row.forEachIndexed { c, letter ->
                    key(letter).touchBounds.apply {
                        left = indent + c * keyWidth
                        top = r * ROW_HEIGHT
                        right = left + keyWidth
                        bottom = top + ROW_HEIGHT
                    }
                    key(letter).visibleBounds.applyFrom(key(letter).touchBounds).deflateBy(4f, 10f)
                }
            }
        }
    }

    private fun board(): Board {
        val keys = ROWS.flatMap { row ->
            row.map { TextKey(TextKeyData(type = KeyType.CHARACTER, code = it.code, label = it.toString())) }
        }
        return Board(keys, Subtype.DEFAULT.copy(id = 458L, primaryLocale = FlorisLocale.from("de")))
    }

    private class FixedVocabulary(private val freq: Map<String, Int>) : StatisticalGlideTypingClassifier.Vocabulary {
        override fun words(subtype: Subtype) = freq.keys.toList()
        override fun frequency(subtype: Subtype, word: String) = (freq[word] ?: 0) / 255.0
    }

    private val german = mapOf(
        "entschuldigung" to 201, "einerlei" to 156, "einladung" to 182, "wahrscheinlich" to 196,
        "winnetou" to 134, "wahrheit" to 186, "bestellung" to 168, "besteck" to 156,
    )

    /** One touch sample per pixel along straight lines through the centre of each letter's key. */
    private fun trace(board: Board, word: String): List<GlideTypingGesture.Detector.Position> {
        val out = mutableListOf<GlideTypingGesture.Detector.Position>()
        var last: Pair<Float, Float>? = null
        for (letter in word) {
            val center = board.key(letter).visibleBounds.center
            val from = last
            if (from == null) {
                out.add(GlideTypingGesture.Detector.Position(center.x, center.y))
            } else {
                val steps = maxOf(1, hypot(center.x - from.first, center.y - from.second).toInt())
                for (i in 1..steps) {
                    val t = i.toFloat() / steps
                    out.add(GlideTypingGesture.Detector.Position(
                        from.first + (center.x - from.first) * t, from.second + (center.y - from.second) * t,
                    ))
                }
            }
            last = center.x to center.y
        }
        return out
    }

    private fun StatisticalGlideTypingClassifier.swipe(points: List<GlideTypingGesture.Detector.Position>): List<String> {
        clear()
        points.forEach { addGesturePoint(it) }
        return getSuggestions(8, true).also { clear() }
    }

    @Test
    fun `a long swipe keeps its end when the keys were handed over before they had a size`() {
        val board = board()
        val glide = StatisticalGlideTypingClassifier(FixedVocabulary(german))
        glide.setLayout(board.keys, board.subtype)
        board.layOut()
        for (word in listOf("entschuldigung", "wahrscheinlich", "bestellung")) {
            val points = trace(board, word)
            check(points.size > GESTURE_CAPACITY) { "$word must exceed the gesture's capacity, has ${points.size} samples" }
            assertEquals(word, glide.swipe(points).firstOrNull(), "swiping $word with ${points.size} samples")
        }
    }

    @Test
    fun `the spacing follows the keys when they are resized`() {
        val board = board()
        val glide = StatisticalGlideTypingClassifier(FixedVocabulary(german))
        // Keys 4 px wide when handed over would otherwise pin the spacing to 1 px for good.
        board.layOut(keyWidth = 12f)
        glide.setLayout(board.keys, board.subtype)
        // The same key objects resized, as after a rotation, one-handed mode or a new keyboard height. In the app
        // setLayout runs again but returns early (same subtype, same keys), so the test does not call it.
        board.layOut()
        val points = trace(board, "entschuldigung")
        assertEquals("entschuldigung", glide.swipe(points).firstOrNull(), "swiping with ${points.size} samples")
    }

    /**
     * The length a word should have is kept per word, and a rotation moves the very same keys: a word swiped in
     * portrait has to be measured again in landscape, or its old length rules it out before it is compared.
     */
    @Test
    fun `a word swiped before is measured again when the keys have moved`() {
        val board = board()
        val glide = StatisticalGlideTypingClassifier(FixedVocabulary(german))
        glide.setLayout(board.keys, board.subtype)
        for (keyWidth in listOf(KEY_WIDTH, 2.2f * KEY_WIDTH, KEY_WIDTH)) {
            board.layOut(keyWidth)
            for (word in listOf("entschuldigung", "wahrscheinlich", "bestellung")) {
                assertEquals(word, glide.swipe(trace(board, word)).firstOrNull(), "swiping $word on keys $keyWidth px wide")
            }
        }
    }
}
