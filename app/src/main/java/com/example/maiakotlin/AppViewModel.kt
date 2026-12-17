package com.example.maiakotlin

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.maiakotlin.chess.BoardState
import com.example.maiakotlin.chess.ChessRules
import com.example.maiakotlin.chess.GameResult
import com.example.maiakotlin.chess.PieceRole
import com.example.maiakotlin.chess.PlayerSide
import com.example.maiakotlin.chess.Square
import com.example.maiakotlin.chess.TimePreset
import com.example.maiakotlin.engine.MaiaEngine
import com.example.maiakotlin.session.SessionRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

data class RatingPoint(
    val gameIndex: Int,
    val rating: Float
)

data class CompletedGameSummary(
    val id: String,
    val title: String,
    val resultLabel: String,
    val dateLabel: String,
    val pgn: String
)

data class AppUiState(
    val selectedTab: Int = 0,
    val rated: Boolean = false,
    val targetElo: Int = 1500,
    val preferredSide: PlayerSide = PlayerSide.White,
    val selectedTime: TimePreset = TimePreset.Rapid10_0,
    val board: BoardState = BoardState.initial(),
    val viewedPly: Int = 0,
    val selectedSquare: Square? = null,
    val playerIsWhite: Boolean = true,
    val gameActive: Boolean = false,
    val gameResult: GameResult? = null,
    val statusBanner: String = "Tap board to start",
    val isMaiaThinking: Boolean = false,
    val whiteTimeMillis: Long = TimePreset.Rapid10_0.initialMillis,
    val blackTimeMillis: Long = TimePreset.Rapid10_0.initialMillis,
    val playerRating: Float = 1500f,
    val ratingDeviation: Float = 180f,
    val recentGames: List<CompletedGameSummary> = emptyList(),
    val ratingHistory: List<RatingPoint> = listOf(RatingPoint(0, 1500f)),
    val soundEnabled: Boolean = true,
    val showCoordinates: Boolean = true,
    val showLegalHints: Boolean = true
)

