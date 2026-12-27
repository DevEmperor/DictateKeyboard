/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.ime.nlp.latin

import dev.patrickgold.florisboard.ime.text.keyboard.TextKey
import dev.patrickgold.florisboard.ime.text.keyboard.TextKeyData
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.floats.plusOrMinus
import io.kotest.matchers.shouldBe

/**
 * The unit the touch model measures in. The evaluations type on a synthetic keyboard whose keys are 1.0
 * apart; these hold the rendered one to it, which was 1.11 apart and so missed what they promised.
 */
class KeyProximityInfoTest : FunSpec({

    /** A row of keys as the layout pass leaves it: [pitch] from key to key, [gap] of it drawn as nothing. */
    fun row(letters: String, left: Float, top: Float, pitch: Float = 108f, gap: Float = 11f): List<TextKey> =
        letters.mapIndexed { i, ch ->
            TextKey(TextKeyData(code = ch.code, label = ch.toString())).apply {
                visibleBounds.left = left + i * pitch + gap / 2f
                visibleBounds.right = left + (i + 1) * pitch - gap / 2f
                visibleBounds.top = top + 10f
                visibleBounds.bottom = top + 130f
            }
        }

    fun qwerty(pitch: Float = 108f, gap: Float = 11f) =
        row("qwertyuiop", 0f, 0f, pitch, gap) + row("asdfghjkl", pitch / 2, 141f, pitch, gap) +
            row("zxcvbnm", pitch * 1.5f, 282f, pitch, gap)

    test("the next key is one key away, whatever the gap between them") {
        for (gap in listOf(0f, 11f, 40f)) {
            KeyProximityInfo.update(qwerty(gap = gap))
            KeyProximityInfo.normSqDistance('u', 'i')!! shouldBe (1f plusOrMinus 0.001f)
            KeyProximityInfo.normSqDistance('n', 'm')!! shouldBe (1f plusOrMinus 0.001f)
        }
    }

    test("a tap is measured in the same unit as the keys") {
        KeyProximityInfo.update(qwerty())
        val (x, y) = KeyProximityInfo.normalize(6.5f * 108f, 70f)!!.let { it[0] to it[1] }
        val layout = KeyProximityInfo.snapshot()!!
        layout.sqDistance(layout.indexOf('u'), x, y) shouldBe (0f plusOrMinus 0.001f)
        layout.sqDistance(layout.indexOf('i'), x, y) shouldBe (1f plusOrMinus 0.001f)
    }

    test("the gap of a split keyboard and a number row with other widths change nothing") {
        val split = row("qwert", 0f, 0f) + row("yuiop", 1400f, 0f) + row("asdfg", 0f, 141f) + row("hjkl", 1400f, 141f)
        KeyProximityInfo.update(split)
        KeyProximityInfo.normSqDistance('u', 'i')!! shouldBe (1f plusOrMinus 0.001f)
        KeyProximityInfo.update(row("1234567890", 0f, 0f, pitch = 108f) + row("qwertzuiopü", 0f, 141f, pitch = 98f))
        KeyProximityInfo.normSqDistance('u', 'i')!! shouldBe (1f plusOrMinus 0.001f)
    }

    test("one clean slip in a four-letter word is within what Space may put right") {
        KeyProximityInfo.update(qwerty())
        val slip = KeyProximityInfo.normSqDistance('u', 'i')!!
        AutoCommitGate.allows(slip, tapCount = 4, AutoCorrectStrength.BALANCED) shouldBe true
        AutoCommitGate.allows(slip, tapCount = 4, AutoCorrectStrength.CAUTIOUS) shouldBe false
    }
})
