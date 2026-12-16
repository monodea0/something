package com.example.maiakotlin.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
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
    onNavigateHome: () -> Unit
) {
    val displayedBoard = if (state.viewedPly == state.board.ply) {
        state.board
    } else {
        val fen = state.board.fenHistory.getOrElse(state.viewedPly) { state.board.toFen() }
        BoardState.fromFen(fen)
    }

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

            Text(
                text = if (state.boardFlipped) "You" else "Maia (${state.targetElo})",
                fontWeight = FontWeight.SemiBold
            )

            ChessBoardView(
                board = displayedBoard,
                flipped = state.boardFlipped,
                selectedSquare = state.selectedSquare,
                onSquareTap = onSquareTap,
                modifier = Modifier.fillMaxWidth()
            )

            Text(
                text = if (state.boardFlipped) "Maia (${state.targetElo})" else "You",
                fontWeight = FontWeight.SemiBold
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
                Button(onClick = onRematch) {
                    Text(if (state.gameResult != null) "Rematch" else "Reset")
                }
            }
        }
    }
}