class AppViewModel(
    private val repository: SessionRepository,
    private val maiaEngine: MaiaEngine = MaiaEngine()
) : ViewModel() {

    var uiState by mutableStateOf(loadInitialState())
        private set

    private var clockJob: Job? = null

    init {
        startClockLoop()
    }

    private fun loadInitialState(): AppUiState {
        val prefs = repository.loadPrefs()
        val active = repository.loadActiveGame()
        val history = repository.loadHistory()
        val points = repository.loadRatingHistory().ifEmpty {
            listOf(RatingPoint(0, prefs.playerRating))
        }

        val restoredBoard = active?.board ?: BoardState.initial()
        val restoredActive = active != null && active.gameResult == null

        return AppUiState(
            selectedTab = 0,
            rated = prefs.rated,
            targetElo = prefs.targetElo,
            preferredSide = prefs.preferredSide,
            selectedTime = prefs.selectedTime,
            board = restoredBoard,
            viewedPly = restoredBoard.ply,
            playerIsWhite = active?.playerIsWhite ?: (prefs.preferredSide != PlayerSide.Black),
            gameActive = restoredActive,
            gameResult = active?.gameResult,
            statusBanner = if (restoredActive) {
                if (restoredBoard.whiteToMove == (active?.playerIsWhite ?: true)) "Your turn" else "Maia is thinking..."
            } else {
                "Tap board to start"
            },
            whiteTimeMillis = active?.whiteTimeMillis ?: prefs.selectedTime.initialMillis,
            blackTimeMillis = active?.blackTimeMillis ?: prefs.selectedTime.initialMillis,
            playerRating = prefs.playerRating,
            ratingDeviation = prefs.ratingDeviation,
            recentGames = history,
            ratingHistory = points,
            soundEnabled = prefs.soundEnabled,
            showCoordinates = prefs.showCoordinates,
            showLegalHints = prefs.showLegalHints
        )
    }

    fun selectTab(index: Int) {
        uiState = uiState.copy(selectedTab = index)
    }

    fun setRated(rated: Boolean) {
        uiState = uiState.copy(rated = rated)
        persistPrefs()
    }

    fun setTargetElo(elo: Int) {
        val clamped = elo.coerceIn(600, 2400)
        uiState = uiState.copy(targetElo = clamped)
        persistPrefs()
    }

    fun setPreferredSide(side: PlayerSide) {
        uiState = uiState.copy(preferredSide = side)
        persistPrefs()
    }

    fun selectTimePreset(preset: TimePreset) {
        uiState = uiState.copy(
            selectedTime = preset,
            whiteTimeMillis = preset.initialMillis,
            blackTimeMillis = preset.initialMillis
        )
        persistPrefs()
    }

    fun startNewGame() {
        val side = when (uiState.preferredSide) {
            PlayerSide.White -> true
            PlayerSide.Black -> false
            PlayerSide.Random -> listOf(true, false).random()
        }
        val fresh = BoardState.initial()
        val preset = uiState.selectedTime
        val startsWithMaia = !side

        uiState = uiState.copy(
            board = fresh,
            viewedPly = 0,
            selectedSquare = null,
            playerIsWhite = side,
            gameActive = true,
            gameResult = null,
            isMaiaThinking = startsWithMaia,
            statusBanner = if (startsWithMaia) "Maia is thinking..." else "Your turn",
            whiteTimeMillis = preset.initialMillis,
            blackTimeMillis = preset.initialMillis
        )
        repository.saveActive(fresh, side, uiState.targetElo, preset.initialMillis, preset.initialMillis, null)

        if (startsWithMaia) {
            triggerMaiaReply()
        }
    }

    fun onSquareTapped(square: Square) {
        if (!uiState.gameActive || uiState.gameResult != null || uiState.isMaiaThinking) return
        if (uiState.viewedPly != uiState.board.ply) {
            uiState = uiState.copy(viewedPly = uiState.board.ply, selectedSquare = null)
            return
        }
        if (uiState.board.whiteToMove != uiState.playerIsWhite) return

        val selected = uiState.selectedSquare
        val clickedPiece = uiState.board.pieceAt(square)

        if (selected == null) {
            if (clickedPiece != null && clickedPiece.isWhite == uiState.playerIsWhite) {
                uiState = uiState.copy(selectedSquare = square)
            }
            return
        }

        if (selected == square) {
            uiState = uiState.copy(selectedSquare = null)
            return
        }

        if (clickedPiece != null && clickedPiece.isWhite == uiState.playerIsWhite) {
            uiState = uiState.copy(selectedSquare = square)
            return
        }

        val moved = uiState.board.tryApplyMove(selected, square, PieceRole.Queen)
        if (moved == null) {
            uiState = uiState.copy(selectedSquare = null)
            return
        }

        val afterHumanBoard = moved as BoardState
        val withIncrement = applyClockIncrement(wasWhiteMove = uiState.playerIsWhite)

        uiState = uiState.copy(
            board = afterHumanBoard,
            viewedPly = afterHumanBoard.ply,
            selectedSquare = null,
            whiteTimeMillis = withIncrement.first,
            blackTimeMillis = withIncrement.second,
            statusBanner = "Maia is thinking..."
        )
        repository.saveActive(
            afterHumanBoard,
            uiState.playerIsWhite,
            uiState.targetElo,
            withIncrement.first,
            withIncrement.second,
            null
        )

        val status = ChessRules.evaluateStatus(afterHumanBoard)
        if (status.isGameOver && status.resultString != null) {
            val result = when (status.resultString) {
                "1-0" -> GameResult.WhiteWins
                "0-1" -> GameResult.BlackWins
                else -> GameResult.Draw
            }
            concludeGame(result, status.outcome?.name ?: "Game over")
            return
        }

        triggerMaiaReply()
    }

    private fun triggerMaiaReply() {
        viewModelScope.launch {
            uiState = uiState.copy(isMaiaThinking = true, statusBanner = "Maia is thinking...")
            delay(250)

            val reply = maiaEngine.chooseMove(uiState.board, uiState.targetElo)
            if (reply == null) {
                concludeGame(
                    if (uiState.playerIsWhite) GameResult.WhiteWins else GameResult.BlackWins,
                    "Maia has no legal moves"
                )
                return@launch
            }

            val moved = uiState.board.tryApplyMove(reply.from, reply.to, reply.promotion) ?: uiState.board
            val afterMaiaBoard = moved as BoardState
            val maiaWasWhite = !uiState.playerIsWhite
            val withIncrement = applyClockIncrement(wasWhiteMove = maiaWasWhite)

            uiState = uiState.copy(
                board = afterMaiaBoard,
                viewedPly = afterMaiaBoard.ply,
                selectedSquare = null,
                isMaiaThinking = false,
                whiteTimeMillis = withIncrement.first,
                blackTimeMillis = withIncrement.second,
                statusBanner = "Your turn"
            )
            repository.saveActive(
                afterMaiaBoard,
                uiState.playerIsWhite,
                uiState.targetElo,
                withIncrement.first,
                withIncrement.second,
                null
            )

            val status = ChessRules.evaluateStatus(afterMaiaBoard)
            if (status.isGameOver && status.resultString != null) {
                val result = when (status.resultString) {
                    "1-0" -> GameResult.WhiteWins
                    "0-1" -> GameResult.BlackWins
                    else -> GameResult.Draw
                }
                concludeGame(result, status.outcome?.name ?: "Game over")
            }
        }
    }

    fun stepViewedPly(delta: Int) {
        val next = (uiState.viewedPly + delta).coerceIn(0, uiState.board.ply)
        uiState = uiState.copy(viewedPly = next, selectedSquare = null)
    }

    fun resignGame() {
        if (!uiState.gameActive || uiState.gameResult != null) return
        val result = if (uiState.playerIsWhite) GameResult.BlackWins else GameResult.WhiteWins
        concludeGame(result, "Resigned")
    }

    fun offerDraw() {
        if (!uiState.gameActive || uiState.gameResult != null) return
        val accepted = ChessRules.shouldMaiaAcceptDraw(
            fen = uiState.board.toFen(),
            maiaIsWhite = !uiState.playerIsWhite,
            whiteEvalCentipawns = 0
        )
        if (accepted) {
            concludeGame(GameResult.Draw, "Draw agreed")
        } else {
            uiState = uiState.copy(statusBanner = "Maia declined draw")
        }
    }

    private fun concludeGame(result: GameResult, reason: String) {
        clockJob?.cancel()
        val scoreForPlayer = when (result) {
            GameResult.WhiteWins -> if (uiState.playerIsWhite) 1.0 else 0.0
            GameResult.BlackWins -> if (!uiState.playerIsWhite) 1.0 else 0.0
            GameResult.Draw -> 0.5
        }

        val nextRating = if (uiState.rated) {
            computeUpdatedElo(
                currentRating = uiState.playerRating,
                opponentRating = uiState.targetElo.toFloat(),
                score = scoreForPlayer
            )
        } else {
            uiState.playerRating
        }

        val nextHistory = if (uiState.rated) {
            uiState.ratingHistory + RatingPoint(uiState.ratingHistory.size, nextRating)
        } else {
            uiState.ratingHistory
        }

        val title = if (uiState.playerIsWhite) {
            "You vs Maia (${uiState.targetElo})"
        } else {
            "Maia (${uiState.targetElo}) vs You"
        }

        val summary = CompletedGameSummary(
            id = "game_${System.currentTimeMillis()}",
            title = title,
            resultLabel = result.pgnTag,
            dateLabel = reason,
            pgn = uiState.board.moveHistory.joinToString(" ")
        )

        val updatedRecent = listOf(summary) + uiState.recentGames

        uiState = uiState.copy(
            gameActive = false,
            gameResult = result,
            isMaiaThinking = false,
            statusBanner = "${result.pgnTag} • $reason",
            playerRating = nextRating,
            recentGames = updatedRecent,
            ratingHistory = nextHistory
        )

        repository.clearActiveGame()
        repository.saveHistory(updatedRecent)
        repository.saveRatingHistory(nextHistory)
        persistPrefs()
    }

    private fun computeUpdatedElo(currentRating: Float, opponentRating: Float, score: Double): Float {
        val expected = 1.0 / (1.0 + Math.pow(10.0, ((opponentRating - currentRating) / 400.0)))
        val kFactor = 24.0
        val updated = currentRating + (kFactor * (score - expected)).toFloat()
        return updated.coerceIn(600f, 3000f)
    }

    private fun applyClockIncrement(wasWhiteMove: Boolean): Pair<Long, Long> {
        val inc = uiState.selectedTime.incrementMillis
        if (uiState.selectedTime.initialMillis <= 0L || inc <= 0L) {
            return uiState.whiteTimeMillis to uiState.blackTimeMillis
        }
        return if (wasWhiteMove) {
            (uiState.whiteTimeMillis + inc) to uiState.blackTimeMillis
        } else {
            uiState.whiteTimeMillis to (uiState.blackTimeMillis + inc)
        }
    }

    private fun startClockLoop() {
        clockJob?.cancel()
        clockJob = viewModelScope.launch {
            while (true) {
                delay(250L)
                val s = uiState
                if (!s.gameActive || s.gameResult != null || s.selectedTime.initialMillis <= 0L) continue

                if (s.board.whiteToMove) {
                    val nextW = (s.whiteTimeMillis - 250L).coerceAtLeast(0L)
                    uiState = s.copy(whiteTimeMillis = nextW)
                    if (nextW == 0L) {
                        concludeGame(GameResult.BlackWins, "White flagged")
                    }
                } else {
                    val nextB = (s.blackTimeMillis - 250L).coerceAtLeast(0L)
                    uiState = s.copy(blackTimeMillis = nextB)
                    if (nextB == 0L) {
                        concludeGame(GameResult.WhiteWins, "Black flagged")
                    }
                }
            }
        }
    }

    fun deleteGame(id: String) {
        val next = uiState.recentGames.filterNot { it.id == id }
        uiState = uiState.copy(recentGames = next)
        repository.saveHistory(next)
    }

    fun setSoundEnabled(enabled: Boolean) {
        uiState = uiState.copy(soundEnabled = enabled)
        persistPrefs()
    }

    fun setShowCoordinates(show: Boolean) {
        uiState = uiState.copy(showCoordinates = show)
        persistPrefs()
    }

    fun setShowLegalHints(show: Boolean) {
        uiState = uiState.copy(showLegalHints = show)
        persistPrefs()
    }

    fun resetProgress() {
        val freshHistory = listOf(RatingPoint(0, 1500f))
        uiState = uiState.copy(
            playerRating = 1500f,
            ratingDeviation = 180f,
            recentGames = emptyList(),
            ratingHistory = freshHistory
        )
        repository.clearAll()
        persistPrefs()
    }

    private fun persistPrefs() {
        repository.savePrefs(
            rated = uiState.rated,
            targetElo = uiState.targetElo,
            preferredSide = uiState.preferredSide,
            selectedTime = uiState.selectedTime,
            playerRating = uiState.playerRating.roundToInt().toFloat(),
            ratingDeviation = uiState.ratingDeviation,
            soundEnabled = uiState.soundEnabled,
            showCoordinates = uiState.showCoordinates,
            showLegalHints = uiState.showLegalHints
        )
    }

    override fun onCleared() {
        super.onCleared()
        clockJob?.cancel()
        maiaEngine.close()
    }

    companion object {
        fun factory(context: Context): ViewModelProvider.Factory {
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    val appCtx = context.applicationContext
                    val repo = SessionRepository(appCtx)
                    val engine = MaiaEngine(appCtx)
                    return AppViewModel(repo, engine) as T
                }
            }
        }
    }
}