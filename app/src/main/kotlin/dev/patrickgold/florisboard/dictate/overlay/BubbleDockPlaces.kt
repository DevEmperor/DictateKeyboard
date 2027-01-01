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

import dev.patrickgold.florisboard.lib.devtools.flogError
import dev.patrickgold.jetpref.datastore.model.PreferenceSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** The size of a display the way it is being held, in pixels. */
@Serializable
data class ScreenSize(val width: Int, val height: Int)

/**
 * Where on the keyboard's edge the button sits (issue #541), one place for each screen.
 *
 * It is the same keyboard in all apps, but not on all screens. The button keeps its size while the tools and keys below
 * it move closer together, so a place between two of them on a large screen can be right on one of them on a small one,
 * or when the screen is turned. A foldable has four such screens, any other phone has two.
 *
 * In the order the places were chosen, the last one at the end, as in [BubbleAnchors].
 */
@Serializable
data class BubbleDockPlaces(val places: List<Place> = emptyList()) {
    @Serializable
    data class Place(val screen: ScreenSize, val anchor: BubbleAnchor)

    /** The place on [screen]. Where none has been chosen yet, the one chosen last on any other. */
    fun on(screen: ScreenSize): BubbleAnchor =
        (places.find { it.screen == screen } ?: places.lastOrNull())?.anchor ?: BubbleAnchor.DockDefault

    /** These places with [anchor] as the one chosen on [screen]. */
    fun with(screen: ScreenSize, anchor: BubbleAnchor): BubbleDockPlaces {
        val others = places.filter { it.screen != screen }
        return BubbleDockPlaces((others + Place(screen, anchor)).takeLast(MAX_SCREENS))
    }

    object Serializer : PreferenceSerializer<BubbleDockPlaces> {
        override fun serialize(value: BubbleDockPlaces): String = Json.encodeToString(value)

        override fun deserialize(value: String): BubbleDockPlaces {
            return try {
                Json.decodeFromString(value)
            } catch (e: Throwable) {
                flogError { "Failed to deserialize BubbleDockPlaces: ${e.message}" }
                Empty
            }
        }
    }

    companion object {
        val Empty = BubbleDockPlaces()

        /** How many screens keep a place. A changed resolution or an external display is a new one each time. */
        const val MAX_SCREENS = 8
    }
}
