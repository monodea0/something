package com.example.maiakotlin.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.maiakotlin.chess.BoardState
import com.example.maiakotlin.chess.ChessPiece
import com.example.maiakotlin.chess.PieceRole
import com.example.maiakotlin.chess.Square
import com.example.maiakotlin.ui.theme.ActiveAmber
import com.example.maiakotlin.ui.theme.BoardThemePrefs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun ChessBoardView(
    board: BoardState,
    flipped: Boolean,
    selectedSquare: Square?,
    onSquareTap: (Square) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current

    LaunchedEffect(Unit) {
        BoardThemePrefs.init(context)
    }

    val theme = BoardThemePrefs.currentTheme
    val pieceRevision = BoardThemePrefs.pieceRevision
    val lightSquare = theme.lightTileColor
    val darkSquare = theme.darkTileColor
    val highlight = Color(0xAA64B5F6)

    val customBitmaps = remember(theme.pieceSetName, pieceRevision) {
        BoardThemePrefs.loadAllCustomPieceBitmaps(context, sizePx = 256)
    }

    val openingAlpha = remember { Animatable(0.85f) }
    LaunchedEffect(Unit) {
        openingAlpha.animateTo(1f, tween(durationMillis = 220, easing = FastOutSlowInEasing))
    }

    var dragStartSquare by remember { mutableStateOf<Square?>(null) }
    var dragPointerOffset by remember { mutableStateOf<Offset?>(null) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clipToBounds()
            .graphicsLayer { alpha = openingAlpha.value }
    ) {
        val boardSizePx = with(density) { maxWidth.toPx() }
        val cellSizePx = boardSizePx / 8f

        fun offsetToSquare(offset: Offset): Square? {
            if (boardSizePx <= 0f) return null
            val col = (offset.x / cellSizePx).toInt().coerceIn(0, 7)
            val row = (offset.y / cellSizePx).toInt().coerceIn(0, 7)
            val file = if (flipped) 7 - col else col
            val rank = if (flipped) row else 7 - row
            return Square(file, rank)
        }

        fun squareCenter(sq: Square): Offset {
            val col = if (flipped) 7 - sq.file else sq.file
            val row = if (flipped) sq.rank else 7 - sq.rank
            return Offset((col + 0.5f) * cellSizePx, (row + 0.5f) * cellSizePx)
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(board, flipped) {
                    detectDragGestures(
                        onDragStart = { startOffset ->
                            val sq = offsetToSquare(startOffset)
                            dragStartSquare = sq
                            dragPointerOffset = startOffset
                            if (sq != null) onSquareTap(sq)
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            dragPointerOffset = change.position
                        },
                        onDragCancel = {
                            dragStartSquare = null
                            dragPointerOffset = null
                        },
                        onDragEnd = {
                            val startSq = dragStartSquare
                            val endSq = dragPointerOffset?.let(::offsetToSquare)
                            dragStartSquare = null
                            dragPointerOffset = null
                            if (startSq != null && endSq != null && startSq != endSq) {
                                onSquareTap(endSq)
                            }
                        }
                    )
                }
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
                                .clipToBounds()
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
                                            .padding(2.dp)
                                    )
                                } else {
                                    Text(
                                        text = pieceUnicode(piece),
                                        fontSize = 36.sp,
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

        val startSq = dragStartSquare
        val pointer = dragPointerOffset
        if (startSq != null && pointer != null) {
            val startCenter = squareCenter(startSq)
            val targetSq = offsetToSquare(pointer)
            val endCenter = if (targetSq != null && targetSq != startSq) squareCenter(targetSq) else pointer
            val dx = endCenter.x - startCenter.x
            val dy = endCenter.y - startCenter.y
            if (dx * dx + dy * dy > (cellSizePx * 0.25f) * (cellSizePx * 0.25f)) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val arrowColor = ActiveAmber.copy(alpha = 0.88f)
                    val strokeWidth = cellSizePx * 0.16f
                    drawLine(
                        color = arrowColor,
                        start = startCenter,
                        end = endCenter,
                        strokeWidth = strokeWidth,
                        cap = StrokeCap.Round
                    )
                    val angle = atan2(dy, dx)
                    val headLen = cellSizePx * 0.42f
                    val headAngle = Math.toRadians(30.0).toFloat()
                    val p1 = Offset(
                        endCenter.x - headLen * cos(angle - headAngle),
                        endCenter.y - headLen * sin(angle - headAngle)
                    )
                    val p2 = Offset(
                        endCenter.x - headLen * cos(angle + headAngle),
                        endCenter.y - headLen * sin(angle + headAngle)
                    )
                    val headPath = Path().apply {
                        moveTo(endCenter.x, endCenter.y)
                        lineTo(p1.x, p1.y)
                        lineTo(p2.x, p2.y)
                        close()
                    }
                    drawPath(headPath, color = arrowColor)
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
