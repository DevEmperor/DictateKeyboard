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
import dev.patrickgold.florisboard.app.FlorisPreferenceStore
import dev.patrickgold.florisboard.editorInstance
import dev.patrickgold.florisboard.ime.nlp.WordSuggestionCandidate
import dev.patrickgold.florisboard.ime.nlp.latin.GlideContext
import dev.patrickgold.florisboard.ime.text.keyboard.TextKey
import dev.patrickgold.florisboard.keyboardManager
import dev.patrickgold.florisboard.nlpManager
import dev.patrickgold.florisboard.subtypeManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.florisboard.lib.kotlin.collectLatestIn

/**
 * Handles the [GlideTypingClassifier]. Basically responsible for linking [GlideTypingGesture.Detector]
 * with [GlideTypingClassifier].
 */
class GlideTypingManager(context: Context) : GlideTypingGesture.Listener {
    companion object {
        private const val MAX_SUGGESTION_COUNT = 8
    }

    private val appContext = context.applicationContext
    private val prefs by FlorisPreferenceStore
    private val keyboardManager by context.keyboardManager()
    private val nlpManager by context.nlpManager()
    private val subtypeManager by context.subtypeManager()

    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private val editorInstance by context.editorInstance()
    private val glideTypingClassifier = StatisticalGlideTypingClassifier(context)
    private val decoding = Mutex()
    private var preview: Job? = null
    private var lastTime = System.currentTimeMillis()

    init {
        // Switching either personal dictionary off or on changes the vocabulary just as much as editing a
        // word in it does (issue #263). The first emission arrives before anything is built, where
        // invalidateWordData is a no-op by design.
        prefs.dictionary.enableFlorisUserDictionary.asFlow().collectLatestIn(scope) { invalidateWordData() }
        prefs.dictionary.enableSystemUserDictionary.asFlow().collectLatestIn(scope) { invalidateWordData() }
    }

    override fun onGlideStart() {
        // Also reset after an interrupted touch stream that never delivered UP or CANCEL.
        onGlideCancelled()
    }

    override fun onGlideComplete(data: GlideTypingGesture.Detector.PointerData) {
        preview?.cancel()
        val snapshot = glideTypingClassifier.snapshot(data.positions.lastOrNull())
        glideTypingClassifier.clear()
        if (snapshot != null) updateSuggestionsAsync(snapshot, commit = true)
    }

    override fun onGlideCancelled() {
        preview?.cancel()
        glideTypingClassifier.clear()
    }

    override fun onGlideAddPoint(point: GlideTypingGesture.Detector.Position) {
        glideTypingClassifier.addGesturePoint(point)

        val time = System.currentTimeMillis()
        if (prefs.glide.showPreview.get() && preview?.isActive != true &&
            time - lastTime > prefs.glide.previewRefreshDelay.get()
        ) {
            val snapshot = glideTypingClassifier.snapshot() ?: return
            preview = updateSuggestionsAsync(snapshot, commit = false)
            lastTime = time
        }
    }

    /**
     * Change the layout of the internal gesture classifier
     */
    fun setLayout(keys: List<TextKey>) {
        if (keys.isNotEmpty()) {
            glideTypingClassifier.setLayout(keys, subtypeManager.activeSubtype)
        }
    }

    /**
     * Tell the classifier that the vocabulary changed — a personal word was added, edited or removed
     * (issue #263). Without this the index and its pruner are built once per subtype and keep answering from
     * the vocabulary as it was, so a word added without leaving the keyboard could not be swiped.
     *
     * Off the main thread: rebuilding the index walks the whole dictionary. Nothing is being swiped at the
     * moment a word is added, so it does not race with a gesture in practice.
     */
    fun invalidateWordData() {
        scope.launch {
            glideTypingClassifier.invalidateWordData(subtypeManager.activeSubtype)
        }
    }

    // Enter the FIFO mutex directly from the input thread. Each final decode and its commit
    // finish together, so rapid swipes cannot commit out of order. Cancelling a preview while
    // it computes prevents it from publishing upon returning to the main dispatcher.
    private fun updateSuggestionsAsync(
        snapshot: StatisticalGlideTypingClassifier.Snapshot,
        commit: Boolean,
    ): Job = scope.launch(Dispatchers.Main.immediate) {
        val editor = editorInstance.activeInfo
        decoding.withLock {
            fun stillCurrent() = editorInstance.activeInfo === editor && subtypeManager.activeSubtype == snapshot.subtype
            if (!stillCurrent()) return@withLock
            val enhanced = commit && prefs.glide.enhanced.get()
            val layout = snapshot.subtype.toShortString()
            val state = if (enhanced && keyboardManager.glideLearningAllowed()) {
                GlideLearningStore.read(appContext, layout)
            } else null
            val matches = withContext(Dispatchers.Default) {
                val limit = if (enhanced) GlidePathMatcher.SHORTLIST else MAX_SUGGESTION_COUNT
                val adjusted = state?.spatial?.adjust(snapshot) ?: snapshot
                glideTypingClassifier.getMatches(adjusted, limit, enhanced)
            }
            if (!stillCurrent()) return@withLock
            val bonuses = if (enhanced && prefs.glide.contextual.get() && matches.isNotEmpty()) {
                val threshold = matches.first().logScore - GlideContext.MAX_BONUS
                val close = matches.takeWhile { it.logScore >= threshold }.map { it.word }
                nlpManager.glideContextBonuses(snapshot.subtype, close)
            } else emptyMap()
            if (!stillCurrent()) return@withLock
            if (state != null && !keyboardManager.glideLearningAllowed()) return@withLock
            val contextual = matches.sortedByDescending { it.logScore + (bonuses[it.word] ?: 0.0) }
            val leader = contextual.firstOrNull()?.word.orEmpty()
            val suggestions = contextual.sortedByDescending {
                it.logScore + (bonuses[it.word] ?: 0.0) + (state?.corrections?.bonus(leader, it.word) ?: 0.0)
            }.take(MAX_SUGGESTION_COUNT).map { it.word }
            val shown = if (commit) suggestions.drop(1) else suggestions.take(1)
            val suggestionList = shown.map { word ->
                val winner = suggestions.first()
                val feedback = if (state != null) {
                    correction(layout, state.generation, winner, word, GlideSpatialModel.sample(snapshot, word))
                } else null
                WordSuggestionCandidate(
                    keyboardManager.fixCase(word), confidence = 1.0,
                    glideOriginal = if (enhanced) keyboardManager.fixCase(winner) else null,
                    onGlideCorrection = feedback,
                )
            }
            // On completion keep the alternatives in the strip through the commit (issue #127).
            nlpManager.suggestDirectly(suggestionList, holdNext = commit && suggestions.isNotEmpty())
            if (commit && suggestions.isNotEmpty()) {
                keyboardManager.commitGesture(suggestions.first())
            }
        }
    }

    // Keep neither a gesture snapshot nor editor content alive in the suggestion strip.
    private fun correction(
        layout: String,
        generation: Long,
        winner: String,
        chosen: String,
        sample: List<GlideSpatialModel.Residual>,
    ): () -> Unit = {
        if (layout == subtypeManager.activeSubtype.toShortString()) {
            GlideLearningStore.update(appContext, layout, generation) { current ->
                current.copy(corrections = current.corrections.note(winner, chosen))
                    .withSpatial(current.spatial.learn(sample))
            }
        }
    }
}
