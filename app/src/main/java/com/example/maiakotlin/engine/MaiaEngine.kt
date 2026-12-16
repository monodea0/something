package com.example.maiakotlin.engine

import android.content.Context
import com.example.maiakotlin.chess.BoardState
import com.example.maiakotlin.chess.Square
import kotlin.random.Random

/**
 * Shell wrapper for Maia-3 ONNX inference (assets/models/maia3-79m.onnx).
 * Currently returns a random valid piece move so the UI shell is playable
 * immediately while we wire up tensor encoding & Stockfish legal move filtering.
 */
class MaiaEngine(private val context: Context) {

    fun chooseMove(board: BoardState, targetElo: Int): Pair<Square, Square>? {
        val candidates = mutableListOf<Pair<Square, Square>>()
        for (i in 0 until 64) {
            val from = Square.fromIndex(i)
            val piece = board.pieceAt(from) ?: continue
            if (piece.isWhite != board.whiteToMove) continue

            val offsets = listOf(
                Pair(0, 1), Pair(0, -1), Pair(1, 0), Pair(-1, 0),
                Pair(1, 1), Pair(-1, 1), Pair(1, -1), Pair(-1, -1),
                Pair(1, 2), Pair(2, 1), Pair(-1, 2), Pair(-2, 1)
            )
            for ((df, dr) in offsets) {
                val nf = from.file + df
                val nr = from.rank + dr
                if (nf in 0..7 && nr in 0..7) {
                    val to = Square(nf, nr)
                    val dest = board.pieceAt(to)
                    if (dest == null || dest.isWhite != piece.isWhite) {
                        candidates.add(from to to)
                    }
                }
            }
        }
        return if (candidates.isEmpty()) null else candidates[Random.nextInt(candidates.size)]
    }

    fun close() {
        // Release OrtSession / OrtEnvironment once wired
    }
}