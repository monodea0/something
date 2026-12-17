package com.example.maiakotlin.chess

import kotlin.math.abs

enum class CastlingSide {
    KingSide,
    QueenSide
}

data class MoveSpec(
    val from: Square,
    val to: Square,
    val promotion: PieceRole? = null,
    val isEnPassant: Boolean = false,
    val castlingSide: CastlingSide? = null
) {
    fun toUci(): String {
        val promoChar = when (promotion) {
            PieceRole.Queen -> "q"
            PieceRole.Rook -> "r"
            PieceRole.Bishop -> "b"
            PieceRole.Knight -> "n"
            else -> ""
        }
        return "${from.toAlgebraic()}${to.toAlgebraic()}$promoChar"
    }

    companion object {
        fun fromUci(uci: String): MoveSpec? {
            val cleaned = uci.trim().lowercase()
            if (cleaned.length < 4) return null
            val from = Square.fromAlgebraic(cleaned.substring(0, 2)) ?: return null
            val to = Square.fromAlgebraic(cleaned.substring(2, 4)) ?: return null
            val promo = if (cleaned.length >= 5) {
                when (cleaned[4]) {
                    'q' -> PieceRole.Queen
                    'r' -> PieceRole.Rook
                    'b' -> PieceRole.Bishop
                    'n' -> PieceRole.Knight
                    else -> null
                }
            } else {
                null
            }
            return MoveSpec(from = from, to = to, promotion = promo)
        }
    }
}

enum class GameOutcome {
    Checkmate,
    Stalemate,
    ThreefoldRepetition,
    FiftyMoveRule,
    InsufficientMaterial
}

data class GameStatus(
    val isGameOver: Boolean,
    val outcome: GameOutcome? = null,
    val resultString: String? = null,
    val inCheck: Boolean = false
)

object ChessRules {

    fun isInCheck(board: BoardState, whiteKing: Boolean): Boolean {
        val kingSq = findKing(board, whiteKing) ?: return false
        return isSquareAttacked(board, kingSq, byWhite = !whiteKing)
    }

    fun findKing(board: BoardState, whiteKing: Boolean): Square? {
        for (rank in 0..7) {
            for (file in 0..7) {
                val sq = Square(file, rank)
                val piece = board.pieceAt(sq)
                if (piece != null && piece.isWhite == whiteKing && piece.role == PieceRole.King) {
                    return sq
                }
            }
        }
        return null
    }

    fun isSquareAttacked(board: BoardState, target: Square, byWhite: Boolean): Boolean {
        // Pawn attacks
        val pawnDir = if (byWhite) 1 else -1
        val attackRank = target.rank - pawnDir
        if (attackRank in 0..7) {
            for (df in listOf(-1, 1)) {
                val af = target.file + df
                if (af in 0..7) {
                    val p = board.pieceAt(Square(af, attackRank))
                    if (p != null && p.isWhite == byWhite && p.role == PieceRole.Pawn) {
                        return true
                    }
                }
            }
        }

        // Knight attacks
        val knightJumps = listOf(
            -2 to -1, -2 to 1, -1 to -2, -1 to 2,
            1 to -2, 1 to 2, 2 to -1, 2 to 1
        )
        for ((df, dr) in knightJumps) {
            val nf = target.file + df
            val nr = target.rank + dr
            if (nf in 0..7 && nr in 0..7) {
                val p = board.pieceAt(Square(nf, nr))
                if (p != null && p.isWhite == byWhite && p.role == PieceRole.Knight) {
                    return true
                }
            }
        }

        // King attacks (adjacent squares)
        for (df in -1..1) {
            for (dr in -1..1) {
                if (df == 0 && dr == 0) continue
                val kf = target.file + df
                val kr = target.rank + dr
                if (kf in 0..7 && kr in 0..7) {
                    val p = board.pieceAt(Square(kf, kr))
                    if (p != null && p.isWhite == byWhite && p.role == PieceRole.King) {
                        return true
                    }
                }
            }
        }

        // Orthogonal sliders: Rook & Queen
        val orthoDirs = listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)
        for ((df, dr) in orthoDirs) {
            var f = target.file + df
            var r = target.rank + dr
            while (f in 0..7 && r in 0..7) {
                val p = board.pieceAt(Square(f, r))
                if (p != null) {
                    if (p.isWhite == byWhite && (p.role == PieceRole.Rook || p.role == PieceRole.Queen)) {
                        return true
                    }
                    break
                }
                f += df
                r += dr
            }
        }

