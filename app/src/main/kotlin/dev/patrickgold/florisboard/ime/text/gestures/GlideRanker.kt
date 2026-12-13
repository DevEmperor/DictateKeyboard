// SPDX-License-Identifier: Apache-2.0

package dev.patrickgold.florisboard.ime.text.gestures

import kotlin.math.exp
import kotlin.math.tanh

/**
 * Pairwise logistic ranker. The only training event is an explicit selection of a glide alternate
 * over the committed winner. Store six weights and a capped warm-up counter, never the examples.
 * The ranker is a small residual on top of the decoder: even a mature model can only exchange
 * candidates separated by less than 0.36 in log score.
 */
internal class GlideRanker private constructor(
    private val weights: DoubleArray,
    private val samples: Int,
) {
    constructor() : this(DoubleArray(DIMENSIONS), 0)

    /** All costs are nonnegative. Frequency is the natural log of the relative dictionary frequency. */
    class Features(
        shapeCost: Double,
        locationCost: Double,
        logFrequency: Double,
        pathPenalty: Double,
        contextBonus: Double,
        personalBonus: Double,
    ) {
        // Bounded inputs keep an outlier in any one channel from dominating an update.
        private val values = doubleArrayOf(
            1.0 / (1.0 + shapeCost.coerceAtLeast(0.0)),
            1.0 / (1.0 + locationCost.coerceAtLeast(0.0)),
            exp(logFrequency.coerceAtMost(0.0)),
            1.0 / (1.0 + pathPenalty.coerceAtLeast(0.0)),
            contextBonus.coerceIn(0.0, 1.0),
            personalBonus.coerceIn(-1.0, 1.0),
        )

        internal operator fun get(index: Int): Double = values[index]
    }

    fun bonus(features: Features): Double {
        if (samples <= WARMUP) return 0.0
        val strength = (samples - WARMUP).toDouble() / (MATURE - WARMUP)
        val score = weights.indices.sumOf { weights[it] * features[it] }
        return if (score.isFinite()) MAX_BONUS * strength * tanh(score) else 0.0
    }

    fun corrected(chosen: Features, rejected: Features): GlideRanker {
        val delta = DoubleArray(DIMENSIONS) { chosen[it] - rejected[it] }
        if (delta.any { !it.isFinite() } || delta.all { it == 0.0 }) return this

        // Gradient of log sigmoid(w · (chosen - rejected)), with decay for changing habits.
        val margin = weights.indices.sumOf { weights[it] * delta[it] }
        val step = 0.15 / (1.0 + exp(margin))
        val updated = DoubleArray(DIMENSIONS) {
            (0.99 * weights[it] + step * delta[it]).coerceIn(-LIMIT, LIMIT)
        }
        return GlideRanker(updated, (samples + 1).coerceAtMost(MATURE))
    }

    fun encode(): String = "v1,$samples," + weights.joinToString(",")

    companion object {
        private const val DIMENSIONS = 6
        private const val LIMIT = 0.6
        private const val WARMUP = 5
        private const val MATURE = 20
        private const val MAX_BONUS = 0.18

        fun decode(value: String?): GlideRanker {
            val fields = value?.split(',') ?: return GlideRanker()
            if (fields.size != DIMENSIONS + 2 || fields[0] != "v1") return GlideRanker()
            val count = fields[1].toIntOrNull()?.takeIf { it in 0..MATURE } ?: return GlideRanker()
            val weights = DoubleArray(DIMENSIONS)
            for (i in weights.indices) {
                val weight = fields[i + 2].toDoubleOrNull() ?: return GlideRanker()
                if (!weight.isFinite() || weight !in -LIMIT..LIMIT) return GlideRanker()
                weights[i] = weight
            }
            return GlideRanker(weights, count)
        }
    }
}

internal val GlideLearningState.ranker: GlideRanker
    get() = GlideRanker.decode(extras["ranker"])

internal fun GlideLearningState.withRanker(model: GlideRanker) = withExtra("ranker", model.encode())

internal class RankedGlide(val word: String, val score: Double, val features: GlideRanker.Features)

internal fun rankGlideMatches(
    matches: List<GlideMatch>,
    bonuses: Map<String, Double>,
    state: GlideLearningState?,
): List<RankedGlide> {
    val leader = matches.maxByOrNull { it.logScore + (bonuses[it.word] ?: 0.0) }?.word ?: return emptyList()
    val ranker = state?.ranker
    return matches.map { match ->
        val context = bonuses[match.word] ?: 0.0
        val personal = state?.corrections?.bonus(leader, match.word) ?: 0.0
        val features = GlideRanker.Features(
            match.shapeCost, match.locationCost, match.logFrequency, match.pathPenalty, context, personal,
        )
        val score = match.logScore + context + personal + (ranker?.bonus(features) ?: 0.0)
        RankedGlide(match.word, score, features)
    }.sortedByDescending { it.score }
}
