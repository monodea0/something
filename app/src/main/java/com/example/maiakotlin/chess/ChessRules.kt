package com.example.maiakotlin.chess

object ChessRules {
    private const val MAIA_DRAW_ENDGAME_PHASE_LIMIT = 8
    private const val MAIA_DRAW_ACCEPTANCE_CP = 30

    /**
     * Ported directly from session_types.dart:
     * Queens = 4, Rooks = 2, Bishops/Knights = 1. Initial position = 24.
     */
    fun materialPhase(fen: String): Int {
        val boardPart = fen.trim().substringBefore(' ')
        var phase = 0
        for (c in boardPart) {
            phase += when (c) {
                'Q', 'q' -> 4
                'R', 'r' -> 2
                'B', 'b', 'N', 'n' -> 1
                else -> 0
            }
        }
        return phase
    }

    fun isDrawOfferEndgame(fen: String): Boolean =
        materialPhase(fen) <= MAIA_DRAW_ENDGAME_PHASE_LIMIT

    fun shouldMaiaAcceptDraw(
        fen: String,
        maiaIsWhite: Boolean,
        whiteEvalCentipawns: Int,
        whiteMate: Int? = null
    ): Boolean {
        if (!isDrawOfferEndgame(fen)) return false
        if (whiteMate != null) {
            val maiaMate = if (maiaIsWhite) whiteMate else -whiteMate
            return maiaMate < 0
        }
        val maiaEval = if (maiaIsWhite) whiteEvalCentipawns else -whiteEvalCentipawns
        return maiaEval <= MAIA_DRAW_ACCEPTANCE_CP
    }

    fun validateFen(fen: String): Boolean {
        val trimmed = fen.trim()
        val fields = trimmed.split(' ')
        if (trimmed.length > 200 || fields.size != 6) return false
        val halfMoves = fields[4].toIntOrNull() ?: return false
        val fullMoves = fields[5].toIntOrNull() ?: return false
        if (halfMoves !in 0..32767 || fullMoves !in 1..100000) return false
        return fields[2].matches(Regex("^(?:K?Q?k?q?|-)$"))
    }
}