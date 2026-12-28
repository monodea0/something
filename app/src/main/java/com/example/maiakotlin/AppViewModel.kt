package com.example.maiakotlin

import android.app.Application
import android.content.Context
import android.net.Uri
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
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
import com.example.maiakotlin.engine.ImportedModelInfo
import com.example.maiakotlin.engine.MaiaEngine
import com.example.maiakotlin.engine.MaiaModelKind
import com.example.maiakotlin.engine.MaiaModelStorage
import com.example.maiakotlin.engine.MaiaPersonality
import com.example.maiakotlin.engine.MaiaPlaySettings
import com.example.maiakotlin.rating.Glicko2
import com.example.maiakotlin.rating.RatingPoint
import com.example.maiakotlin.rating.RatingPool
import com.example.maiakotlin.session.ActiveSessionSnapshot
import com.example.maiakotlin.session.SessionRepository
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext

data class PendingPromotion(val from: Square, val to: Square)

data class CompletedGameSummary(
    val id: String,
    val title: String,
    val resultLabel: String,
    val dateLabel: String,
    val fen: String = BoardState.START_FEN,
    val pgn: String = "",
    val pool: RatingPool = RatingPool.Rapid
)

data class UnratedTournamentRecord(
    val id: String,
    val bracketTitle: String,
    val completedAt: Long,
    val score: Double,
    val gamesPlayed: Int
)

data class AppUiState(
    val selectedTab: Int = 0,
    val rated: Boolean = false,
    val ladderEnabled: Boolean = false,
    val targetElo: Int = 1500,
    val opponentTrueElo: Int = 1500,
    val preferredSide: PlayerSide = PlayerSide.White,
    val sideChoice: PlayerSide = PlayerSide.White,
    val selectedTime: TimePreset = TimePreset.Rapid10_0,
    val timePreset: TimePreset = TimePreset.Rapid10_0,
    val maiaPersonality: MaiaPersonality = MaiaPersonality.STEADY,
    val board: BoardState = BoardState.initial(),
    val viewedPly: Int = 0,
    val selectedSquare: Square? = null,
    val premoveFrom: Square? = null,
    val premoveTo: Square? = null,
    val setupFen: String? = null,
    val pendingPromotion: PendingPromotion? = null,
    val takebacksUsed: Int = 0,
    val playerIsWhite: Boolean = true,
    val boardFlipped: Boolean = false,
    val gameActive: Boolean = false,
    val gameResult: GameResult? = null,
    val statusBanner: String = "Tap board to start",
    val isMaiaThinking: Boolean = false,
    val whiteTimeMillis: Long = TimePreset.Rapid10_0.initialMillis,
    val blackTimeMillis: Long = TimePreset.Rapid10_0.initialMillis,
    val ratedSavedGame: ActiveSessionSnapshot? = null,
    val unratedSavedGame: ActiveSessionSnapshot? = null,
    val playerRating: Float = 1500f,
    val ratingDeviation: Float = 180f,
    val bulletRating: Float = 1500f,
    val blitzRating: Float = 1500f,
    val rapidRating: Float = 1500f,
    val bulletHistory: List<RatingPoint> = listOf(RatingPoint(rating = 1500.0, rd = 350.0, timestampMs = 0L)),
    val blitzHistory: List<RatingPoint> = listOf(RatingPoint(rating = 1500.0, rd = 350.0, timestampMs = 0L)),
    val rapidHistory: List<RatingPoint> = listOf(RatingPoint(rating = 1500.0, rd = 180.0, timestampMs = 0L)),
    val recentGames: List<CompletedGameSummary> = emptyList(),
    val ratingHistory: List<RatingPoint> = listOf(RatingPoint(rating = 1500.0, rd = 180.0, timestampMs = 0L)),
    val soundEnabled: Boolean = true,
    val showCoordinates: Boolean = true,
    val showLegalHints: Boolean = true,
    val importedModel: ImportedModelInfo? = null,
    val isImportingModel: Boolean = false,
    val modelStatusMessage: String? = null,
    val selectedGameId: String? = null,
    val selectedGameIds: Set<String> = emptySet(),
    val previousPlayerRating: Float = 0f,
    val spectatorMode: Boolean = false,
    val spectatorWhiteElo: Int = 0,
    val spectatorBlackElo: Int = 0,
    val spectatorBoard: BoardState = BoardState.initial(),
    val spectatorResult: String? = null,
    val tournamentMode: String? = null,
    val tournamentElo: Int = 1500,
    val tournamentStartTime: Long? = null,
    val tournamentTakebacksUsed: Int = 0,
    val tournamentBracket: TournamentBracket? = null,
    val tournamentPairings: List<TournamentPairing> = emptyList(),
    val tournamentResults: Map<String, String> = emptyMap(),
    val tournamentHikaruSpawned: Boolean = false,
    val tournamentCompletedCount: Int = 0,
    val tournamentPaused: Boolean = false,
    val tournamentPausedAt: Long? = null,
    val unratedTournaments: List<UnratedTournamentRecord> = emptyList()
)

class AppViewModel(application: Application) : AndroidViewModel(application) {

    private val repository: SessionRepository = SessionRepository(
        File(application.filesDir, "maia_session")
    )
    private val tournamentPrefs by lazy {
        application.getSharedPreferences("maia_tournament_prefs", Context.MODE_PRIVATE)
    }
    private val maiaEngine: MaiaEngine = MaiaEngine()
    private val maiaPlaySettings: MaiaPlaySettings = MaiaPlaySettings()

    var uiState by mutableStateOf(loadInitialState())
        private set

    private var clockJob: Job? = null
    private var spectatorJob: Job? = null
    private var gameGeneration: Long = 0L
    private var spectatorGeneration: Long = 0L
    private var gameTransitionPending = false
    private var startsWithMaiaAfterTransition = false

    private fun currentUsername(): String =
        UserPrefs.username.trim().ifEmpty { "Player" }

    private fun currentModeKey(rated: Boolean = uiState.ladderEnabled || uiState.rated): String =
        if (rated) "rated" else "unrated"

    private fun poolFor(preset: TimePreset): RatingPool = when {
        preset.initialMillis <= 0L -> RatingPool.Unlimited
        preset.initialMillis < 180_000L -> RatingPool.Bullet
        preset.initialMillis < 600_000L -> RatingPool.Blitz
        else -> RatingPool.Rapid
    }

    private val availableMaiaBots = listOf(
        600, 800, 1000, 1100, 1200, 1300, 1400, 1500, 1600, 1700, 1800, 1900, 2000, 2100, 2300, 2500, 2600
    )

    private fun selectDynamicOpponent(pool: RatingPool) {
        val playerElo = when (pool) {
            RatingPool.Bullet -> uiState.bulletRating
            RatingPool.Blitz -> uiState.blitzRating
            RatingPool.Rapid -> uiState.rapidRating
            RatingPool.Unlimited -> uiState.playerRating
        }.toInt()

        val minDiff = availableMaiaBots.minOfOrNull { abs(it - playerElo) } ?: 0
        val tiedBots = availableMaiaBots.filter { abs(it - playerElo) == minDiff }
        val trueElo = tiedBots.random()

        val jitter = Random.nextInt(101) - 50
        val displayedElo = (trueElo + jitter).coerceIn(100, 3000)

        uiState = uiState.copy(
            targetElo = displayedElo,
            opponentTrueElo = trueElo
        )
    }

