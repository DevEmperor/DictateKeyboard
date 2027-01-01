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
import kotlin.test.assertFalse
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

    // --- What belongs to it ----------------------------------------------------------------------

    /**
     * What Gboard's window takes touches in while it floats on Android 15: itself, and the strip at the bottom of the
     * screen with the navigation handle. The two together are as wide as the screen.
     */
    @Test
    fun `the strip for the navigation is no part of a floating keyboard`() {
        val floating = KeyboardBounds(windowId = 7, left = 103, top = 1392, right = 1080, bottom = 2169)
        val navigation = KeyboardBounds(windowId = 7, left = 0, top = 2337, right = 1080, bottom = 2400)

        assertEquals(floating, KeyboardBounds.of(listOf(floating, navigation)))
    }

    /** A hint over the keys widens the window upwards, and the button is not to lie on the hint. */
    @Test
    fun `parts that touch are one keyboard`() {
        val hint = KeyboardBounds(windowId = 7, left = 660, top = 1396, right = 1072, bottom = 1500)
        val tip = KeyboardBounds(windowId = 7, left = 990, top = 1500, right = 1050, bottom = 1517)
        val keys = KeyboardBounds(windowId = 7, left = 0, top = 1517, right = 1080, bottom = 2400)

        assertEquals(keys.copy(top = 1396), KeyboardBounds.of(listOf(hint, tip, keys)))
        assertEquals(keys, KeyboardBounds.of(listOf(keys)))
        assertNull(KeyboardBounds.of(emptyList()))
    }

    /** A strip along the side of the screen is taller than the keys, and still not where the button belongs. */
    @Test
    fun `a part away from the keys does not move the edge`() {
        val strip = KeyboardBounds(windowId = 7, left = 1060, top = 63, right = 1080, bottom = 1400)
        val keys = KeyboardBounds(windowId = 7, left = 0, top = 1517, right = 1080, bottom = 2400)

        assertEquals(keys, KeyboardBounds.of(listOf(strip, keys)))
    }

    // --- Sliding in and out ----------------------------------------------------------------------

    private fun fold(top: Int, height: Int = 879, windowId: Int = 7) =
        KeyboardBounds(windowId, left = 0, top = top, right = 1080, bottom = top + height)

    /** What [KeyboardSlide] makes of each report in turn. */
    private fun KeyboardSlide.placesFor(vararg reports: KeyboardBounds?, displayHeight: Int = 2520) =
        reports.map { see(it, displayHeight); keyboard }

    /** Gboard on a 2400 px display: reported at full height all the way up, its lower part below the display. */
    @Test
    fun `a keyboard sliding in counts as if it were in its place`() {
        val slide = KeyboardSlide()
        val places = slide.placesFor(
            fold(2362, 883), fold(1684, 883), fold(1565, 883), fold(1518, 883),
            displayHeight = 2400,
        )

        assertEquals(List(4) { fold(1517, 883) }, places)
        assertFalse(slide.see(fold(1517, 883), displayHeight = 2400), "it has arrived")
        assertEquals(fold(1517, 883), slide.keyboard)
    }

    /** As recorded: Samsung's rests 150 px above the bottom, and is gone for a moment before it slides in. */
    @Test
    fun `a keyboard seen before goes straight to where it stood the last time`() {
        val slide = KeyboardSlide()
        slide.placesFor(fold(1491), null)

        val places = slide.placesFor(fold(2482), null, fold(1670), fold(1635), fold(1491))

        assertEquals(List(5) { fold(1491) }, places)
    }

    /** A keyboard gets a new window with every start, and must still be found again by its place. */
    @Test
    fun `the place is kept for the same keyboard in a new window`() {
        val slide = KeyboardSlide()
        slide.placesFor(fold(1491), null)

        assertEquals(listOf<KeyboardBounds?>(fold(1491, windowId = 8)), slide.placesFor(fold(1800, windowId = 8)))
    }

    @Test
    fun `a keyboard that has stood there and is gone is closed`() {
        val slide = KeyboardSlide()

        assertEquals(listOf(fold(1491), fold(1491), null), slide.placesFor(fold(1491), fold(2494), null))
        assertFalse(slide.see(null, 2520), "nothing left to wait for")
    }

    /** It was opened and closed again before it was up. */
    @Test
    fun `a keyboard that stays away is closed after all`() {
        val slide = KeyboardSlide()
        slide.placesFor(fold(1491), null, fold(2482))

        assertTrue(slide.see(null, 2520))
        slide.settle(null)

        assertNull(slide.keyboard)
        assertFalse(slide.see(null, 2520))
    }

    /** A floating keyboard put down further below looks the same as one on its way up, except that it stays there. */
    @Test
    fun `a keyboard that stays lower is there after all`() {
        val slide = KeyboardSlide()
        slide.placesFor(fold(700))

        assertTrue(slide.see(fold(1200), 2520))
        slide.settle(fold(1200))

        assertEquals(fold(1200), slide.keyboard)
        assertFalse(slide.see(fold(1200), 2520), "it was waited for already")
    }

    /** The emoji panel, a row of suggestions: nothing slides, the keyboard is another one in size. */
    @Test
    fun `a keyboard that changes its height is followed at once`() {
        val slide = KeyboardSlide()
        slide.placesFor(fold(1491))

        assertFalse(slide.see(fold(1591, 779), 2520))
        assertEquals(fold(1591, 779), slide.keyboard)
        assertFalse(slide.see(fold(1391, 979), 2520))
        assertEquals(fold(1391, 979), slide.keyboard)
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
