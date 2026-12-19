package com.example.maiakotlin.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.maiakotlin.AppUiState
import com.example.maiakotlin.chess.BoardState
import com.example.maiakotlin.chess.Square
import com.example.maiakotlin.ui.components.ChessBoardView

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GameScreen(
    state: AppUiState,
    onSquareTap: (Square) -> Unit,
    onStepPly: (Int) -> Unit,
    onResign: () -> Unit,
    onOfferDraw: () -> Unit,
    onFlipBoard: () -> Unit,
    onRematch: () -> Unit,
    onTakeback: () -> Unit = {},
    onNavigateHome: () -> Unit
) {
    val displayedBoard = if (state.viewedPly == state.board.ply) {
        state.board
    } else {
        val fen = state.board.fenHistory.getOrElse(state.viewedPly) { state.board.toFen() }
        BoardState.fromFen(fen)
    }

    val topIsWhite = state.boardFlipped
    val topLabel = if (topIsWhite) "You" else "Maia (${state.targetElo})"
    val bottomLabel = if (topIsWhite) "Maia (${state.targetElo})" else "You"
    val topMillis = if (topIsWhite) state.whiteTimeMillis else state.blackTimeMillis
    val bottomMillis = if (topIsWhite) state.blackTimeMillis else state.whiteTimeMillis
    val topActive = state.gameActive && state.gameResult == null && state.board.whiteToMove == topIsWhite
    val bottomActive = state.gameActive && state.gameResult == null && state.board.whiteToMove != topIsWhite

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Maia ${state.targetElo}") },
                navigationIcon = {
                    IconButton(onClick = onNavigateHome) {
                        Icon(Icons.Default.Home, contentDescription = "Home")
                    }
                },
                actions = {
                    IconButton(onClick = onFlipBoard) {
                        Icon(Icons.Default.SwapVert, contentDescription = "Flip board")
                    }
                    IconButton(onClick = onOfferDraw, enabled = state.gameResult == null) {
                        Icon(Icons.Default.Handshake, contentDescription = "Offer draw")
                    }
                    IconButton(onClick = onResign, enabled = state.gameResult == null) {
                        Icon(Icons.Default.Flag, contentDescription = "Resign")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .padding(12.dp)
                .fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Live move strip
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(36.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(state.board.moveHistory) { idx, move ->
                    val active = idx == state.viewedPly - 1
                    Text(
                        text = "${idx / 2 + 1}.${if (idx % 2 == 1) ".." else ""} $move",
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                        color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            // Top player + clock
            ClockPlayerRow(
                label = topLabel,
                millis = topMillis,
                isUnlimited = state.timePreset.initialMillis <= 0L,
                isActive = topActive
            )

            ChessBoardView(
                board = displayedBoard,
                flipped = state.boardFlipped,
                selectedSquare = state.selectedSquare,
                onSquareTap = onSquareTap,
                modifier = Modifier.fillMaxWidth()
            )

            // Bottom player + clock
            ClockPlayerRow(
                label = bottomLabel,
                millis = bottomMillis,
                isUnlimited = state.timePreset.initialMillis <= 0L,
                isActive = bottomActive
            )

            Text(
                text = state.statusBanner,
                modifier = Modifier.align(Alignment.CenterHorizontally),
                style = MaterialTheme.typography.bodyMedium
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { onStepPly(-1) }, enabled = state.viewedPly > 0) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Previous")
                }
                IconButton(onClick = { onStepPly(1) }, enabled = state.viewedPly < state.board.ply) {
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Next")
                }
                IconButton(onClick = onTakeback, enabled = state.gameActive && state.gameResult == null && !state.isMaiaThinking) {
                    Icon(Icons.Default.Undo, contentDescription = "Takeback")
                }
                Button(onClick = onRematch) {
                    Text(if (state.gameResult != null) "Rematch" else "Reset")
                }
            }
        }
    }
}

@Composable
private fun ClockPlayerRow(
    label: String,
    millis: Long,
    isUnlimited: Boolean,
    isActive: Boolean
) {
    val accent = Color(0xFFF5B041)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            fontWeight = FontWeight.SemiBold
        )
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(if (isActive) accent.copy(alpha = 0.18f) else Color(0xFF1A1714))
                .border(
                    width = 1.dp,
                    color = if (isActive) accent else Color(0xFF2E2822),
                    shape = RoundedCornerShape(10.dp)
                )
                .padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Text(
                text = if (isUnlimited) "∞" else formatClock(millis),
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = if (isActive) accent else Color(0xFFF4EFEA)
            )
        }
    }
}

private fun formatClock(millis: Long): String {
    val totalSeconds = (millis.coerceAtLeast(0L) + 999L) / 1000L
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return "%d:%02d".format(minutes, seconds)
}