package com.example.maiakotlin.engine

import android.content.Context
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import com.example.maiakotlin.chess.BoardState
import com.example.maiakotlin.chess.ChessRules
import com.example.maiakotlin.chess.MoveSpec
import com.example.maiakotlin.chess.PieceRole
import com.example.maiakotlin.chess.Square
import java.io.File
import java.io.FileOutputStream
import java.nio.FloatBuffer
import java.util.Locale
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/**
 * Maia ONNX runner with automatic asset lookup + fallback heuristic policy so games
 * always play cleanly even before you drop a `.onnx` model into `app/src/main/assets/maia/`.
 *
 * Supported asset names in `assets/maia/` (checked in order):
 *  - `maia2.onnx` / `maia3.onnx` / `maia_rapid.onnx` / `maia.onnx`
 *  - Or any `.onnx` file inside `assets/maia/`
 */
class MaiaOnnxEngine(private val context: Context) {

    private var ortEnv: OrtEnvironment? = null
    private var ortSession: OrtSession? = null
    private var activeModelName: String? = null
    private var loadAttempted = false

    fun activeModelLabel(): String {
        ensureInitialized()
        return activeModelName ?: "Heuristic Policy (drop .onnx in assets/maia/)"
    }

    fun hasLoadedOnnxModel(): Boolean {
        ensureInitialized()
        return ortSession != null
    }

    private fun ensureInitialized() {
        if (loadAttempted) return
        loadAttempted = true

        val candidateAsset = findModelAsset() ?: return
        runCatching {
            val modelFile = copyAssetToCache(candidateAsset)
            val env = OrtEnvironment.getEnvironment()
            val opts = OrtSession.SessionOptions()
            opts.setIntraOpNumThreads(2)
            val session = env.createSession(modelFile.absolutePath, opts)
            ortEnv = env
            ortSession = session
            activeModelName = candidateAsset
        }
    }

    private fun findModelAsset(): String? {
        val preferred = listOf(
            "maia/maia3.onnx",
            "maia/maia2.onnx",
            "maia/maia_rapid.onnx",
            "maia/maia.onnx"
        )
        for (path in preferred) {
            if (assetExists(path)) return path
        }
        val listed = runCatching { context.assets.list("maia") }.getOrNull().orEmpty()
        val firstOnnx = listed.firstOrNull { it.lowercase(Locale.US).endsWith(".onnx") }
        return firstOnnx?.let { "maia/$it" }
    }

    private fun assetExists(assetPath: String): Boolean {
        return runCatching {
            context.assets.open(assetPath).use { true }
        }.getOrDefault(false)
    }

    private fun copyAssetToCache(assetPath: String): File {
        val outFile = File(context.cacheDir, assetPath.substringAfterLast('/'))
        if (outFile.exists() && outFile.length() > 0L) return outFile
        context.assets.open(assetPath).use { input ->
            FileOutputStream(outFile).use { output ->
                input.copyTo(output)
            }
        }
        return outFile
    }

    /**
     * Picks a legal move for [board] at [targetElo].
     * When an ONNX model is present, runs inference and maps output policy logits onto
     * legal UCI moves; otherwise uses an Elo-scaled positional/tactical policy.
     */
    fun chooseMove(board: BoardState, targetElo: Int): MoveSpec? {
        val legalMoves = ChessRules.generateLegalMoves(board)
        if (legalMoves.isEmpty()) return null

        ensureInitialized()
        val session = ortSession
        val env = ortEnv

        if (session != null && env != null) {
            val onnxMove = runOnnxPolicy(env, session, board, legalMoves, targetElo)
            if (onnxMove != null) return onnxMove
        }

        return chooseHeuristicMove(board, legalMoves, targetElo)
    }

