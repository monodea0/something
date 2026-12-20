package com.example.maiakotlin.chess

enum class PlayerSide { White, Black, Random }

enum class GameResult(val pgnTag: String) {
    WhiteWins("1-0"),
    BlackWins("0-1"),
    Draw("1/2-1/2")
}

enum class TimePreset(val label: String, val initialMillis: Long, val incrementMillis: Long) {
    Bullet1_0("1 + 0", 60_000L, 0L),
    Blitz3_2("3 + 2", 180_000L, 2_000L),
    Blitz5_0("5 + 0", 300_000L, 0L),
    Rapid10_0("10 + 0", 600_000L, 0L),
    Classical15_10("15 + 10", 900_000L, 10_000L),
    Unlimited("∞", 0L, 0L)
}

enum class PieceRole(val symbol: Char) {
    Pawn('p'),
    Knight('n'),
    Bishop('b'),
    Rook('r'),
    Queen('q'),
    King('k')
}

data class ChessPiece(
    val isWhite: Boolean,
    val role: PieceRole
) {
    fun toFenChar(): Char = if (isWhite) role.symbol.uppercaseChar() else role.symbol

    companion object {
        fun fromFenChar(c: Char): ChessPiece? {
            val isWhite = c.isUpperCase()
            val role = when (c.lowercaseChar()) {
                'p' -> PieceRole.Pawn
                'n' -> PieceRole.Knight
                'b' -> PieceRole.Bishop
                'r' -> PieceRole.Rook
                'q' -> PieceRole.Queen
                'k' -> PieceRole.King
                else -> return null
            }
            return ChessPiece(isWhite, role)
        }
    }
}

data class Square(val file: Int, val rank: Int) {
    fun toAlgebraic(): String = "${'a' + file}${rank + 1}"

    companion object {
        fun fromAlgebraic(str: String): Square? {
            if (str.length < 2) return null
            val f = str[0] - 'a'
            val r = str[1] - '1'
            if (f !in 0..7 || r !in 0..7) return null
            return Square(f, r)
        }
    }
}

