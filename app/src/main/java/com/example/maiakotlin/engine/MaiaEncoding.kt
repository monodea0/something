package com.example.maiakotlin.engine

import kotlin.math.exp
import kotlin.math.max
import kotlin.random.Random

/**
 * Pure-Kotlin port of Mobile Maia's `MaiaEncoding` (from `lib/src/maia.dart`).
 *
 * Responsibilities:
 * 1. Convert a FEN string into the `[64 * 12]` one-hot float tensor (`tokenizeFen`).
 * 2. Build the `[64 * 97]` 8-ply historical tensor (`historicalTokens`).
 * 3. Map any UCI move string into Maia-3's `0..4351` output logit index (`moveIndex`).
 * 4. Normalize logits over legal moves (`legalMoveProbabilities`) and sample a move
 *    with Temperature + Top-P (`sampleLegalMove`).
 *
 * Keeping this object free of Android/ONNX imports makes it easy to unit-test.
 */
object MaiaEncoding {

    private val pieceChannelOffset = mapOf(
        'p' to 0,
        'n' to 1,
        'b' to 2,
        'r' to 3,
        'q' to 4,
        'k' to 5
    )

    private val promotionOffset = mapOf(
        'q' to 0,
        'r' to 1,
        'b' to 2,
        'n' to 3
    )

    /**
     * Returns an 8-element list of FEN strings, oldest first.
     *
     * When [useMoveHistory] is false (the default in released Mobile Maia),
     * the current position is repeated 8 times.
     */
    fun historyWindow(
        positions: List<String>,
        useMoveHistory: Boolean = false
    ): List<String> {
        require(positions.isNotEmpty()) { "positions must not be empty" }
        val window = if (useMoveHistory) {
            positions.takeLast(8)
        } else {
            listOf(positions.last())
        }
        val paddingCount = 8 - window.size
        return buildList(8) {
            repeat(paddingCount) { add(window.first()) }
            addAll(window)
        }
    }

    /**
     * Encodes an 8-board history window into a flat `FloatArray` of size `64 * 97` (`6208`).
     *
     * For each of the 64 squares:
     * - Channels `0..95` = 8 boards × 12 one-hot piece channels
     * - Channel `96`     = padding/reserved `0f`
     */
    fun historicalTokens(
        positions: List<String>,
        useMoveHistory: Boolean = false
    ): FloatArray {
        val cache = HashMap<String, FloatArray>()
        val boards = historyWindow(positions, useMoveHistory).map { fen ->
            cache.getOrPut(fen) { tokenizeFen(fen) }
        }
        return FloatArray(64 * 97) { index ->
            val square = index / 97
            val channel = index % 97
            if (channel == 96) {
                0f
            } else {
                val boardIdx = channel / 12
                val pieceChannel = channel % 12
                boards[boardIdx][square * 12 + pieceChannel]
            }
        }
    }

    /**
     * Encodes a single FEN string into a flat `FloatArray` of size `64 * 12` (`768`).
     *
     * Side-to-move orientation:
     * - When Black is to move, ranks are mirrored (`rank = 9 - originalRank`) and
     *   piece colors are flipped so the side to move always occupies channels `0..5`.
     */
    fun tokenizeFen(fen: String): FloatArray {
        val trimmed = fen.trim()
        val parts = trimmed.split(Regex("\\s+"))
        require(parts.size >= 2) { "Invalid FEN (missing side to move): $fen" }

        val blackToMove = parts[1] == "b"
        val ranks = parts[0].split("/")
        require(ranks.size == 8) { "Invalid FEN (expected 8 ranks): $fen" }

        val result = FloatArray(64 * 12)
        for (fenRank in 0..7) {
            var file = 0
            for (symbol in ranks[fenRank]) {
                if (symbol.isDigit()) {
                    file += symbol - '0'
                    continue
                }
                val originalWhite = symbol.isUpperCase()
                val type = symbol.lowercaseChar()
                val piece = pieceChannelOffset[type]
                    ?: error("Unknown piece symbol '$symbol' in FEN: $fen")

                val originalRank = 8 - fenRank
                val rank = if (blackToMove) 9 - originalRank else originalRank
                val isFriendly = if (blackToMove) !originalWhite else originalWhite

                val square = file + (rank - 1) * 8
                val channel = piece + if (isFriendly) 0 else 6
                result[square * 12 + channel] = 1f
                file++
            }
        }
        return result
    }

