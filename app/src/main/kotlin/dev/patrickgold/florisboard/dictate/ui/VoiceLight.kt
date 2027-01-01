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
import androidx.compose.ui.graphics.toArgb
import dev.patrickgold.florisboard.ime.window.broughtTo
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

/**
 * What the light of the recording indicator GLOW is made of, without anything that draws: its colours, its shape
 * at a given loudness and how it gets from one state to the next. [DictateVoiceLight] puts it on the screen.
 */

/** What the light is there for right now. */
internal enum class LightMode {
    OFF,

    /** It stands at the bottom edge and rises with the voice. */
    LISTENING,

    /** The microphone is open but the recording is paused: as low as in silence, and dimmed. */
    PAUSED,

    /** The dictation is being transcribed or reworded: it runs around the keyboard. */
    WAITING,
}

/** Three shades of one accent, from the bright crest to the haze far above it. */
internal class LightShades(
    val core: Color,
    val body: Color,
    val haze: Color,
    /** Whether the light is added to what is there. On a light ground it tints instead. */
    val adds: Boolean,
    /** How much of the light there may be. Added light brings a key closer to the white writing on it. */
    val strength: Float,
)

/**
 * The shades of [accent] for a keyboard standing on [ground]. Only the hue is the user's: an accent can be
 * anything from white to black, and as it is it would either not shine or cover the letters.
 */
internal fun lightShades(accent: Color, ground: Color): LightShades {
    val adds = ground.luminance() < 0.5f
    fun shade(lightness: Float, chroma: Float) = accent.copy(alpha = 1f).broughtTo(lightness, chroma)
    return if (adds) {
        LightShades(shade(0.82f, 0.13f), shade(0.57f, 0.18f), shade(0.48f, 0.20f), adds = true, strength = 0.78f)
    } else {
        LightShades(shade(0.74f, 0.15f), shade(0.80f, 0.13f), shade(0.84f, 0.11f), adds = false, strength = 1f)
    }
}

/** Where in [lightTexture] the crest is, as a share of its height from the top. */
internal const val CREST_IN_TEXTURE = 0.6f

/**
 * How strong the light is at [above] the crest, 0 on it and 1 where it ends: a narrow seam on the crest itself,
 * and the haze that fades out over the whole way.
 */
internal fun strengthAbove(above: Float): Float {
    val left = 1f - above.coerceIn(0f, 1f)
    return 0.44f * exp(-above * 16f) + 0.52f * left * left * (3f - 2f * left)
}

/** The same [below] the crest, 1 at the edge of the keyboard. It dims, but never goes out on the way. */
internal fun strengthBelow(below: Float): Float = 0.60f + 0.36f * exp(-below.coerceIn(0f, 1f) * 4.5f)

/**
 * The light as a small picture, [width] by [height], not premultiplied. It is laid over the keyboard bent along
 * the crest. That gives a soft light of any shape without a blur, which Android cannot draw before version 12.
 */
internal fun lightTexture(shades: LightShades, width: Int, height: Int): IntArray {
    val pixels = IntArray(width * height)
    val crest = height * CREST_IN_TEXTURE
    for (y in 0 until height) {
        val row = y + 0.5f
        val strength: Float
        val whiteness: Float
        if (row < crest) {
            val above = (crest - row) / crest
            strength = strengthAbove(above)
            whiteness = exp(-above * 24f)
        } else {
            val below = (row - crest) / (height - crest)
            strength = strengthBelow(below)
            whiteness = exp(-below * 9f)
        }
        for (x in 0 until width) {
            // Two slow swells of brighter and deeper light side by side, so it does not look like a printed bar.
            val turn = 2f * PI.toFloat() * x / width
            val deep = 0.5f + 0.32f * sin(turn * 2f) + 0.18f * sin(turn * 3f + 1.1f)
            val colour = mix(mix(shades.body, shades.haze, deep), shades.core, whiteness)
            val alpha = shades.strength * strength * (1f - 0.22f * deep * (1f - whiteness))
            pixels[y * width + x] = colour.copy(alpha = alpha).toArgb()
        }
    }
    return pixels
}

private fun mix(from: Color, to: Color, share: Float): Color {
    val t = share.coerceIn(0f, 1f)
    return Color(
        red = from.red + (to.red - from.red) * t,
        green = from.green + (to.green - from.green) * t,
        blue = from.blue + (to.blue - from.blue) * t,
    )
}