data class BoardState(
    val pieces: Map<Square, ChessPiece> = emptyMap(),
    val isWhiteTurn: Boolean = true,
    val canWhiteCastleKingSide: Boolean = true,
    val canWhiteCastleQueenSide: Boolean = true,
    val canBlackCastleKingSide: Boolean = true,
    val canBlackCastleQueenSide: Boolean = true,
    val enPassantTarget: Square? = null,
    val halfMoveClock: Int = 0,
    val fullMoveNumber: Int = 1,
    val ply: Int = 0,
    val moveHistory: List<String> = emptyList(),
    val fenHistory: List<String> = emptyList()
) {
    // Compatibility alias for AppViewModel
    val whiteToMove: Boolean
        get() = isWhiteTurn

    fun pieceAt(square: Square): ChessPiece? = pieces[square]

    fun tryApplyMove(from: Square, to: Square, promotion: PieceRole? = null): BoardState? {
        val legal = ChessRules.findLegalMove(this, from, to, promotion) ?: return null
        return ChessRules.applyMoveUnchecked(this, legal)
    }

    fun toFen(): String {
        val sb = StringBuilder()
        for (rank in 7 downTo 0) {
            var empty = 0
            for (file in 0..7) {
                val p = pieces[Square(file, rank)]
                if (p == null) {
                    empty++
                } else {
                    if (empty > 0) {
                        sb.append(empty)
                        empty = 0
                    }
                    sb.append(p.toFenChar())
                }
            }
            if (empty > 0) sb.append(empty)
            if (rank > 0) sb.append('/')
        }
        sb.append(if (isWhiteTurn) " w " else " b ")
        val castling = buildString {
            if (canWhiteCastleKingSide) append('K')
            if (canWhiteCastleQueenSide) append('Q')
            if (canBlackCastleKingSide) append('k')
            if (canBlackCastleQueenSide) append('q')
        }
        sb.append(if (castling.isEmpty()) "-" else castling)
        sb.append(' ')
        sb.append(enPassantTarget?.toAlgebraic() ?: "-")
        sb.append(" $halfMoveClock $fullMoveNumber")
        return sb.toString()
    }

    companion object {
        const val START_FEN = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"
        const val INITIAL_FEN = START_FEN

        fun initial(): BoardState {
            val b = fromFen(START_FEN)
            return b.copy(fenHistory = listOf(START_FEN))
        }

        fun fromFen(fen: String): BoardState {
            val parts = fen.trim().split(Regex("\\s+"))
            val map = mutableMapOf<Square, ChessPiece>()
            val ranks = parts.getOrNull(0)?.split('/') ?: emptyList()
            for (rIdx in ranks.indices) {
                val rank = 7 - rIdx
                if (rank !in 0..7) continue
                var file = 0
                for (ch in ranks[rIdx]) {
                    if (ch.isDigit()) {
                        file += ch.digitToInt()
                    } else {
                        val piece = ChessPiece.fromFenChar(ch)
                        if (piece != null && file in 0..7) {
                            map[Square(file, rank)] = piece
                        }
                        file++
                    }
                }
            }
            val turn = parts.getOrNull(1)?.equals("w", ignoreCase = true) ?: true
            val castling = parts.getOrNull(2) ?: "-"
            val ep = parts.getOrNull(3)?.takeIf { it != "-" }?.let { Square.fromAlgebraic(it) }
            val halfMove = parts.getOrNull(4)?.toIntOrNull() ?: 0
            val fullMove = parts.getOrNull(5)?.toIntOrNull() ?: 1
            return BoardState(
                pieces = map,
                isWhiteTurn = turn,
                canWhiteCastleKingSide = 'K' in castling,
                canWhiteCastleQueenSide = 'Q' in castling,
                canBlackCastleKingSide = 'k' in castling,
                canBlackCastleQueenSide = 'q' in castling,
                enPassantTarget = ep,
                halfMoveClock = halfMove,
                fullMoveNumber = fullMove
            )
        }

        fun parseFen(fen: String): BoardState {
            val parts = fen.trim().split(Regex("\\s+"))
            require(parts.size == 6) { "FEN must contain six fields." }
            require(parts[1] == "w" || parts[1] == "b") { "Turn must be w or b." }
            require(
                parts[2] == "-" ||
                    (parts[2].all { it in "KQkq" } && parts[2].toSet().size == parts[2].length)
            ) { "Castling rights are invalid." }
            require(parts[3] == "-" || Square.fromAlgebraic(parts[3]) != null) {
                "En passant square is invalid."
            }
            require(parts[4].toIntOrNull()?.let { it >= 0 } == true) {
                "Halfmove clock must be a non-negative number."
            }
            require(parts[5].toIntOrNull()?.let { it >= 1 } == true) {
                "Fullmove number must be a positive number."
            }

            val ranks = parts[0].split('/')
            require(ranks.size == 8) { "Piece placement must contain eight ranks." }
            val pieces = mutableMapOf<Square, ChessPiece>()
            ranks.forEachIndexed { rankIndex, rankText ->
                var file = 0
                rankText.forEach { symbol ->
                    if (symbol in '1'..'8') {
                        file += symbol.digitToInt()
                    } else {
                        val piece = ChessPiece.fromFenChar(symbol)
                            ?: throw IllegalArgumentException("Piece placement contains an invalid piece.")
                        require(file < 8) { "A rank contains more than eight squares." }
                        pieces[Square(file, 7 - rankIndex)] = piece
                        file++
                    }
                    require(file <= 8) { "A rank contains more than eight squares." }
                }
                require(file == 8) { "Each rank must contain exactly eight squares." }
            }
            require(
                pieces.values.count { it == ChessPiece(true, PieceRole.King) } == 1 &&
                    pieces.values.count { it == ChessPiece(false, PieceRole.King) } == 1
            ) { "Position must contain one king of each color." }

            val parsed = fromFen(fen)
            return parsed.copy(fenHistory = listOf(parsed.toFen()))
        }
    }
}