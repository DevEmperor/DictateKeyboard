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

package dev.patrickgold.florisboard.ime.window

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import io.kotest.core.spec.style.FunSpec
import io.kotest.datatest.withData
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.floats.plusOrMinus
import io.kotest.matchers.floats.shouldBeBetween
import io.kotest.matchers.floats.shouldBeLessThan
import io.kotest.matchers.shouldBe
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * The colour fields behind the keys of a glass theme (#378).
 *
 * Two things in that picture are not ours: the accent the user picks and the app behind the keyboard. What is
 * written on the keys has to be readable for all of them, so it is worked out here for the extremes of both.
 */
class ImeWindowGlowTest : FunSpec({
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
    val apps = mapOf("a white app" to Color.White, "a black app" to Color.Black)
    val defines = Json.parseToJsonElement(glassStylesheet().readText())
        .jsonObject["@defines"]!!.jsonObject.mapValues { it.value.jsonPrimitive.content }
    fun colour(name: String) = parseColor(defines.getValue(name))

    /**
     * Everything a key can end up standing on: over both apps, on and off the lights, at the upper edge and
     * further down, where the ground without a blur is twice as thick.
     */
    fun groundsFor(accent: Color): Map<String, Color> = buildMap {
        val ground = colour("--background")
        for ((appName, app) in apps) {
            val thin = ground.compositeOver(app)
            for ((part, pane) in listOf("above" to thin, "below" to ground.compositeOver(thin))) {
                put("$part over $appName, between the lights", pane)
                glowFields(accent, ground).forEachIndexed { index, field ->
                    put("$part over $appName, in the middle of light $index", field.color.compositeOver(pane))
                }
            }
        }
    }

    context("the writing stays readable on every accent and over every app") {
        withData(accents) { accent ->
            groundsFor(accent).flatMap { (where, ground) ->
                val key = colour("--surface").compositeOver(ground)
                listOf(
                    Triple("a letter on a key", contrast(colour("--on-surface"), key), 4.5f),
                    Triple("an icon on the ground", contrast(colour("--on-background"), ground), 4.5f),
                    Triple("a hint on a key", contrast(colour("--on-surface-variant"), key), 3f),
                ).filter { (_, ratio, needed) -> ratio < needed }.map { (what, ratio, _) -> "$what, $where: $ratio" }
            }.shouldBeEmpty()
        }
    }

    context("no light has another hue than the accent") {
        withData(mapOf("blue" to Color(0xFF30B7E6), "red" to Color(0xFFE53935), "violet" to Color(0xFF673AB7))) { accent ->
            fun hue(color: Color) = color.convert(ColorSpaces.Oklab).let { atan2(it.blue, it.green) }
            for (field in glowFields(accent, Color.Black)) {
                hue(field.color) shouldBe (hue(accent) plusOrMinus 0.06f)
            }
        }
    }

    test("the lights are at the top and do not reach the lower rows, wherever they drift to") {
        for (field in glowFields(Color.Red, Color.Black)) {
            field.y + field.driftY + field.reachY shouldBeLessThan 0.75f
        }
    }

    test("an accent without a colour brings none in") {
        glowFields(Color.Gray, Color.Black).forEach { field ->
            field.color.convert(ColorSpaces.Oklab).let { hypot(it.green, it.blue) } shouldBeLessThan 0.01f
        }
    }

    test("a light ground gets light fields, so dark writing stays readable on it") {
        glowFields(Color(0xFF30B7E6), Color.White).forEach { field ->
            contrast(Color.Black, field.color) shouldBeGreaterThan 10f
        }
    }

    test("the fields stand back where the ground lets the app through") {
        val solid = glowFields(Color.Red, Color.Black).first().color.alpha
        val clear = glowFields(Color.Red, Color.Black.copy(alpha = 0.5f)).first().color.alpha
        clear shouldBeLessThan solid
    }

    test("a field starts where it belongs, stays near it, and never jumps between two pictures") {
        for (field in glowFields(Color.Red, Color.Black)) {
            field.positionAt(0f).x shouldBe field.x
            field.positionAt(0f).y shouldBe field.y
            var last = field.positionAt(0f)
            for (step in 1..2_000) {
                val now = field.positionAt(step * 0.08f)
                (now.x - field.x).shouldBeBetween(-field.driftX, field.driftX, 0.001f)
                (now.y - field.y).shouldBeBetween(-field.driftY, field.driftY, 0.001f)
                hypot(now.x - last.x, now.y - last.y) shouldBeLessThan 0.006f
                last = now
            }
        }
    }
})

private infix fun Float.shouldBeGreaterThan(other: Float) = other shouldBeLessThan this

private fun contrast(a: Color, b: Color): Float {
    val one = a.luminance() + 0.05f
    val two = b.luminance() + 0.05f
    return max(one, two) / min(one, two)
}

private fun glassStylesheet(): File {
    val path = "src/main/assets/ime/theme/org.florisboard.themes/stylesheets/dictate_glass.json"
    return generateSequence(File(System.getProperty("user.dir") ?: ".").absoluteFile) { it.parentFile }
        .flatMap { sequenceOf(File(it, "app/$path"), File(it, path)) }
        .first { it.isFile }
}

private fun parseColor(text: String): Color {
    if (text.startsWith("#")) return Color(0xFF000000 or text.drop(1).toLong(16))
    val (red, green, blue, alpha) = text.removePrefix("rgba(").removeSuffix(")").split(",").map { it.trim().toFloat() }
    return Color(red / 255f, green / 255f, blue / 255f, alpha)
}
