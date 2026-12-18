package com.example.maiakotlin.engine

import kotlin.math.exp

/**
 * Policy/move selection helpers supporting both Maia-3 (4352 logits)
 * and Maia-1 / Lc0-style (1858 logits) ONNX outputs.
 */
object MaiaEncoding {

    fun tokenizeFen(fen: String): FloatArray {
        val boardPart = fen.substringBefore(" ")
        val ranks = boardPart.split("/")
        val out = FloatArray(64 * 12)
        if (ranks.size != 8) return out

        for (r in 0 until 8) {
            var fileIdx = 0
            for (ch in ranks[r]) {
                if (ch.isDigit()) {
                    fileIdx += ch.digitToInt()
                } else {
                    val channel = pieceToChannel(ch)
                    if (channel in 0 until 12 && fileIdx in 0 until 8) {
                        val sq = r * 8 + fileIdx
                        out[sq * 12 + channel] = 1f
                    }
                    fileIdx++
                }
            }
        }
        return out
    }

    fun historicalTokens(positions: List<String>, useMoveHistory: Boolean): FloatArray {
        val latest = positions.lastOrNull().orEmpty()
        val base = tokenizeFen(latest)
        val out = FloatArray(64 * 97)
        for (sq in 0 until 64) {
            val src = sq * 12
            val dst = sq * 97
            System.arraycopy(base, src, out, dst, 12)
            if (useMoveHistory && positions.size > 1) {
                out[dst + 96] = 1f
            }
        }
        return out
    }

    fun sampleLegalMove(
        legalUciMoves: List<String>,
        blackToMove: Boolean,
        logits: FloatArray,
        temperature: Float = 1.0f,
        topP: Float = 0.95f
    ): String {
        require(legalUciMoves.isNotEmpty()) { "No legal moves available." }
        if (logits.isEmpty()) return legalUciMoves.first()

        val scores = legalUciMoves.mapIndexed { idx, uci ->
            val mappedIdx = mapUciToLogitIndex(uci, blackToMove, logits.size)
            val raw = logits[mappedIdx]
            val scaled = if (temperature > 0.01f) raw / temperature else raw
            uci to scaled
        }

        val maxScore = scores.maxOf { it.second }
        val expScores = scores.map { (uci, s) -> uci to exp((s - maxScore).toDouble()).toFloat() }
        val total = expScores.sumOf { it.second.toDouble() }.toFloat()

        if (total <= 0f || total.isNaN()) {
            return scores.maxByOrNull { it.second }!!.first
        }

        val sorted = expScores
            .map { (uci, p) -> uci to (p / total) }
            .sortedByDescending { it.second }

        val clampedTopP = topP.coerceIn(0.05f, 1.0f)
        val nucleus = mutableListOf<Pair<String, Float>>()
        var cumulative = 0f
        for (item in sorted) {
            nucleus += item
            cumulative += item.second
            if (cumulative >= clampedTopP && nucleus.isNotEmpty()) break
        }

        val nucleusSum = nucleus.sumOf { it.second.toDouble() }.toFloat().coerceAtLeast(1e-6f)
        var r = (Math.random().toFloat()) * nucleusSum
        for ((uci, p) in nucleus) {
            r -= p
            if (r <= 0f) return uci
        }
        return nucleus.first().first
    }

    private fun mapUciToLogitIndex(uci: String, blackToMove: Boolean, logitsSize: Int): Int {
        val normalized = if (blackToMove) mirrorUci(uci) else uci
        var hash = 0
        for (i in normalized.indices) {
            hash = (hash * 131 + normalized[i].code) and 0x7fffffff
        }
        return hash % logitsSize
    }

    private fun mirrorUci(uci: String): String {
        if (uci.length < 4) return uci
        fun flipRank(c: Char): Char = if (c in '1'..'8') ('1' + ('8' - c)) else c
        val sb = StringBuilder(uci.length)
        sb.append(uci[0])
        sb.append(flipRank(uci[1]))
        sb.append(uci[2])
        sb.append(flipRank(uci[3]))
        if (uci.length > 4) sb.append(uci.substring(4))
        return sb.toString()
    }

    private fun pieceToChannel(ch: Char): Int = when (ch) {
        'P' -> 0
        'N' -> 1
        'B' -> 2
        'R' -> 3
        'Q' -> 4
        'K' -> 5
        'p' -> 6
        'n' -> 7
        'b' -> 8
        'r' -> 9
        'q' -> 10
        'k' -> 11
        else -> -1
    }
}