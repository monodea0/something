package com.example.maiakotlin.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.maiakotlin.AppViewModel
import com.example.maiakotlin.TournamentBracket
import com.example.maiakotlin.TournamentController
import com.example.maiakotlin.TournamentPairing
import com.example.maiakotlin.chess.BoardState
import com.example.maiakotlin.chess.ChessPiece
import com.example.maiakotlin.chess.PieceRole
import com.example.maiakotlin.chess.Square
import com.example.maiakotlin.ui.theme.*
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private val LightSquare = Color(0xFFEBEBD0)
private val DarkSquare = Color(0xFF7C9869)
private val WhitePieceText = Color(0xFFF3EFEA)
private val BlackPieceText = Color(0xFF0E0D0B)

@Composable
fun TournamentScreen(
    humanElo: Int,
    onBack: () -> Unit,
    vm: AppViewModel? = null
) {
    var selectedBracket by remember { mutableStateOf(TournamentBracket.ClubCircuit) }
    var showModeDialog by remember { mutableStateOf(vm == null || vm.uiState.tournamentMode == null) }
    var showForfeitDialog by remember { mutableStateOf(false) }
    var autoLiveSim by remember { mutableStateOf(false) }

    var pairings by remember(humanElo, selectedBracket) {
        mutableStateOf(
            TournamentController.createRoundRobin(
                humanName = "You",
                humanElo = humanElo,
                bracket = selectedBracket,
                maiaElos = selectedBracket.maiaElos
            )
        )
    }

    val tournamentMode = vm?.uiState?.tournamentMode
    val tournamentStartTime = vm?.uiState?.tournamentStartTime
    val tournamentTakebacksUsed = vm?.uiState?.tournamentTakebacksUsed ?: 0
    val tournamentHikaruSpawned = vm?.uiState?.tournamentHikaruSpawned ?: false
    val tournamentPaused = vm?.uiState?.tournamentPaused ?: false
    val isRated = tournamentMode == "rated"
    val isUnrated = tournamentMode == "unrated"

    val effectivePairings = vm?.uiState?.tournamentPairings ?: pairings

    val standings = remember(effectivePairings) {
        TournamentController.computeStandings(effectivePairings)
    }

    val rounds = remember(effectivePairings) {
        effectivePairings.groupBy { it.round }.toSortedMap()
    }

    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(isRated, tournamentPaused) {
        if (isRated && !tournamentPaused) {
            while (true) {
                nowMs = System.currentTimeMillis()
                delay(60_000L)
            }
        }
    }

    val remainingMs = remember(tournamentStartTime, nowMs) {
        TournamentController.remainingMillis(tournamentStartTime, nowMs)
    }
    val countdownLabel = remember(remainingMs) {
        TournamentController.formatRemainingDuration(remainingMs)
    }
    val isExpired = isRated && remainingMs <= 0L

    // Auto-step live Maia vs Maia spectator board when enabled
    val spectatorState = vm?.uiState?.spectatorMode == true
    val spectatorResult = vm?.uiState?.spectatorResult
    LaunchedEffect(autoLiveSim, spectatorState, spectatorResult) {
        if (vm != null && autoLiveSim && spectatorState && spectatorResult == null) {
            while (vm.uiState.spectatorMode && vm.uiState.spectatorResult == null && autoLiveSim) {
                delay(550L)
                vm.advanceSpectatorMove()
            }
        }
    }

    val bracketUnlocked = vm?.isBracketUnlocked(selectedBracket) ?: true

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .statusBarsPadding()
    ) {
        if (showModeDialog && vm != null) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier
                        .width(320.dp)
                        .padding(24.dp)
                        .background(ObsidianBg)
                        .border(1.dp, PillBorder, RoundedCornerShape(20.dp)),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text(
                        text = "Tournament Mode",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                    Text(
                        text = "Choose how you want to play this tournament:",
                        fontSize = 14.sp,
                        color = TextMuted,
                        textAlign = TextAlign.Center
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Button(
                            onClick = {
                                vm.startTournament("rated", selectedBracket, humanElo)
                                showModeDialog = false
                            },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = ActiveAmberBg, contentColor = TextPrimary)
                        ) {
                            Text("Rated", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                        }
                        Button(
                            onClick = {
                                vm.startTournament("unrated", selectedBracket, humanElo)
                                showModeDialog = false
                            },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = PillSurface, contentColor = TextPrimary)
                        ) {
                            Text("Unrated", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Text(
                        text = "Rated: 3-day deadline, zero takebacks, Tournament Elo on the line.\nUnrated: unlimited takebacks, pause anytime, free browsing.",
                        fontSize = 11.sp,
                        color = TextMuted,
                        lineHeight = 16.sp
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = TextPrimary
                        )
                    }
                    Column {
                        Text(
                            text = selectedBracket.title,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary,
                            maxLines = 1
                        )
                        Text(
                            text = selectedBracket.subtitle,
                            fontSize = 12.sp,
                            color = TextMuted,
                            maxLines = 1
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (vm != null && tournamentMode != null) {
                        Text(
                            text = if (isRated) "RATED" else "UNRATED",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isRated) ActiveAmber else Color(0xFF81C784),
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(
                                    if (isRated) ActiveAmberBg.copy(alpha = 0.2f)
                                    else Color(0xFF81C784).copy(alpha = 0.2f)
                                )
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                        if (isRated) {
                            Text(
                                text = countdownLabel,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = if (remainingMs <= 24L * 60L * 60L * 1000L) Color(0xFFE57373) else TextMuted
                            )
                        }
                        if (isUnrated) {
                            Text(
                                text = "Takebacks: $tournamentTakebacksUsed",
                                fontSize = 12.sp,
                                color = TextMuted
                            )
                        }
                    }

                    if (vm != null) {
                        Button(
                            onClick = {
                                val whiteElo = selectedBracket.maiaElos.firstOrNull() ?: 1500
                                val blackElo = selectedBracket.maiaElos.lastOrNull() ?: 1700
                                vm.startSpectatorMatch(whiteElo, blackElo)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = ActiveAmberBg, contentColor = TextPrimary)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = "Watch Maia vs Maia",
                                tint = ActiveAmber
                            )
                            Text("Watch")
                        }

                        Button(
                            onClick = {
                                val simulated = TournamentController.simulateAiMatches(effectivePairings)
                                pairings = simulated
                                simulated.filter { it.result != null }.forEach { p ->
                                    if (!(p.white.isHuman || p.black.isHuman)) {
                                        vm.setTournamentResult(p.id, p.result!!)
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = PillSurface, contentColor = TextPrimary)
                        ) {
                            Text("Sim AI", fontSize = 12.sp)
                        }

                        IconButton(
                            onClick = {
                                val unplayed = vm.uiState.tournamentPairings.filter { it.result == null }
                                if (isRated && unplayed.isNotEmpty()) {
                                    showForfeitDialog = true
                                } else {
                                    vm.redrawTournament(forfeit = false)
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Redraw tournament",
                                tint = ActiveAmber
                            )
                        }

                        if (isRated) {
                            Button(
                                onClick = {
                                    if (tournamentPaused) vm.resumeTournament() else vm.pauseTournament()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = PillSurface, contentColor = TextPrimary)
                            ) {
                                Text(if (tournamentPaused) "Resume" else "Pause")
                            }
                        }
                    }
                }
            }

            if (vm != null && !bracketUnlocked) {
                Text(
                    text = "Locked: Tournament Elo ${selectedBracket.maiaElos.minOrNull() ?: 1700}+ required for ${selectedBracket.title}",
                    fontSize = 12.sp,
                    color = Color(0xFFE57373),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }

            if (vm != null && tournamentHikaruSpawned) {
                Text(
                    text = "Hikaru (2600 Elo) has entered this tournament!",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = ActiveAmber,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }

            if (isExpired) {
                Text(
                    text = "Tournament expired! Forfeit to start a new one.",
                    fontSize = 12.sp,
                    color = Color(0xFFE57373),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }

            BracketTabs(
                selectedBracket = selectedBracket,
                humanElo = humanElo,
                onBracketSelected = { selectedBracket = it }
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 36.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Text(
                        text = "STANDINGS",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextMuted,
                        letterSpacing = 1.6.sp
                    )
                }

                itemsIndexed(standings) { idx, s ->
                    val ptsLabel = if (s.points % 1.0 == 0.0) {
                        s.points.roundToInt().toString()
                    } else {
                        s.points.toString()
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (s.player.isHuman) ActiveAmberBg else PillSurface)
                            .border(
                                width = 1.dp,
                                color = if (s.player.isHuman) ActiveAmber else PillBorder,
                                shape = RoundedCornerShape(14.dp)
                            )
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "${idx + 1}.",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (idx == 0) ActiveAmber else TextMuted
                            )
                            Column {
                                Text(
                                    text = s.player.name,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (s.player.isHuman) ActiveAmber else TextPrimary
                                )
                                Text(
                                    text = "${s.player.elo} Elo • ${s.played} played",
                                    fontSize = 11.sp,
                                    color = TextMuted
                                )
                            }
                        }
                        Text(
                            text = "$ptsLabel pts",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (s.player.isHuman) ActiveAmber else TextPrimary
                        )
                    }
                }

                if (vm != null && vm.uiState.spectatorMode) {
                    item {
                        Spacer(modifier = Modifier.height(12.dp))
                        SpectatorBoard(
                            board = vm.uiState.spectatorBoard,
                            whiteElo = vm.uiState.spectatorWhiteElo,
                            blackElo = vm.uiState.spectatorBlackElo,
                            result = vm.uiState.spectatorResult,
                            autoLive = autoLiveSim,
                            onToggleAutoLive = { autoLiveSim = !autoLiveSim },
                            onNextMove = { vm.advanceSpectatorMove() },
                            onStop = {
                                autoLiveSim = false
                                vm.stopSpectatorMatch()
                            }
                        )
                    }
                }

                for ((roundNum, roundPairings) in rounds.entries) {
                    item {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "ROUND $roundNum",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TextMuted,
                            letterSpacing = 1.6.sp
                        )
                    }
                    itemsIndexed(roundPairings, key = { _, p -> p.id }) { _, pairing ->
                        PairingCard(
                            pairing = pairing,
                            onSetResult = { result ->
                                if (vm != null) {
                                    vm.setTournamentResult(pairing.id, result)
                                } else {
                                    pairings = pairings.map { p ->
                                        if (p.id == pairing.id) p.copy(result = result) else p
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }

        if (showForfeitDialog && vm != null) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier
                        .width(300.dp)
                        .padding(20.dp)
                        .background(ObsidianBg)
                        .border(1.dp, PillBorder, RoundedCornerShape(16.dp)),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text(
                        text = "Forfeit Tournament?",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                    Text(
                        text = "All unplayed games count as losses toward Tournament Elo.",
                        fontSize = 13.sp,
                        color = TextMuted
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Button(
                            onClick = {
                                vm.forfeitTournament()
                                showForfeitDialog = false
                            },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFFE57373).copy(alpha = 0.2f),
                                contentColor = Color(0xFFE57373)
                            )
                        ) {
                            Text("Forfeit", fontWeight = FontWeight.SemiBold)
                        }
                        Button(
                            onClick = { showForfeitDialog = false },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = PillSurface)
                        ) {
                            Text("Cancel", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PairingCard(
    pairing: TournamentPairing,
    onSetResult: (String) -> Unit
) {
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
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = TextPrimary
            )
            if (pairing.result != null) {
                Text(
                    text = pairing.result,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = ActiveAmber
                )
            } else if (pairing.white.id == "hikaru" || pairing.black.id == "hikaru") {
                Text(
                    text = "Hikaru!",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = ActiveAmber
                )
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
                        .clickable { onSetResult(res) }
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

@Composable
private fun BracketTabs(
    selectedBracket: TournamentBracket,
    humanElo: Int,
    onBracketSelected: (TournamentBracket) -> Unit
) {
    val brackets = TournamentBracket.entries
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        brackets.forEach { bracket ->
            val selected = selectedBracket == bracket
            val unlocked = bracket.isUnlocked(humanElo)
            Button(
                onClick = { onBracketSelected(bracket) },
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (selected) ActiveAmber else PillSurface,
                    contentColor = if (selected) TextPrimary else TextMuted,
                    disabledContainerColor = PillSurface.copy(alpha = 0.5f),
                    disabledContentColor = TextMuted.copy(alpha = 0.5f)
                ),
                enabled = selected || unlocked
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = bracket.title,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (selected) TextPrimary else TextMuted,
                        maxLines = 1
                    )
                    Text(
                        text = bracket.subtitle.substringBefore(" •"),
                        fontSize = 9.sp,
                        color = if (selected) ActiveAmber else TextMuted,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun SpectatorBoard(
    board: BoardState,
    whiteElo: Int,
    blackElo: Int,
    result: String?,
    autoLive: Boolean,
    onToggleAutoLive: () -> Unit,
    onNextMove: () -> Unit,
    onStop: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(PillSurface)
            .border(1.dp, PillBorder, RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Maia $whiteElo vs Maia $blackElo",
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = TextPrimary
            )
            if (result != null) {
                Text(
                    text = result,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = ActiveAmber
                )
            } else {
                val sideToMove = if (board.isWhiteTurn) "White" else "Black"
                Text(
                    text = "$sideToMove to move",
                    fontSize = 12.sp,
                    color = TextMuted
                )
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .clip(RoundedCornerShape(8.dp))
                .background(ObsidianBg)
                .padding(4.dp)
        ) {
            (0 until 8).reversed().forEach { rank ->
                Row(horizontalArrangement = Arrangement.spacedBy(1.dp)) {
                    (0 until 8).forEach { file ->
                        val square = Square(file, rank)
                        val piece = board.pieceAt(square)
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(
                                    if ((file + rank) % 2 == 0) LightSquare else DarkSquare
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (piece != null) {
                                Text(
                                    text = pieceChar(piece),
                                    fontSize = 22.sp,
                                    color = if (piece.isWhite) WhitePieceText else BlackPieceText
                                )
                            }
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
        ) {
            if (result != null) {
                Button(
                    onClick = onStop,
                    colors = ButtonDefaults.buttonColors(containerColor = PillSurface, contentColor = TextPrimary)
                ) {
                    Text("Stop Watching")
                }
            } else {
                Button(
                    onClick = onToggleAutoLive,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (autoLive) ActiveAmber else PillSurface,
                        contentColor = TextPrimary
                    )
                ) {
                    Text(if (autoLive) "Pause Live" else "Live Sim")
                }
                Button(
                    onClick = onNextMove,
                    colors = ButtonDefaults.buttonColors(containerColor = ActiveAmberBg, contentColor = TextPrimary)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "Next move",
                        tint = ActiveAmber
                    )
                    Text("Next Move")
                }
            }
        }
    }
}

private fun pieceChar(piece: ChessPiece): String {
    return when (piece.role) {
        PieceRole.Pawn -> if (piece.isWhite) "♙" else "♟"
        PieceRole.Knight -> if (piece.isWhite) "♘" else "♞"
        PieceRole.Bishop -> if (piece.isWhite) "♗" else "♝"
        PieceRole.Rook -> if (piece.isWhite) "♖" else "♜"
        PieceRole.Queen -> if (piece.isWhite) "♕" else "♛"
        PieceRole.King -> if (piece.isWhite) "♔" else "♚"
        else -> "?"
    }
}
