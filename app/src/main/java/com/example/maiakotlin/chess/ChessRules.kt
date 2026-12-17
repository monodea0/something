package com.example.maiakotlin.chess

import kotlin.math.abs

data class MoveSpec(
    val from: Square,
    val to: Square,
    val promotion: PieceRole? = null,
    val isEnPassant: Boolean = false,
    val isCastleKingSide: Boolean = false,
    val isCastleQueenSide: Boolean = false
) {
    fun toUci(): String {
        val promo = promotion?.symbol?.lowercaseChar()?.toString() ?: ""
        return "${from.toAlgebraic()}${to.toAlgebraic()}$promo"
    }
}

enum class GameOutcome {
    Checkmate,
    Stalemate,
    InsufficientMaterial,
    FiftyMoveRule,
    ThreefoldRepetition
}

data class GameStatus(
    val isGameOver: Boolean,
    val outcome: GameOutcome? = null,
    val resultString: String? = null,
    val inCheck: Boolean = false
)

object ChessRules {

    fun generateLegalMoves(board: BoardState): List<MoveSpec> {
        val isWhite = board.isWhiteTurn
        val pseudo = generatePseudoLegalMoves(board, isWhite)
        return pseudo.filter { move ->
            val next = applyMoveUnchecked(board, move, includeNotation = false)
            !isInCheck(next, isWhite)
        }
    }

    fun generateLegalMovesFrom(board: BoardState, from: Square): List<MoveSpec> {
        val piece = board.pieceAt(from) ?: return emptyList()
        if (piece.isWhite != board.isWhiteTurn) return emptyList()
        return generateLegalMoves(board).filter { it.from == from }
    }

    fun findLegalMove(
        board: BoardState,
        from: Square,
        to: Square,
        promotion: PieceRole? = null
    ): MoveSpec? {
        val matches = generateLegalMoves(board).filter { it.from == from && it.to == to }
        if (matches.isEmpty()) return null
        if (promotion != null) {
            matches.firstOrNull { it.promotion == promotion }?.let { return it }
        }
        return matches.firstOrNull { it.promotion == PieceRole.Queen } ?: matches.first()
    }

    fun isInCheck(board: BoardState, whiteKing: Boolean): Boolean {
        val kingSq = board.pieces.entries
            .firstOrNull { it.value.isWhite == whiteKing && it.value.role == PieceRole.King }
            ?.key ?: return false
        return isSquareAttacked(board, kingSq, byWhite = !whiteKing)
    }

    fun isSquareAttacked(board: BoardState, target: Square, byWhite: Boolean): Boolean {
        // Pawn attacks
        val pawnRank = if (byWhite) target.rank - 1 else target.rank + 1
        if (pawnRank in 0..7) {
            for (df in intArrayOf(-1, 1)) {
                val f = target.file + df
                if (f in 0..7) {
                    val p = board.pieceAt(Square(f, pawnRank))
                    if (p != null && p.isWhite == byWhite && p.role == PieceRole.Pawn) return true
                }
            }
        }

        // Knight attacks
        val knightOffsets = arrayOf(
            intArrayOf(-2, -1), intArrayOf(-2, 1),
            intArrayOf(-1, -2), intArrayOf(-1, 2),
            intArrayOf(1, -2), intArrayOf(1, 2),
            intArrayOf(2, -1), intArrayOf(2, 1)
        )
        for (o in knightOffsets) {
            val f = target.file + o[0]
            val r = target.rank + o[1]
            if (f in 0..7 && r in 0..7) {
                val p = board.pieceAt(Square(f, r))
                if (p != null && p.isWhite == byWhite && p.role == PieceRole.Knight) return true
            }
        }

        // King attacks
        for (df in -1..1) {
            for (dr in -1..1) {
                if (df == 0 && dr == 0) continue
                val f = target.file + df
                val r = target.rank + dr
                if (f in 0..7 && r in 0..7) {
                    val p = board.pieceAt(Square(f, r))
                    if (p != null && p.isWhite == byWhite && p.role == PieceRole.King) return true
                }
            }
        }

        // Orthogonal sliders (Rook / Queen)
        val orthoDirs = arrayOf(
            intArrayOf(1, 0), intArrayOf(-1, 0),
            intArrayOf(0, 1), intArrayOf(0, -1)
        )
        for (d in orthoDirs) {
            var f = target.file + d[0]
            var r = target.rank + d[1]
            while (f in 0..7 && r in 0..7) {
                val p = board.pieceAt(Square(f, r))
                if (p != null) {
                    if (p.isWhite == byWhite && (p.role == PieceRole.Rook || p.role == PieceRole.Queen)) {
                        return true
                    }
                    break
                }
                f += d[0]
                r += d[1]
            }
        }

        // Diagonal sliders (Bishop / Queen)
        val diagDirs = arrayOf(
            intArrayOf(1, 1), intArrayOf(1, -1),
            intArrayOf(-1, 1), intArrayOf(-1, -1)
        )
        for (d in diagDirs) {
            var f = target.file + d[0]
            var r = target.rank + d[1]
            while (f in 0..7 && r in 0..7) {
                val p = board.pieceAt(Square(f, r))
                if (p != null) {
                    if (p.isWhite == byWhite && (p.role == PieceRole.Bishop || p.role == PieceRole.Queen)) {
                        return true
                    }
                    break
                }
                f += d[0]
                r += d[1]
            }
        }

        return false
    }

