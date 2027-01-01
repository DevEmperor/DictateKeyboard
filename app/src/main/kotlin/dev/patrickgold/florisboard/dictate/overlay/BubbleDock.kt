/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package dev.patrickgold.florisboard.dictate.overlay

/**
 * The visible part of an on-screen keyboard, any keyboard, in pixels of the display: what the accessibility
 * service is told about its window. [windowId] tells one keyboard window from the next.
 */
data class KeyboardBounds(
    val windowId: Int,
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
) {
    private val area: Long get() = (right - left).toLong() * (bottom - top)

    /** Whether this is the same spot on the display as [other], whatever window it is of. */
    fun samePlaceAs(other: KeyboardBounds?): Boolean = other != null &&
        left == other.left && top == other.top && right == other.right && bottom == other.bottom

    /** Whether this could be the keyboard at [place], further down. */
    fun isBelow(place: KeyboardBounds): Boolean =
        top > place.top && left == place.left && right == place.right && bottom - top == place.bottom - place.top

    companion object {
        /**
         * The keyboard among the [parts] its window takes touches in: the largest one, and whatever joins it above
         * or below. A floating keyboard has another part at the bottom of the screen on Android 15, for the
         * navigation handle, and with that one included it would seem to be as wide as the screen.
         */
        fun of(parts: List<KeyboardBounds>): KeyboardBounds? {
            var keyboard = parts.maxByOrNull { it.area } ?: return null
            val others = (parts - keyboard).toMutableList()
            while (true) {
                val next = others.find { it.top <= keyboard.bottom && it.bottom >= keyboard.top } ?: return keyboard
                others -= next
                keyboard = keyboard.copy(
                    left = minOf(keyboard.left, next.left),
                    top = minOf(keyboard.top, next.top),
                    right = maxOf(keyboard.right, next.right),
                    bottom = maxOf(keyboard.bottom, next.bottom),
                )
            }
        }
    }
}

/**
 * Tells where a keyboard that is sliding in or out belongs (issue #541).
 *
 * A keyboard reports its window all the way up, at full height and in steps of up to a quarter of a second. The button
 * is to go to the keyboard's place in one move and not to follow it there. Where that place is, a keyboard on its way
 * does not say: Gboard ends at the bottom of the display, Samsung's 150 px above it. But it is where a keyboard of the
 * same size stood the last time, and until one has, the bottom of the display is a fair guess.
 */
class KeyboardSlide {
    /** The keyboard in its place, or null when there is none. */
    var keyboard: KeyboardBounds? = null
        private set

    /** The last place a keyboard has come to a stand at. */
    private var stood: KeyboardBounds? = null

    /** Whether [keyboard] has come to a stand, and is not just expected to. */
    private var arrived = false

    /**
     * Takes in what the keyboard reports, on a display of [displayHeight].
     *
     * Returns true when that is most likely not the last word, and [keyboard] is where it should end up. If nothing
     * else is reported for a while, it was the last word after all, and is to be passed to [settle].
     */
    fun see(seen: KeyboardBounds?, displayHeight: Int): Boolean {
        val last = stood
        when {
            // Samsung's keyboard is gone again for a moment right after it has appeared.
            seen == null -> if (keyboard != null && !arrived) return true
            seen.samePlaceAs(last) -> Unit
            last != null && seen.isBelow(last) -> {
                keyboard = last.copy(windowId = seen.windowId)
                return true
            }
            seen.bottom > displayHeight -> {
                val below = seen.bottom - displayHeight
                keyboard = seen.copy(top = seen.top - below, bottom = seen.bottom - below)
                return true
            }
        }
        settle(seen)
        return false
    }

    /** Takes [seen] for what it is: this is where the keyboard stands, or that there is none. */
    fun settle(seen: KeyboardBounds?) {
        keyboard = seen
        arrived = seen != null
        if (seen != null) stood = seen
    }
}

/**
 * Where the floating button can be: its top left corner goes from ([left], [top]) as far as [travelX] and
 * [travelY]. A [BubbleAnchor] is a share of that travel, so one rule places the button on the whole screen and
 * along the top edge of a keyboard alike.
 */
data class BubbleArea(
    val left: Int,
    val top: Int,
    val travelX: Int,
    val travelY: Int,
)

/** The floating button docked to the keyboard (issue #541): it sits on its top edge and goes where that goes. */
object BubbleDock {

    /**
     * The keyboard to dock to, out of what the service has just [reported] and the one docked to so far
     * ([current]), or null when the button goes to its own place on the screen.
     *
     * A keyboard that takes (nearly) all of the [screenHeight] has no edge to sit on. That is either the
     * full-screen keyboard some apps get in landscape, which is nothing to dock to, or the keyboard from a
     * moment ago: several claim the whole screen for touches for a while, the ones built on Android's own as
     * long as the accent popup of a key is open, Gboard while it is being resized. Nothing has moved then, and
     * neither must the button. A keyboard only becomes a full-screen one when the screen turns, and that starts
     * over without a [current].
     */
    fun keyboardFrom(reported: KeyboardBounds?, current: KeyboardBounds?, screenHeight: Int): KeyboardBounds? = when {
        reported == null || reported.right <= reported.left || reported.bottom <= reported.top -> null
        reported.bottom - reported.top < screenHeight * WHOLE_SCREEN -> reported
        reported.windowId == current?.windowId -> current
        else -> null
    }

    /**
     * From how much of the display's height on a keyboard counts as taking all of it. Between what was seen: 92 %
     * for one that leaves out the system bars, 76 % for Gboard's floating keyboard in landscape.
     */
    private const val WHOLE_SCREEN = 0.85f

    /**
     * The button's room along the top edge of a keyboard that goes from [left] to [right] with its edge at [top].
     *
     * Sideways that is the width of the keyboard. Upwards it reaches from sitting just above the edge to sitting
     * just below it, [gap] away from it either way, measured to the shape the user sees ([inset] is the empty
     * margin around that). It always stays at the edge, and still can be moved off whatever it covers: the send
     * button of a messenger above the edge, or a toolbar below it.
     *
     * All of it in the coordinates the button's window uses. ([maxX], [maxY]) is as far as the button's corner can
     * go without leaving the screen.
     */
    fun area(
        left: Int,
        top: Int,
        right: Int,
        bubbleWidth: Int,
        bubbleHeight: Int,
        inset: Int,
        gap: Int,
        maxX: Int,
        maxY: Int,
    ): BubbleArea {
        val x = left.coerceIn(0, maxX)
        val above = (top - gap + inset - bubbleHeight).coerceIn(0, maxY)
        val below = (top + gap - inset).coerceIn(above, maxY)
        return BubbleArea(
            left = x,
            top = above,
            travelX = (right - bubbleWidth).coerceIn(x, maxX) - x,
            travelY = below - above,
        )
    }
}
