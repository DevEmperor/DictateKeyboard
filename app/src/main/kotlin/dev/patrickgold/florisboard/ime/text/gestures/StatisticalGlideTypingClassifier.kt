/*
 * Copyright (C) 2025 The FlorisBoard Contributors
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

package dev.patrickgold.florisboard.ime.text.gestures

import android.content.Context
import androidx.collection.LruCache
import dev.patrickgold.florisboard.ime.core.Subtype
import dev.patrickgold.florisboard.ime.text.keyboard.TextKey
import dev.patrickgold.florisboard.nlpManager
import java.util.*
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Classifies gestures by comparing them with an "ideal gesture".
 *
 * Check out Étienne Desticourt's excellent write up at https://github.com/AnySoftKeyboard/AnySoftKeyboard/pull/1870
 */
class StatisticalGlideTypingClassifier internal constructor(
    private val vocabulary: Vocabulary,
) : GlideTypingClassifier {
    constructor(context: Context) : this(NlpVocabulary(context))

    /**
     * Where the words to match a gesture against come from, and how common each one is. The app asks the
     * NLP manager; a test hands in a fixed dictionary, so the classifier can be measured without a device.
     */
    interface Vocabulary {
        fun words(subtype: Subtype): List<String>
        fun frequency(subtype: Subtype, word: String): Double
    }

    private class NlpVocabulary(context: Context) : Vocabulary {
        private val nlpManager by context.nlpManager()
        override fun words(subtype: Subtype) = nlpManager.getListOfWords(subtype)
        override fun frequency(subtype: Subtype, word: String) = nlpManager.getFrequencyForWord(subtype, word)
    }

    private val gesture = Gesture()
    private var keyMap = GlideKeyMap(emptyList(), Locale.ROOT)
    private var words: List<String> = emptyList()
    private var keys: List<TextKey> = emptyList()
    private lateinit var pruner: Pruner
    private var wordDataSubtype: Subtype? = null
    private var layoutSubtype: Subtype? = null
    private var currentSubtype: Subtype? = null
    val ready: Boolean
        get() = currentSubtype == layoutSubtype && wordDataSubtype == layoutSubtype && wordDataSubtype != null
    private val prunerCache = LruCache<Subtype, Pruner>(PRUNER_CACHE_SIZE)

    /**
     * The minimum distance between points to be added to a gesture.
     */
    private var distanceThresholdSquared = 0f

    companion object {
        /**
         * Describes the allowed length variance in a gesture. If a gesture is too long or too short, it is immediately
         * discarded to save cycles.
         */
        private const val PRUNING_LENGTH_THRESHOLD = 8.42

        /**
         * describes the number of points to sample a gesture at, i.e the resolution.
         */
        private const val SAMPLING_POINTS: Int = 200

        /**
         * Standard deviation of the distribution of distances between the shapes of two gestures
         * representing the same word. It's expressed for normalized gestures and is therefore
         * independent of the keyboard or key size.
         */
        private const val SHAPE_STD = 22.08f

        /**
         * Standard deviation of the distribution of distances between the locations of two gestures
         * representing the same word. It's expressed as a factor of key radius as it's applied to
         * un-normalized gestures and is therefore dependent on the size of the keys/keyboard.
         */
        private const val LOCATION_STD = 0.5109f

        /**
         * For multiple subtypes, the pruner is cached.
         */
        private const val PRUNER_CACHE_SIZE = 5
    }

    override fun addGesturePoint(position: GlideTypingGesture.Detector.Position) {
        if (!gesture.isEmpty) {
            val dx = gesture.getLastX() - position.x
            val dy = gesture.getLastY() - position.y

            if (dx * dx + dy * dy > distanceThresholdSquared) {
                gesture.addPoint(position.x, position.y)
            }
        } else {
            // Composition can set the layout before measurement, and resizing can reuse the same
            // TextKey instances. Sample the live geometry once per stroke (DevEmperor #458).
            val width = keys.firstOrNull { it.visibleBounds.width > 0f }?.visibleBounds?.width ?: 0f
            distanceThresholdSquared = (width / 4f).pow(2)
            gesture.addPoint(position.x, position.y)
        }
    }

    @Synchronized
    override fun setLayout(keyViews: List<TextKey>, subtype: Subtype) {
        setWordData(subtype)
        // stop duplicate calls
        if (layoutSubtype == subtype && keys == keyViews) {
            return
        }

        // if only layout changed but not subtype
        val layoutChanged = layoutSubtype == subtype

        keys = keyViews.toList()
        keyMap = GlideKeyMap(keyViews, subtype.primaryLocale.base)
        layoutSubtype = subtype

        if (
            (wordDataSubtype == layoutSubtype)
            || layoutChanged // should force a re-initialize
        ) {
            initializePruner(layoutChanged)
        }
    }

    @Synchronized
    override fun setWordData(subtype: Subtype) {
        // stop duplicate calls..
        if (wordDataSubtype == subtype) {
            return
        }

        this.words = vocabulary.words(subtype)

        this.wordDataSubtype = subtype
        if (wordDataSubtype == layoutSubtype) {
            initializePruner(false)
        }
    }

    @Synchronized
    override fun invalidateWordData(subtype: Subtype) {
        // Nothing built yet: leave it that way. Building here would load the whole dictionary early for a
        // keyboard that may never be opened, and the first real build reads the new words regardless.
        if (wordDataSubtype == null) return
        // Cached pruners would continue returning the old vocabulary after an edit.
        prunerCache.evictAll()
        wordDataSubtype = null
        setWordData(subtype)
    }

    /**
     * Exists because Pruner requires both word data and layout are initialized,
     * however we don't know what order they're initialized in.
     */
    private fun initializePruner(invalidateCache: Boolean) {
        val currentSubtype = this.layoutSubtype!!
        val cached = when {
            invalidateCache -> null
            else -> prunerCache.get(currentSubtype)
        }
        if (cached == null) {
            this.pruner = Pruner(PRUNING_LENGTH_THRESHOLD, this.words, keyMap)
            prunerCache.put(currentSubtype, this.pruner)
        } else {
            this.pruner = cached
        }
        this.currentSubtype = currentSubtype
    }

    override fun initGestureFromPointerData(pointerData: GlideTypingGesture.Detector.PointerData) {
        for (position in pointerData.positions) {
            addGesturePoint(position)
        }
    }

    internal class Snapshot(
        val gesture: Gesture,
        val keyMap: GlideKeyMap,
        val keys: List<TextKey>,
        val pruner: Pruner,
        val subtype: Subtype,
    )

    // Copy the live stroke on the input thread. Preview results must never be cached under
    // a newer stroke or read points belonging to a subsequent word.
    @Synchronized
    internal fun snapshot(endpoint: GlideTypingGesture.Detector.Position? = null): Snapshot? {
        if (!ready || gesture.isEmpty) return null
        val copy = gesture.clone()
        // The final sample is significant even if it falls inside the point spacing threshold.
        if (endpoint != null && (endpoint.x != copy.getLastX() || endpoint.y != copy.getLastY())) {
            copy.addPoint(endpoint.x, endpoint.y)
        }
        return Snapshot(copy, keyMap, keys, pruner, currentSubtype!!)
    }

    override fun getSuggestions(maxSuggestionCount: Int, gestureCompleted: Boolean): List<String> =
        snapshot()?.let { getSuggestions(it, maxSuggestionCount) }.orEmpty()

    internal fun getSuggestions(snapshot: Snapshot, maxSuggestionCount: Int): List<String> =
        getMatches(snapshot, maxSuggestionCount, enhanced = false).map { it.word }

    internal fun getMatches(snapshot: Snapshot, maxSuggestionCount: Int, enhanced: Boolean): List<GlideMatch> {
        if (maxSuggestionCount <= 0) return emptyList()
        val gesture = snapshot.gesture
        val keyMap = snapshot.keyMap
        val keys = snapshot.keys
        val key = keys.firstOrNull { it.visibleBounds.width > 0f && it.visibleBounds.height > 0f } ?: return emptyList()
        val radius = min(key.visibleBounds.height, key.visibleBounds.width)
        val endpoints = snapshot.pruner.pruneByExtremities(gesture, keys, enhanced)
        val userGesture = gesture.resample(SAMPLING_POINTS)
        val normalizedUserGesture = userGesture.normalizeByBoxSide()
        val candidates = arrayListOf<Pair<GlideMatch, Gesture>>()
        val limit = if (enhanced) GlidePathMatcher.SHORTLIST else maxSuggestionCount
        for (word in snapshot.pruner.pruneByLength(gesture, endpoints, keyMap, keys)) {
            // Compare in log space. Gaussian normalizers are constant across this stroke.
            // Retain one path per word, including alternative popup keys and double-letter loops.
            var bestPath: Gesture? = null
            var bestShape = Double.POSITIVE_INFINITY
            var bestLocation = Double.POSITIVE_INFINITY
            for (ideal in Gesture.generateIdealGestures(word, keyMap)) {
                val path = ideal.resample(SAMPLING_POINTS)
                val shape = calcShapeDistance(path.normalizeByBoxSide(), normalizedUserGesture)
                val location = calcLocationDistance(path, userGesture)
                val shapeCost = 0.5 * (shape / SHAPE_STD).toDouble().pow(2)
                val locationCost = 0.5 * (location / (LOCATION_STD * radius)).toDouble().pow(2)
                if (shapeCost + locationCost < bestShape + bestLocation) {
                    bestShape = shapeCost
                    bestLocation = locationCost
                    bestPath = ideal
                }
            }
            val path = bestPath ?: continue
            val logFrequency = ln(vocabulary.frequency(snapshot.subtype, word).coerceIn(1e-9, 1.0))
            val score = logFrequency - bestShape - bestLocation
            if (!score.isFinite() || candidates.size == limit && score <= candidates.last().first.logScore) continue
            val match = GlideMatch(word, score, bestShape, bestLocation, logFrequency, 0.0)
            val position = candidates.indexOfFirst { it.first.logScore < score }
            candidates.add(if (position < 0) candidates.size else position, match to path)
            if (candidates.size > limit) candidates.removeAt(limit)
        }

        if (!enhanced) return candidates.map { it.first }
        val matcher = GlidePathMatcher(gesture, radius)
        return candidates.map { (match, ideal) ->
            // Give the flexible alignment part of the weight of the rigid comparison.
            val penalty = matcher.penalty(ideal)
            val score = match.logFrequency - 0.7 * (match.shapeCost + match.locationCost) - penalty
            match.copy(logScore = score, pathPenalty = penalty)
        }.sortedByDescending { it.logScore }.take(maxSuggestionCount)
    }

    override fun clear() {
        gesture.clear()
    }

    private fun calcLocationDistance(gesture1: Gesture, gesture2: Gesture): Float {
        var totalDistance = 0.0f
        for (i in 0 until SAMPLING_POINTS) {
            val x1 = gesture1.getX(i)
            val x2 = gesture2.getX(i)
            val y1 = gesture1.getY(i)
            val y2 = gesture2.getY(i)
            val distance = abs(x1 - x2) + abs(y1 - y2)
            totalDistance += distance
        }
        return totalDistance / SAMPLING_POINTS / 2
    }

    private fun calcShapeDistance(gesture1: Gesture, gesture2: Gesture): Float {
        var distance: Float
        var totalDistance = 0.0f
        for (i in 0 until SAMPLING_POINTS) {
            val x1 = gesture1.getX(i)
            val x2 = gesture2.getX(i)
            val y1 = gesture1.getY(i)
            val y2 = gesture2.getY(i)
            distance = Gesture.distance(x1, y1, x2, y2)
            totalDistance += distance
        }
        return totalDistance
    }

    class Pruner(
        /**
         * The length difference between a user gesture and a word gesture above which a word will
         * be pruned.
         */
        private val lengthThreshold: Double,
        words: List<String>,
        keyMap: GlideKeyMap,
    ) {

        /** A tree that provides fast access to words based on their first and last letter.  */
        private val wordTree = Collections.synchronizedMap(HashMap<Pair<Int, Int>, ArrayList<String>>())

        /**
         * Finds the words whose start and end letter are closest to the start and end points of the
         * user gesture.
         *
         * @param userGesture The current user gesture.
         * @param keys The keys on the keyboard.
         * @return A list of likely words.
         */
        fun pruneByExtremities(
            userGesture: Gesture,
            keys: Iterable<TextKey>,
            enhanced: Boolean = false,
        ): ArrayList<String> {
            // A word whose first or last letter has more than one key is filed under each of them, and two of
            // those keys can both be among the closest — it is still one candidate.
            val remainingWords = LinkedHashSet<String>()
            val startX = userGesture.getFirstX()
            val startY = userGesture.getFirstY()
            val endX = userGesture.getLastX()
            val endY = userGesture.getLastY()
            val startKeys = findNClosestKeys(startX, startY, if (enhanced) 3 else 2, keys)
            val endKeys = findNClosestKeys(endX, endY, if (enhanced) 4 else 2, keys)
            for (startKey in startKeys) {
                for (endKey in endKeys) {
                    val keyPair = Pair(startKey, endKey)
                    val wordsForKeys = synchronized(wordTree) { wordTree[keyPair] }
                    if (wordsForKeys != null) {
                        remainingWords.addAll(wordsForKeys)
                    }
                }
            }
            return ArrayList(remainingWords)
        }

        /**
         * Finds the words whose ideal gesture length is within a certain threshold of the user
         * gesture's length.
         *
         * @param userGesture The current user gesture.
         * @param words A list of words to consider.
         * @return A list of words that remained after pruning the input list by length.
         */
        fun pruneByLength(
            userGesture: Gesture,
            words: ArrayList<String>,
            keyMap: GlideKeyMap,
            keys: List<TextKey>,
        ): ArrayList<String> {
            val remainingWords = ArrayList<String>()

            val key = keys.firstOrNull { it.visibleBounds.width > 0f && it.visibleBounds.height > 0f } ?: return arrayListOf()
            val radius = min(key.visibleBounds.height, key.visibleBounds.width)
            val userLength = userGesture.getLength()
            for (word in words) {
                // Kept once if any way of swiping it is about as long as the swipe. It used to be added once per
                // path that passed, and measured against the length of the first path only.
                if (idealLengths(word, keyMap).any { abs(userLength - it) < lengthThreshold * radius }) {
                    remainingWords.add(word)
                }
            }
            return remainingWords
        }

        private val cachedIdealLengths = ConcurrentHashMap<String, FloatArray>()
        private fun idealLengths(word: String, keyMap: GlideKeyMap): FloatArray {
            return cachedIdealLengths.getOrPut(word) {
                Gesture.generateIdealGestures(word, keyMap).map { it.getLength() }.toFloatArray()
            }
        }

        companion object {
            /**
             * Finds a chosen number of keys closest to a given point on the keyboard.
             *
             * @param x X coordinate of the point.
             * @param y Y coordinate of the point.
             * @param n The number of keys to return.
             * @param keys The keys of the keyboard.
             * @return A list of the n closest keys.
             */
            private fun findNClosestKeys(
                x: Float, y: Float, n: Int, keys: Iterable<TextKey>
            ): Iterable<Int> {
                val keyDistances = HashMap<TextKey, Float>()
                for (key in keys) {
                    val visibleBoundsCenter = key.visibleBounds.center
                    val distance = Gesture.distance(
                        visibleBoundsCenter.x,
                        visibleBoundsCenter.y,
                        x,
                        y
                    )
                    keyDistances[key] = distance
                }

                return keyDistances.entries.sortedWith { c1, c2 -> c1.value.compareTo(c2.value) }.take(n)
                    .map { it.key.glideCode() }
            }
        }

        init {
            synchronized(wordTree) {
                for (word in words) {
                    if (word.isEmpty()) continue
                    // Under every key its first and last letter can be swiped from — the same keys its ideal path
                    // starts and ends on (issue #426). This used to strip the accent instead, so `állatkert` sat
                    // under `a` while its swipe starts on `á`, and a word ending in `ß` or `ł` sat nowhere.
                    // [GlideKeyMap] lower-cases, so a capitalised noun is filed like any other word (issue #127).
                    for (first in keyMap.keysFor(word.first())) {
                        for (last in keyMap.keysFor(word.last())) {
                            wordTree.getOrPut(first.glideCode() to last.glideCode()) { arrayListOf() }.add(word)
                        }
                    }
                }
            }
        }
    }

    class Gesture(
        private val xs: FloatArray = FloatArray(MAX_SIZE),
        private val ys: FloatArray = FloatArray(MAX_SIZE),
        private var size: Int = 0,
    ) {
        companion object {
            // TODO: Find out optimal max size
            private const val MAX_SIZE = 500

            /**
             * At most this many ways of swiping one word are scored. Only a letter offered by more than one key
             * multiplies them — Hungarian `ő` through `o` or `ö` (issue #426) — so this bounds the rare word with
             * four of them; such a word is then tried with each letter through its first key, and through its
             * second, rather than every mixture.
             */
            private const val MAX_KEY_PATHS = 8

            fun generateIdealGestures(word: String, keyMap: GlideKeyMap): List<Gesture> {
                // A letter this layout cannot type is left out of the path, as the finger leaves it out.
                val letters = ArrayList<Char>(word.length)
                val options = ArrayList<List<TextKey>>(word.length)
                for (c in word) {
                    val keys = keyMap.keysFor(c)
                    if (keys.isEmpty()) continue
                    letters.add(Character.toLowerCase(c))
                    options.add(keys)
                }
                if (options.all { it.size == 1 }) {
                    return idealGesturesAlong(letters, options.map { it[0] })
                }
                val combinations = options.fold(1) { n, keys -> (n * keys.size).coerceAtMost(MAX_KEY_PATHS + 1) }
                val paths = if (combinations <= MAX_KEY_PATHS) {
                    options.fold(listOf(emptyList<TextKey>())) { paths, keys ->
                        paths.flatMap { path -> keys.map { path + it } }
                    }
                } else {
                    (0 until options.maxOf { it.size }).map { j -> options.map { it[min(j, it.size - 1)] } }
                }
                return paths.flatMap { idealGesturesAlong(letters, it) }
            }

            /**
             * The path through [keys], the key for each of [letters]; and a second one with a loop on every doubled
             * letter, if the word has any.
             */
            private fun idealGesturesAlong(letters: List<Char>, keys: List<TextKey>): List<Gesture> {
                val idealGesture = Gesture()
                val idealGestureWithLoops = Gesture()
                var previousLetter = '\u0000'
                var hasLoops = false

                // Add points for each key
                for (i in letters.indices) {
                    val lc = letters[i]
                    val key = keys[i]
                    val visibleBoundsCenter = key.visibleBounds.center

                    // We adda little loop on  the key for duplicate letters
                    // so that we can differentiate words like pool and poll, lull and lul, etc...
                    if (previousLetter == lc) {
                        // bottom right
                        idealGestureWithLoops.addPoint(
                            visibleBoundsCenter.x + key.visibleBounds.width / 4.0f,
                            visibleBoundsCenter.y + key.visibleBounds.height / 4.0f
                        )
                        // top right
                        idealGestureWithLoops.addPoint(
                            visibleBoundsCenter.x + key.visibleBounds.width / 4.0f,
                            visibleBoundsCenter.y - key.visibleBounds.height / 4.0f
                        )
                        // top left
                        idealGestureWithLoops.addPoint(
                            visibleBoundsCenter.x - key.visibleBounds.width / 4.0f,
                            visibleBoundsCenter.y - key.visibleBounds.height / 4.0f
                        )
                        // bottom left
                        idealGestureWithLoops.addPoint(
                            visibleBoundsCenter.x - key.visibleBounds.width / 4.0f,
                            visibleBoundsCenter.y + key.visibleBounds.height / 4.0f
                        )
                        hasLoops = true

                        idealGesture.addPoint(
                            visibleBoundsCenter.x,
                            visibleBoundsCenter.y
                        )
                    } else {
                        idealGesture.addPoint(
                            visibleBoundsCenter.x,
                            visibleBoundsCenter.y
                        )
                        idealGestureWithLoops.addPoint(
                            visibleBoundsCenter.x,
                            visibleBoundsCenter.y
                        )
                    }
                    previousLetter = lc
                }
                return when (hasLoops) {
                    true -> listOf(idealGesture, idealGestureWithLoops)
                    false -> listOf(idealGesture)
                }
            }

            fun distance(x1: Float, y1: Float, x2: Float, y2: Float): Float {
                return sqrt((x1 - x2).pow(2) + (y1 - y2).pow(2))
            }
        }

        internal val pointCount: Int get() = size

        val isEmpty: Boolean
            get() = size == 0

        fun addPoint(x: Float, y: Float) {
            if (size >= MAX_SIZE) {
                // Bound memory without ever losing the end of an exceptionally long swipe.
                for (i in 1 until MAX_SIZE / 2) {
                    xs[i] = xs[2 * i]
                    ys[i] = ys[2 * i]
                }
                size = MAX_SIZE / 2
            }
            xs[size] = x
            ys[size] = y
            size += 1
        }

        /** Interpolate on the original polyline, including both endpoints, without accumulating turn drift. */
        fun resample(numPoints: Int): Gesture {
            require(numPoints in 1..MAX_SIZE)
            val result = Gesture()
            if (isEmpty) return result
            result.addPoint(xs[0], ys[0])
            if (numPoints == 1) return result
            val length = getLength()
            var sample = 1
            var start = 0f
            for (i in 1 until size) {
                val x = xs[i - 1]
                val y = ys[i - 1]
                val segment = distance(x, y, xs[i], ys[i])
                if (segment == 0f) continue
                val end = start + segment
                while (sample < numPoints - 1) {
                    val target = length * sample / (numPoints - 1)
                    if (target > end) break
                    val t = ((target - start) / segment).coerceIn(0f, 1f)
                    result.addPoint(x + (xs[i] - x) * t, y + (ys[i] - y) * t)
                    sample++
                }
                start = end
            }
            // Also covers stationary strokes and ideal paths made up of one repeated letter.
            repeat(numPoints - sample) { result.addPoint(getLastX(), getLastY()) }
            return result
        }

        fun normalizeByBoxSide(): Gesture {
            val normalizedGesture = Gesture()

            var maxX = -1.0f
            var maxY = -1.0f
            var minX = 10000.0f
            var minY = 10000.0f

            for (i in 0 until size) {
                maxX = max(xs[i], maxX)
                maxY = max(ys[i], maxY)
                minX = min(xs[i], minX)
                minY = min(ys[i], minY)
            }

            val width = maxX - minX
            val height = maxY - minY
            val longestSide = max(max(width, height), 0.00001f)

            val centroidX = (width / 2 + minX) / longestSide
            val centroidY = (height / 2 + minY) / longestSide

            for (i in 0 until size) {
                val x = xs[i] / longestSide - centroidX
                val y = ys[i] / longestSide - centroidY
                normalizedGesture.addPoint(x, y)
            }

            return normalizedGesture
        }

        fun getFirstX(): Float = xs.getOrElse(0) { 0f }
        fun getFirstY(): Float = ys.getOrElse(0) { 0f }
        fun getLastX(): Float = xs.getOrElse(size - 1) { 0f }
        fun getLastY(): Float = ys.getOrElse(size - 1) { 0f }

        fun getLength(): Float {
            var length = 0f
            for (i in 1 until size) {
                val previousX = xs[i - 1]
                val previousY = ys[i - 1]
                val currentX = xs[i]
                val currentY = ys[i]
                length += distance(previousX, previousY, currentX, currentY)
            }

            return length
        }

        fun clear() {
            this.size = 0
        }

        fun getX(i: Int): Float = xs.getOrElse(i) { 0f }
        fun getY(i: Int): Float = ys.getOrElse(i) { 0f }

        fun clone(): Gesture {
            return Gesture(xs.clone(), ys.clone(), size)
        }

        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (javaClass != other?.javaClass) return false

            other as Gesture

            if (this.size != other.size) return false

            for (i in 0 until size) {
                if (xs[i] != other.xs[i] || ys[i] != other.ys[i]) return false
            }

            return true
        }

        override fun hashCode(): Int {
            var result = size
            for (i in 0 until size) {
                // Equality treats positive and negative zero as the same coordinate.
                result = 31 * result + (xs[i] + 0f).hashCode()
                result = 31 * result + (ys[i] + 0f).hashCode()
            }
            return result
        }
    }
}
