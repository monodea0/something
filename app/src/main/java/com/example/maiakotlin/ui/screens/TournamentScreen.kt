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
import androidx.compose.ui.text.TextAlign
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.maiakotlin.AppViewModel
import com.example.maiakotlin.TournamentBracket
import com.example.maiakotlin.TournamentController
import com.example.maiakotlin.TournamentPairing
import com.example.maiakotlin.chess.BoardState
import com.example.maiakotlin.chess.ChessPiece
import com.example.maiakotlin.chess.ChessRules
import com.example.maiakotlin.chess.PieceRole
import com.example.maiakotlin.chess.Square
import com.example.maiakotlin.ui.theme.*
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
    var showRedrawConfirm by remember { mutableStateOf(false) }

    var pairings by remember(humanElo, selectedBracket) {
        mutableStateOf(
            TournamentController.createRoundRobin(
                humanName = "You",
                humanElo = humanElo,
                maiaElos = selectedBracket.maiaElos
            )
        )
    }

    val standings = remember(pairings) {
        TournamentController.computeStandings(pairings)
    }

    val rounds = remember(pairings) {
        pairings.groupBy { it.round }.toSortedMap()
    }

    // Read tournament state from ViewModel (null-safe)
    val tournamentMode = vm?.uiState?.tournamentMode
    val tournamentBracket = vm?.uiState?.tournamentBracket
    val tournamentElo = vm?.uiState?.tournamentElo ?: humanElo
    val tournamentStartTime = vm?.uiState?.tournamentStartTime
    val tournamentTakebacksUsed = vm?.uiState?.tournamentTakebacksUsed ?: 0
    val tournamentHikaruSpawned = vm?.uiState?.tournamentHikaruSpawned ?: false
    val tournamentPaused = vm?.uiState?.tournamentPaused ?: false
    val isRated = tournamentMode == "rated"
    val isUnrated = tournamentMode == "unrated"

    // Use VM pairings when available, otherwise fall back to local state
    val effectivePairings = vm?.uiState?.tournamentPairings ?: pairings

    val standings = remember(effectivePairings) {
        TournamentController.computeStandings(effectivePairings)
    }

    val rounds = remember(effectivePairings) {
        effectivePairings.groupBy { it.round }.toSortedMap()
    }

    val daysRemaining = if (isRated) {
        val start = tournamentStartTime ?: 0L
        val threeDaysMs = 3L * 24 * 60 * 60 * 1000
        val remaining = threeDaysMs - (System.currentTimeMillis() - start)
        (remaining / (24 * 60 * 60 * 1000)).coerceAtLeast(0).toInt()
    } else 0

    val bracketUnlocked = vm?.uiState?.let { it.isBracketUnlocked(selectedBracket) } ?: true

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .statusBarsPadding()
    ) {
        // Mode selection dialog (shows before tournament starts)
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
                            colors = ButtonDefaults.buttonColors(containerColor = ActiveAmberBg)
                        ) {
                            Text("Rated", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                        }
                        Button(
                            onClick = {
                                vm.startTournament("unrated", selectedBracket, humanElo)
                                showModeDialog = false
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = PillSurface)
                        ) {
                            Text("Unrated", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Text(
                        text = "Rated: 3-day deadline, zero takebacks, Tournament Elo on the line.\nUnrated: unlimited takebacks, pause anytime, free browsing.",
                        fontSize = 11.sp,
                        color = TextMuted,
                        textAlign = TextAlign.Center,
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
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                        Text(
                            text = selectedBracket.subtitle,
                            fontSize = 12.sp,
                            color = TextMuted
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (vm != null && tournamentMode != null) {
                        // Mode chip
                        Text(
                            text = if (isRated) "RATED" else "UNRATED",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isRated) ActiveAmber else Color(0xFF81C784),
                            modifier = Modifier
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                .background(if (isRated) ActiveAmberBg.copy(alpha = 0.2f) else Color(0xFF81C784).copy(alpha = 0.2f))
                                .clip(RoundedCornerShape(6.dp))
                        )
                        // Deadline timer (rated only)
                        if (isRated) {
                            Text(
                                text = "$daysRemaining days left",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = if (daysRemaining <= 1) Color(0xFFE57373) else TextMuted
                            )
                        }
                        // Takebacks (unrated only)
                        if (isUnrated) {
                            Text(
                                text = "Takebacks: $tournamentTakebacksUsed (unlimited)",
                                fontSize = 12.sp,
                                color = TextMuted
                            )
                        }
                    }
                    if (vm != null) {
                        Button(
                            onClick = {
                                vm!!.startSpectatorMatch(1500, selectedBracket.maiaElos.last())
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = ActiveAmberBg)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = "Play / Watch",
                                tint = ActiveAmber
                            )
                            Text("Play / Watch")
                        }
                    }
                    // Sim AI / Redraw button
                    Button(
                        onClick = {
                            if (vm != null && isRated) {
                                val unplayed = vm.uiState.tournamentPairings.filter { it.result == null }
                                if (unplayed.isNotEmpty()) {
                                    showForfeitDialog = true
                                } else {
                                    vm.redrawTournament(forfeit = false)
                                }
                            } else if (vm != null) {
                                vm.redrawTournament(forfeit = false)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = PillSurface)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Redraw",
                            tint = ActiveAmber
                        )
                        Text("Redraw")
                    }
                    // Reset button
                    IconButton(
                        onClick = {
                            if (vm != null && isRated) {
                                val unplayed = vm.uiState.tournamentPairings.filter { it.result == null }
                                if (unplayed.isNotEmpty()) {
                                    showForfeitDialog = true
                                } else {
                                    vm.redrawTournament(forfeit = false)
                                }
                            } else if (vm != null) {
                                vm.redrawTournament(forfeit = false)
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Reset tournament",
                            tint = ActiveAmber
                        )
                    }
                    // Pause / Resume (rated only)
                    if (vm != null && isRated) {
                        Button(
                            onClick = {
                                if (tournamentPaused) vm.resumeTournament() else vm.pauseTournament()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = PillSurface)
                        ) {
                            Text(if (tournamentPaused) "Resume" else "Pause")
                        }
                    }
                }
            }

            // Tier lock indicator
            if (vm != null && !bracketUnlocked) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                ) {
                    Text(
                        text = "Locked: Tournament Elo ${selectedBracket.maiaElos.minOrNull() ?: 1700}+ required for ${selectedBracket.title}",
                        fontSize = 12.sp,
                        color = Color(0xFFE57373),
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                }
            }

            // Hikaru warning
            if (vm != null && tournamentHikaruSpawned) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = "\u26A0 Hikaru (2600 Elo) has entered this tournament!",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = ActiveAmber,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                }
            }

            // Expired warning (rated)
            if (vm != null && isRated && daysRemaining <= 0) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = "Tournament expired! Forfeit to start a new one.",
                        fontSize = 12.sp,
                        color = Color(0xFFE57373),
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                }
            }

            BracketTabs(
                selectedBracket = selectedBracket,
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

                if (vm != null && vm!!.uiState.spectatorMode) {
                    item {
                        Spacer(modifier = Modifier.height(12.dp))
                    }
                    item {
                        SpectatorBoard(
                            board = vm!!.uiState.spectatorBoard,
                            whiteElo = vm!!.uiState.spectatorWhiteElo,
                            blackElo = vm!!.uiState.spectatorBlackElo,
                            result = vm!!.uiState.spectatorResult,
                            onNextMove = { vm!!.advanceSpectatorMove() },
                            onStop = { vm!!.stopSpectatorMatch() }
                        )
                    }
                }

                rounds.forEach { (roundNum, roundPairings) ->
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
                    itemsIndexed(roundPairings) { _, pairing ->
                        PairingCard(
                            pairing = pairing,
                            onSetResult = { result ->
                                if (vm != null) {
                                    vm.setTournamentResult(pairing.id, result)
                                } else {
                                    pairings = pairings.map { p ->
                                        if (p.round == pairing.round &&
                                            p.white.id == pairing.white.id &&
                                            p.black.id == pairing.black.id
                                        ) {
                                            p.copy(result = result)
                                        } else {
                                            p
                                        }
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }

        // Forfeit confirmation dialog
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
                        color = TextMuted,
                        textAlign = TextAlign.Center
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
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE57373).copy(alpha = 0.2f))
                        ) {
                            Text("Forfeit", color = Color(0xFFE57373), fontWeight = FontWeight.SemiBold)
                        }
                        Button(
                            onClick = { showForfeitDialog = false },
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
            } else if (pairing.white.name == "Hikaru" || pairing.black.name == "Hikaru") {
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
    onBracketSelected: (TournamentBracket) -> Unit
) {
    val brackets = TournamentBracket.values()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        brackets.forEach { bracket ->
            val selected = selectedBracket == bracket
            val unlocked = bracket.isUnlocked(1500) // Default check; actual check done via VM
            Button(
                onClick = { onBracketSelected(bracket) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (selected) ActiveAmber else PillSurface,
                    contentColor = if (selected) TextPrimary else TextMuted,
                    disabledBackgroundColor = PillSurface.copy(alpha = 0.5f),
                    disabledContentColor = TextMuted.copy(alpha = 0.5f)
                ),
                enabled = selected || unlocked
            ) {
                Column(
                    horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally
                ) {
                    Text(
                        text = bracket.title,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (selected) TextPrimary else TextMuted,
                        maxLines = 1
                    )
                    Text(
                        text = bracket.subtitle,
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
    onNextMove: () -> Unit,
    onStop: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(PillSurface)
            .border(1.dp, PillBorder, RoundedCornerShape(14.dp)),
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
                .width(320.dp)
                .height(320.dp)
                .background(ObsidianBg)
                .clip(RoundedCornerShape(8.dp)),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            (0 until 8).reversed().forEach { rank ->
                Row(horizontalArrangement = Arrangement.spacedBy(1.dp)) {
                    (0 until 8).forEach { file ->
                        val square = Square(file, rank)
                        val piece = board.pieceAt(square)
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(
                                    if ((file + rank) % 2 == 0) LightSquare else DarkSquare
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (piece != null) {
                                Text(
                                    text = pieceChar(piece),
                                    fontSize = 24.sp,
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
            horizontalArrangement = Arrangement.Center
        ) {
            if (result != null) {
                Button(
                    onClick = onStop,
                    colors = ButtonDefaults.buttonColors(containerColor = PillSurface)
                ) {
                    Text("Stop Watching", color = TextPrimary)
                }
            } else {
                Button(
                    onClick = onNextMove,
                    colors = ButtonDefaults.buttonColors(containerColor = ActiveAmberBg)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = "Next move",
                            tint = ActiveAmber
                        )
                        Text("Next Move", color = TextPrimary)
                    }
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