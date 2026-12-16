package com.example.maiakotlin

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.maiakotlin.chess.*
import com.example.maiakotlin.engine.MaiaEngine
import com.example.maiakotlin.rating.Glicko2Manager
import com.example.maiakotlin.rating.RatingPoint
import com.example.maiakotlin.session.RecentSession
import com.example.maiakotlin.session.SessionRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.random.Random

data class AppUiState(
    val sideChoice: PlayerSide = PlayerSide.White,
    val targetElo: Int = 1500,
    val timePreset: TimePreset = TimePreset.Rapid10_0,
    val ladderEnabled: Boolean = true,
    val playerRating: Double = 1500.0,
    val ratingHistory: List<RatingPoint> = emptyList(),
    val board: BoardState = BoardState.initial(),
    val viewedPly: Int = 0,
    val selectedSquare: Square? = null,
    val playerIsWhite: Boolean = true,
    val boardFlipped: Boolean = false,
    val isMaiaThinking: Boolean = false,
    val statusBanner: String = "Ready",
    val gameResult: GameResult? = null,
    val recentGames: List<RecentSession> = emptyList()
)

class AppViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = SessionRepository(application.filesDir)
    private val glicko = Glicko2Manager(application)
    private val maiaEngine = MaiaEngine(application)

    var uiState by mutableStateOf(
        AppUiState(
            playerRating = glicko.currentRating,
            ratingHistory = glicko.history,
            recentGames = repository.listRecent()
        )
    )
        private set

    fun setSideChoice(side: PlayerSide) {
        uiState = uiState.copy(sideChoice = side)
    }

    fun setTargetElo(elo: Int) {
        uiState = uiState.copy(targetElo = elo.coerceIn(600, 2600))
    }

    fun setTimePreset(preset: TimePreset) {
        uiState = uiState.copy(timePreset = preset)
    }

    fun setLadderEnabled(enabled: Boolean) {
        uiState = uiState.copy(ladderEnabled = enabled)
    }

    fun startNewGame() {
        val playWhite = when (uiState.sideChoice) {
            PlayerSide.White -> true
            PlayerSide.Black -> false
            PlayerSide.Random -> Random.nextBoolean()
        }
        val effectiveOpponentElo = if (uiState.ladderEnabled) {
            uiState.playerRating.toInt().coerceIn(600, 2600)
        } else {
            uiState.targetElo
        }
        val initialBoard = BoardState.initial()
        uiState = uiState.copy(
            targetElo = effectiveOpponentElo,
            board = initialBoard,
            viewedPly = 0,
            selectedSquare = null,
            playerIsWhite = playWhite,
            boardFlipped = !playWhite,
            isMaiaThinking = false,
            gameResult = null,
            statusBanner = if (playWhite) "Your turn" else "Maia is thinking..."
        )
        if (!playWhite) {
            triggerMaiaReply()
        }
    }

    fun onSquareTapped(square: Square) {
        if (uiState.gameResult != null || uiState.isMaiaThinking) return
        if (uiState.viewedPly != uiState.board.ply) {
            uiState = uiState.copy(viewedPly = uiState.board.ply, selectedSquare = null)
            return
        }

        val isPlayerTurn = uiState.board.whiteToMove == uiState.playerIsWhite
        if (!isPlayerTurn) return

        val selected = uiState.selectedSquare
        val pieceAtTap = uiState.board.pieceAt(square)

        if (selected == null) {
            if (pieceAtTap != null && pieceAtTap.isWhite == uiState.playerIsWhite) {
                uiState = uiState.copy(selectedSquare = square)
            }
            return
        }

        if (selected == square) {
            uiState = uiState.copy(selectedSquare = null)
            return
        }

        if (pieceAtTap != null && pieceAtTap.isWhite == uiState.playerIsWhite) {
            uiState = uiState.copy(selectedSquare = square)
            return
        }

        val nextBoard = uiState.board.tryApplyMove(selected, square)
        if (nextBoard == null) {
            uiState = uiState.copy(selectedSquare = null)
            return
        }

        uiState = uiState.copy(
            board = nextBoard,
            viewedPly = nextBoard.ply,
            selectedSquare = null,
            statusBanner = "Maia is thinking..."
        )
        repository.saveActive(nextBoard, uiState.playerIsWhite, uiState.targetElo)
        triggerMaiaReply()
    }

    private fun triggerMaiaReply() {
        viewModelScope.launch {
            uiState = uiState.copy(isMaiaThinking = true)
            delay(350) // Human-like timing placeholder before ONNX wiring
            val reply = maiaEngine.chooseMove(uiState.board, uiState.targetElo)
            if (reply == null) {
                concludeGame(
                    if (uiState.playerIsWhite) GameResult.WhiteWins else GameResult.BlackWins,
                    "Maia has no legal moves"
                )
                return@launch
            }
            val updated = uiState.board.tryApplyMove(reply.first, reply.second) ?: uiState.board
            uiState = uiState.copy(
                board = updated,
                viewedPly = updated.ply,
                isMaiaThinking = false,
                statusBanner = "Your turn"
            )
            repository.saveActive(updated, uiState.playerIsWhite, uiState.targetElo)
        }
    }

    fun stepViewedPly(delta: Int) {
        val next = (uiState.viewedPly + delta).coerceIn(0, uiState.board.ply)
        uiState = uiState.copy(viewedPly = next, selectedSquare = null)
    }

    fun flipBoard() {
        uiState = uiState.copy(boardFlipped = !uiState.boardFlipped)
    }

    fun offerDraw() {
        if (uiState.gameResult != null) return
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

    fun resignGame() {
        if (uiState.gameResult != null) return
        val result = if (uiState.playerIsWhite) GameResult.BlackWins else GameResult.WhiteWins
        concludeGame(result, "You resigned")
    }

    private fun concludeGame(result: GameResult, reason: String) {
        val score = when (result) {
            GameResult.WhiteWins -> if (uiState.playerIsWhite) 1.0 else 0.0
            GameResult.BlackWins -> if (!uiState.playerIsWhite) 1.0 else 0.0
            GameResult.Draw -> 0.5
        }
        if (uiState.ladderEnabled) {
            glicko.recordMatch(opponentRating = uiState.targetElo.toDouble(), score = score)
        }
        repository.archiveCompleted(uiState.board, uiState.playerIsWhite, uiState.targetElo, result)
        uiState = uiState.copy(
            isMaiaThinking = false,
            gameResult = result,
            statusBanner = reason,
            playerRating = glicko.currentRating,
            ratingHistory = glicko.history,
            recentGames = repository.listRecent()
        )
    }

    fun saveAndLeaveToHome() {
        if (uiState.gameResult == null && uiState.board.ply > 0) {
            repository.archiveIncomplete(uiState.board, uiState.playerIsWhite, uiState.targetElo)
        }
        refreshRecentGames()
    }

    fun refreshRecentGames() {
        uiState = uiState.copy(recentGames = repository.listRecent())
    }

    fun deleteRecentGame(id: String) {
        repository.delete(id)
        refreshRecentGames()
    }

    override fun onCleared() {
        maiaEngine.close()
        super.onCleared()
    }
}