/**
 * How high the crest stands at [x] (0 at the left edge, 1 at the right one), as a share of its full height, after
 * [seconds] of moving. It is an arch over the middle with two waves running through it in opposite directions,
 * and both of its ends stay down in the corners.
 */
internal fun crestAt(x: Float, seconds: Float, voice: Float): Float {
    if (x <= 0f || x >= 1f) return 0f
    val arch = sin(PI.toFloat() * x).pow(1.35f)
    val waves = 0.13f * sin(2f * PI.toFloat() * (1.15f * x - 0.42f * seconds)) +
        0.08f * sin(2f * PI.toFloat() * (2.3f * x + 0.61f * seconds))
    return (voice * arch * (0.82f + waves)).coerceIn(0f, 1f)
}

/** How far the haze reaches above the crest at [x], as a share of its full reach. Three tongues, each in its own time. */
internal fun hazeAt(x: Float, seconds: Float, voice: Float): Float {
    val turn = 2f * PI.toFloat()
    val tongues = 0.5f +
        0.24f * sin(turn * (1.6f * x - 0.17f * seconds)) +
        0.16f * sin(turn * (2.7f * x + 0.23f * seconds) + 0.9f) +
        0.10f * sin(turn * (4.1f * x - 0.31f * seconds) + 2.2f)
    val middle = 0.55f + 0.45f * sin(PI.toFloat() * x.coerceIn(0f, 1f))
    return (voice.pow(0.8f) * middle * (0.35f + 0.65f * tongues)).coerceIn(0f, 1f)
}

/**
 * The light in motion. Every value runs towards where [LightMode] wants it, so a state that changes its mind halfway,
 * or one that is over before it was all there, never makes it jump.
 */
internal class VoiceLight {
    /** Whether there is a light at the bottom at all, 0 to 1, and how loud the voice under it is. */
    var glow = 0f
        private set
    var voice = 0f
        private set

    /** The same for the one that runs around, and the share of its way it has behind it since it set off. */
    var beam = 0f
        private set
    var travelled = 0f
        private set

    /** The time the waves run by. It goes faster with the voice. */
    var seconds = 0f
        private set

    val isOut: Boolean get() = glow < GONE && beam < GONE

    /** Whether nothing but the slow waves of silence is moving, which a few pictures a second are enough for. */
    val isQuiet: Boolean get() = beam < GONE && voice < 0.02f

    /** Goes on by [dt] seconds in [mode], with the microphone at [level]. */
    fun step(dt: Float, mode: LightMode, level: Float) {
        val glowGoal = when (mode) {
            LightMode.LISTENING -> 1f
            LightMode.PAUSED -> 0.4f
            else -> 0f
        }
        val voiceGoal = if (mode == LightMode.LISTENING) level.coerceIn(0f, 1f) else 0f
        if (mode == LightMode.WAITING && beam < GONE) travelled = 0f
        // It falls before it goes out: what is seen is the light sinking to the edge and setting off from there.
        glow = towards(glow, glowGoal, dt, if (glowGoal > glow) 0.12f else 0.20f)
        voice = towards(voice, voiceGoal, dt, if (voiceGoal > voice) 0.06f else 0.15f)
        beam = towards(beam, if (mode == LightMode.WAITING) 1f else 0f, dt, if (mode == LightMode.WAITING) 0.20f else 0.13f)
        seconds += dt * (0.45f + 0.75f * voice)
        if (beam >= GONE) travelled += dt / BEAM_SECONDS
    }

    /** The light where nothing may move: there while it is wanted, and as high as in a quiet voice. */
    fun hold(mode: LightMode) {
        glow = when (mode) {
            LightMode.LISTENING -> 1f
            LightMode.PAUSED, LightMode.WAITING -> 0.4f
            LightMode.OFF -> 0f
        }
        voice = if (mode == LightMode.LISTENING) 0.3f else 0f
        beam = 0f
    }

    private fun towards(from: Float, goal: Float, dt: Float, within: Float): Float {
        val next = goal + (from - goal) * exp(-dt / within)
        return if (abs(next - goal) < 0.002f) goal else next
    }

    companion object {
        /** Below this nobody sees it any more. */
        const val GONE = 0.01f

        /** How long the light takes for one way around the keyboard. */
        const val BEAM_SECONDS = 3.0f
    }
}
