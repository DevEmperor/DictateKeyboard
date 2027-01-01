/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.dictate.overlay

/**
 * What the on-screen keyboard covers, as its window reports it to the accessibility service. That is the part
 * which takes touches, so a keyboard whose window is larger than what one sees of it is measured by what one sees.
 */
data class KeyboardOutline(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    /** The same outline measured from another corner than the display's. */
    fun relativeTo(x: Int, y: Int) = KeyboardOutline(left - x, top - y, right - x, bottom - y)

    val area: Int get() = (right - left) * (bottom - top)

    companion object {
        /**
         * The keyboard among the [parts] its window takes touches in: the largest one, and whatever joins it above or
         * below. A floating keyboard has another part at the bottom of the screen, for the navigation, and with that
         * one included it would seem to be as wide as the screen.
         */
        fun of(parts: List<KeyboardOutline>): KeyboardOutline? {
            var keyboard = parts.maxByOrNull { it.area } ?: return null
            val others = (parts - keyboard).toMutableList()
            while (true) {
                val next = others.find { it.top <= keyboard.bottom && it.bottom >= keyboard.top } ?: return keyboard
                others -= next
                keyboard = KeyboardOutline(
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
 * The top edge of the keyboard, as the place the floating button is docked to (issue #541).
 *
 * A place on the screen knows nothing of the keyboard. The button covers keys when the keyboard is a tall one and
 * hangs in the middle of the text when it is not. Docked, it is placed from the keyboard's edge instead, and goes
 * where that edge goes.
 *
 * Unless the user has moved it, the button sits astride the edge. Standing on it, it would cover what messengers have
 * right above the keyboard, which is their Send button. Right below the edge most keyboards have a row of tools. Half
 * and half it leaves enough of both to be seen and to be hit.
 *
 * Free of Android types for the same reason as [BubbleAnchor]: it is arithmetic.
 *
 * @property left Where the edge begins. Not 0 on a keyboard that floats.
 * @property travel How far the button can move along the edge.
 * @property level The button's y when its centre is on the edge.
 * @property floor The lowest y the button can be dragged to: right below the edge, where it is still off the letters.
 * @property density Pixels per dp on this screen, for the distance the user has chosen ([BubbleAnchor.aboveKeyboardDp]).
 */
data class BubbleDock(val left: Int, val travel: Int, val level: Int, val floor: Int, val density: Float) {
    companion object {
        /**
         * The dock [keyboard] offers a button of [width] x [height], or null when there is none and the button
         * belongs at its place on the screen: no keyboard, one with nothing to see of it, or one whose edge is too
         * close to the top of the screen, as it is with some in landscape.
         *
         * Everything is in the coordinates the button is placed in, a frame of [frameWidth] x [frameHeight].
         */
        fun on(
            keyboard: KeyboardOutline?,
            frameWidth: Int,
            frameHeight: Int,
            width: Int,
            height: Int,
            density: Float,
        ): BubbleDock? {
            if (keyboard == null || keyboard.top >= frameHeight || keyboard.bottom <= keyboard.top) return null
            val left = keyboard.left.coerceAtLeast(0)
            val right = keyboard.right.coerceAtMost(frameWidth)
            val level = keyboard.top - height / 2
            if (right <= left || level < 0) return null
            return BubbleDock(
                // The open pill can be wider than a small keyboard; then it begins where it still fits the screen.
                left = left.coerceAtMost((frameWidth - width).coerceAtLeast(0)),
                travel = (right - left - width).coerceAtLeast(0),
                level = level,
                floor = keyboard.top.coerceAtMost((frameHeight - height).coerceAtLeast(0)),
                density = density,
            )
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
    var keyboard: KeyboardOutline? = null
        private set

    /** The last place a keyboard has come to a stand at. */
    private var stood: KeyboardOutline? = null

    /** Whether [keyboard] has come to a stand, and is not just expected to. */
    private var arrived = false

    /**
     * Takes in what the keyboard reports, on a display of [displayHeight].
     *
     * Returns true when that is most likely not the last word, and [keyboard] is where it should end up. If nothing
     * else is reported for a while, it was the last word after all, and is to be passed to [settle].
     */
    fun see(seen: KeyboardOutline?, displayHeight: Int): Boolean {
        val last = stood
        when {
            // Samsung's keyboard is gone again for a moment right after it has appeared.
            seen == null -> if (keyboard != null && !arrived) return true
            seen == last -> Unit
            last != null && seen.isBelow(last) -> {
                keyboard = last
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
    fun settle(seen: KeyboardOutline?) {
        keyboard = seen
        arrived = seen != null
        if (seen != null) stood = seen
    }

    /** Whether this could be the keyboard at [place], further down. */
    private fun KeyboardOutline.isBelow(place: KeyboardOutline): Boolean =
        top > place.top && left == place.left && right == place.right && bottom - top == place.bottom - place.top
}