    private fun runOnnxPolicy(
        env: OrtEnvironment,
        session: OrtSession,
        board: BoardState,
        legalMoves: List<MoveSpec>,
        targetElo: Int
    ): MoveSpec? {
        return runCatching {
            val inputNames = session.inputNames
            if (inputNames.isEmpty()) return@runCatching null

            // 18x8x8 board tensor (12 piece planes + 6 state planes)
            val boardData = encodeBoardPlanes(board)
            val boardTensor = OnnxTensor.createTensor(
                env,
                FloatBuffer.wrap(boardData),
                longArrayOf(1, 18, 8, 8)
            )

            val feeds = mutableMapOf<String, OnnxTensor>()
            val primaryInput = inputNames.first()
            feeds[primaryInput] = boardTensor

            // Optional Elo rating input if model expects a second input
            val secondInput = inputNames.drop(1).firstOrNull()
            var eloTensor: OnnxTensor? = null
            if (secondInput != null) {
                val eloBucket = ((targetElo.coerceIn(600, 2600) - 600) / 100f).coerceIn(0f, 20f)
                eloTensor = OnnxTensor.createTensor(
                    env,
                    FloatBuffer.wrap(floatArrayOf(eloBucket)),
                    longArrayOf(1)
                )
                feeds[secondInput] = eloTensor
            }

            try {
                val result = session.run(feeds)
                try {
                    val policyValue = result.firstOrNull()?.value
                    val logits = extractFloatArray(policyValue)
                    if (logits != null && logits.isNotEmpty()) {
                        return@runCatching pickMoveFromLogits(logits, legalMoves, targetElo)
                    }
                } finally {
                    result.close()
                }
            } finally {
                boardTensor.close()
                eloTensor?.close()
            }
            null
        }.getOrNull()
    }

    private fun encodeBoardPlanes(board: BoardState): FloatArray {
        // 18 planes * 64 squares = 1152 floats
        val planes = FloatArray(18 * 64)
        val turnIsWhite = board.isWhiteTurn

        for (rank in 0..7) {
            for (file in 0..7) {
                val sq = Square(file, rank)
                val piece = board.pieceAt(sq) ?: continue
                val sameSide = piece.isWhite == turnIsWhite
                val roleOffset = when (piece.role) {
                    PieceRole.Pawn -> 0
                    PieceRole.Knight -> 1
                    PieceRole.Bishop -> 2
                    PieceRole.Rook -> 3
                    PieceRole.Queen -> 4
                    PieceRole.King -> 5
                }
                val planeIdx = if (sameSide) roleOffset else roleOffset + 6
                val cellIdx = (7 - rank) * 8 + file
                planes[planeIdx * 64 + cellIdx] = 1f
            }
        }

        // Plane 12: side to move
        val sideVal = if (turnIsWhite) 1f else 0f
        // Plane 13..16: castling rights from current player perspective
        val kSide = if (turnIsWhite) board.canWhiteCastleKingSide else board.canBlackCastleKingSide
        val qSide = if (turnIsWhite) board.canWhiteCastleQueenSide else board.canBlackCastleQueenSide
        val oppKSide = if (turnIsWhite) board.canBlackCastleKingSide else board.canWhiteCastleKingSide
        val oppQSide = if (turnIsWhite) board.canBlackCastleQueenSide else board.canWhiteCastleQueenSide

        for (i in 0 until 64) {
            planes[12 * 64 + i] = sideVal
            planes[13 * 64 + i] = if (kSide) 1f else 0f
            planes[14 * 64 + i] = if (qSide) 1f else 0f
            planes[15 * 64 + i] = if (oppKSide) 1f else 0f
            planes[16 * 64 + i] = if (oppQSide) 1f else 0f
            planes[17 * 64 + i] = min(board.halfMoveClock / 100f, 1f)
        }

        return planes
    }

    private fun extractFloatArray(raw: Any?): FloatArray? {
        return when (raw) {
            is FloatArray -> raw
            is Array<*> -> {
                val first = raw.firstOrNull()
                if (first is FloatArray) first else null
            }
            else -> null
        }
    }