        // Diagonal sliders: Bishop & Queen
        val diagDirs = listOf(1 to 1, 1 to -1, -1 to 1, -1 to -1)
        for ((df, dr) in diagDirs) {
            var f = target.file + df
            var r = target.rank + dr
            while (f in 0..7 && r in 0..7) {
                val p = board.pieceAt(Square(f, r))
                if (p != null) {
                    if (p.isWhite == byWhite && (p.role == PieceRole.Bishop || p.role == PieceRole.Queen)) {
                        return true
                    }
                    break
                }
                f += df
                r += dr
            }
        }

        return false
    }

    fun generatePseudoLegalMoves(board: BoardState, sideToMoveWhite: Boolean): List<MoveSpec> {
        val moves = mutableListOf<MoveSpec>()
        for (rank in 0..7) {
            for (file in 0..7) {
                val from = Square(file, rank)
                val piece = board.pieceAt(from) ?: continue
                if (piece.isWhite != sideToMoveWhite) continue

                when (piece.role) {
                    PieceRole.Pawn -> addPawnMoves(board, from, sideToMoveWhite, moves)
                    PieceRole.Knight -> addStepMoves(
                        board, from, sideToMoveWhite,
                        listOf(-2 to -1, -2 to 1, -1 to -2, -1 to 2, 1 to -2, 1 to 2, 2 to -1, 2 to 1),
                        moves
                    )
                    PieceRole.King -> {
                        addStepMoves(
                            board, from, sideToMoveWhite,
                            listOf(-1 to -1, -1 to 0, -1 to 1, 0 to -1, 0 to 1, 1 to -1, 1 to 0, 1 to 1),
                            moves
                        )
                        addCastlingMoves(board, from, sideToMoveWhite, moves)
                    }
                    PieceRole.Rook -> addRayMoves(
                        board, from, sideToMoveWhite,
                        listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1),
                        moves
                    )
                    PieceRole.Bishop -> addRayMoves(
                        board, from, sideToMoveWhite,
                        listOf(1 to 1, 1 to -1, -1 to 1, -1 to -1),
                        moves
                    )
                    PieceRole.Queen -> addRayMoves(
                        board, from, sideToMoveWhite,
                        listOf(
                            1 to 0, -1 to 0, 0 to 1, 0 to -1,
                            1 to 1, 1 to -1, -1 to 1, -1 to -1
                        ),
                        moves
                    )
                }
            }
        }
        return moves
    }

    private fun addPawnMoves(
        board: BoardState,
        from: Square,
        isWhite: Boolean,
        out: MutableList<MoveSpec>
    ) {
        val dir = if (isWhite) 1 else -1
        val startRank = if (isWhite) 1 else 6
        val promoRank = if (isWhite) 7 else 0

        val oneRank = from.rank + dir
        if (oneRank in 0..7) {
            val oneStepSq = Square(from.file, oneRank)
            if (board.pieceAt(oneStepSq) == null) {
                if (oneRank == promoRank) {
                    for (role in listOf(PieceRole.Queen, PieceRole.Rook, PieceRole.Bishop, PieceRole.Knight)) {
                        out.add(MoveSpec(from, oneStepSq, promotion = role))
                    }
                } else {
                    out.add(MoveSpec(from, oneStepSq))
                    val twoRank = from.rank + 2 * dir
                    if (from.rank == startRank && twoRank in 0..7) {
                        val twoStepSq = Square(from.file, twoRank)
                        if (board.pieceAt(twoStepSq) == null) {
                            out.add(MoveSpec(from, twoStepSq))
                        }
                    }
                }
            }

            // Captures (normal and en passant)
            for (df in listOf(-1, 1)) {
                val cf = from.file + df
                if (cf in 0..7) {
                    val targetSq = Square(cf, oneRank)
                    val targetPiece = board.pieceAt(targetSq)
                    if (targetPiece != null && targetPiece.isWhite != isWhite) {
                        if (oneRank == promoRank) {
                            for (role in listOf(PieceRole.Queen, PieceRole.Rook, PieceRole.Bishop, PieceRole.Knight)) {
                                out.add(MoveSpec(from, targetSq, promotion = role))
                            }
                        } else {
                            out.add(MoveSpec(from, targetSq))
                        }
                    } else if (board.enPassantTarget == targetSq) {
                        out.add(MoveSpec(from, targetSq, isEnPassant = true))
                    }
                }
            }
        }
    }

    private fun addStepMoves(
        board: BoardState,
        from: Square,
        isWhite: Boolean,
        offsets: List<Pair<Int, Int>>,
        out: MutableList<MoveSpec>
    ) {
        for ((df, dr) in offsets) {
            val f = from.file + df
            val r = from.rank + dr
            if (f in 0..7 && r in 0..7) {
                val target = Square(f, r)
                val occupant = board.pieceAt(target)
                if (occupant == null || occupant.isWhite != isWhite) {
                    out.add(MoveSpec(from, target))
                }
            }
        }
    }

    private fun addRayMoves(
        board: BoardState,
        from: Square,
        isWhite: Boolean,
        dirs: List<Pair<Int, Int>>,
        out: MutableList<MoveSpec>
    ) {
        for ((df, dr) in dirs) {
            var f = from.file + df
            var r = from.rank + dr
            while (f in 0..7 && r in 0..7) {
                val target = Square(f, r)
                val occupant = board.pieceAt(target)
                if (occupant == null) {
                    out.add(MoveSpec(from, target))
                } else {
                    if (occupant.isWhite != isWhite) {
                        out.add(MoveSpec(from, target))
                    }
                    break
                }
                f += df
                r += dr
            }
        }
    }

    private fun addCastlingMoves(
        board: BoardState,
        kingFrom: Square,
        isWhite: Boolean,
        out: MutableList<MoveSpec>
    ) {
        val homeRank = if (isWhite) 0 else 7
        if (kingFrom != Square(4, homeRank)) return
        if (isInCheck(board, isWhite)) return

        val canKingSide = if (isWhite) board.canWhiteCastleKingSide else board.canBlackCastleKingSide
        if (canKingSide) {
            val f1 = Square(5, homeRank)
            val g1 = Square(6, homeRank)
            val rookSq = Square(7, homeRank)
            val rook = board.pieceAt(rookSq)
            if (rook != null && rook.isWhite == isWhite && rook.role == PieceRole.Rook &&
                board.pieceAt(f1) == null && board.pieceAt(g1) == null &&
                !isSquareAttacked(board, f1, !isWhite) && !isSquareAttacked(board, g1, !isWhite)
            ) {
                out.add(MoveSpec(kingFrom, g1, castlingSide = CastlingSide.KingSide))
            }
        }

        val canQueenSide = if (isWhite) board.canWhiteCastleQueenSide else board.canBlackCastleQueenSide
        if (canQueenSide) {
            val d1 = Square(3, homeRank)
            val c1 = Square(2, homeRank)
            val b1 = Square(1, homeRank)
            val rookSq = Square(0, homeRank)
            val rook = board.pieceAt(rookSq)
            if (rook != null && rook.isWhite == isWhite && rook.role == PieceRole.Rook &&
                board.pieceAt(d1) == null && board.pieceAt(c1) == null && board.pieceAt(b1) == null &&
                !isSquareAttacked(board, d1, !isWhite) && !isSquareAttacked(board, c1, !isWhite)
            ) {
                out.add(MoveSpec(kingFrom, c1, castlingSide = CastlingSide.QueenSide))
            }
        }
    }

    fun generateLegalMoves(board: BoardState): List<MoveSpec> {
        val side = board.isWhiteTurn
        return generatePseudoLegalMoves(board, side).filter { move ->
            val nextBoard = applyMoveUnchecked(board, move)
            !isInCheck(nextBoard, side)
        }
    }

    fun generateLegalMovesFrom(board: BoardState, from: Square): List<MoveSpec> {
        return generateLegalMoves(board).filter { it.from == from }
    }

    fun findLegalMove(
        board: BoardState,
        from: Square,
        to: Square,
        promotion: PieceRole? = null
    ): MoveSpec? {
        val candidates = generateLegalMoves(board).filter { it.from == from && it.to == to }
        if (candidates.isEmpty()) return null
        if (promotion != null) {
            candidates.find { it.promotion == promotion }?.let { return it }
        }
        return candidates.find { it.promotion == PieceRole.Queen } ?: candidates.first()
    }

    fun applyMoveUnchecked(board: BoardState, move: MoveSpec): BoardState {
        val movingPiece = board.pieceAt(move.from) ?: return board
        val capturedPiece = board.pieceAt(move.to)
        val nextMap = board.pieces.toMutableMap()
        nextMap.remove(move.from)

        val finalRole = if (movingPiece.role == PieceRole.Pawn && (move.to.rank == 7 || move.to.rank == 0)) {
            move.promotion ?: PieceRole.Queen
        } else {
            movingPiece.role
        }

        nextMap[move.to] = ChessPiece(isWhite = movingPiece.isWhite, role = finalRole)

        // Handle en passant capture
        val isEp = move.isEnPassant || (
            movingPiece.role == PieceRole.Pawn &&
                move.to == board.enPassantTarget &&
                capturedPiece == null &&
                move.from.file != move.to.file
            )
        if (isEp) {
            val capturedPawnSq = Square(move.to.file, move.from.rank)
            nextMap.remove(capturedPawnSq)
        }

        // Handle castling rook shift
        val cSide = move.castlingSide ?: if (movingPiece.role == PieceRole.King && abs(move.to.file - move.from.file) == 2) {
            if (move.to.file == 6) CastlingSide.KingSide else CastlingSide.QueenSide
        } else {
            null
        }
        if (cSide != null) {
            val rank = move.from.rank
            when (cSide) {
                CastlingSide.KingSide -> {
                    val rook = nextMap.remove(Square(7, rank))
                    if (rook != null) nextMap[Square(5, rank)] = rook
                }
                CastlingSide.QueenSide -> {
                    val rook = nextMap.remove(Square(0, rank))
                    if (rook != null) nextMap[Square(3, rank)] = rook
                }
            }
        }

        // Update castling rights
        var wK = board.canWhiteCastleKingSide
        var wQ = board.canWhiteCastleQueenSide
        var bK = board.canBlackCastleKingSide
        var bQ = board.canBlackCastleQueenSide

        if (movingPiece.role == PieceRole.King) {
            if (movingPiece.isWhite) {
                wK = false
                wQ = false
            } else {
                bK = false
                bQ = false
            }
        }
        if (move.from == Square(7, 0) || move.to == Square(7, 0)) wK = false
        if (move.from == Square(0, 0) || move.to == Square(0, 0)) wQ = false
        if (move.from == Square(7, 7) || move.to == Square(7, 7)) bK = false
        if (move.from == Square(0, 7) || move.to == Square(0, 7)) bQ = false

        // Update en passant target
        val nextEp = if (movingPiece.role == PieceRole.Pawn && abs(move.to.rank - move.from.rank) == 2) {
            Square(move.from.file, (move.from.rank + move.to.rank) / 2)
        } else {
            null
        }

        // Clocks & counters
        val resetHalfMove = movingPiece.role == PieceRole.Pawn || capturedPiece != null || isEp
        val nextHalfMove = if (resetHalfMove) 0 else board.halfMoveClock + 1
        val nextFullMove = if (!board.isWhiteTurn) board.fullMoveNumber + 1 else board.fullMoveNumber
        val nextPly = board.ply + 1

        val sanLike = buildMoveNotation(board, move, movingPiece, capturedPiece != null || isEp)
        val nextMoveHistory = board.moveHistory.take(board.ply) + sanLike

        val nextBoard = BoardState(
            pieces = nextMap,
            isWhiteTurn = !board.isWhiteTurn,
            canWhiteCastleKingSide = wK,
            canWhiteCastleQueenSide = wQ,
            canBlackCastleKingSide = bK,
            canBlackCastleQueenSide = bQ,
            enPassantTarget = nextEp,
            halfMoveClock = nextHalfMove,
            fullMoveNumber = nextFullMove,
            ply = nextPly,
            moveHistory = nextMoveHistory,
            fenHistory = board.fenHistory.take(board.ply + 1)
        )

        val nextFen = nextBoard.toFen()
        return nextBoard.copy(fenHistory = nextBoard.fenHistory + nextFen)
    }

    fun applyLegalMove(board: BoardState, move: MoveSpec): BoardState? {
        val legal = generateLegalMoves(board).find {
            it.from == move.from &&
                it.to == move.to &&
                (move.promotion == null || it.promotion == move.promotion)
        } ?: return null
        return applyMoveUnchecked(board, legal)
    }

    private fun buildMoveNotation(
        board: BoardState,
        move: MoveSpec,
        piece: ChessPiece,
        isCapture: Boolean
    ): String {
        if (move.castlingSide == CastlingSide.KingSide || (piece.role == PieceRole.King && move.to.file - move.from.file == 2)) {
            return "O-O"
        }
        if (move.castlingSide == CastlingSide.QueenSide || (piece.role == PieceRole.King && move.from.file - move.to.file == 2)) {
            return "O-O-O"
        }
        val prefix = when (piece.role) {
            PieceRole.Pawn -> if (isCapture) "${'a' + move.from.file}x" else ""
            PieceRole.Knight -> "N" + if (isCapture) "x" else ""
            PieceRole.Bishop -> "B" + if (isCapture) "x" else ""
            PieceRole.Rook -> "R" + if (isCapture) "x" else ""
            PieceRole.Queen -> "Q" + if (isCapture) "x" else ""
            PieceRole.King -> "K" + if (isCapture) "x" else ""
        }
        val promo = move.promotion?.let {
            "=" + when (it) {
                PieceRole.Queen -> "Q"
                PieceRole.Rook -> "R"
                PieceRole.Bishop -> "B"
                PieceRole.Knight -> "N"
                else -> ""
            }
        } ?: ""
        val afterMove = applyMoveUnchecked(board, move)
        val checkSuffix = if (isInCheck(afterMove, afterMove.isWhiteTurn)) {
            if (generateLegalMoves(afterMove).isEmpty()) "#" else "+"
        } else {
            ""
        }
        return "$prefix${move.to.toAlgebraic()}$promo$checkSuffix"
    }

    fun evaluateStatus(board: BoardState): GameStatus {
        val inCheck = isInCheck(board, board.isWhiteTurn)
        val legalMoves = generateLegalMoves(board)

        if (legalMoves.isEmpty()) {
            return if (inCheck) {
                val winnerResult = if (board.isWhiteTurn) "0-1" else "1-0"
                GameStatus(
                    isGameOver = true,
                    outcome = GameOutcome.Checkmate,
                    resultString = winnerResult,
                    inCheck = true
                )
            } else {
                GameStatus(
                    isGameOver = true,
                    outcome = GameOutcome.Stalemate,
                    resultString = "1/2-1/2",
                    inCheck = false
                )
            }
        }

        if (board.halfMoveClock >= 100) {
            return GameStatus(
                isGameOver = true,
                outcome = GameOutcome.FiftyMoveRule,
                resultString = "1/2-1/2",
                inCheck = inCheck
            )
        }

        if (isInsufficientMaterial(board)) {
            return GameStatus(
                isGameOver = true,
                outcome = GameOutcome.InsufficientMaterial,
                resultString = "1/2-1/2",
                inCheck = inCheck
            )
        }

        // Threefold repetition based on position key (piece placement + turn + castling + ep)
        val currentKey = positionKey(board.toFen())
        val occurrences = board.fenHistory.count { positionKey(it) == currentKey }
        if (occurrences >= 3) {
            return GameStatus(
                isGameOver = true,
                outcome = GameOutcome.ThreefoldRepetition,
                resultString = "1/2-1/2",
                inCheck = inCheck
            )
        }

        return GameStatus(isGameOver = false, inCheck = inCheck)
    }

    private fun positionKey(fen: String): String {
        val parts = fen.trim().split(" ")
        return parts.take(4).joinToString(" ")
    }

    fun isInsufficientMaterial(board: BoardState): Boolean {
        val minorOrMajorPieces = mutableListOf<Pair<Boolean, PieceRole>>()
        for ((_, piece) in board.pieces) {
            if (piece.role == PieceRole.Pawn || piece.role == PieceRole.Rook || piece.role == PieceRole.Queen) {
                return false
            }
            if (piece.role == PieceRole.Bishop || piece.role == PieceRole.Knight) {
                minorOrMajorPieces.add(piece.isWhite to piece.role)
            }
        }
        // K vs K, K+B vs K, K+N vs K
        return minorOrMajorPieces.size <= 1
    }
}