package com.example.maiakotlin.chess

enum class PlayerSide { White, Black, Random }

enum class GameResult(val pgnTag: String) {
    WhiteWins("1-0"),
    BlackWins("0-1"),
    Draw("1/2-1/2")
}

enum class TimePreset(val label: String, val minutes: Int, val incrementSeconds: Int) {
    Unlimited("Unlimited", 0, 0),
    Bullet1_0("1 + 0", 1, 0),
    Bullet2_1("2 + 1", 2, 1),
    Blitz3_0("3 + 0", 3, 0),
    Blitz3_2("3 + 2", 3, 2),
    Blitz5_0("5 + 0", 5, 0),
    Blitz5_3("5 + 3", 5, 3),
    Rapid10_0("10 + 0", 10, 0),
    Rapid10_5("10 + 5", 10, 5),
    Classical15_10("15 + 10", 15, 10),
    Classical30_0("30 + 0", 30, 0)
}

enum class PieceRole(val symbol: Char) {
    Pawn('P'),
    Knight('N'),
    Bishop('B'),
    Rook('R'),
    Queen('Q'),
    King('K')
}

data class ChessPiece(val role: PieceRole, val isWhite: Boolean) {
    val fenChar: Char get() = if (isWhite) role.symbol else role.symbol.lowercaseChar()

    companion object {
        fun fromFenChar(c: Char): ChessPiece? {
            val isWhite = c.isUpperCase()
            val role = when (c.uppercaseChar()) {
                'P' -> PieceRole.Pawn
                'N' -> PieceRole.Knight
                'B' -> PieceRole.Bishop
                'R' -> PieceRole.Rook
                'Q' -> PieceRole.Queen
                'K' -> PieceRole.King
                else -> return null
            }
            return ChessPiece(role, isWhite)
        }
    }
}

data class Square(val file: Int, val rank: Int) {
    val index: Int get() = rank * 8 + file
    val algebraic: String get() = "${'a' + file}${rank + 1}"

    companion object {
        fun fromIndex(index: Int): Square = Square(index % 8, index / 8)
    }
}

data class BoardState(
    val squares: List<ChessPiece?>,
    val whiteToMove: Boolean,
    val moveHistory: List<String>,
    val fenHistory: List<String>
) {
    val ply: Int get() = moveHistory.size

    fun pieceAt(square: Square): ChessPiece? = squares.getOrNull(square.index)

    fun toFen(): String {
        val sb = StringBuilder()
        for (rank in 7 downTo 0) {
            var empty = 0
            for (file in 0..7) {
                val piece = squares[rank * 8 + file]
                if (piece == null) {
                    empty++
                } else {
                    if (empty > 0) {
                        sb.append(empty)
                        empty = 0
                    }
                    sb.append(piece.fenChar)
                }
            }
            if (empty > 0) sb.append(empty)
            if (rank > 0) sb.append('/')
        }
        val fullMoves = (ply / 2) + 1
        sb.append(if (whiteToMove) " w KQkq - 0 $fullMoves" else " b KQkq - 0 $fullMoves")
        return sb.toString()
    }

    fun tryApplyMove(from: Square, to: Square): BoardState? {
        val moving = pieceAt(from) ?: return null
        if (moving.isWhite != whiteToMove) return null
        val target = pieceAt(to)
        if (target != null && target.isWhite == moving.isWhite) return null

        val mutable = squares.toMutableList()
        mutable[from.index] = null
        // Auto-queen pawn promotion in V1 shell
        val promoted = if (moving.role == PieceRole.Pawn && (to.rank == 7 || to.rank == 0)) {
            ChessPiece(PieceRole.Queen, moving.isWhite)
        } else {
            moving
        }
        mutable[to.index] = promoted

        val uci = "${from.algebraic}${to.algebraic}"
        val nextFen = BoardState(mutable, !whiteToMove, moveHistory + uci, fenHistory).toFen()
        return BoardState(
            squares = mutable,
            whiteToMove = !whiteToMove,
            moveHistory = moveHistory + uci,
            fenHistory = fenHistory + nextFen
        )
    }

    companion object {
        const val INITIAL_FEN = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"

        fun fromFen(fen: String): BoardState {
            val parts = fen.trim().split(" ")
            val ranks = parts[0].split("/")
            val cells = MutableList<ChessPiece?>(64) { null }
            for (fenRankIdx in 0..7) {
                val rank = 7 - fenRankIdx
                var file = 0
                for (ch in ranks[fenRankIdx]) {
                    if (ch.isDigit()) {
                        file += ch.digitToInt()
                    } else {
                        cells[rank * 8 + file] = ChessPiece.fromFenChar(ch)
                        file++
                    }
                }
            }
            val whiteTurn = parts.getOrNull(1) != "b"
            return BoardState(
                squares = cells,
                whiteToMove = whiteTurn,
                moveHistory = emptyList(),
                fenHistory = listOf(fen.trim())
            )
        }

        fun initial(): BoardState = fromFen(INITIAL_FEN)
    }
}