    /**
     * Maps a UCI move string (e.g. `"e2e4"` or `"e7e8q"`) to Maia-3's `0..4351` logit index.
     *
     * - Normal moves: `fromSquare * 64 + toSquare` -> `0..4095`
     * - Promotions:   `4096 + ((fromFile * 8 + toFile) * 4 + pieceOffset)` -> `4096..4351`
     */
    fun moveIndex(uci: String, blackToMove: Boolean): Int {
        val normalized = if (blackToMove) mirrorMove(uci) else uci
        if (normalized.length == 5) {
            val fromFile = fileIndex(normalized[0])
            val toFile = fileIndex(normalized[2])
            val piece = promotionOffset[normalized[4].lowercaseChar()]
                ?: error("Unknown promotion piece in UCI move: $uci")
            return 4096 + ((fromFile * 8 + toFile) * 4 + piece)
        }
        val fromSq = squareIndex(normalized.substring(0, 2))
        val toSq = squareIndex(normalized.substring(2, 4))
        return fromSq * 64 + toSq
    }

    /**
     * Mirrors a UCI move vertically (flips ranks `1 <-> 8`, `2 <-> 7`, etc.).
     * Files stay the same; promotion piece suffix (if any) is preserved.
     */
    fun mirrorMove(uci: String): String {
        fun mirrorSquare(sq: String): String {
            val file = sq[0]
            val rank = sq[1] - '0'
            return "$file${9 - rank}"
        }
        val from = mirrorSquare(uci.substring(0, 2))
        val to = mirrorSquare(uci.substring(2, 4))
        val promo = if (uci.length == 5) uci[4].toString() else ""
        return "$from$to$promo"
    }

    /**
     * Computes raw softmax probabilities over [legalUciMoves] only.
     * Temperature and Top-P are intentionally ignored here (policy explanation).
     */
    fun legalMoveProbabilities(
        legalUciMoves: List<String>,
        blackToMove: Boolean,
        logits: FloatArray
    ): List<Pair<String, Double>> {
        if (legalUciMoves.isEmpty()) return emptyList()
        val scored = legalUciMoves.map { uci ->
            uci to logits[moveIndex(uci, blackToMove)].toDouble()
        }
        val maxLogit = scored.maxOf { it.second }
        val weights = scored.map { (_, logit) -> exp(logit - maxLogit) }
        val total = weights.sum()
        return scored.mapIndexed { i, (uci, _) ->
            uci to (weights[i] / total)
        }.sortedWith(compareByDescending<Pair<String, Double>> { it.second }.thenBy { it.first })
    }

    /**
     * Samples a legal move from [logits] using Temperature and Top-P (nucleus sampling).
     *
     * - `temperature <= 0.0` picks the highest-logit legal move (deterministic argmax),
     *   tie-breaking alphabetically by UCI string.
     * - `temperature > 0.0` scales logits by `1 / temperature`, applies softmax,
     *   keeps the smallest prefix whose cumulative mass reaches `topP`, and samples.
     */
    fun sampleLegalMove(
        legalUciMoves: List<String>,
        blackToMove: Boolean,
        logits: FloatArray,
        temperature: Double = 1.0,
        topP: Double = 1.0,
        random: Random = Random.Default
    ): String {
        require(legalUciMoves.isNotEmpty()) { "legalUciMoves must not be empty" }
        val safeTopP = topP.coerceIn(0.0, 1.0)

        if (temperature <= 0.0) {
            return legalUciMoves.reduce { best, move ->
                val bestLogit = logits[moveIndex(best, blackToMove)]
                val moveLogit = logits[moveIndex(move, blackToMove)]
                when {
                    moveLogit > bestLogit -> move
                    moveLogit == bestLogit && move < best -> move
                    else -> best
                }
            }
        }

        val safeTemp = temperature.coerceIn(0.001, 1.0)
        val scored = legalUciMoves.map { uci ->
            uci to (logits[moveIndex(uci, blackToMove)].toDouble() / safeTemp)
        }
        val maxLogit = scored.maxOf { it.second }

        val weighted = scored.map { (uci, logit) ->
            uci to exp(logit - maxLogit)
        }.sortedWith(compareByDescending<Pair<String, Double>> { it.second }.thenBy { it.first })

        val fullTotal = weighted.sumOf { it.second }
        val nucleus = mutableListOf<Pair<String, Double>>()
        var cumulative = 0.0
        for (item in weighted) {
            nucleus.add(item)
            cumulative += item.second / fullTotal
            if (safeTopP < 1.0 && cumulative >= safeTopP) break
        }

        val nucleusTotal = nucleus.sumOf { it.second }
        var target = random.nextDouble() * nucleusTotal
        for ((uci, weight) in nucleus) {
            target -= weight
            if (target <= 0.0) return uci
        }
        return nucleus.last().first
    }

    private fun fileIndex(file: Char): Int = file - 'a'
    private fun squareIndex(square: String): Int =
        fileIndex(square[0]) + ((square[1] - '0') - 1) * 8
}