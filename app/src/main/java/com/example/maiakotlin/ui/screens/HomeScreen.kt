package com.example.maiakotlin.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.maiakotlin.AppUiState
import com.example.maiakotlin.TournamentBracket
import com.example.maiakotlin.TournamentController
import com.example.maiakotlin.TournamentPairing
import com.example.maiakotlin.chess.*
import com.example.maiakotlin.ui.theme.*
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class PlayMode(val label: String) {
    Rated("Rated"),
    Unrated("Unrated"),
    Tournament("Tournament")
}

@Composable
@OptIn(ExperimentalSharedTransitionApi::class)
fun HomeScreen(
    state: AppUiState,
    onSideChanged: (PlayerSide) -> Unit,
    onEloChanged: (Int) -> Unit,
    onTimePresetChanged: (TimePreset) -> Unit,
    onLadderToggled: (Boolean) -> Unit,
    onStartGame: () -> Unit,
    onResumeMode: (rated: Boolean) -> Unit = { _ -> onStartGame() },
    onWatchBotMatch: (whiteElo: Int, blackElo: Int) -> Unit = { _, _ -> },
    onOpenAnalysis: () -> Unit = {},
    onImportFen: (String) -> String? = { null },
    tournamentMode: Boolean = false,
    onPlayModeChanged: (PlayMode) -> Unit = { mode ->
        onLadderToggled(mode == PlayMode.Rated)
    },
    tournamentBracket: TournamentBracket = TournamentBracket.ClubCircuit,
    onTournamentBracketChanged: (TournamentBracket) -> Unit = {},
    tournamentPairings: List<TournamentPairing> = emptyList(),
    onSetTournamentResult: (pairingId: String, result: String) -> Unit = { _, _ -> },
    onPlayTournamentPairing: (TournamentPairing) -> Unit = {},
    onResetTournament: () -> Unit = {},
    onGameSelectedForExport: (String?) -> Unit = {},
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    LaunchedEffect(Unit) {
        BoardThemePrefs.init(context)
        withContext(Dispatchers.IO) {
            BoardThemePrefs.loadAllCustomPieceBitmaps(context, sizePx = 128)
        }
    }
    val boardTheme = BoardThemePrefs.currentTheme
    val pieceRevision = BoardThemePrefs.pieceRevision

    var localModeOverride by remember { mutableStateOf<PlayMode?>(null) }
    LaunchedEffect(tournamentMode, state.ladderEnabled) {
        localModeOverride = null
    }

    val activeMode = localModeOverride ?: when {
        tournamentMode -> PlayMode.Tournament
        state.ladderEnabled -> PlayMode.Rated
        else -> PlayMode.Unrated
    }
    val isTournament = activeMode == PlayMode.Tournament

    var tournamentRated by remember { mutableStateOf(true) }
    var showFenImporter by remember { mutableStateOf(false) }
    var fenText by remember { mutableStateOf("") }
    var fenError by remember { mutableStateOf<String?>(null) }

    var localBracket by remember(tournamentBracket) { mutableStateOf(tournamentBracket) }
    var localPairings by remember(localBracket, tournamentPairings) {
        mutableStateOf(
            if (tournamentPairings.isNotEmpty()) tournamentPairings
            else TournamentController.createRoundRobin(
                humanName = "You",
                humanElo = state.playerRating.roundToInt(),
                bracket = localBracket
            )
        )
    }

    val quickPresets = listOf(
        TimePreset.Bullet1_0,
        TimePreset.Blitz3_2,
        TimePreset.Blitz5_0,
        TimePreset.Rapid10_0,
        TimePreset.Classical15_10,
        TimePreset.Unlimited
    )

    var previewedGameId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(previewedGameId) {
        onGameSelectedForExport(previewedGameId)
    }
    val previewedGame = state.recentGames.find { it.id == previewedGameId }
    val modeSavedGame = when (activeMode) {
        PlayMode.Rated -> state.ratedSavedGame
        PlayMode.Unrated -> state.unratedSavedGame
        PlayMode.Tournament -> null
    }
    val miniBoardState = remember(previewedGame?.fen, state.setupFen, modeSavedGame?.fen) {
        if (previewedGame != null) {
            runCatching { BoardState.fromFen(previewedGame.fen) }.getOrElse { BoardState.initial() }
        } else if (state.setupFen != null) {
            runCatching { BoardState.fromFen(state.setupFen) }.getOrElse { BoardState.initial() }
        } else if (modeSavedGame != null) {
            runCatching { BoardState.parseFen(modeSavedGame.fen) }.getOrElse { BoardState.initial() }
        } else {
            BoardState.initial()
        }
    }

    val glassBrush = Brush.verticalGradient(
        colors = listOf(
            Color.White.copy(alpha = 0.08f),
            Color.White.copy(alpha = 0.03f)
        )
    )
    val glassBorderBrush = Brush.verticalGradient(
        colors = listOf(
            Color.White.copy(alpha = 0.20f),
            Color.White.copy(alpha = 0.04f)
        )
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(top = 24.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Play chess",
                    fontSize = 34.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary,
                    letterSpacing = (-1).sp
                )
                Text(
                    text = when (activeMode) {
                        PlayMode.Rated -> "Glicko-2 • ${state.playerRating.roundToInt()}"
                        PlayMode.Unrated -> "Custom • ${state.targetElo}"
                        PlayMode.Tournament -> "${localBracket.title} • ${if (tournamentRated) "Rated" else "Unrated"}"
                    },
                    fontSize = 13.sp,
                    color = TextMuted
                )
            }

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(PillSurface)
                    .border(1.dp, PillBorder, RoundedCornerShape(20.dp))
                    .padding(3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PlayMode.entries.forEach { mode ->
                    val selected = mode == activeMode
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(18.dp))
                            .background(if (selected) ActiveAmberBg else Color.Transparent)
                            .clickable {
                                localModeOverride = mode
                                when (mode) {
                                    PlayMode.Rated -> onLadderToggled(true)
                                    PlayMode.Unrated -> onLadderToggled(false)
                                    PlayMode.Tournament -> {
                                        onLadderToggled(false)
                                        onSideChanged(PlayerSide.Random)
                                        onTimePresetChanged(TimePreset.Unlimited)
                                    }
                                }
                                onPlayModeChanged(mode)
                            }
                            .padding(horizontal = 11.dp, vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = mode.label,
                            fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) ActiveAmber else TextMuted
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = activeMode == PlayMode.Unrated,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(glassBrush)
                    .border(1.dp, glassBorderBrush, RoundedCornerShape(18.dp))
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Opponent rating", fontSize = 13.sp, color = TextMuted)
                    Text(
                        "${state.targetElo}",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = ActiveAmber
                    )
                }
                Slider(
                    value = state.targetElo.toFloat(),
                    onValueChange = { onEloChanged(it.roundToInt()) },
                    valueRange = 600f..2600f,
                    steps = 19,
                    colors = SliderDefaults.colors(
                        thumbColor = ActiveAmber,
                        activeTrackColor = ActiveAmber,
                        inactiveTrackColor = PillSurface
                    )
                )
            }
        }

        AnimatedContent(
            targetState = isTournament,
            label = "tournament-mode-selector"
        ) { inTournament ->
            if (!inTournament) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PlayerSide.entries.forEach { side ->
                        val selected = state.sideChoice == side
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (selected) ActiveAmberBg else PillSurface)
                                .border(
                                    width = 1.dp,
                                    color = if (selected) ActiveAmber else Color.Transparent,
                                    shape = RoundedCornerShape(16.dp)
                                )
                                .clickable { onSideChanged(side) },
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(
                                            when (side) {
                                                PlayerSide.White -> Color(0xFFF3EFEA)
                                                PlayerSide.Black -> Color(0xFF151310)
                                                PlayerSide.Random -> ActiveAmber
                                            }
                                        )
                                        .border(1.dp, TextMuted.copy(alpha = 0.4f), CircleShape)
                                )
                                Text(
                                    text = side.name,
                                    fontSize = 13.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (selected) ActiveAmber else TextPrimary
                                )
                            }
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    listOf(true to "Rated", false to "Unrated").forEach { (ratedOpt, label) ->
                        val selected = tournamentRated == ratedOpt
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (selected) ActiveAmberBg else PillSurface)
                                .border(
                                    width = 1.dp,
                                    color = if (selected) ActiveAmber else PillBorder,
                                    shape = RoundedCornerShape(16.dp)
                                )
                                .clickable {
                                    tournamentRated = ratedOpt
                                    onLadderToggled(ratedOpt)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (selected) ActiveAmber else TextPrimary
                            )
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize(
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    )
                ),
            horizontalArrangement = Arrangement.spacedBy(if (isTournament) 0.dp else 14.dp),
            verticalAlignment = Alignment.Top
        ) {
            AnimatedVisibility(
                visible = !isTournament,
                enter = expandVertically(tween(240)) + fadeIn(tween(180)),
                exit = shrinkVertically(tween(240)) + fadeOut(tween(160))
            ) {
                Column(
                    modifier = Modifier.width(104.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "TIME",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextMuted,
                        letterSpacing = 1.5.sp,
                        modifier = Modifier.padding(start = 4.dp)
                    )
                    quickPresets.forEach { preset ->
                        val selected = state.timePreset == preset
                        val label = if (preset == TimePreset.Unlimited) "∞" else preset.label.replace(" ", "")
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(
                                    brush = if (selected) {
                                        Brush.verticalGradient(
                                            listOf(ActiveAmber.copy(alpha = 0.25f), ActiveAmberBg)
                                        )
                                    } else {
                                        glassBrush
                                    }
                                )
                                .border(
                                    width = 1.dp,
                                    brush = if (selected) {
                                        Brush.verticalGradient(listOf(ActiveAmber, ActiveAmber.copy(alpha = 0.5f)))
                                    } else {
                                        glassBorderBrush
                                    },
                                    shape = RoundedCornerShape(16.dp)
                                )
                                .clickable { onTimePresetChanged(preset) }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                fontSize = 14.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) ActiveAmber else TextPrimary
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = when {
                            previewedGame != null -> "GAME PREVIEW"
                            state.setupFen != null -> "CUSTOM POSITION"
                            isTournament -> "TOURNAMENT BOARD"
                            modeSavedGame != null -> "RESUME ${activeMode.label.uppercase()}"
                            else -> "NEW GAME"
                        },
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (previewedGame != null || modeSavedGame != null) ActiveAmber else TextMuted,
                        letterSpacing = 1.5.sp
                    )
                    if (previewedGame != null) {
                        Text(
                            text = "Reset",
                            fontSize = 11.sp,
                            color = ActiveAmber,
                            modifier = Modifier.clickable { previewedGameId = null }
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .animateContentSize(
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessMediumLow
                            )
                        )
                        .then(
                            with(sharedTransitionScope) {
                                Modifier.sharedElement(
                                    rememberSharedContentState(key = "main-chess-board"),
                                    animatedVisibilityScope,
                                    boundsTransform = { _, _ ->
                                        tween(durationMillis = 360, easing = FastOutSlowInEasing)
                                    }
                                )
                            }
                        )
                        .clip(RoundedCornerShape(16.dp))
                        .border(
                            width = 1.5.dp,
                            color = if (previewedGame != null || modeSavedGame != null) {
                                ActiveAmber.copy(alpha = 0.7f)
                            } else {
                                PillBorder
                            },
                            shape = RoundedCornerShape(16.dp)
                        )
                        .clickable {
                            if (activeMode == PlayMode.Rated || activeMode == PlayMode.Unrated) {
                                onResumeMode(activeMode == PlayMode.Rated)
                            } else {
                                onStartGame()
                            }
                        }
                ) {
                    MiniBoardPreview(
                        board = miniBoardState,
                        flipped = !isTournament && state.sideChoice == PlayerSide.Black,
                        lightSquare = boardTheme.lightTileColor,
                        darkSquare = boardTheme.darkTileColor,
                        pieceSetName = boardTheme.pieceSetName,
                        pieceRevision = pieceRevision
                    )
                }

                if (previewedGame != null) {
                    Text(
                        text = "${previewedGame.title} • ${previewedGame.resultLabel}",
                        fontSize = 12.sp,
                        color = TextMuted
                    )
                } else if (modeSavedGame != null) {
                    Text(
                        text = "Saved (${modeSavedGame.elo}) • Tap board to resume",
                        fontSize = 12.sp,
                        color = ActiveAmber
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    HomeToolButton(
                        label = "Analysis",
                        icon = { Icon(Icons.Rounded.Analytics, contentDescription = null) },
                        onClick = onOpenAnalysis,
                        modifier = Modifier.weight(1f)
                    )
                    HomeToolButton(
                        label = "FEN",
                        icon = { Icon(Icons.Rounded.ContentPaste, contentDescription = null) },
                        onClick = {
                            fenText = state.setupFen.orEmpty()
                            fenError = null
                            showFenImporter = true
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        if (isTournament) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(glassBrush)
                    .border(1.dp, glassBorderBrush, RoundedCornerShape(20.dp))
                    .padding(14.dp)
            ) {
                TournamentScheduleSection(
                    bracket = localBracket,
                    pairings = localPairings,
                    onSelectBracket = { chosen ->
                        localBracket = chosen
                        localPairings = TournamentController.createRoundRobin(
                            humanName = "You",
                            humanElo = state.playerRating.roundToInt(),
                            bracket = chosen
                        )
                        onTournamentBracketChanged(chosen)
                    },
                    onSimulateAi = {
                        localPairings = TournamentController.simulateAiMatches(
                            pairings = localPairings,
                            overwriteExisting = true
                        )
                    },
                    onReset = {
                        localPairings = TournamentController.createRoundRobin(
                            humanName = "You",
                            humanElo = state.playerRating.roundToInt(),
                            bracket = localBracket,
                            shuffleSeats = true
                        )
                        onResetTournament()
                    },
                    onSetResult = { pairingId, res ->
                        localPairings = localPairings.map { p ->
                            if (p.id == pairingId) p.copy(result = res) else p
                        }
                        onSetTournamentResult(pairingId, res)
                    },
                    onPlayPairing = { pairing ->
                        val opp = if (pairing.white.isHuman) pairing.black else pairing.white
                        onSideChanged(if (pairing.white.isHuman) PlayerSide.White else PlayerSide.Black)
                        onEloChanged(opp.elo)
                        onPlayTournamentPairing(pairing)
                        onStartGame()
                    },
                    onWatchBotPairing = { pairing ->
                        onWatchBotMatch(pairing.white.elo, pairing.black.elo)
                    },
                    glassBrush = glassBrush,
                    glassBorderBrush = glassBorderBrush
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "GAME HISTORY",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TextMuted,
                    letterSpacing = 1.6.sp
                )

                if (state.recentGames.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(glassBrush)
                            .border(1.dp, glassBorderBrush, RoundedCornerShape(16.dp))
                            .padding(16.dp)
                    ) {
                        Text(
                            text = "No games played yet. Tap the board to start.",
                            fontSize = 13.sp,
                            color = TextMuted
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        state.recentGames.take(6).forEach { game ->
                            val isPreviewing = game.id == previewedGameId
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(if (isPreviewing) ActiveAmberBg else PillSurface)
                                    .border(
                                        width = 1.dp,
                                        color = if (isPreviewing) ActiveAmber else Color.Transparent,
                                        shape = RoundedCornerShape(16.dp)
                                    )
                                    .clickable {
                                        previewedGameId = if (isPreviewing) null else game.id
                                    }
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = game.title,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = if (isPreviewing) ActiveAmber else TextPrimary
                                    )
                                    Text(
                                        text = game.dateLabel,
                                        fontSize = 11.sp,
                                        color = TextMuted
                                    )
                                }
                                Text(
                                    text = game.resultLabel,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isPreviewing) ActiveAmber else TextMuted
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showFenImporter) {
        AlertDialog(
            onDismissRequest = { showFenImporter = false },
            title = { Text("Set up a position", color = TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Paste a FEN position to use next game.", color = TextMuted)
                        TextButton(onClick = {
                            clipboardManager.getText()?.text?.let {
                                fenText = it
                                fenError = null
                            }
                        }) {
                            Text("Paste", color = ActiveAmber)
                        }
                    }
                    OutlinedTextField(
                        value = fenText,
                        onValueChange = {
                            fenText = it
                            fenError = null
                        },
                        placeholder = { Text("Paste FEN") },
                        minLines = 2,
                        maxLines = 4,
                        singleLine = false,
                        isError = fenError != null,
                        supportingText = { fenError?.let { Text(it) } },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            focusedBorderColor = ActiveAmber,
                            cursorColor = ActiveAmber
                        )
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val error = onImportFen(fenText)
                    if (error == null) {
                        showFenImporter = false
                    } else {
                        fenError = error
                    }
                }) {
                    Text("Use position", color = ActiveAmber)
                }
            },
            dismissButton = {
                TextButton(onClick = { showFenImporter = false }) {
                    Text("Cancel", color = TextMuted)
                }
            },
            containerColor = ObsidianBg
        )
    }
}

@Composable
private fun HomeToolButton(
    label: String,
    icon: @Composable () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .height(42.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(PillSurface)
            .border(1.dp, PillBorder, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        CompositionLocalProvider(LocalContentColor provides ActiveAmber) {
            icon()
        }
        Spacer(Modifier.width(5.dp))
        Text(label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
    }
}

@Composable
private fun TournamentScheduleSection(
    bracket: TournamentBracket,
    pairings: List<TournamentPairing>,
    onSelectBracket: (TournamentBracket) -> Unit,
    onSimulateAi: () -> Unit,
    onReset: () -> Unit,
    onSetResult: (String, String) -> Unit,
    onPlayPairing: (TournamentPairing) -> Unit,
    onWatchBotPairing: (TournamentPairing) -> Unit,
    glassBrush: Brush,
    glassBorderBrush: Brush
) {
    val standings = remember(pairings) {
        TournamentController.computeStandings(pairings)
    }
    val rounds = remember(pairings) {
        pairings.groupBy { it.round }.toSortedMap()
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "TOURNAMENT SCHEDULE",
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = TextMuted,
                letterSpacing = 1.6.sp
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(ActiveAmberBg)
                        .clickable { onSimulateAi() }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "Simulate AI matches",
                        tint = ActiveAmber,
                        modifier = Modifier.size(15.dp)
                    )
                    Text("Sim AI", fontSize = 12.sp, color = ActiveAmber, fontWeight = FontWeight.SemiBold)
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onReset() }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "New draw",
                        tint = ActiveAmber,
                        modifier = Modifier.size(15.dp)
                    )
                    Text("Redraw", fontSize = 12.sp, color = ActiveAmber, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TournamentBracket.entries.forEach { b ->
                val selected = b == bracket
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (selected) ActiveAmberBg else PillSurface)
                        .border(
                            1.dp,
                            if (selected) ActiveAmber else PillBorder,
                            RoundedCornerShape(14.dp)
                        )
                        .clickable { onSelectBracket(b) }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = b.title,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (selected) ActiveAmber else TextPrimary
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(glassBrush)
                .border(1.dp, glassBorderBrush, RoundedCornerShape(16.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            standings.forEachIndexed { idx, s ->
                val ptsLabel = if (s.points % 1.0 == 0.0) s.points.roundToInt().toString() else s.points.toString()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${idx + 1}. ${s.player.name}",
                        fontSize = 13.sp,
                        fontWeight = if (s.player.isHuman) FontWeight.Bold else FontWeight.Medium,
                        color = if (s.player.isHuman) ActiveAmber else TextPrimary
                    )
                    Text(
                        text = "$ptsLabel pts (${s.played})",
                        fontSize = 12.sp,
                        color = TextMuted
                    )
                }
            }
        }

        rounds.forEach { (roundNum, roundPairings) ->
            Text(
                text = "ROUND $roundNum",
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = ActiveAmber,
                letterSpacing = 1.4.sp
            )
            roundPairings.forEach { pairing ->
                val isHumanMatch = pairing.white.isHuman || pairing.black.isHuman
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(PillSurface)
                        .border(1.dp, PillBorder, RoundedCornerShape(14.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${pairing.white.name} vs ${pairing.black.name}",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = TextPrimary
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(ActiveAmberBg)
                                .clickable {
                                    if (isHumanMatch) onPlayPairing(pairing) else onWatchBotPairing(pairing)
                                }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = if (isHumanMatch) "Play pairing" else "Watch bot battle",
                                    tint = ActiveAmber,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = if (isHumanMatch) "Play" else "Watch AI",
                                    fontSize = 11.sp,
                                    color = ActiveAmber,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("1-0", "1/2-1/2", "0-1").forEach { res ->
                            val selected = pairing.result == res
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) ActiveAmberBg else ObsidianBg)
                                    .border(
                                        1.dp,
                                        if (selected) ActiveAmber else PillBorder,
                                        RoundedCornerShape(10.dp)
                                    )
                                    .clickable { onSetResult(pairing.id, res) }
                                    .padding(vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (res == "1/2-1/2") "½-½" else res,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (selected) ActiveAmber else TextMuted
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniBoardPreview(
    board: BoardState,
    flipped: Boolean,
    lightSquare: Color,
    darkSquare: Color,
    pieceSetName: String,
    pieceRevision: Int
) {
    val context = LocalContext.current
    val customBitmaps = remember(pieceSetName, pieceRevision) {
        BoardThemePrefs.loadAllCustomPieceBitmaps(context, sizePx = 128)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        for (row in 0..7) {
            val rank = if (flipped) row else 7 - row
            Row(modifier = Modifier.weight(1f)) {
                for (col in 0..7) {
                    val file = if (flipped) 7 - col else col
                    val sq = Square(file, rank)
                    val isLight = (file + rank) % 2 == 1
                    val piece = board.pieceAt(sq)

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .background(if (isLight) lightSquare else darkSquare),
                        contentAlignment = Alignment.Center
                    ) {
                        if (piece != null) {
                            val customBitmap = customBitmaps[piece]
                            if (customBitmap != null) {
                                Image(
                                    bitmap = customBitmap,
                                    contentDescription = "${if (piece.isWhite) "White" else "Black"} ${piece.role.name}",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(1.dp)
                                )
                            } else {
                                Text(
                                    text = miniPieceUnicode(piece),
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (piece.isWhite) Color(0xFFFFFDF9) else Color(0xFF14110E)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun miniPieceUnicode(piece: ChessPiece): String = when (piece.role) {
    PieceRole.King -> if (piece.isWhite) "♔" else "♚"
    PieceRole.Queen -> if (piece.isWhite) "♕" else "♛"
    PieceRole.Rook -> if (piece.isWhite) "♖" else "♜"
    PieceRole.Bishop -> if (piece.isWhite) "♗" else "♝"
    PieceRole.Knight -> if (piece.isWhite) "♘" else "♞"
    PieceRole.Pawn -> if (piece.isWhite) "♙" else "♟"
}
