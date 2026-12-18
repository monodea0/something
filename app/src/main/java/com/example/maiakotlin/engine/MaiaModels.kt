package com.example.maiakotlin.engine

import kotlin.math.exp

/**
 * Shared constants, settings, and output models for Maia-3 inference.
 * Ported from Mobile Maia's `maia.dart`, `maia_play_settings.dart`, and `maia_score.dart`.
 */
object MaiaConfig {
    const val MIN_RATING = 600
    const val MAX_RATING = 2600
    const val RATING_STEP = 100
    const val DEFAULT_RATING = 1500
    const val SECOND_ANALYSIS_ELO = 2600
    const val MOVE_LOGIT_COUNT = 4352

    /** Clamps any rating to the range Maia-3 was trained/calibrated on (`600..2600`). */
    fun normalizeRating(rating: Int): Int =
        rating.coerceIn(MIN_RATING, MAX_RATING)
}

/**
 * Sampling settings for a game against Maia.
 *
 * When [maxOpeningVariety] is enabled, moves 1..5 temporarily override
 * temperature and top-P to `1.0` so games don't repeat the exact same opening.
 */
data class MaiaPlaySettings(
    val temperature: Double = 1.0,
    val topP: Double = 0.95,
    val maxOpeningVariety: Boolean = true
) {
    data class Resolved(
        val temperature: Double,
        val topP: Double,
        val isOpeningOverride: Boolean,
        val fullMoveNumber: Int
    )

    fun forFen(fen: String): Resolved {
        val fields = fen.trim().split(Regex("\\s+"))
        val moveNumber = if (fields.size == 6) fields.last().toIntOrNull() else null
        val opening = maxOpeningVariety && moveNumber != null && moveNumber in 1..5
        return Resolved(
            temperature = if (opening) 1.0 else temperature,
            topP = if (opening) 1.0 else topP,
            isOpeningOverride = opening,
            fullMoveNumber = moveNumber ?: 0
        )
    }
}

/**
 * Maia-3 value head probabilities: Loss / Draw / Win from the side-to-move's perspective.
 */
data class MaiaOutcome(
    val loss: Double,
    val draw: Double,
    val win: Double
) {
    /**
     * Converts side-to-move expected score into White's expected score (`0.0..1.0`).
     * Uses `win + 0.5 * draw`, matching Mobile Maia's convention.
     */
    fun whiteScore(fen: String): Double {
        val fields = fen.trim().split(Regex("\\s+"))
        require(fields.size >= 2 && (fields[1] == "w" || fields[1] == "b")) {
            "Missing or invalid side to move in FEN: $fen"
        }
        val score = win + 0.5 * draw
        return if (fields[1] == "w") score else 1.0 - score
    }

    companion object {
        fun fromLogits(logits: FloatArray): MaiaOutcome? {
            if (logits.size != 3 || logits.any { !it.isFinite() }) return null
            val maxLogit = logits.maxOrNull() ?: return null
            val weights = logits.map { exp((it - maxLogit).toDouble()) }
            val sum = weights.sum()
            if (sum <= 0.0 || !sum.isFinite()) return null
            return MaiaOutcome(
                loss = weights[0] / sum,
                draw = weights[1] / sum,
                win = weights[2] / sum
            )
        }
    }
}

/**
 * Result of a single ONNX forward pass.
 */
class MaiaInferenceResult(
    val moveLogits: FloatArray,
    val outcome: MaiaOutcome? = null
) {
    init {
        require(moveLogits.size == MaiaConfig.MOVE_LOGIT_COUNT) {
            "Expected ${MaiaConfig.MOVE_LOGIT_COUNT} move logits, got ${moveLogits.size}"
        }
    }
}