    private fun autoLoadExistingModel(onReady: () -> Unit = {}) {
        val activeFile = MaiaModelStorage.activeModelFile(getApplication<Application>().filesDir)
        if (!activeFile.exists() || activeFile.length() == 0L) {
            onReady()
            return
        }

        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    maiaEngine.loadModel(activeFile, displayName = activeFile.name)
                }
            }.onSuccess { info ->
                uiState = uiState.copy(
                    importedModel = info,
                    targetElo = info.clampElo(uiState.targetElo),
                    modelStatusMessage = "Loaded saved model (${info.kind.displayName})"
                )
                onReady()
            }.onFailure { err ->
                uiState = uiState.copy(
                    modelStatusMessage = "Failed to auto-load saved model: ${err.message}"
                )
                onReady()
            }
        }
    }

    fun importModel(
        uri: Uri,
        displayName: String,
        preferredKind: MaiaModelKind?
    ) {
        val app = getApplication<Application>()
        val destFile = MaiaModelStorage.activeModelFile(app.filesDir)

        viewModelScope.launch {
            uiState = uiState.copy(
                isImportingModel = true,
                modelStatusMessage = "Importing $displayName..."
            )

            runCatching {
                val inputStream = app.contentResolver.openInputStream(uri)
                    ?: error("Could not open selected file.")
                maiaEngine.importFromStream(
                    inputStream = inputStream,
                    sourceDisplayName = displayName,
                    destinationFile = destFile,
                    preferredKind = preferredKind
                )
            }.onSuccess { info ->
                uiState = uiState.copy(
                    importedModel = info,
                    isImportingModel = false,
                    targetElo = info.clampElo(uiState.targetElo),
                    modelStatusMessage = "Imported ${info.fileName} (${info.kind.displayName})"
                )
            }.onFailure { err ->
                uiState = uiState.copy(
                    isImportingModel = false,
                    modelStatusMessage = "Import failed: ${err.message}"
                )
            }
        }
    }

    fun unloadModel() {
        val activeFile = MaiaModelStorage.activeModelFile(getApplication<Application>().filesDir)
        viewModelScope.launch {
            runCatching {
                maiaEngine.close()
                if (activeFile.exists()) activeFile.delete()
            }
            uiState = uiState.copy(
                importedModel = null,
                modelStatusMessage = "Model unloaded (using legal-move fallback)"
            )
        }
    }

    private fun loadInitialState(): AppUiState {
        val ctx = getApplication<Application>()
        UserPrefs.init(ctx)
        val bullet = Glicko2.loadRating(ctx, RatingPool.Bullet)
        val blitz = Glicko2.loadRating(ctx, RatingPool.Blitz)
        val rapid = Glicko2.loadRating(ctx, RatingPool.Rapid)
        val bulletHist = Glicko2.loadHistory(ctx, RatingPool.Bullet)
        val blitzHist = Glicko2.loadHistory(ctx, RatingPool.Blitz)
        val rapidHist = Glicko2.loadHistory(ctx, RatingPool.Rapid)

        val defaultSide = PlayerSide.White
        val defaultTime = TimePreset.Rapid10_0
        val freshBoard = BoardState.initial()

        val savedTournamentElo = tournamentPrefs.getInt("tournament_elo", 1500)
        val savedCompletedCount = tournamentPrefs.getInt("tournament_completed_count", 0)
        val ratedSaved = repository.loadActive("rated")
        val unratedSaved = repository.loadActive("unrated")

        return AppUiState(
            selectedTab = 0,
            rated = false,
            ladderEnabled = false,
            targetElo = 1500,
            preferredSide = defaultSide,
            sideChoice = defaultSide,
            selectedTime = defaultTime,
            timePreset = defaultTime,
            maiaPersonality = MaiaPersonality.STEADY,
            board = freshBoard,
            viewedPly = freshBoard.ply,
            playerIsWhite = true,
            boardFlipped = false,
            gameActive = false,
            gameResult = null,
            statusBanner = "Tap board to start",
            whiteTimeMillis = defaultTime.initialMillis,
            blackTimeMillis = defaultTime.initialMillis,
            ratedSavedGame = ratedSaved,
            unratedSavedGame = unratedSaved,
            playerRating = rapid.rating.toFloat(),
            ratingDeviation = rapid.rd.toFloat(),
            bulletRating = bullet.rating.toFloat(),
            blitzRating = blitz.rating.toFloat(),
            rapidRating = rapid.rating.toFloat(),
            bulletHistory = bulletHist,
            blitzHistory = blitzHist,
            rapidHistory = rapidHist,
            recentGames = repository.listRecent().map { s ->
                CompletedGameSummary(
                    id = s.id,
                    title = s.title,
                    resultLabel = s.resultLabel,
                    dateLabel = s.dateLabel,
                    fen = s.fen,
                    pgn = s.moves,
                    pool = RatingPool.Rapid
                )
            },
            ratingHistory = rapidHist,
            tournamentElo = savedTournamentElo,
            tournamentCompletedCount = savedCompletedCount
        )
    }

    fun selectTab(index: Int) {
        uiState = uiState.copy(selectedTab = index)
    }

    fun setRated(rated: Boolean) {
        val allowed = rated && uiState.timePreset.initialMillis > 0L
        uiState = uiState.copy(rated = allowed, ladderEnabled = allowed)
    }

    fun setLadderEnabled(enabled: Boolean) {
        val allowed = enabled && uiState.timePreset.initialMillis > 0L
        uiState = uiState.copy(rated = allowed, ladderEnabled = allowed)
    }

    fun setTargetElo(elo: Int) {
        val info = uiState.importedModel
        val clamped = info?.clampElo(elo) ?: elo.coerceIn(600, 2600)
        uiState = uiState.copy(targetElo = clamped)
    }

    fun setPreferredSide(side: PlayerSide) {
        uiState = uiState.copy(preferredSide = side, sideChoice = side)
    }

    fun setSideChoice(side: PlayerSide) {
        uiState = uiState.copy(preferredSide = side, sideChoice = side)
    }

    fun setMaiaPersonality(personality: MaiaPersonality) {
        uiState = uiState.copy(maiaPersonality = personality)
    }

    fun selectTimePreset(preset: TimePreset) {
        val isUnlimited = preset.initialMillis <= 0L
        val pool = poolFor(preset)
        val poolRating = when (pool) {
            RatingPool.Bullet -> uiState.bulletRating
            RatingPool.Blitz -> uiState.blitzRating
            RatingPool.Rapid -> uiState.rapidRating
            RatingPool.Unlimited -> uiState.playerRating
        }
        val poolHistory = when (pool) {
            RatingPool.Bullet -> uiState.bulletHistory
            RatingPool.Blitz -> uiState.blitzHistory
            RatingPool.Rapid -> uiState.rapidHistory
            RatingPool.Unlimited -> uiState.ratingHistory
        }
        uiState = uiState.copy(
            selectedTime = preset,
            timePreset = preset,
            rated = if (isUnlimited) false else uiState.rated,
            ladderEnabled = if (isUnlimited) false else uiState.ladderEnabled,
            playerRating = poolRating,
            ratingHistory = poolHistory,
            whiteTimeMillis = preset.initialMillis,
            blackTimeMillis = preset.initialMillis
        )
    }

    fun setTimePreset(preset: TimePreset) {
        selectTimePreset(preset)
    }

    fun flipBoard() {
        uiState = uiState.copy(boardFlipped = !uiState.boardFlipped)
    }

    fun hasActiveUnfinishedGame(): Boolean {
        return uiState.gameActive && uiState.gameResult == null
    }

    private fun saveAbandonedGamePgn() {
        runCatching {
            val app = getApplication<Application>()
            val dir = File(app.filesDir, "abandoned_games")
            if (!dir.exists()) dir.mkdirs()
            val file = File(dir, "abandoned_${System.currentTimeMillis()}.pgn")
            file.writeText(exportSelectedOrLatestPgn())
        }
    }

    fun saveAndLeaveToHome() {
        if (uiState.spectatorMode) {
            stopSpectatorMatch()
            uiState = uiState.copy(selectedTab = 0, selectedSquare = null)
            return
        }
        if (uiState.gameActive && uiState.gameResult == null) {
            persistActiveGame()
            saveAbandonedGamePgn()
        }
        clockJob?.cancel()
        uiState = uiState.copy(
            selectedTab = 0,
            selectedSquare = null,
            gameActive = false,
            isMaiaThinking = false
        )
    }

    fun resumeSavedGameForMode(rated: Boolean): Boolean {
        val mode = if (rated) "rated" else "unrated"
        val snapshot = repository.loadActive(mode) ?: return false
        val restoredBoard = runCatching { BoardState.parseFen(snapshot.fen) }
            .getOrElse { BoardState.initial() }
        val movesList = if (snapshot.moves.isBlank()) {
            emptyList()
        } else {
            snapshot.moves.split(" ").filter { it.isNotBlank() }
        }
        val boardWithMoves = restoredBoard.copy(
            moveHistory = movesList,
            fenHistory = listOf(snapshot.fen),
            ply = movesList.size
        )
        val isWhiteTurn = boardWithMoves.isWhiteTurn
        val maiaTurn = snapshot.gameActiveTurn(isWhiteTurn, snapshot.playerIsWhite)

        gameGeneration++
        uiState = uiState.copy(
            rated = rated,
            ladderEnabled = rated,
            board = boardWithMoves,
            viewedPly = boardWithMoves.ply,
            targetElo = snapshot.elo,
            playerIsWhite = snapshot.playerIsWhite,
            boardFlipped = !snapshot.playerIsWhite,
            whiteTimeMillis = snapshot.whiteTimeMillis,
            blackTimeMillis = snapshot.blackTimeMillis,
            gameActive = true,
            gameResult = null,
            spectatorMode = false,
            isMaiaThinking = maiaTurn,
            statusBanner = if (maiaTurn) "Maia thinking..." else "Resumed",
            selectedSquare = null,
            premoveFrom = null,
            premoveTo = null,
            ratedSavedGame = if (rated) snapshot else uiState.ratedSavedGame,
            unratedSavedGame = if (!rated) snapshot else uiState.unratedSavedGame
        )
        gameTransitionPending = true
        startsWithMaiaAfterTransition = maiaTurn
        return true
    }

    private fun ActiveSessionSnapshot.gameActiveTurn(isWhiteTurn: Boolean, playerIsWhite: Boolean): Boolean =
        isWhiteTurn != playerIsWhite

    fun importFen(fen: String): String? {
        return try {
            val parsed = BoardState.parseFen(fen)
            uiState = uiState.copy(
                setupFen = parsed.toFen(),
                rated = false,
                ladderEnabled = false
            )
            null
        } catch (error: IllegalArgumentException) {
            error.message ?: "Invalid FEN."
        }
    }

    fun refreshRecentGames() {
        uiState = uiState.copy(recentGames = uiState.recentGames)
    }

    fun deleteRecentGame(id: String) {
        deleteGame(id)
    }

    fun startNewGame() {
        if (uiState.gameActive && uiState.gameResult == null) {
            persistActiveGame()
        }
        gameGeneration++
        val chosenSide = uiState.sideChoice
        val importedFen = uiState.setupFen
        val fresh = importedFen
            ?.let(BoardState::parseFen)
            ?: BoardState.initial()
        val side = if (importedFen != null) {
            fresh.isWhiteTurn
        } else {
            when (chosenSide) {
                PlayerSide.White -> true
                PlayerSide.Black -> false
                PlayerSide.Random -> listOf(true, false).random()
            }
        }
        val preset = uiState.timePreset
        val isUnlimited = preset.initialMillis <= 0L
        val startsWithMaia = !side
        val personality = uiState.maiaPersonality
        val initialBanner = if (startsWithMaia) {
            personality.statusLabel(fullMoveNumber = 1, maiaRemainingMs = preset.initialMillis)
        } else {
            "Your turn"
        }

        if ((uiState.rated || uiState.ladderEnabled) && !isUnlimited) {
            selectDynamicOpponent(poolFor(preset))
        }

        uiState = uiState.copy(
            board = fresh,
            viewedPly = 0,
            setupFen = null,
            selectedSquare = null,
            premoveFrom = null,
            premoveTo = null,
            pendingPromotion = null,
            takebacksUsed = 0,
            rated = if (isUnlimited) false else uiState.rated,
            ladderEnabled = if (isUnlimited) false else uiState.ladderEnabled,
            playerIsWhite = side,
            boardFlipped = !side,
            gameActive = true,
            gameResult = null,
            spectatorMode = false,
            isMaiaThinking = startsWithMaia,
            statusBanner = initialBanner,
            whiteTimeMillis = preset.initialMillis,
            blackTimeMillis = preset.initialMillis
        )
        persistActiveGame()
        gameTransitionPending = true
        startsWithMaiaAfterTransition = startsWithMaia
    }

    fun onGameTransitionSettled() {
        if (uiState.spectatorMode) {
            startSpectatorLoop()
            return
        }
        if (!gameTransitionPending) return
        gameTransitionPending = false
        val shouldTriggerMaia = startsWithMaiaAfterTransition
        startsWithMaiaAfterTransition = false
        startClockLoop()
        autoLoadExistingModel(
            onReady = if (shouldTriggerMaia) {
                { triggerMaiaReply() }
            } else {
                {}
            }
        )
    }

    fun onSquareTapped(square: Square) {
        if (uiState.spectatorMode) return
        if (!uiState.gameActive || uiState.gameResult != null) return
        if (uiState.viewedPly != uiState.board.ply) {
            uiState = uiState.copy(viewedPly = uiState.board.ply, selectedSquare = null)
            return
        }

        if (uiState.isMaiaThinking || uiState.board.whiteToMove != uiState.playerIsWhite) {
            val from = uiState.selectedSquare
            val piece = uiState.board.pieceAt(square)
            if (from == null) {
                if (piece != null && piece.isWhite == uiState.playerIsWhite) {
                    uiState = uiState.copy(selectedSquare = square)
                } else {
                    uiState = uiState.copy(premoveFrom = null, premoveTo = null)
                }
            } else if (from == square) {
                uiState = uiState.copy(selectedSquare = null, premoveFrom = null, premoveTo = null)
            } else {
                uiState = uiState.copy(
                    selectedSquare = null,
                    premoveFrom = from,
                    premoveTo = square,
                    statusBanner = "Premove queued: ${from.toAlgebraic()}->${square.toAlgebraic()}"
                )
            }
            return
        }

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

        val movingPiece = uiState.board.pieceAt(selected)
        val isPromo = movingPiece?.role == PieceRole.Pawn &&
            ((movingPiece.isWhite && square.rank == 7) || (!movingPiece.isWhite && square.rank == 0))
        if (isPromo && ChessRules.findLegalMove(uiState.board, selected, square, PieceRole.Queen) != null) {
            uiState = uiState.copy(
                selectedSquare = null,
                pendingPromotion = PendingPromotion(from = selected, to = square)
            )
            return
        }

        val moved = uiState.board.tryApplyMove(selected, square, PieceRole.Queen)
        if (moved == null) {
            uiState = uiState.copy(selectedSquare = null)
            return
        }

        val withIncrement = applyClockIncrement(wasWhiteMove = uiState.playerIsWhite)
        val personality = uiState.maiaPersonality
        val fen = moved.toFen()
        val moveNum = personality.samplingForFen(fen).fullMoveNumber
        val maiaRemaining = if (uiState.playerIsWhite) withIncrement.second else withIncrement.first

        uiState = uiState.copy(
            board = moved,
            viewedPly = moved.ply,
            selectedSquare = null,
            premoveFrom = null,
            premoveTo = null,
            whiteTimeMillis = withIncrement.first,
            blackTimeMillis = withIncrement.second,
            statusBanner = personality.statusLabel(moveNum, maiaRemaining)
        )
        persistActiveGame()

        val status = ChessRules.evaluateStatus(moved)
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

    fun takebackMove() {
        if (!uiState.gameActive || uiState.gameResult != null || uiState.isMaiaThinking) return
        val hist = uiState.board.fenHistory
        val stepsBack = if (hist.size >= 3) 2 else if (hist.size >= 2) 1 else return
        val targetIdx = (hist.size - 1 - stepsBack).coerceAtLeast(0)
        val targetFen = hist[targetIdx]
        val reverted = BoardState.fromFen(targetFen).copy(
            moveHistory = uiState.board.moveHistory.dropLast(stepsBack.coerceAtMost(uiState.board.moveHistory.size)),
            fenHistory = hist.take(targetIdx + 1),
            ply = targetIdx
        )
        gameGeneration++
        uiState = uiState.copy(
            board = reverted,
            viewedPly = reverted.ply,
            selectedSquare = null,
            premoveFrom = null,
            premoveTo = null,
            takebacksUsed = uiState.takebacksUsed + 1,
            statusBanner = "Takeback (${uiState.takebacksUsed + 1}) -33% rating delta"
        )
        persistActiveGame()
    }

    private fun triggerMaiaReply() {
        val expectedGeneration = gameGeneration
        val personality = uiState.maiaPersonality

        viewModelScope.launch {
            val startBoard = uiState.board
            val startFen = startBoard.toFen()
            val samplingInfo = personality.samplingForFen(startFen)
            val maiaRemainingStart = if (uiState.playerIsWhite) uiState.blackTimeMillis else uiState.whiteTimeMillis

            uiState = uiState.copy(
                isMaiaThinking = true,
                statusBanner = personality.statusLabel(samplingInfo.fullMoveNumber, maiaRemainingStart)
            )

            val inferenceStartMs = SystemClock.elapsedRealtime()
            val legalMoves = ChessRules.generateLegalMoves(startBoard)
            if (legalMoves.isEmpty()) {
                if (expectedGeneration == gameGeneration && uiState.gameActive) {
                    concludeGame(
                        if (uiState.playerIsWhite) GameResult.WhiteWins else GameResult.BlackWins,
                        "Maia has no legal moves"
                    )
                }
                return@launch
            }

            if (!maiaEngine.isLoaded) {
                if (expectedGeneration == gameGeneration) {
                    uiState = uiState.copy(
                        isMaiaThinking = false,
                        statusBanner = "Import a Maia .onnx model in Settings to play"
                    )
                }
                return@launch
            }

            val uciMap = legalMoves.associateBy { move -> move.toUci() }
            maiaPlaySettings.forFen(startFen)
            val prediction = runCatching {
                maiaEngine.predict(
                    positions = listOf(startFen),
                    selfElo = uiState.importedModel?.fixedElo ?: uiState.targetElo,
                    opponentElo = uiState.playerRating.toInt()
                )
            }.getOrElse { err ->
                if (expectedGeneration == gameGeneration) {
                    uiState = uiState.copy(
                        isMaiaThinking = false,
                        statusBanner = "Maia error: ${err.message ?: "inference failed"}"
                    )
                }
                return@launch
            }

            if (expectedGeneration != gameGeneration || !uiState.gameActive || uiState.gameResult != null) {
                return@launch
            }

            val logits = prediction.moveLogits
            val chosenUci = personality.sampleMove(
                legalMoves = uciMap.keys.toList(),
                logitForMove = { uci ->
                    val idx = moveIndexForUci(uci, blackToMove = !startBoard.isWhiteTurn)
                    if (idx in logits.indices) logits[idx].toDouble() else Double.NEGATIVE_INFINITY
                },
                tieBreakKey = { it },
                fen = startFen
            )

            val chosenMove = uciMap[chosenUci] ?: run {
                uiState = uiState.copy(
                    isMaiaThinking = false,
                    statusBanner = "Maia returned unmapped move: $chosenUci"
                )
                return@launch
            }

            val preset = uiState.timePreset
            val baseSeconds = if (preset.initialMillis > 0L) (preset.initialMillis / 1000L).toInt() else null
            val incrementSeconds = (preset.incrementMillis / 1000L).toInt()
            val targetDelayMs = personality.sampleTargetDelayMs(
                baseSeconds = baseSeconds,
                incrementSeconds = incrementSeconds,
                fullMoveNumber = samplingInfo.fullMoveNumber
            )
            val remainingPauseMs = personality.remainingPauseMs(inferenceStartMs, targetDelayMs)
            if (remainingPauseMs > 0L) {
                delay(remainingPauseMs)
            }

            if (expectedGeneration != gameGeneration || !uiState.gameActive || uiState.gameResult != null) {
                return@launch
            }

            val currentBoard = uiState.board
            val moved = currentBoard.tryApplyMove(
                chosenMove.from,
                chosenMove.to,
                chosenMove.promotion
            ) ?: currentBoard

            val maiaWasWhite = !uiState.playerIsWhite
            val withIncrement = applyClockIncrement(wasWhiteMove = maiaWasWhite)

            val queuedFrom = uiState.premoveFrom
            val queuedTo = uiState.premoveTo

            uiState = uiState.copy(
                board = moved,
                viewedPly = moved.ply,
                selectedSquare = null,
                premoveFrom = null,
                premoveTo = null,
                isMaiaThinking = false,
                whiteTimeMillis = withIncrement.first,
                blackTimeMillis = withIncrement.second,
                statusBanner = "Your turn"
            )
            persistActiveGame()

            val status = ChessRules.evaluateStatus(moved)
            if (status.isGameOver && status.resultString != null) {
                val res = when (status.resultString) {
                    "1-0" -> GameResult.WhiteWins
                    "0-1" -> GameResult.BlackWins
                    else -> GameResult.Draw
                }
                concludeGame(res, status.outcome?.name ?: "Game over")
                return@launch
            }

            if (queuedFrom != null && queuedTo != null) {
                val preMoveApplied = moved.tryApplyMove(queuedFrom, queuedTo, PieceRole.Queen)
                if (preMoveApplied != null) {
                    val incAfter = applyClockIncrement(wasWhiteMove = uiState.playerIsWhite)
                    val nextFen = preMoveApplied.toFen()
                    val nextMoveNum = personality.samplingForFen(nextFen).fullMoveNumber
                    val maiaRemaining = if (uiState.playerIsWhite) incAfter.second else incAfter.first
                    uiState = uiState.copy(
                        board = preMoveApplied,
                        viewedPly = preMoveApplied.ply,
                        whiteTimeMillis = incAfter.first,
                        blackTimeMillis = incAfter.second,
                        statusBanner = personality.statusLabel(nextMoveNum, maiaRemaining)
                    )
                    persistActiveGame()
                    val afterPreStatus = ChessRules.evaluateStatus(preMoveApplied)
                    if (afterPreStatus.isGameOver && afterPreStatus.resultString != null) {
                        val res = when (afterPreStatus.resultString) {
                            "1-0" -> GameResult.WhiteWins
                            "0-1" -> GameResult.BlackWins
                            else -> GameResult.Draw
                        }
                        concludeGame(res, afterPreStatus.outcome?.name ?: "Game over")
                    } else {
                        triggerMaiaReply()
                    }
                }
            }
        }
    }

    private fun moveIndexForUci(uci: String, blackToMove: Boolean): Int {
        val normalized = if (blackToMove) mirrorUci(uci) else uci
        if (normalized.length == 5) {
            val fromFile = (normalized[0] - 'a').coerceIn(0, 7)
            val toFile = (normalized[2] - 'a').coerceIn(0, 7)
            val promo = when (normalized[4].lowercaseChar()) {
                'q' -> 0
                'r' -> 1
                'b' -> 2
                'n' -> 3
                else -> 0
            }
            return 4096 + ((fromFile * 8 + toFile) * 4 + promo)
        }
        val fromSq = squareIndex(normalized.take(2))
        val toSq = squareIndex(normalized.drop(2).take(2))
        return fromSq * 64 + toSq
    }

    private fun mirrorUci(uci: String): String {
        fun mirrorSquare(sq: String): String {
            val file = sq[0]
            val rank = sq[1].digitToIntOrNull() ?: 1
            return "$file${9 - rank}"
        }
        val promo = if (uci.length == 5) uci[4].toString() else ""
        return "${mirrorSquare(uci.take(2))}${mirrorSquare(uci.drop(2).take(2))}$promo"
    }

    private fun squareIndex(sq: String): Int {
        val file = (sq[0] - 'a').coerceIn(0, 7)
        val rank = ((sq[1].digitToIntOrNull() ?: 1) - 1).coerceIn(0, 7)
        return rank * 8 + file
    }

    fun selectPromotion(role: PieceRole) {
        val pending = uiState.pendingPromotion ?: return
        val moved = uiState.board.tryApplyMove(pending.from, pending.to, role) ?: run {
            uiState = uiState.copy(pendingPromotion = null)
            return
        }
        val withIncrement = applyClockIncrement(wasWhiteMove = uiState.playerIsWhite)
        val personality = uiState.maiaPersonality
        val moveNum = personality.samplingForFen(moved.toFen()).fullMoveNumber
        val maiaRemaining = if (uiState.playerIsWhite) withIncrement.second else withIncrement.first
        uiState = uiState.copy(
            board = moved,
            viewedPly = moved.ply,
            selectedSquare = null,
            pendingPromotion = null,
            premoveFrom = null,
            premoveTo = null,
            whiteTimeMillis = withIncrement.first,
            blackTimeMillis = withIncrement.second,
            statusBanner = personality.statusLabel(moveNum, maiaRemaining)
        )
        persistActiveGame()
        val status = ChessRules.evaluateStatus(moved)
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

    fun dismissPromotion() {
        uiState = uiState.copy(pendingPromotion = null, selectedSquare = null)
    }

    fun exportPgnHistoryZip(context: Context): File? {
        val username = currentUsername()
        return runCatching {
            val outFile = File(context.cacheDir, "maia_pgn_history.zip")
            ZipOutputStream(FileOutputStream(outFile)).use { zos ->
                val gamesToExport = if (uiState.selectedGameIds.isNotEmpty()) {
                    uiState.recentGames.filter { it.id in uiState.selectedGameIds }
                } else {
                    uiState.recentGames
                }
                if (gamesToExport.isEmpty()) {
                    val pgn = exportLatestPgn()
                    zos.putNextEntry(ZipEntry("latest_game.pgn"))
                    zos.write(pgn.toByteArray(Charsets.UTF_8))
                    zos.closeEntry()
                } else {
                    val bundle = StringBuilder()
                    gamesToExport.forEachIndexed { idx, g ->
                        val moves = g.pgn.split(" ").filter { it.isNotBlank() }
                        val pgnText = buildPgn(
                            moves = moves,
                            white = if (g.title.startsWith("Maia ")) g.title.substringBefore(" vs ") else username,
                            black = if (g.title.startsWith("Maia ")) username else g.title.substringAfter(" vs ", "Maia"),
                            result = g.resultLabel
                        ) + "\n\n"
                        zos.putNextEntry(ZipEntry("game_${idx + 1}_${g.id}.pgn"))
                        zos.write(pgnText.toByteArray(Charsets.UTF_8))
                        zos.closeEntry()
                        bundle.append(pgnText)
                    }
                    zos.putNextEntry(ZipEntry("selected_games.pgn"))
                    zos.write(bundle.toString().toByteArray(Charsets.UTF_8))
                    zos.closeEntry()
                }
            }
            outFile
        }.getOrNull()
    }

    fun exportSelectedOrLatestPgn(): String {
        val username = currentUsername()
        val selectedGames = uiState.recentGames.filter { it.id in uiState.selectedGameIds && it.pgn.isNotBlank() }
        if (selectedGames.isNotEmpty()) {
            return selectedGames.joinToString("\n\n") { game ->
                val moves = game.pgn.split(" ").filter { it.isNotBlank() }
                val white = if (game.title.startsWith("Maia ")) game.title.substringBefore(" vs ") else username
                val black = if (game.title.startsWith("Maia ")) username else game.title.substringAfter(" vs ", "Maia")
                buildPgn(
                    moves = moves,
                    white = white,
                    black = black,
                    result = game.resultLabel
                )
            }
        }
        return exportLatestPgn()
    }

    fun exportLatestPgn(): String {
        val username = currentUsername()
        if (uiState.board.moveHistory.isNotEmpty()) {
            return buildPgn(
                moves = uiState.board.moveHistory,
                white = if (uiState.playerIsWhite) username else "Maia (${uiState.targetElo})",
                black = if (uiState.playerIsWhite) "Maia (${uiState.targetElo})" else username,
                result = uiState.gameResult?.pgnTag ?: "*"
            )
        }

        uiState.selectedGameId?.let { id ->
            uiState.recentGames.find { it.id == id }?.takeIf { it.pgn.isNotBlank() }?.let { game ->
                val moves = game.pgn.split(" ").filter { it.isNotBlank() }
                return buildPgn(
                    moves = moves,
                    white = username,
                    black = "Maia",
                    result = game.resultLabel
                )
            }
        }

        val latest = uiState.recentGames.firstOrNull()
        if (latest != null && latest.pgn.isNotBlank()) {
            val moves = latest.pgn.split(" ").filter { it.isNotBlank() }
            return buildPgn(
                moves = moves,
                white = username,
                black = "Maia",
                result = latest.resultLabel
            )
        }

        return buildPgn(moves = emptyList(), white = username, black = "Maia", result = "*")
    }

    private fun buildPgn(moves: List<String>, white: String, black: String, result: String): String {
        val body = moves.chunked(2).mapIndexed { i, pair ->
            "${i + 1}. ${pair.joinToString(" ")}"
        }.joinToString(" ")
        return "[Event \"Maia Kotlin Game\"]\n[White \"$white\"]\n[Black \"$black\"]\n[Result \"$result\"]\n\n$body $result".trim()
    }

    fun stepViewedPly(delta: Int) {
        val next = (uiState.viewedPly + delta).coerceIn(0, uiState.board.ply)
        uiState = uiState.copy(viewedPly = next, selectedSquare = null)
    }

    fun resignGame() {
        if (!uiState.gameActive || uiState.gameResult != null) return
        gameGeneration++
        val result = if (uiState.playerIsWhite) GameResult.BlackWins else GameResult.WhiteWins
        concludeGame(result, "Resigned")
    }

    fun offerDraw() {
        if (!uiState.gameActive || uiState.gameResult != null) return
        uiState = uiState.copy(statusBanner = "Maia declined draw")
    }

    fun startSpectatorMatch(whiteElo: Int, blackElo: Int) {
        clockJob?.cancel()
        spectatorGeneration++
        val fresh = BoardState.initial()
        uiState = uiState.copy(
            spectatorMode = true,
            spectatorWhiteElo = whiteElo,
            spectatorBlackElo = blackElo,
            spectatorBoard = fresh,
            spectatorResult = null,
            board = fresh,
            viewedPly = 0,
            targetElo = blackElo,
            playerIsWhite = true,
            boardFlipped = false,
            gameActive = false,
            gameResult = null,
            isMaiaThinking = true,
            statusBanner = "Bot battle: Maia $whiteElo vs Maia $blackElo"
        )
        autoLoadExistingModel { startSpectatorLoop() }
    }

    fun stopSpectatorMatch() {
        spectatorGeneration++
        spectatorJob?.cancel()
        uiState = uiState.copy(
            spectatorMode = false,
            spectatorWhiteElo = 0,
            spectatorBlackElo = 0,
            spectatorBoard = BoardState.initial(),
            spectatorResult = null,
            isMaiaThinking = false
        )
    }

    private fun startSpectatorLoop() {
        spectatorJob?.cancel()
        val expectedGen = spectatorGeneration
        spectatorJob = viewModelScope.launch {
            while (expectedGen == spectatorGeneration && uiState.spectatorMode && uiState.spectatorResult == null) {
                advanceSpectatorMove()
                delay(650L)
            }
        }
    }

    fun advanceSpectatorMove() {
        if (!uiState.spectatorMode) return
        val expectedSpectatorGen = spectatorGeneration

        val board = uiState.spectatorBoard
        val status = ChessRules.evaluateStatus(board)
        if (status.isGameOver && status.resultString != null) {
            uiState = uiState.copy(
                spectatorResult = status.resultString,
                isMaiaThinking = false,
                statusBanner = "Bot battle finished: ${status.resultString}"
            )
            return
        }

        val legalMoves = ChessRules.generateLegalMoves(board)
        if (legalMoves.isEmpty()) {
            uiState = uiState.copy(
                spectatorResult = "1/2-1/2",
                isMaiaThinking = false,
                statusBanner = "Bot battle draw"
            )
            return
        }

        val uciMap = legalMoves.associateBy { move -> move.toUci() }
        val selfElo = if (board.isWhiteTurn) uiState.spectatorWhiteElo else uiState.spectatorBlackElo
        val opponentElo = if (board.isWhiteTurn) uiState.spectatorBlackElo else uiState.spectatorWhiteElo

        viewModelScope.launch {
            val prediction = if (maiaEngine.isLoaded) {
                runCatching {
                    maiaEngine.predict(
                        positions = listOf(board.toFen()),
                        selfElo = selfElo,
                        opponentElo = opponentElo
                    )
                }.getOrNull()
            } else {
                null
            }

            if (expectedSpectatorGen != spectatorGeneration || !uiState.spectatorMode) return@launch

            val chosenUci = if (prediction != null) {
                val logits = prediction.moveLogits
                uiState.maiaPersonality.sampleMove(
                    legalMoves = uciMap.keys.toList(),
                    logitForMove = { uci ->
                        val idx = moveIndexForUci(uci, blackToMove = !board.isWhiteTurn)
                        if (idx in logits.indices) logits[idx].toDouble() else Double.NEGATIVE_INFINITY
                    },
                    tieBreakKey = { it },
                    fen = board.toFen()
                )
            } else {
                uciMap.keys.random()
            }

            val chosenMove = uciMap[chosenUci] ?: uciMap.values.random()
            val moved = board.tryApplyMove(chosenMove.from, chosenMove.to, chosenMove.promotion) ?: board
            val newStatus = ChessRules.evaluateStatus(moved)
            val resultStr = if (newStatus.isGameOver && newStatus.resultString != null) newStatus.resultString else null

            uiState = uiState.copy(
                spectatorBoard = moved,
                board = moved,
                viewedPly = moved.ply,
                spectatorResult = resultStr,
                isMaiaThinking = resultStr == null,
                statusBanner = resultStr?.let { "Bot battle: $it" }
                    ?: "Maia ${uiState.spectatorWhiteElo} vs Maia ${uiState.spectatorBlackElo}"
            )
        }
    }

    private fun saveTournamentMeta(
        elo: Int = uiState.tournamentElo,
        completedCount: Int = uiState.tournamentCompletedCount
    ) {
        tournamentPrefs.edit()
            .putInt("tournament_elo", elo)
            .putInt("tournament_completed_count", completedCount)
            .apply()
    }

    fun startTournament(
        mode: String,
        bracket: TournamentBracket,
        humanElo: Int,
        forceReset: Boolean = false
    ) {
        val hasActiveSameTournament = !forceReset &&
            uiState.tournamentMode == mode &&
            uiState.tournamentBracket == bracket &&
            uiState.tournamentPairings.isNotEmpty()

        if (hasActiveSameTournament) {
            return
        }

        val humanName = currentUsername()
        val now = System.currentTimeMillis()
        val startTime = if (mode == "rated") now else null
        var pairings = TournamentController.createRoundRobin(
            humanName = humanName,
            humanElo = uiState.tournamentElo.takeIf { it > 0 } ?: humanElo,
            bracket = bracket,
            maiaElos = bracket.maiaElos
        )

        var hikaruSpawned = false
        if (TournamentController.shouldSpawnHikaru(uiState.tournamentCompletedCount + 1, cadence = 3)) {
            pairings = TournamentController.injectHikaruPairing(
                pairings = pairings,
                humanName = humanName,
                humanElo = uiState.tournamentElo
            )
            hikaruSpawned = true
        }

        uiState = uiState.copy(
            tournamentMode = mode,
            tournamentStartTime = startTime,
            tournamentTakebacksUsed = 0,
            tournamentBracket = bracket,
            tournamentPairings = pairings,
            tournamentResults = emptyMap(),
            tournamentHikaruSpawned = hikaruSpawned,
            tournamentPaused = false,
            tournamentPausedAt = null
        )
    }

    fun redrawTournament(forfeit: Boolean = false) {
        val currentBracket = uiState.tournamentBracket ?: return
        val currentMode = uiState.tournamentMode ?: return
        var updatedElo = uiState.tournamentElo

        if (!forfeit) {
            val unplayed = uiState.tournamentPairings.filter { it.result == null }
            if (unplayed.isNotEmpty()) {
                return
            }
        }

        if (forfeit && currentMode == "rated") {
            val unplayedHumanGames = uiState.tournamentPairings.filter {
                it.result == null && (it.white.isHuman || it.black.isHuman)
            }
            updatedElo = (updatedElo - unplayedHumanGames.size * 25).coerceAtLeast(100)
        }

        val humanName = currentUsername()
        val nextCompleted = uiState.tournamentCompletedCount + 1
        saveTournamentMeta(elo = updatedElo, completedCount = nextCompleted)

        var pairings = TournamentController.createRoundRobin(
            humanName = humanName,
            humanElo = updatedElo,
            bracket = currentBracket,
            maiaElos = currentBracket.maiaElos,
            shuffleSeats = true
        )

        var hikaruSpawned = false
        if (TournamentController.shouldSpawnHikaru(nextCompleted + 1, cadence = 3)) {
            pairings = TournamentController.injectHikaruPairing(
                pairings = pairings,
                humanName = humanName,
                humanElo = updatedElo
            )
            hikaruSpawned = true
        }

        uiState = uiState.copy(
            tournamentMode = currentMode,
            tournamentElo = updatedElo,
            tournamentStartTime = if (currentMode == "rated") System.currentTimeMillis() else null,
            tournamentTakebacksUsed = 0,
            tournamentBracket = currentBracket,
            tournamentPairings = pairings,
            tournamentResults = emptyMap(),
            tournamentHikaruSpawned = hikaruSpawned,
            tournamentCompletedCount = nextCompleted,
            tournamentPaused = false,
            tournamentPausedAt = null
        )
    }

    fun forfeitTournament() {
        redrawTournament(forfeit = true)
    }

    fun setTournamentResult(pairingId: String, result: String) {
        val pairing = uiState.tournamentPairings.find { it.id == pairingId } ?: return
        val wasAlreadyScored = pairing.result != null

        val updatedPairings = uiState.tournamentPairings.map { p ->
            if (p.id == pairingId) p.copy(result = result) else p
        }

        var newElo = uiState.tournamentElo
        val isHumanMatch = pairing.white.isHuman || pairing.black.isHuman
        if (!wasAlreadyScored && uiState.tournamentMode == "rated" && isHumanMatch) {
            val humanIsWhite = pairing.white.isHuman
            val opponentElo = if (humanIsWhite) pairing.black.elo else pairing.white.elo
            val score = when (result) {
                "1-0" -> if (humanIsWhite) 1.0 else 0.0
                "0-1" -> if (!humanIsWhite) 1.0 else 0.0
                "1/2-1/2" -> 0.5
                else -> 0.0
            }
            val expected = 1.0 / (1.0 + 10.0.pow((opponentElo - newElo) / 400.0))
            val delta = ((score - expected) * 32).roundToInt()
            newElo = (newElo + delta).coerceIn(100, 3000)
            saveTournamentMeta(elo = newElo)
        }

        val allComplete = updatedPairings.isNotEmpty() && updatedPairings.all { it.result != null }
        if (uiState.tournamentMode == "unrated" && allComplete) {
            val bracket = uiState.tournamentBracket ?: TournamentBracket.ClubCircuit
            val totalScore = updatedPairings.sumOf { p: TournamentPairing ->
                when (p.result) {
                    "1-0" -> if (p.white.isHuman) 1.0 else 0.0
                    "0-1" -> if (p.black.isHuman) 1.0 else 0.0
                    "1/2-1/2" -> 0.5
                    else -> 0.0
                }
            }
            val humanGamesCount = updatedPairings.count { p -> p.white.isHuman || p.black.isHuman }
            val record = UnratedTournamentRecord(
                id = "unrated_${System.currentTimeMillis()}",
                bracketTitle = bracket.title,
                completedAt = System.currentTimeMillis(),
                score = totalScore,
                gamesPlayed = humanGamesCount
            )
            val nextCompleted = uiState.tournamentCompletedCount + 1
            saveTournamentMeta(elo = newElo, completedCount = nextCompleted)
            val restartedPairings = TournamentController.createRoundRobin(
                humanName = currentUsername(),
                humanElo = newElo,
                bracket = bracket,
                maiaElos = bracket.maiaElos,
                shuffleSeats = false
            )
            uiState = uiState.copy(
                unratedTournaments = listOf(record) + uiState.unratedTournaments,
                tournamentMode = "unrated",
                tournamentPairings = restartedPairings,
                tournamentResults = emptyMap(),
                tournamentBracket = bracket,
                tournamentStartTime = null,
                tournamentTakebacksUsed = 0,
                tournamentHikaruSpawned = false,
                tournamentCompletedCount = nextCompleted,
                tournamentPaused = false,
                tournamentPausedAt = null
            )
            return
        }

        uiState = uiState.copy(
            tournamentPairings = updatedPairings,
            tournamentResults = uiState.tournamentResults + (pairingId to result),
            tournamentElo = newElo
        )
    }

    fun pauseTournament() {
        if (uiState.tournamentMode == null || uiState.tournamentPaused) return
        uiState = uiState.copy(
            tournamentPaused = true,
            tournamentPausedAt = System.currentTimeMillis()
        )
    }

    fun resumeTournament() {
        if (!uiState.tournamentPaused) return
        val pauseDuration = System.currentTimeMillis() - (uiState.tournamentPausedAt ?: 0L)
        val newStartTime = (uiState.tournamentStartTime ?: 0L) + pauseDuration
        uiState = uiState.copy(
            tournamentPaused = false,
            tournamentPausedAt = null,
            tournamentStartTime = newStartTime
        )
    }

    fun isTournamentExpired(): Boolean {
        if (uiState.tournamentMode != "rated") return false
        return TournamentController.remainingMillis(uiState.tournamentStartTime) <= 0L
    }

    fun tournamentDaysRemaining(): Int {
        if (uiState.tournamentMode != "rated") return 0
        val remaining = TournamentController.remainingMillis(uiState.tournamentStartTime)
        return (remaining / (24L * 60L * 60L * 1000L)).toInt()
    }

    fun isBracketUnlocked(bracket: TournamentBracket): Boolean {
        return bracket.isUnlocked(uiState.tournamentElo)
    }

    fun tournamentTakebacksRemaining(): Int {
        if (uiState.tournamentMode == "unrated") return Int.MAX_VALUE
        return 0
    }

    private fun concludeGame(result: GameResult, reason: String) {
        gameGeneration++
        clockJob?.cancel()
        val previousRating = uiState.playerRating
        val username = currentUsername()
        val scoreForPlayer = when (result) {
            GameResult.WhiteWins -> if (uiState.playerIsWhite) 1.0 else 0.0
            GameResult.BlackWins -> if (!uiState.playerIsWhite) 1.0 else 0.0
            GameResult.Draw -> 0.5
        }

        val pool = poolFor(uiState.timePreset)
        val isRatedGame = (uiState.rated || uiState.ladderEnabled) && pool != RatingPool.Unlimited
        val modeKey = currentModeKey(isRatedGame)
        var nextBullet = uiState.bulletRating
        var nextBlitz = uiState.blitzRating
        var nextRapid = uiState.rapidRating
        var nextBulletHist = uiState.bulletHistory
        var nextBlitzHist = uiState.blitzHistory
        var nextRapidHist = uiState.rapidHistory
        var nextRating = uiState.playerRating
        var nextHistory = uiState.ratingHistory

        if (isRatedGame) {
            val (updated, hist) = Glicko2.recordGame(
                context = getApplication<Application>(),
                opponentRating = uiState.opponentTrueElo.toDouble(),
                score = scoreForPlayer,
                pool = pool,
                takebacksUsed = uiState.takebacksUsed
            )
            nextRating = updated.rating.toFloat()
            nextHistory = hist
            when (pool) {
                RatingPool.Bullet -> {
                    nextBullet = nextRating
                    nextBulletHist = hist
                }
                RatingPool.Blitz -> {
                    nextBlitz = nextRating
                    nextBlitzHist = hist
                }
                RatingPool.Rapid -> {
                    nextRapid = nextRating
                    nextRapidHist = hist
                }
                RatingPool.Unlimited -> Unit
            }
        }

        val title = if (uiState.playerIsWhite) {
            "$username vs Maia (${uiState.targetElo})"
        } else {
            "Maia (${uiState.targetElo}) vs $username"
        }

        val summary = CompletedGameSummary(
            id = "game_${System.currentTimeMillis()}",
            title = title,
            resultLabel = result.pgnTag,
            dateLabel = if (uiState.takebacksUsed > 0) "$reason - ${uiState.takebacksUsed} tb" else reason,
            fen = uiState.board.toFen(),
            pgn = uiState.board.moveHistory.joinToString(" "),
            pool = pool
        )

        repository.archiveCompleted(
            board = uiState.board,
            playerIsWhite = uiState.playerIsWhite,
            elo = uiState.targetElo,
            result = result,
            modeKey = modeKey
        )

        uiState = uiState.copy(
            gameActive = false,
            gameResult = result,
            isMaiaThinking = false,
            statusBanner = "${result.pgnTag} - $reason",
            ratedSavedGame = if (modeKey == "rated") null else uiState.ratedSavedGame,
            unratedSavedGame = if (modeKey == "unrated") null else uiState.unratedSavedGame,
            playerRating = nextRating,
            bulletRating = nextBullet,
            blitzRating = nextBlitz,
            rapidRating = nextRapid,
            bulletHistory = nextBulletHist,
            blitzHistory = nextBlitzHist,
            rapidHistory = nextRapidHist,
            recentGames = listOf(summary) + uiState.recentGames,
            ratingHistory = nextHistory,
            previousPlayerRating = previousRating
        )
    }

    private fun persistActiveGame() {
        val isRated = uiState.rated || uiState.ladderEnabled
        val modeKey = currentModeKey(isRated)
        runCatching {
            repository.saveActive(
                board = uiState.board,
                playerIsWhite = uiState.playerIsWhite,
                elo = uiState.targetElo,
                modeKey = modeKey,
                whiteTimeMillis = uiState.whiteTimeMillis,
                blackTimeMillis = uiState.blackTimeMillis
            )
            val snapshot = repository.loadActive(modeKey)
            uiState = if (isRated) {
                uiState.copy(ratedSavedGame = snapshot)
            } else {
                uiState.copy(unratedSavedGame = snapshot)
            }
        }
    }

    private fun applyClockIncrement(wasWhiteMove: Boolean): Pair<Long, Long> {
        val inc = uiState.timePreset.incrementMillis
        if (uiState.timePreset.initialMillis <= 0L || inc <= 0L) {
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
                if (!s.gameActive || s.gameResult != null || s.timePreset.initialMillis <= 0L) continue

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
        val nextSelected = uiState.selectedGameIds - id
        uiState = uiState.copy(
            recentGames = next,
            selectedGameIds = nextSelected,
            selectedGameId = if (uiState.selectedGameId == id) next.lastOrNull { it.id in nextSelected }?.id else uiState.selectedGameId
        )
        repository.delete(id)
    }

    fun selectGameForExport(gameId: String?) {
        if (gameId == null) {
            uiState = uiState.copy(selectedGameId = null, selectedGameIds = emptySet())
            return
        }
        toggleGameSelectionForExport(gameId)
    }

    fun toggleGameSelectionForExport(gameId: String) {
        val next = if (gameId in uiState.selectedGameIds) {
            uiState.selectedGameIds - gameId
        } else {
            uiState.selectedGameIds + gameId
        }
        uiState = uiState.copy(
            selectedGameIds = next,
            selectedGameId = uiState.recentGames.lastOrNull { it.id in next }?.id
        )
    }

    fun setSoundEnabled(enabled: Boolean) {
        uiState = uiState.copy(soundEnabled = enabled)
    }

    fun setShowCoordinates(show: Boolean) {
        uiState = uiState.copy(showCoordinates = show)
    }

    fun setShowLegalHints(show: Boolean) {
        uiState = uiState.copy(showLegalHints = show)
    }

    fun resetProgress() {
        Glicko2.reset(getApplication<Application>())
        val freshHistory = listOf(RatingPoint(rating = 1500.0, rd = 350.0, timestampMs = 0L))
        uiState = uiState.copy(
            playerRating = 1500f,
            ratingDeviation = 350f,
            bulletRating = 1500f,
            blitzRating = 1500f,
            rapidRating = 1500f,
            bulletHistory = freshHistory,
            blitzHistory = freshHistory,
            rapidHistory = freshHistory,
            recentGames = emptyList(),
            ratingHistory = freshHistory,
            selectedGameId = null,
            selectedGameIds = emptySet()
        )
    }

    override fun onCleared() {
        super.onCleared()
        gameGeneration++
        spectatorGeneration++
        clockJob?.cancel()
        spectatorJob?.cancel()
        runBlocking { maiaEngine.close() }
    }

    companion object {
        fun factory(context: Context): ViewModelProvider.Factory {
            val app = context.applicationContext as Application
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return AppViewModel(app) as T
                }
            }
        }
    }
}