    fun applyMoveUnchecked(
        board: BoardState,
        move: MoveSpec,
        includeNotation: Boolean = true
    ): BoardState {
        val moving = board.pieceAt(move.from) ?: return board
        val nextPieces = board.pieces.toMutableMap()
        val captured = board.pieceAt(move.to)

        // Remove moving piece from origin
        nextPieces.remove(move.from)

        // Handle en passant capture
        if (move.isEnPassant) {
            val capturedPawnSq = Square(move.to.file, move.from.rank)
            nextPieces.remove(capturedPawnSq)
        }

        // Handle castling rook movement
        if (move.isCastleKingSide) {
            val rank = move.from.rank
            val rookFrom = Square(7, rank)
            val rookTo = Square(5, rank)
            val rook = nextPieces.remove(rookFrom)
            if (rook != null) nextPieces[rookTo] = rook
        } else if (move.isCastleQueenSide) {
            val rank = move.from.rank
            val rookFrom = Square(0, rank)
            val rookTo = Square(3, rank)
            val rook = nextPieces.remove(rookFrom)
            if (rook != null) nextPieces[rookTo] = rook
        }

        // Place moved (or promoted) piece
        val placedPiece = if (move.promotion != null) {
            ChessPiece(moving.isWhite, move.promotion)
        } else {
            moving
        }
        nextPieces[move.to] = placedPiece

        // Update castling rights
        var wK = board.canWhiteCastleKingSide
        var wQ = board.canWhiteCastleQueenSide
        var bK = board.canBlackCastleKingSide
        var bQ = board.canBlackCastleQueenSide

        if (moving.role == PieceRole.King) {
            if (moving.isWhite) { wK = false; wQ = false } else { bK = false; bQ = false }
        }
        if (move.from == Square(0, 0) || move.to == Square(0, 0)) wQ = false
        if (move.from == Square(7, 0) || move.to == Square(7, 0)) wK = false
        if (move.from == Square(0, 7) || move.to == Square(0, 7)) bQ = false
        if (move.from == Square(7, 7) || move.to == Square(7, 7)) bK = false

        // Update en passant target
        val nextEp = if (moving.role == PieceRole.Pawn && abs(move.to.rank - move.from.rank) == 2) {
            Square(move.from.file, (move.from.rank + move.to.rank) / 2)
        } else {
            null
        }

        // Update clocks
        val isCapture = captured != null || move.isEnPassant
        val nextHalfMove = if (moving.role == PieceRole.Pawn || isCapture) 0 else board.halfMoveClock + 1
        val nextFullMove = if (board.isWhiteTurn) board.fullMoveNumber else board.fullMoveNumber + 1

        val nextBoard = BoardState(
            pieces = nextPieces,
            isWhiteTurn = !board.isWhiteTurn,
            canWhiteCastleKingSide = wK,
            canWhiteCastleQueenSide = wQ,
            canBlackCastleKingSide = bK,
            canBlackCastleQueenSide = bQ,
            enPassantTarget = nextEp,
            halfMoveClock = nextHalfMove,
            fullMoveNumber = nextFullMove,
            ply = board.ply + 1,
            moveHistory = board.moveHistory,
            fenHistory = board.fenHistory
        )

        if (!includeNotation) {
            return nextBoard
        }

        val notation = buildMoveNotation(board, move, nextBoard, isCapture)
        val fen = nextBoard.toFen()
        return nextBoard.copy(
            moveHistory = board.moveHistory + notation,
            fenHistory = board.fenHistory + fen
        )
    }

    private fun buildMoveNotation(
        before: BoardState,
        move: MoveSpec,
        after: BoardState,
        isCapture: Boolean
    ): String {
        val base = when {
            move.isCastleKingSide -> "O-O"
            move.isCastleQueenSide -> "O-O-O"
            else -> {
                val moving = before.pieceAt(move.from)
                val piecePrefix = when (moving?.role) {
                    PieceRole.Pawn, null -> if (isCapture) "${'a' + move.from.file}" else ""
                    else -> moving.role.symbol.uppercaseChar().toString()
                }
                val captureMark = if (isCapture) "x" else ""
                val dest = move.to.toAlgebraic()
                val promo = move.promotion?.let { "=${it.symbol.uppercaseChar()}" } ?: ""
                "$piecePrefix$captureMark$dest$promo"
            }
        }

        val opponentInCheck = isInCheck(after, after.isWhiteTurn)
        if (!opponentInCheck) return base

        val opponentHasReplies = generateLegalMoves(after).isNotEmpty()
        return if (opponentHasReplies) "$base+" else "$base#"
    }

