package com.example.maiakotlin.engine

import android.os.SystemClock
import kotlin.math.exp
import kotlin.math.max
import kotlin.random.Random

/**
 * Human-like pacing and sampling profiles for Maia, ported from the Mobile Maia
 * sampling/timing model (temperature, top-p, opening variety on moves 1-5, and
 * inference-aware delay clamping).
 */
enum class MaiaPersonality(
    val displayName: String,
    val temperature: Double,
    val topP: Double,
    val maxOpeningVariety: Boolean,
    val thinkMultiplier: Double,
    val minDelayMs: Long,
    val maxDelayMs: Long
) {
    STEADY(
        displayName = "Steady",
        temperature = 0.85,
        topP = 0.90,
        maxOpeningVariety = true,
        thinkMultiplier = 1.0,
        minDelayMs = 450L,
        maxDelayMs = 4_500L
    ),
    CREATIVE(
        displayName = "Creative",
        temperature = 1.0,
        topP = 1.0,
        maxOpeningVariety = true,
        thinkMultiplier = 1.15,
        minDelayMs = 600L,
        maxDelayMs = 5_500L
    ),
    BLITZER(
        displayName = "Blitzer",
        temperature = 0.90,
        topP = 0.95,
        maxOpeningVariety = false,
        thinkMultiplier = 0.45,
        minDelayMs = 200L,
        maxDelayMs = 1_600L
    ),
    CAUTIOUS(
        displayName = "Cautious",
        temperature = 0.65,
        topP = 0.80,
        maxOpeningVariety = true,
        thinkMultiplier = 1.35,
        minDelayMs = 700L,
        maxDelayMs = 6_500L
    );

    data class EffectiveSampling(
        val temperature: Double,
        val topP: Double,
        val openingVarietyApplied: Boolean,
        val fullMoveNumber: Int
    )

    /**
     * Applies the opening variety override on moves 1..5 when enabled, matching
     * MaiaPlaySettings.forFen(fen).
     */
    fun samplingForFen(fen: String): EffectiveSampling {
        val fields = fen.trim().split(Regex("\\s+"))
        val moveNumber = if (fields.size == 6) fields.last().toIntOrNull() ?: 0 else 0
        val opening = maxOpeningVariety && moveNumber in 1..5
        return EffectiveSampling(
            temperature = if (opening) 1.0 else temperature,
            topP = if (opening) 1.0 else topP,
            openingVarietyApplied = opening,
            fullMoveNumber = moveNumber
        )
    }

    /**
     * Computes how long Maia should appear to think, scaled by the time control
     * and clamped so bullet/blitz games stay snappy and unlimited games don't stall.
     */
    fun sampleTargetDelayMs(
        baseSeconds: Int?,
        incrementSeconds: Int,
        fullMoveNumber: Int,
        random: Random = Random.Default
    ): Long {
        val rawBaseMs = when {
            baseSeconds == null -> 1_800.0
            baseSeconds <= 60 -> 450.0 + incrementSeconds * 180.0
            baseSeconds <= 180 -> 900.0 + incrementSeconds * 250.0
            baseSeconds <= 300 -> 1_300.0 + incrementSeconds * 300.0
            baseSeconds <= 600 -> 1_900.0 + incrementSeconds * 350.0
            else -> 2_600.0 + incrementSeconds * 400.0
        }

        // Slight natural pacing curve: faster in the first few book moves, a bit
        // more deliberate in the middlegame.
        val phaseFactor = when {
            fullMoveNumber in 1..5 -> 0.55
            fullMoveNumber in 6..15 -> 1.05
            fullMoveNumber in 16..35 -> 1.20
            else -> 0.90
        }

        // Skewed jitter around 1.0 so pauses feel varied instead of robotic.
        val jitter = 0.45 + random.nextDouble() * random.nextDouble() * 1.45
        val target = (rawBaseMs * phaseFactor * thinkMultiplier * jitter).toLong()

        val timeCap = when {
            baseSeconds == null -> maxDelayMs
            baseSeconds <= 60 -> minOf(maxDelayMs, 1_400L)
            baseSeconds <= 180 -> minOf(maxDelayMs, 2_800L)
            else -> maxDelayMs
        }

        return target.coerceIn(minOf(minDelayMs, timeCap), max(minOf(minDelayMs, timeCap), timeCap))
    }

    /**
     * Subtracts actual ONNX inference time from the target pause so the user never
     * gets double-charged for slow device inference.
     */
    fun remainingPauseMs(
        inferenceStartRealtimeMs: Long,
        targetDelayMs: Long,
        nowRealtimeMs: Long = SystemClock.elapsedRealtime()
    ): Long {
        val elapsed = (nowRealtimeMs - inferenceStartRealtimeMs).coerceAtLeast(0L)
        return (targetDelayMs - elapsed).coerceAtLeast(0L)
    }

    /**
     * Optional UI status line for the thinking indicator.
     */
    fun statusLabel(fullMoveNumber: Int, maiaRemainingMs: Long?): String = when {
        maiaRemainingMs != null && maiaRemainingMs in 1..15_000L -> "Low on time…"
        maxOpeningVariety && fullMoveNumber in 1..5 -> "Playing opening…"
        this == BLITZER -> "Moving fast…"
        this == CAUTIOUS -> "Double-checking…"
        this == CREATIVE -> "Looking for ideas…"
        else -> "Thinking…"
    }

    /**
     * Temperature + Top-P (nucleus) sampler over legal move logits.
     * Mirrors MaiaEncoding.sampleLegalMove.
     */
    fun <T> sampleMove(
        legalMoves: List<T>,
        logitForMove: (T) -> Double,
        tieBreakKey: (T) -> String,
        fen: String,
        random: Random = Random.Default
    ): T {
        require(legalMoves.isNotEmpty()) { "legalMoves must not be empty" }
        val effective = samplingForFen(fen)
        if (effective.temperature <= 0.0) {
            return legalMoves.maxWith(
                compareBy<T> { logitForMove(it) }.thenByDescending { tieBreakKey(it) }
            )
        }

        val safeTemp = effective.temperature.coerceIn(0.001, 1.0)
        val safeTopP = effective.topP.coerceIn(0.0, 1.0)

        data class Scored<M>(val move: M, val logit: Double, var weight: Double = 0.0)

        val scored = legalMoves.map { Scored(it, logitForMove(it) / safeTemp) }
        val maxLogit = scored.maxOf { it.logit }
        val weighted = scored.map {
            it.copy(weight = exp(it.logit - maxLogit))
        }.sortedWith(
            compareByDescending<Scored<T>> { it.weight }.thenBy { tieBreakKey(it.move) }
        )

        val fullTotal = weighted.sumOf { it.weight }
        val nucleus = mutableListOf<Scored<T>>()
        var cumulative = 0.0
        for (item in weighted) {
            nucleus.add(item)
            cumulative += item.weight / fullTotal
            if (safeTopP < 1.0 && cumulative >= safeTopP) break
        }

        val nucleusTotal = nucleus.sumOf { it.weight }
        var target = random.nextDouble() * nucleusTotal
        for (item in nucleus) {
            target -= item.weight
            if (target <= 0.0) return item.move
        }
        return nucleus.last().move
    }
}