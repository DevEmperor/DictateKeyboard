/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.ime.nlp.latin

import dev.patrickgold.florisboard.ime.keyboard.KeyData
import dev.patrickgold.florisboard.ime.text.keyboard.TextKey
import kotlin.math.abs

/**
 * Live snapshot of the character keyboard's key geometry, for the autocorrect touch model (issue #242).
 * Updated from the rendered layout every time the CHARACTERS keyboard is shown — independent of glide
 * typing (the layout normally only feeds the glide classifier, which is off for many users).
 *
 * All coordinates are stored **normalized to key widths**, so everything downstream is resolution- and
 * DPI-independent: a distance of 1.0 means "one key further". A key's width here includes its share of the
 * gap between the keys, see [keyPitchOf].
 *
 * Two consumers, deliberately different in what they know:
 *  - [normSqDistance] compares two *keys* and serves the legacy edit-distance ranking, which only ever sees
 *    the resolved character, not where the finger actually landed.
 *  - [snapshot] hands the beam decoder an immutable [Layout] so one decode sees one consistent geometry
 *    even if the keyboard re-lays-out underneath it.
 */
object KeyProximityInfo {

    /**
     * Immutable view of one keyboard layout, in key-width units. Primitive arrays throughout: this is a
     * per-keystroke hot path and the decoder queries it thousands of times per word.
     */
    class Layout(
        private val codes: IntArray,
        private val xs: FloatArray,
        private val ys: FloatArray,
    ) {
        val size: Int get() = codes.size

        fun codeAt(index: Int): Int = codes[index]

        /** Squared distance from the normalized point ([x], [y]) to the key at [index], in key-width². */
        fun sqDistance(index: Int, x: Float, y: Float): Float {
            val dx = xs[index] - x
            val dy = ys[index] - y
            return dx * dx + dy * dy
        }

        /** Squared distance between two keys of this layout, in key-width². */
        fun sqDistanceBetween(a: Int, b: Int): Float = sqDistance(a, xs[b], ys[b])

        /** Squared distance to the closest key of all — the reference cost for a likelihood ratio. */
        fun nearestSqDistance(x: Float, y: Float): Float {
            var best = Float.MAX_VALUE
            for (i in codes.indices) {
                val d = sqDistance(i, x, y)
                if (d < best) best = d
            }
            return if (best == Float.MAX_VALUE) 0f else best
        }

        /**
         * Writes the indices of the [out].size keys closest to ([x], [y]) into [out], nearest first, and
         * returns how many were written. Insertion into a tiny fixed array — with ~30 keys and a handful of
         * slots this beats allocating and sorting a list on every tap of every beam expansion.
         */
        fun nearestKeys(x: Float, y: Float, out: IntArray): Int {
            val want = minOf(out.size, codes.size)
            if (want == 0) return 0
            val dists = FloatArray(want) { Float.MAX_VALUE }
            var filled = 0
            for (i in codes.indices) {
                val d = sqDistance(i, x, y)
                if (filled < want || d < dists[want - 1]) {
                    var pos = if (filled < want) filled else want - 1
                    while (pos > 0 && dists[pos - 1] > d) {
                        dists[pos] = dists[pos - 1]
                        out[pos] = out[pos - 1]
                        pos--
                    }
                    dists[pos] = d
                    out[pos] = i
                    if (filled < want) filled++
                }
            }
            return filled
        }

        /** Index of the key for [char], or -1 — tries the exact code first, then the lowercase one. */
        fun indexOf(char: Char): Int {
            val code = char.code
            for (i in codes.indices) if (codes[i] == code) return i
            val lower = char.lowercaseChar().code
            if (lower != code) {
                for (i in codes.indices) if (codes[i] == lower) return i
            }
            return -1
        }
    }

    @Volatile
    private var layout: Layout? = null

    // Pixels from one key to the next in the currently rendered layout, for converting raw touch coordinates.
    @Volatile
    private var keyWidthPx: Float = 0f

    /** Update from the currently rendered character keys. Cheap; called on each layout of the letters view. */
    fun update(keys: List<TextKey>) {
        if (keys.isEmpty()) return
        val width = keyPitchOf(keys)
        if (width <= 0f) return
        val codes = ArrayList<Int>(keys.size)
        val xs = ArrayList<Float>(keys.size)
        val ys = ArrayList<Float>(keys.size)
        for (k in keys) {
            val code = (k.data as? KeyData)?.code ?: continue
            if (code < 32) continue // skip control/action keys (space, shift, delete, …)
            val bounds = k.visibleBounds
            codes.add(code)
            xs.add(bounds.center.x / width)
            ys.add(bounds.center.y / width)
        }
        if (codes.isEmpty()) return
        keyWidthPx = width
        layout = Layout(codes.toIntArray(), xs.toFloatArray(), ys.toFloatArray())
    }

    /**
     * How far apart two neighbouring keys are, in pixels: the unit everything here is measured in.
     *
     * It was the width of the key one *sees*, which is a tenth less, because the gap between two keys is
     * part of neither. A neighbour then sat at squared distance 1.24 instead of 1.0, while every threshold
     * downstream was measured on 1.0. [AutoCommitGate] allows a four-letter word 1.2, so a clean slip in
     * one was never put right by Space, `knoe` as little as `usnt`, and a wider key spacing (issue #365)
     * made the corrector more timid still.
     *
     * The closest pair of one row, so neither a split keyboard's gap nor a wider key at an edge counts.
     */
    private fun keyPitchOf(keys: List<TextKey>): Float {
        var pitch = Float.MAX_VALUE
        var visibleWidth = 0f
        var previous: TextKey? = null
        for (k in keys) {
            val code = (k.data as? KeyData)?.code ?: continue
            if (code < 32 || k.visibleBounds.width <= 0f) continue
            if (visibleWidth <= 0f) visibleWidth = k.visibleBounds.width
            val here = k.visibleBounds.center
            val before = previous?.visibleBounds?.center
            if (before != null && abs(here.y - before.y) < k.visibleBounds.height / 2f) {
                val apart = abs(here.x - before.x)
                if (apart > 0f && apart < pitch) pitch = apart
            }
            previous = k
        }
        return if (pitch < Float.MAX_VALUE) pitch else visibleWidth
    }

    /** True once a layout has been captured and distances can be computed. */
    val isReady: Boolean
        get() = layout != null && keyWidthPx > 0f

    /** Immutable geometry for one decode, or null if no layout has been rendered yet. */
    fun snapshot(): Layout? = layout

    /** Converts a raw touch coordinate in pixels to key-width units, or null if no layout is known. */
    fun normalize(xPx: Float, yPx: Float): FloatArray? {
        val w = keyWidthPx
        if (w <= 0f) return null
        return floatArrayOf(xPx / w, yPx / w)
    }

    /**
     * Squared physical distance between the keys for [a] and [b] in key-width² units (0 for the same char,
     * ~1 for horizontally adjacent keys). Returns null when either key is not in the current layout, so the
     * caller can fall back to a neutral cost.
     */
    fun normSqDistance(a: Char, b: Char): Float? {
        if (a == b) return 0f
        val l = layout ?: return null
        val ia = l.indexOf(a)
        if (ia < 0) return null
        val ib = l.indexOf(b)
        if (ib < 0) return null
        return l.sqDistanceBetween(ia, ib)
    }
}
