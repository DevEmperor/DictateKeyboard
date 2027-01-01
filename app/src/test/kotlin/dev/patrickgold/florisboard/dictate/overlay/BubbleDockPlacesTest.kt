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

/** One place on the keyboard's edge for each screen, with the four screens of a Galaxy Z Fold7. */
class BubbleDockPlacesTest {

    private val cover = ScreenSize(1080, 2520)
    private val coverTurned = ScreenSize(2520, 1080)
    private val inner = ScreenSize(1968, 2184)
    private val innerTurned = ScreenSize(2184, 1968)
    private val screens = listOf(cover, coverTurned, inner, innerTurned)

    private fun at(x: Float) = BubbleAnchor(if (x < 0.5f) BubbleEdge.LEFT else BubbleEdge.RIGHT, x, yFraction = 0.5f)

    @Test
    fun `each screen has the place the button was moved to on it`() {
        val places = screens.foldIndexed(BubbleDockPlaces.Empty) { i, all, screen -> all.with(screen, at(i * 0.25f)) }
        assertEquals(listOf(at(0f), at(0.25f), at(0.5f), at(0.75f)), screens.map { places.on(it) })
    }

    @Test
    fun `screens that share one side are two screens`() {
        val places = BubbleDockPlaces.Empty.with(ScreenSize(1080, 2400), at(0.1f)).with(cover, at(0.8f))
        assertEquals(at(0.1f), places.on(ScreenSize(1080, 2400)))
        assertEquals(at(0.8f), places.on(cover))
    }

    @Test
    fun `a screen it was not moved on has the place chosen last`() {
        val places = BubbleDockPlaces.Empty.with(inner, at(0.3f)).with(cover, at(0.6f))
        assertEquals(at(0.6f), places.on(innerTurned))
        assertEquals(at(0.9f), places.with(inner, at(0.9f)).on(innerTurned))
    }

    @Test
    fun `it begins at the end of the edge on every screen`() {
        for (screen in screens) assertEquals(BubbleAnchor.DockDefault, BubbleDockPlaces.Empty.on(screen))
    }

    @Test
    fun `moving it again on a screen changes only that one`() {
        val places = BubbleDockPlaces.Empty.with(cover, at(0.1f)).with(inner, at(0.2f)).with(cover, at(0.8f))
        assertEquals(at(0.8f), places.on(cover))
        assertEquals(at(0.2f), places.on(inner))
        assertEquals(2, places.places.size)
    }

    /** A change of resolution or an external display is a new screen each time, and nothing else clears them away. */
    @Test
    fun `of many screens the ones it was moved on last are kept`() {
        var places = BubbleDockPlaces.Empty.with(inner, at(0.2f)).with(cover, at(0.4f))
        repeat(BubbleDockPlaces.MAX_SCREENS - 1) { places = places.with(ScreenSize(100 + it, 200), at(0.9f)) }
        assertEquals(BubbleDockPlaces.MAX_SCREENS, places.places.size)
        assertEquals(at(0.4f), places.on(cover))
        assertEquals(at(0.9f), places.on(inner))
    }

    @Test
    fun `the places survive the way through the preferences`() {
        val places = BubbleDockPlaces.Empty.with(cover, at(0.3f)).with(inner, at(0.7f))
        val read = BubbleDockPlaces.Serializer.deserialize(BubbleDockPlaces.Serializer.serialize(places))
        assertEquals(places, read)
    }

    @Test
    fun `places that cannot be read are as good as none`() {
        for (text in listOf("", "{", """{"edge":"RIGHT","xFraction":1.0,"yFraction":1.0}""")) {
            assertEquals(BubbleDockPlaces.Empty, BubbleDockPlaces.Serializer.deserialize(text))
        }
    }
}
