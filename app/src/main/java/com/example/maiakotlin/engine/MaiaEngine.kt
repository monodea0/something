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
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/**
 * Clean, self-contained Maia ONNX + Elo-scaled heuristic engine.
 *
 * - Looks for `.onnx` models in `assets/maia/` (e.g. `maia3.onnx`, `maia2.onnx`, `maia.onnx`)
 * - Safely supports both `MaiaOnnxEngine(context)` and `MaiaEngine(context)`
 * - Provides `chooseMove`, `shouldMaiaAcceptDraw`, `activeModelLabel`, `hasLoadedOnnxModel`, and `close`
 */
class MaiaOnnxEngine(private val context: Context? = null) {

    private var ortEnv: OrtEnvironment? = null
    private var ortSession: OrtSession? = null
    private var activeModelName: String? = null
    private var initialized = false

    fun activeModelLabel(): String {
        ensureInitialized()
        return activeModelName ?: "Heuristic Policy (no .onnx in assets/maia/)"
    }

    fun hasLoadedOnnxModel(): Boolean {
        ensureInitialized()
        return ortSession != null
    }

    fun shouldMaiaAcceptDraw(board: BoardState): Boolean {
        if (board.halfMoveClock >= 50) return true
        if (ChessRules.isInsufficientMaterial(board)) return true
        return false
    }

    fun chooseMove(board: BoardState, targetElo: Int): MoveSpec? {
        val legalMoves = ChessRules.generateLegalMoves(board)
        if (legalMoves.isEmpty()) return null

        ensureInitialized()
        val env = ortEnv
        val session = ortSession

        if (env != null && session != null) {
            val picked = runOnnxInference(env, session, board, legalMoves, targetElo)
            if (picked != null) return picked
        }

        return chooseHeuristicMove(board, legalMoves, targetElo)
    }

    private fun ensureInitialized() {
        if (initialized) return
        initialized = true

        val ctx = context ?: return
        val assetPath = findModelAsset(ctx) ?: return

        runCatching {
            val cachedFile = copyAssetToCache(ctx, assetPath)
            val env = OrtEnvironment.getEnvironment()
            val options = OrtSession.SessionOptions().apply {
                setIntraOpNumThreads(2)
            }
            val session = env.createSession(cachedFile.absolutePath, options)
            ortEnv = env
            ortSession = session
            activeModelName = assetPath
        }
    }

    private fun findModelAsset(ctx: Context): String? {
        val preferredPaths = listOf(
            "maia/maia3.onnx",
            "maia/maia2.onnx",
            "maia/maia_rapid.onnx",
            "maia/maia.onnx"
        )
        for (path in preferredPaths) {
            if (assetExists(ctx, path)) return path
        }
        val files = runCatching { ctx.assets.list("maia") }.getOrNull().orEmpty()
        val firstOnnx = files.firstOrNull { it.lowercase(Locale.US).endsWith(".onnx") }
        return firstOnnx?.let { "maia/$it" }
    }

    private fun assetExists(ctx: Context, path: String): Boolean {
        return runCatching {
            ctx.assets.open(path).use { true }
        }.getOrDefault(false)
    }

    private fun copyAssetToCache(ctx: Context, assetPath: String): File {
        val fileName = assetPath.substringAfterLast('/')
        val outFile = File(ctx.cacheDir, fileName)
        if (outFile.exists() && outFile.length() > 0L) return outFile

        ctx.assets.open(assetPath).use { input ->
            FileOutputStream(outFile).use { output ->
                input.copyTo(output)
            }
        }
        return outFile
    }

    private fun runOnnxInference(
        env: OrtEnvironment,
        session: OrtSession,
        board: BoardState,
        legalMoves: List<MoveSpec>,
        targetElo: Int
    ): MoveSpec? {
        return runCatching {
            val inputNames = session.inputNames.toList()
            if (inputNames.isEmpty()) return@runCatching null

            val planeData = buildBoardPlanes(board)
            val boardTensor = OnnxTensor.createTensor(
                env,
                FloatBuffer.wrap(planeData),
                longArrayOf(1, 18, 8, 8)
            )

            val inputs = mutableMapOf<String, OnnxTensor>()
            inputs[inputNames.first()] = boardTensor

            var eloTensor: OnnxTensor? = null
            val eloInputName = inputNames.drop(1).firstOrNull()
            if (eloInputName != null) {
                val normalizedElo = ((targetElo.coerceIn(600, 2600) - 600) / 100f).coerceIn(0f, 20f)
                eloTensor = OnnxTensor.createTensor(
                    env,
                    FloatBuffer.wrap(floatArrayOf(normalizedElo)),
                    longArrayOf(1)
                )
                inputs[eloInputName] = eloTensor
            }

            try {
                val outputs = session.run(inputs)
                try {
                    val rawPolicy = outputs.firstOrNull()?.value
                    val logits = extractPolicyLogits(rawPolicy)
                    if (logits != null && logits.isNotEmpty()) {
                        return@runCatching sampleMoveFromLogits(logits, legalMoves, targetElo)
                    }
                } finally {
                    outputs.close()
                }
            } finally {
                boardTensor.close()
                eloTensor?.close()
            }

            null
        }.getOrNull()
    }