    fun evaluateStatus(board: BoardState): GameStatus {
        val inCheck = isInCheck(board, board.isWhiteTurn)
        val legal = generateLegalMoves(board)

        if (legal.isEmpty()) {
            return if (inCheck) {
                val result = if (board.isWhiteTurn) "0-1" else "1-0"
                GameStatus(isGameOver = true, outcome = GameOutcome.Checkmate, resultString = result, inCheck = true)
            } else {
                GameStatus(isGameOver = true, outcome = GameOutcome.Stalemate, resultString = "1/2-1/2", inCheck = false)
            }
        }

        if (isInsufficientMaterial(board)) {
            return GameStatus(isGameOver = true, outcome = GameOutcome.InsufficientMaterial, resultString = "1/2-1/2", inCheck = inCheck)
        }

        if (board.halfMoveClock >= 100) {
            return GameStatus(isGameOver = true, outcome = GameOutcome.FiftyMoveRule, resultString = "1/2-1/2", inCheck = inCheck)
        }

        if (isThreefoldRepetition(board)) {
            return GameStatus(isGameOver = true, outcome = GameOutcome.ThreefoldRepetition, resultString = "1/2-1/2", inCheck = inCheck)
        }

        return GameStatus(isGameOver = false, inCheck = inCheck)
    }

    fun isInsufficientMaterial(board: BoardState): Boolean {
        val nonKings = board.pieces.values.filter { it.role != PieceRole.King }
        if (nonKings.isEmpty()) return true
        if (nonKings.size == 1) {
            val role = nonKings.first().role
            return role == PieceRole.Bishop || role == PieceRole.Knight
        }
        return false
    }

    fun isThreefoldRepetition(board: BoardState): Boolean {
        if (board.fenHistory.size < 5) return false
        val key = board.toFen().split(" ").take(4).joinToString(" ")
        val count = board.fenHistory.count { it.split(" ").take(4).joinToString(" ") == key }
        return count >= 3
    }

    fun shouldMaiaAcceptDraw(
        fen: String,
        maiaIsWhite: Boolean,
        whiteEvalCentipawns: Int = 0
    ): Boolean {
        val board = BoardState.fromFen(fen)
        if (board.halfMoveClock >= 50 || isInsufficientMaterial(board)) return true
        val relativeEval = if (maiaIsWhite) whiteEvalCentipawns else -whiteEvalCentipawns
        return abs(relativeEval) <= 40 && board.fullMoveNumber >= 25
    }

    private fun generatePseudoLegalMoves(board: BoardState, isWhite: Boolean): List<MoveSpec> {
        val moves = mutableListOf<MoveSpec>()
        for ((sq, piece) in board.pieces) {
            if (piece.isWhite != isWhite) continue
            when (piece.role) {
                PieceRole.Pawn -> addPawnMoves(board, sq, isWhite, moves)
                PieceRole.Knight -> addKnightMoves(board, sq, isWhite, moves)
                PieceRole.Bishop -> addSliderMoves(board, sq, isWhite, DIAG_DIRS, moves)
                PieceRole.Rook -> addSliderMoves(board, sq, isWhite, ORTHO_DIRS, moves)
                PieceRole.Queen -> {
                    addSliderMoves(board, sq, isWhite, ORTHO_DIRS, moves)
                    addSliderMoves(board, sq, isWhite, DIAG_DIRS, moves)
                }
                PieceRole.King -> addKingMoves(board, sq, isWhite, moves)
            }
        }
        return moves
    }

    private fun addPawnMoves(board: BoardState, from: Square, isWhite: Boolean, out: MutableList<MoveSpec>) {
        val dir = if (isWhite) 1 else -1
        val startRank = if (isWhite) 1 else 6
        val promoRank = if (isWhite) 7 else 0
        val nextRank = from.rank + dir
        if (nextRank !in 0..7) return

        val oneForward = Square(from.file, nextRank)
        if (board.pieceAt(oneForward) == null) {
            if (nextRank == promoRank) {
                for (r in PROMO_ROLES) out.add(MoveSpec(from, oneForward, promotion = r))
            } else {
                out.add(MoveSpec(from, oneForward))
                if (from.rank == startRank) {
                    val twoForward = Square(from.file, from.rank + 2 * dir)
                    if (board.pieceAt(twoForward) == null) {
                        out.add(MoveSpec(from, twoForward))
                    }
                }
            }
        }

        for (df in intArrayOf(-1, 1)) {
            val tf = from.file + df
            if (tf !in 0..7) continue
            val targetSq = Square(tf, nextRank)
            val targetPiece = board.pieceAt(targetSq)
            if (targetPiece != null && targetPiece.isWhite != isWhite) {
                if (nextRank == promoRank) {
                    for (r in PROMO_ROLES) out.add(MoveSpec(from, targetSq, promotion = r))
                } else {
                    out.add(MoveSpec(from, targetSq))
                }
            } else if (board.enPassantTarget == targetSq) {
                out.add(MoveSpec(from, targetSq, isEnPassant = true))
            }
        }
    }

