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

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The floating button on the top edge of the keyboard (issue #541).
 *
 * The bounds are what Android 13 reported for the real keyboards on a 1080 x 2340 screen: Gboard's top edge
 * at 1430, SwiftKey's at 1218, and the whole screen for a keyboard built on Android's own while the accent
 * popup of a key is open.
 */
class BubbleDockTest {

    private val gboard = KeyboardBounds(windowId = 7, left = 0, top = 1430, right = 1080, bottom = 2221)
    private val swiftKey = KeyboardBounds(windowId = 9, left = 0, top = 1218, right = 1080, bottom = 2221)

    private fun KeyboardBounds.fullScreen() = copy(top = 0, bottom = 2340)

    private fun area(
        keyboard: KeyboardBounds,
        width: Int = 140,
        height: Int = 140,
        inset: Int = 0,
        screenWidth: Int = 1080,
        screenHeight: Int = 2221,
    ) = BubbleDock.area(
        left = keyboard.left,
        top = keyboard.top,
        right = keyboard.right,
        bubbleWidth = width,
        bubbleHeight = height,
        inset = inset,
        gap = 10,
        maxX = screenWidth - width,
        maxY = screenHeight - height,
    )

    // --- Which keyboard --------------------------------------------------------------------------

    @Test
    fun `no keyboard is nothing to dock to`() {
        assertNull(BubbleDock.keyboardFrom(reported = null, current = gboard, screenHeight = 2340))
    }

    @Test
    fun `a keyboard that changes its height or is replaced by another is followed`() {
        val taller = gboard.copy(top = 1200)
        assertEquals(taller, BubbleDock.keyboardFrom(taller, current = gboard, screenHeight = 2340))
        assertEquals(swiftKey, BubbleDock.keyboardFrom(swiftKey, current = gboard, screenHeight = 2340))
    }

    /** The accent popup: the keyboard claims the screen for touches, and has not moved at all. */
    @Test
    fun `the button stays put while the same keyboard claims the whole screen`() {
        assertEquals(gboard, BubbleDock.keyboardFrom(gboard.fullScreen(), current = gboard, screenHeight = 2340))
        // Gboard while it is being resized, which leaves out the system bars.
        val resizing = gboard.copy(top = 59)
        assertEquals(gboard, BubbleDock.keyboardFrom(resizing, current = gboard, screenHeight = 2340))
    }

    /** A floating keyboard dragged to the top of the screen still has an edge, near the top as it may be. */
    @Test
    fun `a floating keyboard is followed to the top of the screen`() {
        val atTheTop = KeyboardBounds(windowId = 7, left = 30, top = 60, right = 870, bottom = 790)
        assertEquals(atTheTop, BubbleDock.keyboardFrom(atTheTop, current = gboard, screenHeight = 2340))
        val inLandscape = atTheTop.copy(top = 59, bottom = 875)
        assertEquals(inLandscape, BubbleDock.keyboardFrom(inLandscape, current = null, screenHeight = 1080))
    }

    /** The landscape keyboard that covers the app: there is no edge, so the button is at its own place. */
    @Test
    fun `a full-screen keyboard is nothing to dock to`() {
        assertNull(BubbleDock.keyboardFrom(gboard.fullScreen(), current = null, screenHeight = 2340))
        assertNull(BubbleDock.keyboardFrom(gboard.fullScreen(), current = swiftKey, screenHeight = 2340))
    }

    @Test
    fun `a window without an extent is nothing to dock to`() {
        assertNull(BubbleDock.keyboardFrom(gboard.copy(bottom = 1430), current = null, screenHeight = 2340))
        assertNull(BubbleDock.keyboardFrom(gboard.copy(right = 0), current = null, screenHeight = 2340))
    }

    // --- Where on it -----------------------------------------------------------------------------

    @Test
    fun `the button reaches from just above the edge to just below it`() {
        val area = area(gboard)
        assertEquals(1430 - 10, area.top + 140, "above, its bottom is the gap away from the edge")
        assertEquals(1430 + 10, area.top + area.travelY, "below, its top is")
    }

    /** The glow designs carry an empty margin around what the user sees, and it is not part of the gap. */
    @Test
    fun `the gap is measured to the shape and not to its empty margin`() {
        val plain = area(gboard)
        val glowing = area(gboard, width = 140 + 2 * 30, height = 140 + 2 * 30, inset = 30)
        assertEquals(plain.top, glowing.top + 30)
        assertEquals(plain.top + plain.travelY, glowing.top + glowing.travelY + 30)
    }

    @Test
    fun `a keyboard that grows takes the button up by as much`() {
        val place = BubbleAnchor.DockDefault
        val before = area(gboard)
        val after = area(swiftKey)
        assertEquals(
            swiftKey.top - gboard.top,
            (after.top + place.toY(after.travelY)) - (before.top + place.toY(before.travelY)),
        )
    }

    /** One-handed or floating: the edge is as long as the keyboard is wide, wherever it stands. */
    @Test
    fun `the button stays on a keyboard narrower than the screen`() {
        val floating = KeyboardBounds(windowId = 7, left = 200, top = 900, right = 900, bottom = 1500)
        val area = area(floating)
        assertEquals(200, area.left)
        assertEquals(900, area.left + area.travelX + 140)
    }

    @Test
    fun `the button never leaves the screen`() {
        // Hanging over the right and the bottom edge, as a floating keyboard can be dragged to.
        val halfOut = KeyboardBounds(windowId = 7, left = 1000, top = 2200, right = 1700, bottom = 2800)
        val area = area(halfOut)
        assertEquals(1080, area.left + area.travelX + 140)
        assertTrue(area.top + area.travelY + 140 <= 2221)
        // And a button wider than the keyboard has one place on it instead of a negative range.
        assertEquals(0, area(gboard.copy(left = 500, right = 600)).travelX)
    }

    /** The place is kept across restarts; what cannot be read falls back to the default instead of failing. */
    @Test
    fun `a place on the edge survives the way through the preferences`() {
        val place = BubbleAnchor.capture(x = 300, y = 60, maxX = 940, maxY = 160)
        assertEquals(place, BubbleAnchor.Serializer.deserialize(BubbleAnchor.Serializer.serialize(place)))
        assertNull(BubbleAnchor.Serializer.deserialize("not an anchor"))
    }
}
