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
)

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