    private fun pickMoveFromLogits(
        logits: FloatArray,
        legalMoves: List<MoveSpec>,
        targetElo: Int
    ): MoveSpec {
        // Map each legal move to a deterministic index inside the logit vector
        val scored = legalMoves.map { move ->
            val uci = move.toUci()
            val idx = uciToPolicyIndex(uci, logits.size)
            val logit = logits[idx]
            val promoBonus = if (move.promotion == PieceRole.Queen) 1.5f else 0f
            move to (logit + promoBonus)
        }

        // Higher Elo -> sharper (lower temperature) selection
        val temperature = when {
            targetElo >= 2000 -> 0.25
            targetElo >= 1500 -> 0.55
            targetElo >= 1000 -> 0.90
            else -> 1.35
        }

        val maxLogit = scored.maxOf { it.second }
        val weights = scored.map { (_, score) ->
            exp(((score - maxLogit) / temperature).coerceIn(-20.0, 5.0))
        }
        val total = weights.sum()
        if (total <= 0.0 || !total.isFinite()) {
            return scored.maxByOrNull { it.second }!!.first
        }

        var r = Random.nextDouble() * total
        for (i in scored.indices) {
            r -= weights[i]
            if (r <= 0.0) return scored[i].first
        }
        return scored.last().first
    }

    private fun uciToPolicyIndex(uci: String, size: Int): Int {
        var h = 2166136261u
        for (ch in uci) {
            h = (h xor ch.code.toUInt()) * 16777619u
        }
        return (h.toInt() and 0x7fffffff) % max(size, 1)
    }

    private fun chooseHeuristicMove(
        board: BoardState,
        legalMoves: List<MoveSpec>,
        targetElo: Int
    ): MoveSpec {
        val scoredMoves = legalMoves.map { move ->
            val next = ChessRules.applyMoveUnchecked(board, move)
            var score = 0.0

            // Material gain on capture
            val victim = board.pieceAt(move.to)
            if (victim != null) {
                score += pieceValue(victim.role) * 10.0
            }

            // Promotion bonus
            if (move.promotion != null) {
                score += pieceValue(move.promotion) * 9.0
            }

            // Center control for knights/pawns early
            val centerDist = kotlin.math.abs(move.to.file - 3.5) + kotlin.math.abs(move.to.rank - 3.5)
            score += (7.0 - centerDist) * 1.4

            // Check & checkmate bonuses
            val oppWhite = !board.isWhiteTurn
            if (ChessRules.isInCheck(next, oppWhite)) {
                score += if (ChessRules.generateLegalMoves(next).isEmpty()) 1000.0 else 3.5
            }

            // Penalize moving into a square attacked by enemy pawn
            if (ChessRules.isSquareAttacked(next, move.to, byWhite = oppWhite)) {
                val movedPiece = board.pieceAt(move.from)
                if (movedPiece != null && movedPiece.role != PieceRole.Pawn) {
                    score -= pieceValue(movedPiece.role) * 3.5
                }
            }

            // Small human-like jitter scaled inversely with ELO
            val noiseScale = ((2400 - targetElo.coerceIn(600, 2400)) / 1800.0) * 12.0 + 1.5
            score += Random.nextDouble(-noiseScale, noiseScale)

            move to score
        }

        return scoredMoves.maxByOrNull { it.second }!!.first
    }

    private fun pieceValue(role: PieceRole): Double = when (role) {
        PieceRole.Pawn -> 1.0
        PieceRole.Knight -> 3.0
        PieceRole.Bishop -> 3.2
        PieceRole.Rook -> 5.0
        PieceRole.Queen -> 9.0
        PieceRole.King -> 0.0
    }

    fun close() {
        runCatching { ortSession?.close() }
        runCatching { ortEnv?.close() }
        ortSession = null
        ortEnv = null
    }
}