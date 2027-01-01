/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package dev.patrickgold.florisboard.dictate.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import io.kotest.core.spec.style.FunSpec
import io.kotest.datatest.withData
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.floats.plusOrMinus
import io.kotest.matchers.floats.shouldBeBetween
import io.kotest.matchers.floats.shouldBeGreaterThan
import io.kotest.matchers.floats.shouldBeLessThan
import io.kotest.matchers.shouldBe
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * The light of the recording indicator GLOW and the threads of the voice ring: everything about them that is a
 * number. The light lies over the keys, so the writing on them has to be readable through it in every accent.
 */
class VoiceLightTest : FunSpec({
    val accents = mapOf(
        "Dictate blue" to Color(0xFF30B7E6),
        "white" to Color.White,
        "black" to Color.Black,
        "red" to Color.Red,
        "yellow" to Color.Yellow,
        "green" to Color.Green,
        "deep blue" to Color.Blue,
        "grey" to Color.Gray,
    )

    context("the writing on a dark key stays readable in the light") {
        withData(accents) { accent ->
            val shades = lightShades(accent, Color(0xFF212121))
            shades.adds.shouldBeTrue()
            val contrasts = contrasts(shades, key = Color(0xFF424242), letter = Color.White)
            // Only the crest itself, a line no wider than a stroke of a letter, comes close to the white.
            contrasts.min() shouldBeGreaterThan 1.9f
            contrasts.count { it < 4.5f }.toFloat() / contrasts.size shouldBeLessThan 0.12f
        }
    }

    context("the writing on a light key stays readable in the light") {
        withData(accents) { accent ->
            val shades = lightShades(accent, Color(0xFFE0E0E0))
            shades.adds.shouldBeFalse()
            contrasts(shades, key = Color.White, letter = Color.Black).min() shouldBeGreaterThan 7f
        }
    }

    test("the crest stays down in both corners and within its height") {
        for (step in 0..200) {
            val seconds = step * 0.37f
            crestAt(0f, seconds, 1f) shouldBe 0f
            crestAt(1f, seconds, 1f) shouldBe 0f
            for (x in 0..50) {
                crestAt(x / 50f, seconds, 1f).shouldBeBetween(0f, 1f, 0f)
                hazeAt(x / 50f, seconds, 1f).shouldBeBetween(0f, 1f, 0f)
            }
        }
    }

    test("in silence there is no crest and no haze left") {
        for (x in 0..50) {
            crestAt(x / 50f, 3f, 0f) shouldBe 0f
            hazeAt(x / 50f, 3f, 0f) shouldBe 0f
        }
    }

    test("a louder voice lifts the crest") {
        for (x in 5..45) crestAt(x / 50f, 1.3f, 0.9f) shouldBeGreaterThan crestAt(x / 50f, 1.3f, 0.3f)
    }

    test("the light fades out at the top of its picture and holds to the edge of the keyboard") {
        strengthAbove(1f) shouldBe (0f plusOrMinus 0.001f)
        strengthAbove(0f) shouldBe (strengthBelow(0f) plusOrMinus 0.001f)
        var last = strengthAbove(0f)
        for (step in 1..50) strengthAbove(step / 50f).let {
            it shouldBeLessThan last
            last = it
        }
        strengthBelow(1f) shouldBeGreaterThan 0.5f
    }

    test("the recording indicator rises with the voice and sinks in silence") {
        val light = VoiceLight()
        light.isOut.shouldBeTrue()
        light.run(1f, LightMode.LISTENING, level = 0.8f)
        light.glow shouldBe 1f
        light.voice shouldBe (0.8f plusOrMinus 0.01f)
        light.beam shouldBe 0f
        light.run(1.5f, LightMode.LISTENING, level = 0f)
        light.glow shouldBe 1f
        light.voice shouldBe 0f
        light.isQuiet.shouldBeTrue()
    }

    test("at the end of the recording it sinks and sets off around the keyboard") {
        val light = VoiceLight()
        light.run(1f, LightMode.LISTENING, level = 1f)
        light.run(1.5f, LightMode.WAITING, level = 1f)
        light.glow shouldBe 0f
        light.voice shouldBe 0f
        light.beam shouldBe 1f
        light.travelled.shouldBeBetween(0.4f, 0.55f, 0f)
        light.run(1.5f, LightMode.OFF)
        light.isOut.shouldBeTrue()
        // The next one starts at the bottom again, not where the last one was when the text came.
        light.run(0.1f, LightMode.WAITING)
        light.travelled shouldBeLessThan 0.05f
    }

    test("nothing jumps, whatever follows on what") {
        val light = VoiceLight()
        val modes = listOf(
            LightMode.LISTENING, LightMode.PAUSED, LightMode.LISTENING, LightMode.WAITING, LightMode.LISTENING,
            LightMode.OFF, LightMode.WAITING, LightMode.OFF, LightMode.PAUSED, LightMode.WAITING,
        )
        for (mode in modes) repeat(7) { picture ->
            val before = listOf(light.glow, light.voice, light.beam)
            light.step(1f / 60f, mode, level = if (picture % 2 == 0) 1f else 0f)
            val after = listOf(light.glow, light.voice, light.beam)
            before.zip(after).forEach { (a, b) -> abs(a - b) shouldBeLessThan 0.26f }
        }
    }

    test("where nothing may move it stands still, and is gone when it is over") {
        val light = VoiceLight()
        light.hold(LightMode.LISTENING)
        light.glow shouldBe 1f
        light.hold(LightMode.WAITING)
        light.beam shouldBe 0f
        light.glow shouldBeGreaterThan 0f
        light.hold(LightMode.OFF)
        light.isOut.shouldBeTrue()
    }

    test("the threads of the voice ring stay on its disc and off the glyph in the middle") {
        val loudest = DictateVoiceRingView.Mood.entries.maxOf { it.bend }
        for (thread in 0 until DictateVoiceRingView.THREADS) for (step in 0..400) for (point in 0 until 24) {
            val angle = 2f * PI.toFloat() * point / 24
            val radius = DictateVoiceRingView.ringRadius(thread, angle, step * 0.11f, loudest, voice = 1f)
            // The glyph reaches a third of the way out.
            radius.shouldBeBetween(0.40f, 0.97f, 0f)
        }
    }
})

private fun VoiceLight.run(seconds: Float, mode: LightMode, level: Float = 0f) =
    repeat((seconds * 60).toInt()) { step(1f / 60f, mode, level) }

/** The contrast of [letter] on [key] everywhere in the light in full strength, mixed as the painter does it. */
private fun contrasts(shades: LightShades, key: Color, letter: Color): List<Float> {
    return lightTexture(shades, width = 16, height = 160).map { argb ->
        val light = Color(argb)
        contrast(light.over(key, shades.adds), light.over(letter, shades.adds))
    }
}

private fun Color.over(ground: Color, adds: Boolean): Color {
    fun mixed(light: Float, below: Float): Float =
        if (adds) light * alpha + below - light * alpha * below
        else min(below, light * alpha + below * (1f - alpha))
    return Color(mixed(red, ground.red), mixed(green, ground.green), mixed(blue, ground.blue))
}

private fun contrast(a: Color, b: Color): Float =
    (max(a.luminance(), b.luminance()) + 0.05f) / (min(a.luminance(), b.luminance()) + 0.05f)
