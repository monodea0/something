package com.example.maiakotlin.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.maiakotlin.chess.BoardState
import com.example.maiakotlin.chess.ChessPiece
import com.example.maiakotlin.chess.PieceRole
import com.example.maiakotlin.chess.Square
import com.example.maiakotlin.ui.theme.BoardThemePrefs

@Composable
fun ChessBoardView(
    board: BoardState,
    flipped: Boolean,
    selectedSquare: Square?,
    onSquareTap: (Square) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    // Load saved theme from SharedPreferences on first render
    LaunchedEffect(Unit) {
        BoardThemePrefs.init(context)
    }

    // Reading currentTheme makes Compose recompose live whenever Settings updates it
    val theme = BoardThemePrefs.currentTheme
    val lightSquare = theme.lightTileColor
    val darkSquare = theme.darkTileColor
    val highlight = Color(0xAA64B5F6)

    // Preload custom piece bitmaps once per pieceSetName change (fast, no decode per frame)
    val customBitmaps = remember(theme.pieceSetName) {
        if (theme.pieceSetName != "custom") {
            emptyMap()
        } else {
            val map = mutableMapOf<ChessPiece, androidx.compose.ui.graphics.ImageBitmap>()
            for (isWhite in listOf(true, false)) {
                for (role in PieceRole.entries) {
                    val piece = ChessPiece(isWhite, role)
                    BoardThemePrefs.customPieceBitmap(context, piece)?.let { bmp ->
                        map[piece] = bmp
                    }
                }
            }
            map
        }
    }

    Column(
        modifier = modifier
            .aspectRatio(1f)
            .border(1.dp, Color.DarkGray)
    ) {
        for (row in 0..7) {
            val rank = if (flipped) row else 7 - row
            Row(modifier = Modifier.weight(1f)) {
                for (col in 0..7) {
                    val file = if (flipped) 7 - col else col
                    val sq = Square(file, rank)
                    val isLight = (file + rank) % 2 == 1
                    val isSelected = sq == selectedSquare
                    val piece = board.pieceAt(sq)

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .background(
                                when {
                                    isSelected -> highlight
                                    isLight -> lightSquare
                                    else -> darkSquare
                                }
                            )
                            .clickable { onSquareTap(sq) },
                        contentAlignment = Alignment.Center
                    ) {
                        if (piece != null) {
                            val bmp = customBitmaps[piece]
                            if (bmp != null) {
                                Image(
                                    bitmap = bmp,
                                    contentDescription = "${if (piece.isWhite) "White" else "Black"} ${piece.role.name}",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(4.dp)
                                )
                            } else {
                                Text(
                                    text = pieceUnicode(piece),
                                    fontSize = 28.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (piece.isWhite) Color.White else Color(0xFF1A1A1A)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun pieceUnicode(piece: ChessPiece): String = when (piece.role) {
    PieceRole.King -> if (piece.isWhite) "♔" else "♚"
    PieceRole.Queen -> if (piece.isWhite) "♕" else "♛"
    PieceRole.Rook -> if (piece.isWhite) "♖" else "♜"
    PieceRole.Bishop -> if (piece.isWhite) "♗" else "♝"
    PieceRole.Knight -> if (piece.isWhite) "♘" else "♞"
    PieceRole.Pawn -> if (piece.isWhite) "♙" else "♟"
}
