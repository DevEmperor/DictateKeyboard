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

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Docking the floating button to the keyboard (issue #541).
 *
 * The measurements are a Galaxy Z Fold7's: a cover screen of 1080 x 2520 px at 2.625 px per dp whose status
 * bar takes the first 110 px, and the Samsung keyboard reporting its outline as (0, 1491)-(1080, 2370).
 */
class BubbleDockTest {

    private val density = 2.625f
    private val bubble = 150
    private val frameW = 1080
    private val frameH = 2410
    private val margin = 42

    /** The Samsung keyboard in the coordinates the bubble is placed in, which begin below the status bar. */
    private val samsung = KeyboardOutline(left = 0, top = 1381, right = 1080, bottom = 2260)

    private fun dockOn(keyboard: KeyboardOutline?, width: Int = bubble, height: Int = bubble) =
        BubbleDock.on(keyboard, frameW, frameH, width, height, density)

    /**
     * Half above it and half below. Right above the keyboard a messenger has its Send button, and right below the
     * edge most keyboards have a row of tools: this way the button takes a little of both and all of neither.
     */
    @Test
    fun `a docked button sits astride the keyboard's top edge`() {
        val dock = assertNotNull(dockOn(samsung))

        assertEquals(1381 - bubble / 2, BubbleAnchor.Default.toDockedY(dock))
    }

    /** What the issue is about: a place on the screen covers the keys of a taller keyboard. */
    @Test
    fun `it moves along when the keyboard gets taller or shorter`() {
        val taller = assertNotNull(dockOn(samsung.copy(top = 1100)))
        val shorter = assertNotNull(dockOn(samsung.copy(top = 1700)))

        assertEquals(1100 - bubble / 2, BubbleAnchor.Default.toDockedY(taller))
        assertEquals(1700 - bubble / 2, BubbleAnchor.Default.toDockedY(shorter))
    }

    /** Apps and keyboards differ in what they have at the edge, so the distance is the user's to choose. */
    @Test
    fun `a button dropped higher or lower keeps its distance to the edge`() {
        val dock = assertNotNull(dockOn(samsung))
        val taller = assertNotNull(dockOn(samsung.copy(top = 1100)))

        val higher = BubbleAnchor.Default.captureDocked(x = 888, y = dock.level - 168, dock = dock)
        assertEquals(64f, higher.aboveKeyboardDp)
        assertEquals(taller.level - 168, higher.toDockedY(taller))

        val lower = BubbleAnchor.Default.captureDocked(x = 888, y = dock.level + 42, dock = dock)
        assertEquals(-16f, lower.aboveKeyboardDp)
        assertEquals(taller.level + 42, lower.toDockedY(taller))
    }

    /** A larger button, or a design with a border around its shape, is as much above the edge as below it. */
    @Test
    fun `the button's size does not move its centre`() {
        val large = assertNotNull(dockOn(samsung, width = 200, height = 200))

        assertEquals(1381, BubbleAnchor.Default.toDockedY(large) + 100)
    }

    /** The cover screen and the inner one differ in density, so a distance in pixels would change its look. */
    @Test
    fun `the distance is kept in dp`() {
        val dock = assertNotNull(dockOn(samsung))
        val anchor = BubbleAnchor.Default.captureDocked(x = 888, y = dock.level - 168, dock = dock)
        val inner = assertNotNull(BubbleDock.on(samsung, frameW, frameH, bubble, bubble, density = 2f))

        assertEquals(inner.level - 128, anchor.toDockedY(inner))
    }

    /** That is the row of tools. Further down there is nothing but keys, on any keyboard. */
    @Test
    fun `it goes no lower than right below the edge`() {
        val dock = assertNotNull(dockOn(samsung))

        assertEquals(1381, dock.floor)
        assertEquals(1381, BubbleAnchor.Default.copy(aboveKeyboardDp = -400f).toDockedY(dock))
    }

    /** A floating keyboard can be pushed down until little more than its edge is left. */
    @Test
    fun `it stays on the screen with a keyboard at the very bottom`() {
        val dock = assertNotNull(dockOn(samsung.copy(top = frameH - 20, bottom = frameH + 800)))

        assertEquals(frameH - bubble, dock.floor)
        assertEquals(frameH - bubble, BubbleAnchor.Default.toDockedY(dock))
    }

    @Test
    fun `a distance that does not fit ends at the top of the screen`() {
        val anchor = BubbleAnchor.Default.copy(aboveKeyboardDp = 400f)
        val landscape = assertNotNull(dockOn(samsung.copy(top = 500)))

        assertEquals(0, anchor.toDockedY(landscape))
    }

    /**
     * The place is read back at every change of app. Cut off at the top of the screen it must not be taken
     * for the user's own choice, or one visit to a screen in landscape would shorten the distance everywhere.
     */
    @Test
    fun `reading back a button nobody moved changes nothing`() {
        val anchor = BubbleAnchor(BubbleEdge.RIGHT, xFraction = 1f, yFraction = 0.4f, aboveKeyboardDp = 400f)
        val landscape = assertNotNull(dockOn(samsung.copy(top = 500)))
        val x = landscape.left + anchor.toX(landscape.travel, margin, snapToEdge = true)

        assertEquals(400f, anchor.captureDocked(x, anchor.toDockedY(landscape), landscape).aboveKeyboardDp)
    }

    /** The place without a keyboard is another one, and is there again once the keyboard is gone. */
    @Test
    fun `moving the docked button leaves its height without a keyboard alone`() {
        val dock = assertNotNull(dockOn(samsung))
        val parked = BubbleAnchor.capture(x = 888, y = 600, maxX = frameW - bubble, maxY = frameH - bubble)

        val moved = parked.captureDocked(x = 42, y = dock.floor - 100, dock = dock)

        assertEquals(parked.yFraction, moved.yFraction)
        assertEquals(BubbleEdge.LEFT, moved.edge)
    }

    /** And the other way round: a drag without a keyboard says nothing about the distance to one. */
    @Test
    fun `moving the button without a keyboard leaves its distance to the keyboard alone`() {
        val docked = BubbleAnchor.Default.copy(aboveKeyboardDp = 64f)

        val moved = docked.moved(x = 42, y = 600, maxX = frameW - bubble, maxY = frameH - bubble)

        assertEquals(64f, moved.aboveKeyboardDp)
        assertEquals(BubbleEdge.LEFT, moved.edge)
        assertEquals(600, moved.toY(frameH - bubble))
    }

    @Test
    fun `without a keyboard there is nothing to dock to`() {
        assertNull(dockOn(null))
    }

    /** What a window reports while it is being built or torn down. */
    @Test
    fun `an outline without an area is no keyboard`() {
        assertNull(dockOn(KeyboardOutline(0, 0, 0, 0)))
        assertNull(dockOn(KeyboardOutline(0, 1381, 1080, 1381)))
    }

    /** In landscape some keyboards take the whole screen and show the text themselves. */
    @Test
    fun `a keyboard with no room above it cannot be docked to`() {
        assertNull(dockOn(samsung.copy(top = 0)))
        assertNull(dockOn(samsung.copy(top = bubble / 2 - 1)))
        assertNotNull(dockOn(samsung.copy(top = bubble / 2)))
    }

    @Test
    fun `a keyboard below the screen has no edge to stand on`() {
        assertNull(dockOn(samsung.copy(top = frameH, bottom = frameH + 40)))
    }

    /** A floating keyboard has a top edge of its own length, and the button stays on it. */
    @Test
    fun `on a narrow keyboard the button moves along that keyboard's edge`() {
        val floating = KeyboardOutline(left = 200, top = 900, right = 900, bottom = 1500)
        val dock = assertNotNull(dockOn(floating))

        assertEquals(200, dock.left)
        assertEquals(700 - bubble, dock.travel)
        val right = BubbleAnchor.Default
        assertEquals(900 - margin - bubble, dock.left + right.toX(dock.travel, margin, snapToEdge = true))
        val left = right.copy(edge = BubbleEdge.LEFT)
        assertEquals(200 + margin, dock.left + left.toX(dock.travel, margin, snapToEdge = true))
    }

    /** With snapping off the place along the edge is a share of that edge, in both directions. */
    @Test
    fun `a place along a narrow keyboard's edge is read back as it was written`() {
        val dock = assertNotNull(dockOn(KeyboardOutline(left = 200, top = 900, right = 900, bottom = 1500)))

        val moved = BubbleAnchor.Default.captureDocked(x = 200 + 110, y = dock.floor, dock = dock)

        assertEquals(BubbleEdge.LEFT, moved.edge)
        assertEquals(0.2f, moved.xFraction)
        assertEquals(200 + 110, dock.left + moved.toX(dock.travel, margin, snapToEdge = false))
    }

    /** Half off the screen: a keyboard can be dragged there, the button on it must stay within reach. */
    @Test
    fun `only the part of the keyboard on the screen counts`() {
        val right = assertNotNull(dockOn(KeyboardOutline(left = 600, top = 900, right = 1300, bottom = 1500)))
        assertEquals(600, right.left)
        assertEquals(480 - bubble, right.travel)

        val left = assertNotNull(dockOn(KeyboardOutline(left = -300, top = 900, right = 400, bottom = 1500)))
        assertEquals(0, left.left)
        assertEquals(400 - bubble, left.travel)

        assertNull(dockOn(KeyboardOutline(left = 1080, top = 900, right = 1780, bottom = 1500)))
    }

    /**
     * What Gboard's window takes touches in while it floats on Android 15: itself, and the strip at the bottom of the
     * screen with the navigation handle. The two together are as wide as the screen.
     */
    @Test
    fun `the strip for the navigation is no part of a floating keyboard`() {
        val floating = KeyboardOutline(left = 103, top = 1392, right = 1080, bottom = 2169)
        val navigation = KeyboardOutline(left = 0, top = 2337, right = 1080, bottom = 2400)

        assertEquals(floating, KeyboardOutline.of(listOf(floating, navigation)))
    }

    /** A hint over the keys widens the window upwards, and the button is not to lie on the hint. */
    @Test
    fun `parts that touch are one keyboard`() {
        val hint = KeyboardOutline(left = 660, top = 1396, right = 1072, bottom = 1500)
        val tip = KeyboardOutline(left = 990, top = 1500, right = 1050, bottom = 1517)
        val keys = KeyboardOutline(left = 0, top = 1517, right = 1080, bottom = 2400)

        assertEquals(KeyboardOutline(0, 1396, 1080, 2400), KeyboardOutline.of(listOf(hint, tip, keys)))
        assertEquals(keys, KeyboardOutline.of(listOf(keys)))
        assertNull(KeyboardOutline.of(emptyList()))
    }

    /** A strip along the side of the screen is taller than the keys, and still not where the button belongs. */
    @Test
    fun `a part away from the keys does not move the edge`() {
        val strip = KeyboardOutline(left = 1060, top = 63, right = 1080, bottom = 1400)
        val keys = KeyboardOutline(left = 0, top = 1517, right = 1080, bottom = 2400)

        assertEquals(keys, KeyboardOutline.of(listOf(strip, keys)))
    }

    /** The keyboard is measured on the display, the button placed below its status bar and beside its cutout. */
    @Test
    fun `an outline can be told from another corner`() {
        val onDisplay = KeyboardOutline(left = 200, top = 1491, right = 1000, bottom = 2370)

        assertEquals(KeyboardOutline(left = 110, top = 1381, right = 910, bottom = 2260), onDisplay.relativeTo(90, 110))
    }

    /** The open pill is wider than a small floating keyboard. */
    @Test
    fun `a button wider than the keyboard still has a place`() {
        val floating = KeyboardOutline(left = 200, top = 900, right = 500, bottom = 1500)
        val dock = assertNotNull(dockOn(floating, width = 400))

        assertEquals(0, dock.travel)
        assertTrue(dock.left + 400 <= frameW)
    }

    /** Near the right wall the edge can begin where the open pill no longer fits. */
    @Test
    fun `a button wider than the keyboard is kept on the screen`() {
        val floating = KeyboardOutline(left = 780, top = 900, right = 1080, bottom = 1500)
        val dock = assertNotNull(dockOn(floating, width = 400))

        assertEquals(frameW - 400, dock.left)
    }

    /** There is one place for it then, which is as much on the left as on the right. */
    @Test
    fun `a keyboard too narrow to move along keeps the side as it was`() {
        val dock = assertNotNull(dockOn(KeyboardOutline(left = 200, top = 900, right = 500, bottom = 1500), width = 400))

        for (edge in BubbleEdge.entries) {
            val anchor = BubbleAnchor(edge, xFraction = 0.3f, yFraction = 0.4f)
            val read = anchor.captureDocked(dock.left, anchor.toDockedY(dock), dock)
            assertEquals(anchor, read)
        }
    }

    /** Positions stored before this existed have no distance in them, and the list must not be lost over it. */
    @Test
    fun `a position stored by an earlier version can still be read`() {
        val stored = """{"edge":"LEFT","xFraction":0.0,"yFraction":0.25}"""

        assertEquals(BubbleAnchor(BubbleEdge.LEFT, 0f, 0.25f, aboveKeyboardDp = 0f), Json.decodeFromString(stored))
    }

    /** Whoever never docks the button keeps a list that the version before this one can read. */
    @Test
    fun `a position without a distance is stored as before`() {
        val stored = Json.encodeToString(BubbleAnchor(BubbleEdge.LEFT, 0f, 0.25f))

        assertEquals("""{"edge":"LEFT","xFraction":0.0,"yFraction":0.25}""", stored)
    }

    // --- Sliding in and out ----------------------------------------------------------------------

    private fun fold(top: Int, height: Int = 879) =
        KeyboardOutline(left = 0, top = top, right = 1080, bottom = top + height)

    /** What [KeyboardSlide] makes of each report in turn. */
    private fun KeyboardSlide.placesFor(vararg reports: KeyboardOutline?, displayHeight: Int = 2520) =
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
        assertEquals(listOf<KeyboardOutline?>(fold(1200)), slide.placesFor(fold(1200)))
    }

    @Test
    fun `a keyboard that stays partly below the display is taken as it is`() {
        val slide = KeyboardSlide()

        assertTrue(slide.see(fold(1800), 2520))
        slide.settle(fold(1800))

        assertFalse(slide.see(fold(1800), 2520))
        assertEquals(fold(1800), slide.keyboard)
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

    /** A place is only good for a keyboard of the size that stood there. */
    @Test
    fun `another keyboard is not sent to the last one's place`() {
        val slide = KeyboardSlide()
        slide.placesFor(fold(1491), null)

        assertEquals(listOf<KeyboardOutline?>(fold(2520 - 700, 700)), slide.placesFor(fold(2400, 700)))
    }

    /** A slide goes straight up or down. */
    @Test
    fun `a floating keyboard moved to the side is followed at once`() {
        val slide = KeyboardSlide()
        slide.placesFor(KeyboardOutline(left = 100, top = 700, right = 800, bottom = 1200))
        val aside = KeyboardOutline(left = 300, top = 900, right = 1000, bottom = 1400)

        assertFalse(slide.see(aside, 2520))
        assertEquals(aside, slide.keyboard)
    }

    /** Dragged up, a floating keyboard is higher than it was, which no keyboard is on its way in. */
    @Test
    fun `a keyboard moved higher is followed at once`() {
        val slide = KeyboardSlide()
        slide.placesFor(fold(1200))

        assertFalse(slide.see(fold(700), 2520))
        assertEquals(fold(700), slide.keyboard)
    }
}
