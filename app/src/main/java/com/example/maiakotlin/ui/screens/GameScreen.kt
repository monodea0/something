package com.example.maiakotlin.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Handshake
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.maiakotlin.AppUiState
import com.example.maiakotlin.UserPrefs
import com.example.maiakotlin.chess.*
import com.example.maiakotlin.ui.theme.*
import kotlin.math.roundToInt

@Composable
fun GameScreen(
    state: AppUiState,
    onSquareTap: (Square) -> Unit,
    onStepPly: (Int) -> Unit,
    onResign: () -> Unit,
    onOfferDraw: () -> Unit,
    onFlipBoard: () -> Unit,
    onRematch: () -> Unit,
    onTakeback: () -> Unit,
    onSelectPromotion: (PieceRole) -> Unit,
    onDismissPromotion: () -> Unit,
    onNavigateHome: () -> Unit
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        BoardThemePrefs.init(context)
        UserPrefs.init(context)
    }

    val username = UserPrefs.username
    val boardTheme = BoardThemePrefs.currentTheme
    val pieceRevision = BoardThemePrefs.pieceRevision

    val humanIsWhite = state.sideChoice == PlayerSide.White
    val flipped = state.boardFlipped || !humanIsWhite

    val topIsWhite = flipped
    val bottomIsWhite = !flipped

    val topName = if (topIsWhite == humanIsWhite) username else "Maia (${state.targetElo})"
    val bottomName = if (bottomIsWhite == humanIsWhite) username else "Maia (${state.targetElo})"

    val topRating = if (topIsWhite == humanIsWhite) state.playerRating.roundToInt() else state.targetElo
    val bottomRating = if (bottomIsWhite == humanIsWhite) state.playerRating.roundToInt() else state.targetElo

    val topActive = state.board.isWhiteTurn == topIsWhite
    val bottomActive = state.board.isWhiteTurn == bottomIsWhite

    val material = remember(state.board) { computeMaterialSummary(state.board) }
    val topMaterialText = formatSideMaterial(isWhite = topIsWhite, summary = material)
    val bottomMaterialText = formatSideMaterial(isWhite = bottomIsWhite, summary = material)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                IconButton(onClick = onNavigateHome) {
                    Icon(Icons.Rounded.Home, contentDescription = "Home", tint = TextPrimary)
                }
                Text(
                    text = "Maia ${state.targetElo}",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                IconButton(onClick = onFlipBoard) {
                    Icon(Icons.Rounded.SwapVert, contentDescription = "Flip board", tint = TextPrimary)
                }
                IconButton(onClick = onOfferDraw) {
                    Icon(Icons.Rounded.Handshake, contentDescription = "Offer draw", tint = TextPrimary)
                }
                IconButton(onClick = onResign) {
                    Icon(Icons.Rounded.Flag, contentDescription = "Resign", tint = TextPrimary)
                }
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        FloatingPlayerClockRow(
            name = topName,
            rating = topRating,
            materialDiff = topMaterialText,
            timeLabel = null,
            isActive = topActive
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
        ) {
            GameBoardGrid(
                board = state.board,
                selectedSquare = state.selectedSquare,
                flipped = flipped,
                lightSquare = boardTheme.lightTileColor,
                darkSquare = boardTheme.darkTileColor,
                pieceSetName = boardTheme.pieceSetName,
                pieceRevision = pieceRevision,
                onSquareTap = onSquareTap
            )
        }

        FloatingPlayerClockRow(
            name = bottomName,
            rating = bottomRating,
            materialDiff = bottomMaterialText,
            timeLabel = null,
            isActive = bottomActive
        )

        Spacer(modifier = Modifier.weight(1f))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 28.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { onStepPly(-1) }) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Previous move", tint = TextPrimary)
            }
            IconButton(onClick = { onStepPly(1) }) {
                Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = "Next move", tint = TextPrimary)
            }
            IconButton(onClick = onTakeback) {
                Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = "Takeback", tint = TextPrimary)
            }
        }
    }

    if (state.pendingPromotion != null) {
        AlertDialog(
            onDismissRequest = onDismissPromotion,
            containerColor = ObsidianBg,
            title = { Text("Promote pawn", color = TextPrimary) },
            text = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(PieceRole.Queen, PieceRole.Rook, PieceRole.Bishop, PieceRole.Knight).forEach { role ->
                        TextButton(onClick = { onSelectPromotion(role) }) {
                            Text(role.name, color = ActiveAmber, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            },
            confirmButton = {}
        )
    }
}

@Composable
private fun GameBoardGrid(
    board: BoardState,
    selectedSquare: Square?,
    flipped: Boolean,
    lightSquare: Color,
    darkSquare: Color,
    pieceSetName: String,
    pieceRevision: Int,
    onSquareTap: (Square) -> Unit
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
                    val isSelected = selectedSquare == sq
                    val piece = board.pieceAt(sq)

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .background(if (isLight) lightSquare else darkSquare)
                            .then(
                                if (isSelected) {
                                    Modifier.border(2.dp, ActiveAmber, RoundedCornerShape(0.dp))
                                } else {
                                    Modifier
                                }
                            )
                            .clickable { onSquareTap(sq) },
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
                                        .padding(2.dp)
                                )
                            } else {
                                Text(
                                    text = gamePieceUnicode(piece),
                                    fontSize = 24.sp,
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

private fun gamePieceUnicode(piece: ChessPiece): String = when (piece.role) {
    PieceRole.King -> if (piece.isWhite) "♔" else "♚"
    PieceRole.Queen -> if (piece.isWhite) "♕" else "♛"
    PieceRole.Rook -> if (piece.isWhite) "♖" else "♜"
    PieceRole.Bishop -> if (piece.isWhite) "♗" else "♝"
    PieceRole.Knight -> if (piece.isWhite) "♘" else "♞"
    PieceRole.Pawn -> if (piece.isWhite) "♙" else "♟"
}

@Composable
private fun FloatingPlayerClockRow(
    name: String,
    rating: Int,
    materialDiff: String?,
    timeLabel: String?,
    isActive: Boolean
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = name,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary
            )
            Text(
                text = "$rating",
                fontSize = 13.sp,
                color = TextMuted
            )
            if (materialDiff != null) {
                Text(
                    text = materialDiff,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = ActiveAmber
                )
            }
        }

        if (timeLabel != null) {
            Text(
                text = timeLabel,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = if (isActive) ActiveAmber else TextPrimary
            )
        }
    }
}

private data class MaterialSummary(
    val whiteScore: Int,
    val blackScore: Int
)

private fun computeMaterialSummary(board: BoardState): MaterialSummary {
    var white = 0
    var black = 0
    for (rank in 0..7) {
        for (file in 0..7) {
            val p = board.pieceAt(Square(file, rank)) ?: continue
            val value = when (p.role) {
                PieceRole.Queen -> 9
                PieceRole.Rook -> 5
                PieceRole.Bishop, PieceRole.Knight -> 3
                PieceRole.Pawn -> 1
                PieceRole.King -> 0
            }
            if (p.isWhite) white += value else black += value
        }
    }
    return MaterialSummary(white, black)
}

private fun formatSideMaterial(isWhite: Boolean, summary: MaterialSummary): String? {
    val diff = if (isWhite) summary.whiteScore - summary.blackScore else summary.blackScore - summary.whiteScore
    return if (diff > 0) "+$diff" else null
}
