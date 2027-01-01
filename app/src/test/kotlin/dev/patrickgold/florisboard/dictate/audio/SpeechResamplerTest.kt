/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.dictate.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** What a file at another rate sounds like once it is at ours. */
class SpeechResamplerTest {

    private fun resampled(input: FloatArray, srcRate: Int, dstRate: Int = 16_000): FloatArray {
        val out = ArrayList<Float>()
        val resampler = SpeechResampler(srcRate, dstRate) { block, count -> repeat(count) { out.add(block[it]) } }
        input.forEach(resampler::push)
        resampler.finish()
        return out.toFloatArray()
    }

    private fun tone(hz: Int, rate: Int, count: Int) =
        FloatArray(count) { (0.5 * sin(2 * PI * hz * it / rate)).toFloat() }

    /** The level of the middle of [samples] against the tone that went in, in dB. */
    private fun levelOf(samples: FloatArray): Double {
        val middle = samples.copyOfRange(samples.size / 4, samples.size * 3 / 4)
        val rms = sqrt(middle.sumOf { it.toDouble() * it } / middle.size)
        return 20 * log10(maxOf(rms, 1e-9) / (0.5 / sqrt(2.0)))
    }

    @Test
    fun `what 16 kHz cannot hold is left out instead of folded back into the speech`() {
        for (rate in listOf(24_000, 32_000, 44_100, 48_000, 96_000)) {
            for (hz in listOf(9_000, 10_000, 11_000, 13_000, 15_000, 20_000)) {
                if (hz >= rate / 2) continue
                val level = levelOf(resampled(tone(hz, rate, rate), rate))
                assertTrue(level < -60, "$hz Hz at $rate Hz comes out at $level dB")
            }
        }
    }

    @Test
    fun `speech comes through as it was`() {
        for (rate in listOf(8_000, 11_025, 12_000, 16_000, 22_050, 24_000, 32_000, 44_100, 48_000, 96_000)) {
            for (hz in listOf(100, 440, 1_000, 3_000, 5_000, 6_500)) {
                if (hz > rate * 0.4) continue
                val actual = resampled(tone(hz, rate, rate), rate)
                for (i in 1_000 until 15_000) {
                    val expected = 0.5 * sin(2 * PI * hz * i / 16_000)
                    assertTrue(abs(expected - actual[i]) < 2e-3, "sample $i of $hz Hz at $rate Hz")
                }
            }
        }
    }

    @Test
    fun `every position of the source counts`() {
        for (rate in listOf(8_000, 11_025, 12_000, 16_000, 22_050, 24_000, 32_000, 44_100, 48_000, 96_000)) {
            for (count in listOf(0, 1, 2, 3, 100, rate, rate + 1, rate * 2 + 7)) {
                val actual = resampled(FloatArray(count) { 0.25f }, rate)
                assertEquals((count * 16_000L + rate - 1) / rate, actual.size.toLong(), "$count samples at $rate Hz")
                // To both ends: a file neither fades in nor clicks.
                assertTrue(actual.all { abs(it - 0.25f) < 1e-5f }, "$count samples at $rate Hz")
            }
        }
    }

    @Test
    fun `the first and the last samples are those of a recording that stands still around them`() {
        for (rate in listOf(8_000, 44_100, 48_000)) {
            for (count in listOf(5, 60, 1_000, rate / 2 + 1)) {
                val input = FloatArray(count) { (0.4 * sin(it * 0.7) + 0.3 * sin(it * 0.11)).toFloat() }
                val actual = resampled(input, rate)
                // A tenth of a second is a whole number of samples at every one of these rates.
                val still = rate / 10
                val longer = resampled(FloatArray(still) { input[0] } + input + FloatArray(still) { input.last() }, rate)
                for (i in actual.indices) assertEquals(longer[i + 1_600], actual[i], 1e-5f, "sample $i of $count at $rate Hz")
            }
        }
    }

    @Test
    fun `a recording at full level stays within it`() {
        for (rate in listOf(24_000, 44_100, 48_000)) {
            val clipped = FloatArray(rate) { if (sin(2 * PI * 310 * it / rate) >= 0) 1f else -1f }
            assertTrue(resampled(clipped, rate).all { it in -1f..1f }, "$rate Hz")
        }
    }

    @Test
    fun `a recording at our rate is not touched`() {
        val input = FloatArray(20_000) { sin(it * 1.3).toFloat() }
        assertContentEquals(input, resampled(input, 16_000))
    }

    @Test
    fun `a rate no recorder writes is read all the same`() {
        for (rate in listOf(1, 7, 44_099, 1_000_003, Int.MAX_VALUE)) {
            val actual = resampled(FloatArray(5_000) { 0.25f }, rate, dstRate = if (rate < 8) 16 else 16_000)
            val dst = if (rate < 8) 16L else 16_000L
            assertEquals((5_000 * dst + rate - 1) / rate, actual.size.toLong(), "$rate Hz")
            assertTrue(actual.all { abs(it - 0.25f) < 1e-4f }, "$rate Hz")
        }
    }
}
