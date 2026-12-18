package com.example.maiakotlin.engine

import kotlin.math.exp
import kotlin.random.Random

object MaiaEncoding {
    private val pieceOrder = mapOf(
        'p' to 0, 'n' to 1, 'b' to 2, 'r' to 3, 'q' to 4, 'k' to 5
    )
    private val promoOrder = mapOf(
        'q' to 0, 'r' to 1, 'b' to 2, 'n' to 3
    )

    fun tokenizeFen(fen: String): FloatArray {
        val parts = fen.trim().split(Regex("\\s+"))
        require(parts.size >= 2) { "Invalid FEN: $fen" }
        val blackToMove = parts[1] == "b"
        val result = FloatArray(64 * 12)
        val ranks = parts[0].split('/')
        require(ranks.size == 8) { "Invalid FEN ranks: $fen" }

        for (fenRank in 0 until 8) {
            var file = 0
            for (symbol in ranks[fenRank]) {
                val empty = symbol.digitToIntOrNull()
                if (empty != null) {
                    file += empty
                    continue
                }
                val originalWhite = symbol.isUpperCase()
                val type = symbol.lowercaseChar()
                val originalRank = 8 - fenRank
                val rank = if (blackToMove) 9 - originalRank else originalRank
                val white = if (blackToMove) !originalWhite else originalWhite
                val square = file + (rank - 1) * 8
                val piece = pieceOrder[type] ?: error("Unknown piece: $symbol")
                val channel = piece + if (white) 0 else 6
                result[square * 12 + channel] = 1f
                file++
            }
        }
        return result
    }

    fun historicalTokens(
        positions: List<String>,
        useMoveHistory: Boolean = false
    ): FloatArray {
        require(positions.isNotEmpty()) { "positions must not be empty" }
        val window = if (useMoveHistory) {
            positions.takeLast(8)
        } else {
            listOf(positions.last())
        }
        val padded = List(8 - window.size) { window.first() } + window
        val cache = HashMap<String, FloatArray>()
        val boards = padded.map { fen -> cache.getOrPut(fen) { tokenizeFen(fen) } }

        val out = FloatArray(64 * 97)
        for (square in 0 until 64) {
            val base = square * 97
            val boardBase = square * 12
            for (channel in 0 until 96) {
                if (channel == 96) continue
                out[base + channel] = boards[channel / 12][boardBase + (channel % 12)]
            }
            out[base + 96] = 0f
        }
        return out
    }

    fun mirrorMove(uci: String): String {
        fun mirrorSquare(sq: String): String {
            val file = sq[0]
            val rank = 9 - sq[1].digitToInt()
            return "$file$rank"
        }
        val from = mirrorSquare(uci.substring(0, 2))
        val to = mirrorSquare(uci.substring(2, 4))
        val promo = if (uci.length == 5) uci[4].lowercaseChar().toString() else ""
        return "$from$to$promo"
    }

    fun moveIndex(uci: String, blackToMove: Boolean): Int {
        val normalized = if (blackToMove) mirrorMove(uci) else uci.lowercase()
        if (normalized.length == 5) {
            val fromFile = normalized[0] - 'a'
            val toFile = normalized[2] - 'a'
            val piece = promoOrder[normalized[4]] ?: error("Unknown promo: ${normalized[4]}")
            return 4096 + ((fromFile * 8 + toFile) * 4 + piece)
        }
        val fromSq = (normalized[0] - 'a') + (normalized[1].digitToInt() - 1) * 8
        val toSq = (normalized[2] - 'a') + (normalized[3].digitToInt() - 1) * 8
        return fromSq * 64 + toSq
    }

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
                val bestIdx = moveIndex(best, blackToMove).coerceIn(0, logits.lastIndex)
                val moveIdx = moveIndex(move, blackToMove).coerceIn(0, logits.lastIndex)
                val cmp = logits[moveIdx].compareTo(logits[bestIdx])
                if (cmp > 0 || (cmp == 0 && move < best)) move else best
            }
        }

        val safeTemp = temperature.coerceIn(0.001, 1.0)
        val scored = legalUciMoves.map { uci ->
            val idx = moveIndex(uci, blackToMove).coerceIn(0, logits.lastIndex)
            uci to (logits[idx].toDouble() / safeTemp)
        }
        val maxLogit = scored.maxOf { it.second }
        val weighted = scored
            .map { (uci, scaled) -> uci to exp(scaled - maxLogit) }
            .sortedWith { a, b ->
                val cmp = b.second.compareTo(a.second)
                if (cmp != 0) cmp else a.first.compareTo(b.first)
            }

        val fullTotal = weighted.sumOf { it.second }
        val nucleus = ArrayList<Pair<String, Double>>(weighted.size)
        var cumulative = 0.0
        for ((uci, weight) in weighted) {
            nucleus.add(uci to weight)
            cumulative += weight / fullTotal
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
}