    private fun buildBoardPlanes(board: BoardState): FloatArray {
        val planes = FloatArray(18 * 64)
        val whiteToMove = board.isWhiteTurn

        for (rank in 0..7) {
            for (file in 0..7) {
                val square = Square(file, rank)
                val piece = board.pieceAt(square) ?: continue
                val friendly = piece.isWhite == whiteToMove
                val roleIndex = when (piece.role) {
                    PieceRole.Pawn -> 0
                    PieceRole.Knight -> 1
                    PieceRole.Bishop -> 2
                    PieceRole.Rook -> 3
                    PieceRole.Queen -> 4
                    PieceRole.King -> 5
                }
                val planeOffset = if (friendly) roleIndex else roleIndex + 6
                val cellIndex = (7 - rank) * 8 + file
                planes[planeOffset * 64 + cellIndex] = 1f
            }
        }

        val turnFlag = if (whiteToMove) 1f else 0f
        val ourK = if (whiteToMove) board.canWhiteCastleKingSide else board.canBlackCastleKingSide
        val ourQ = if (whiteToMove) board.canWhiteCastleQueenSide else board.canBlackCastleQueenSide
        val oppK = if (whiteToMove) board.canBlackCastleKingSide else board.canWhiteCastleKingSide
        val oppQ = if (whiteToMove) board.canBlackCastleQueenSide else board.canWhiteCastleQueenSide
        val fiftyMoveNorm = min(board.halfMoveClock / 100f, 1f)

        for (cell in 0 until 64) {
            planes[12 * 64 + cell] = turnFlag
            planes[13 * 64 + cell] = if (ourK) 1f else 0f
            planes[14 * 64 + cell] = if (ourQ) 1f else 0f
            planes[15 * 64 + cell] = if (oppK) 1f else 0f
            planes[16 * 64 + cell] = if (oppQ) 1f else 0f
            planes[17 * 64 + cell] = fiftyMoveNorm
        }

        return planes
    }

    private fun extractPolicyLogits(rawValue: Any?): FloatArray? {
        return when (rawValue) {
            is FloatArray -> rawValue
            is Array<*> -> rawValue.firstOrNull() as? FloatArray
            else -> null
        }
    }

    private fun sampleMoveFromLogits(
        logits: FloatArray,
        legalMoves: List<MoveSpec>,
        targetElo: Int
    ): MoveSpec {
        val candidates = legalMoves.map { move ->
            val idx = hashMoveToIndex(move.toUci(), logits.size)
            val promoBoost = if (move.promotion == PieceRole.Queen) 1.5f else 0f
            move to (logits[idx] + promoBoost)
        }

        val temperature = when {
            targetElo >= 2000 -> 0.25
            targetElo >= 1500 -> 0.55
            targetElo >= 1000 -> 0.90
            else -> 1.35
        }

        val topScore = candidates.maxOf { it.second }
        val weights = candidates.map { (_, score) ->
            exp(((score - topScore) / temperature).coerceIn(-20.0, 5.0))
        }
        val weightSum = weights.sum()
        if (weightSum <= 0.0 || !weightSum.isFinite()) {
            return candidates.maxByOrNull { it.second }!!.first
        }

        var roll = Random.nextDouble() * weightSum
        for (i in candidates.indices) {
            roll -= weights[i]
            if (roll <= 0.0) return candidates[i].first
        }
        return candidates.last().first
    }

    private fun hashMoveToIndex(uci: String, size: Int): Int {
        var hash = 2166136261u
        for (ch in uci) {
            hash = (hash xor ch.code.toUInt()) * 16777619u
        }
        return (hash.toInt() and 0x7fffffff) % max(size, 1)
    }

    private fun chooseHeuristicMove(
        board: BoardState,
        legalMoves: List<MoveSpec>,
        targetElo: Int
    ): MoveSpec {
        val opponentIsWhite = !board.isWhiteTurn

        val ranked = legalMoves.map { move ->
            val nextBoard = ChessRules.applyMoveUnchecked(board, move)
            var score = 0.0

            val captured = board.pieceAt(move.to)
            if (captured != null) {
                score += roleValue(captured.role) * 10.0
            }

            if (move.promotion != null) {
                score += roleValue(move.promotion) * 9.0
            }

            val centerDist = abs(move.to.file - 3.5) + abs(move.to.rank - 3.5)
            score += (7.0 - centerDist) * 1.4

            if (ChessRules.isInCheck(nextBoard, opponentIsWhite)) {
                val hasReplies = ChessRules.generateLegalMoves(nextBoard).isNotEmpty()
                score += if (!hasReplies) 1000.0 else 3.5
            }

            if (ChessRules.isSquareAttacked(nextBoard, move.to, byWhite = opponentIsWhite)) {
                val movedPiece = board.pieceAt(move.from)
                if (movedPiece != null && movedPiece.role != PieceRole.Pawn) {
                    score -= roleValue(movedPiece.role) * 3.5
                }
            }

            val clampedElo = targetElo.coerceIn(600, 2400)
            val jitter = ((2400 - clampedElo) / 1800.0) * 12.0 + 1.5
            score += Random.nextDouble(-jitter, jitter)

            move to score
        }

        return ranked.maxByOrNull { it.second }!!.first
    }

    private fun roleValue(role: PieceRole): Double = when (role) {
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