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
 * Unified Maia engine runner (alias `MaiaEngine` kept for AppViewModel compatibility).
 */
class MaiaOnnxEngine(private val context: Context? = null) {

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

    fun shouldMaiaAcceptDraw(board: BoardState): Boolean {
        return board.halfMoveClock >= 50 || ChessRules.isInsufficientMaterial(board)
    }

    private fun ensureInitialized() {
        val ctx = context ?: return
        if (loadAttempted) return
        loadAttempted = true

        val candidateAsset = findModelAsset(ctx) ?: return
        runCatching {
            val modelFile = copyAssetToCache(ctx, candidateAsset)
            val env = OrtEnvironment.getEnvironment()
            val opts = OrtSession.SessionOptions()
            opts.setIntraOpNumThreads(2)
            val session = env.createSession(modelFile.absolutePath, opts)
            ortEnv = env
            ortSession = session
            activeModelName = candidateAsset
        }
    }

    private fun findModelAsset(ctx: Context): String? {
        val preferred = listOf(
            "maia/maia3.onnx",
            "maia/maia2.onnx",
            "maia/maia_rapid.onnx",
            "maia/maia.onnx"
        )
        for (path in preferred) {
            if (assetExists(ctx, path)) return path
        }
        val listed = runCatching { ctx.assets.list("maia") }.getOrNull().orEmpty()
        val firstOnnx = listed.firstOrNull { it.lowercase(Locale.US).endsWith(".onnx") }
        return firstOnnx?.let { "maia/$it" }
    }

    private fun assetExists(ctx: Context, assetPath: String): Boolean {
        return runCatching {
            ctx.assets.open(assetPath).use { true }
        }.getOrDefault(false)
    }

    private fun copyAssetToCache(ctx: Context, assetPath: String): File {
        val outFile = File(ctx.cacheDir, assetPath.substringAfterLast('/'))
        if (outFile.exists() && outFile.length() > 0L) return outFile
        ctx.assets.open(assetPath).use { input ->
            FileOutputStream(outFile).use { output ->
                input.copyTo(output)
            }
        }
        return outFile
    }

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

            val boardData = encodeBoardPlanes(board)
            val boardTensor = OnnxTensor.createTensor(
                env,
                FloatBuffer.wrap(boardData),
                longArrayOf(1, 18, 8, 8)
            )

            val feeds = mutableMapOf<String, OnnxTensor>()
            feeds[inputNames.first()] = boardTensor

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

        val sideVal = if (turnIsWhite) 1f else 0f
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
            is Array<*> -> raw.firstOrNull() as? FloatArray
            else -> null
        }
    }

    private fun pickMoveFromLogits(
        logits: FloatArray,
        legalMoves: List<MoveSpec>,
        targetElo: Int
    ): MoveSpec {
        val scored = legalMoves.map { move ->
            val idx = uciToPolicyIndex(move.toUci(), logits.size)
            val promoBonus = if (move.promotion == PieceRole.Queen) 1.5f else 0f
            move to (logits[idx] + promoBonus)
        }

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

            val victim = board.pieceAt(move.to)
            if (victim != null) score += pieceValue(victim.role) * 10.0
            if (move.promotion != null) score += pieceValue(move.promotion) * 9.0

            val centerDist = kotlin.math.abs(move.to.file - 3.5) + kotlin.math.abs(move.to.rank - 3.5)
            score += (7.0 - centerDist) * 1.4

            val oppWhite = !board.isWhiteTurn
            if (ChessRules.isInCheck(next, oppWhite)) {
                score += if (ChessRules.generateLegalMoves(next).isEmpty()) 1000.0 else 3.5
            }

            if (ChessRules.isSquareAttacked(next, move.to, byWhite = oppWhite)) {
                val movedPiece = board.pieceAt(move.from)
                if (movedPiece != null && movedPiece.role != PieceRole.Pawn) {
                    score -= pieceValue(movedPiece.role) * 3.5
                }
            }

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

typealias MaiaEngine = MaiaOnnxEngine