    private fun addKnightMoves(board: BoardState, from: Square, isWhite: Boolean, out: MutableList<MoveSpec>) {
        val offsets = arrayOf(
            intArrayOf(-2, -1), intArrayOf(-2, 1),
            intArrayOf(-1, -2), intArrayOf(-1, 2),
            intArrayOf(1, -2), intArrayOf(1, 2),
            intArrayOf(2, -1), intArrayOf(2, 1)
        )
        for (o in offsets) {
            val f = from.file + o[0]
            val r = from.rank + o[1]
            if (f !in 0..7 || r !in 0..7) continue
            val to = Square(f, r)
            val occ = board.pieceAt(to)
            if (occ == null || occ.isWhite != isWhite) {
                out.add(MoveSpec(from, to))
            }
        }
    }

    private fun addSliderMoves(
        board: BoardState,
        from: Square,
        isWhite: Boolean,
        dirs: Array<IntArray>,
        out: MutableList<MoveSpec>
    ) {
        for (d in dirs) {
            var f = from.file + d[0]
            var r = from.rank + d[1]
            while (f in 0..7 && r in 0..7) {
                val to = Square(f, r)
                val occ = board.pieceAt(to)
                if (occ == null) {
                    out.add(MoveSpec(from, to))
                } else {
                    if (occ.isWhite != isWhite) out.add(MoveSpec(from, to))
                    break
                }
                f += d[0]
                r += d[1]
            }
        }
    }

    private fun addKingMoves(board: BoardState, from: Square, isWhite: Boolean, out: MutableList<MoveSpec>) {
        for (df in -1..1) {
            for (dr in -1..1) {
                if (df == 0 && dr == 0) continue
                val f = from.file + df
                val r = from.rank + dr
                if (f !in 0..7 || r !in 0..7) continue
                val to = Square(f, r)
                val occ = board.pieceAt(to)
                if (occ == null || occ.isWhite != isWhite) {
                    out.add(MoveSpec(from, to))
                }
            }
        }

        // Castling
        val homeRank = if (isWhite) 0 else 7
        if (from.file == 4 && from.rank == homeRank && !isSquareAttacked(board, from, byWhite = !isWhite)) {
            val canK = if (isWhite) board.canWhiteCastleKingSide else board.canBlackCastleKingSide
            val canQ = if (isWhite) board.canWhiteCastleQueenSide else board.canBlackCastleQueenSide

            if (canK &&
                board.pieceAt(Square(5, homeRank)) == null &&
                board.pieceAt(Square(6, homeRank)) == null &&
                board.pieceAt(Square(7, homeRank))?.let { it.isWhite == isWhite && it.role == PieceRole.Rook } == true &&
                !isSquareAttacked(board, Square(5, homeRank), byWhite = !isWhite) &&
                !isSquareAttacked(board, Square(6, homeRank), byWhite = !isWhite)
            ) {
                out.add(MoveSpec(from, Square(6, homeRank), isCastleKingSide = true))
            }

            if (canQ &&
                board.pieceAt(Square(3, homeRank)) == null &&
                board.pieceAt(Square(2, homeRank)) == null &&
                board.pieceAt(Square(1, homeRank)) == null &&
                board.pieceAt(Square(0, homeRank))?.let { it.isWhite == isWhite && it.role == PieceRole.Rook } == true &&
                !isSquareAttacked(board, Square(3, homeRank), byWhite = !isWhite) &&
                !isSquareAttacked(board, Square(2, homeRank), byWhite = !isWhite)
            ) {
                out.add(MoveSpec(from, Square(2, homeRank), isCastleQueenSide = true))
            }
        }
    }

    private val ORTHO_DIRS = arrayOf(
        intArrayOf(1, 0), intArrayOf(-1, 0),
        intArrayOf(0, 1), intArrayOf(0, -1)
    )

    private val DIAG_DIRS = arrayOf(
        intArrayOf(1, 1), intArrayOf(1, -1),
        intArrayOf(-1, 1), intArrayOf(-1, -1)
    )

    private val PROMO_ROLES = arrayOf(
        PieceRole.Queen, PieceRole.Rook, PieceRole.Bishop, PieceRole.Knight
    )
}