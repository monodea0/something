package com.example.maiakotlin.ui.screens

import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.maiakotlin.AppUiState
import com.example.maiakotlin.ClockState
import com.example.maiakotlin.UserPrefs
import com.example.maiakotlin.chess.*
import com.example.maiakotlin.ui.theme.*
import java.io.File
import kotlin.math.roundToInt

@Composable
@OptIn(ExperimentalSharedTransitionApi::class)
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
    onNavigateHome: () -> Unit,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope
) {
    val context = LocalContext.current
    var avatarBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(Unit) {
        BoardThemePrefs.init(context)
        UserPrefs.init(context)
        val avatarFile = File(context.filesDir, "dea_avatar.jpg")
        avatarBitmap = if (avatarFile.exists() && avatarFile.length() > 0L) {
            BitmapFactory.decodeFile(avatarFile.absolutePath)?.asImageBitmap()
        } else {
            null
        }
    }

    val username = UserPrefs.username
    val boardTheme = BoardThemePrefs.currentTheme
    val pieceRevision = BoardThemePrefs.pieceRevision
    val displayedBoard = remember(state.board.fenHistory, state.viewedPly, state.board) {
        state.board.fenHistory.getOrNull(state.viewedPly)?.let { BoardState.fromFen(it) } ?: state.board
    }

    val humanIsWhite = state.playerIsWhite
    val flipped = state.boardFlipped || !humanIsWhite

    val topIsWhite = flipped
    val bottomIsWhite = !flipped

    val topName = if (topIsWhite == humanIsWhite) username else "Maia (${state.targetElo})"
    val bottomName = if (bottomIsWhite == humanIsWhite) username else "Maia (${state.targetElo})"

    val topRating = if (topIsWhite == humanIsWhite) state.playerRating.roundToInt() else state.targetElo
    val bottomRating = if (bottomIsWhite == humanIsWhite) state.playerRating.roundToInt() else state.targetElo

    val topActive = state.board.isWhiteTurn == topIsWhite
    val bottomActive = state.board.isWhiteTurn == bottomIsWhite
    val topCaptured = remember(state.board.fenHistory, state.viewedPly, topIsWhite) {
        computeCapturedPieces(state.board.fenHistory, state.viewedPly, topIsWhite)
    }
    val bottomCaptured = remember(state.board.fenHistory, state.viewedPly, bottomIsWhite) {
        computeCapturedPieces(state.board.fenHistory, state.viewedPly, bottomIsWhite)
    }
    val topTime = if (state.timePreset.initialMillis <= 0L) {
        "∞"
    } else {
        ClockState.formatClockMillis(if (topIsWhite) state.whiteTimeMillis else state.blackTimeMillis)
    }
    val bottomTime = if (state.timePreset.initialMillis <= 0L) {
        "∞"
    } else {
        ClockState.formatClockMillis(if (bottomIsWhite) state.whiteTimeMillis else state.blackTimeMillis)
    }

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
            capturedPieces = topCaptured,
            avatarBitmap = if (topIsWhite == humanIsWhite) avatarBitmap else null,
            timeLabel = topTime,
            isActive = topActive,
            isUnlimited = state.timePreset.initialMillis <= 0L
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .then(
                    with(sharedTransitionScope) {
                        Modifier.sharedElement(
                            rememberSharedContentState(key = "main-chess-board"),
                            animatedVisibilityScope,
                            boundsTransform = { _, _ ->
                                tween(durationMillis = 480, easing = FastOutSlowInEasing)
                            }
                        )
                    }
                )
        ) {
            GameBoardGrid(
                board = displayedBoard,
                selectedSquare = state.selectedSquare.takeIf { state.viewedPly == state.board.ply },
                premoveFrom = state.premoveFrom,
                premoveTo = state.premoveTo,
                lastMove = lastMoveAt(state.board, state.viewedPly),
                animationKey = state.viewedPly,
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
            capturedPieces = bottomCaptured,
            avatarBitmap = if (bottomIsWhite == humanIsWhite) avatarBitmap else null,
            timeLabel = bottomTime,
            isActive = bottomActive,
            isUnlimited = state.timePreset.initialMillis <= 0L
        )

        Spacer(modifier = Modifier.weight(1f))

        MoveHistoryStrip(
            moves = state.board.moveHistory,
            viewedPly = state.viewedPly,
            onStepPly = onStepPly
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 28.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                enabled = state.viewedPly > 0,
                onClick = { onStepPly(-1) }
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Previous move",
                    tint = if (state.viewedPly > 0) TextPrimary else TextMuted
                )
            }
            IconButton(
                enabled = state.viewedPly < state.board.ply,
                onClick = { onStepPly(1) }
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = "Next move",
                    tint = if (state.viewedPly < state.board.ply) TextPrimary else TextMuted
                )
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
    premoveFrom: Square?,
    premoveTo: Square?,
    lastMove: Pair<Square, Square>?,
    animationKey: Int,
    flipped: Boolean,
    lightSquare: Color,
    darkSquare: Color,
    pieceSetName: String,
    pieceRevision: Int,
    onSquareTap: (Square) -> Unit
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val customBitmaps = remember(pieceSetName, pieceRevision) {
        BoardThemePrefs.loadAllCustomPieceBitmaps(context, sizePx = 128)
    }
    val moveProgress = remember { Animatable(1f) }
    LaunchedEffect(animationKey, lastMove) {
        if (lastMove != null && animationKey > 0) {
            moveProgress.snapTo(0f)
            moveProgress.animateTo(
                1f,
                animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing)
            )
        } else {
            moveProgress.snapTo(1f)
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val cellSizePx = with(density) { (maxWidth / 8).toPx() }
        Column(modifier = Modifier.fillMaxSize()) {
            for (row in 0..7) {
                val rank = if (flipped) row else 7 - row
                Row(modifier = Modifier.weight(1f)) {
                    for (col in 0..7) {
                        val file = if (flipped) 7 - col else col
                        val sq = Square(file, rank)
                        val isLight = (file + rank) % 2 == 1
                        val isSelected = selectedSquare == sq
                        val isPremoveFrom = premoveFrom == sq
                        val isPremoveTo = premoveTo == sq
                        val isLastMoveFrom = lastMove?.first == sq
                        val isLastMoveTo = lastMove?.second == sq
                        val piece = board.pieceAt(sq)
                        val moveFromColumn = lastMove?.first?.let { if (flipped) 7 - it.file else it.file }
                        val moveFromRow = lastMove?.first?.let { if (flipped) it.rank else 7 - it.rank }
                        val moveToColumn = lastMove?.second?.let { if (flipped) 7 - it.file else it.file }
                        val moveToRow = lastMove?.second?.let { if (flipped) it.rank else 7 - it.rank }
                        val translationX = if (piece != null && isLastMoveTo && moveFromColumn != null && moveToColumn != null) {
                            (moveFromColumn - moveToColumn) * cellSizePx * (1f - moveProgress.value)
                        } else {
                            0f
                        }
                        val translationY = if (piece != null && isLastMoveTo && moveFromRow != null && moveToRow != null) {
                            (moveFromRow - moveToRow) * cellSizePx * (1f - moveProgress.value)
                        } else {
                            0f
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .background(if (isLight) lightSquare else darkSquare)
                                .clickable { onSquareTap(sq) }
                                .zIndex(if (isLastMoveTo && moveProgress.value < 1f) 1f else 0f),
                            contentAlignment = Alignment.Center
                        ) {
                            when {
                                isPremoveFrom -> Box(
                                    Modifier.fillMaxSize()
                                        .background(ActiveAmber.copy(alpha = 0.32f))
                                        .border(2.dp, ActiveAmber, RoundedCornerShape(0.dp))
                                )
                                isPremoveTo -> Box(
                                    Modifier.fillMaxSize()
                                        .background(Color(0xFF72C98B).copy(alpha = 0.32f))
                                        .border(2.dp, Color(0xFF72C98B), RoundedCornerShape(0.dp))
                                )
                                isSelected -> Box(
                                    Modifier.fillMaxSize()
                                        .background(ActiveAmber.copy(alpha = 0.24f))
                                        .border(2.dp, ActiveAmber, RoundedCornerShape(0.dp))
                                )
                                isLastMoveFrom || isLastMoveTo -> Box(Modifier.fillMaxSize().background(ActiveAmber.copy(alpha = 0.18f)))
                            }
                            if (piece != null) {
                                val pieceModifier = Modifier
                                    .fillMaxSize()
                                    .padding(2.dp)
                                    .graphicsLayer {
                                        this.translationX = translationX
                                        this.translationY = translationY
                                    }
                                val customBitmap = customBitmaps[piece]
                                if (customBitmap != null) {
                                    Image(
                                        bitmap = customBitmap,
                                        contentDescription = "${if (piece.isWhite) "White" else "Black"} ${piece.role.name}",
                                        contentScale = ContentScale.Fit,
                                        modifier = pieceModifier
                                    )
                                } else {
                                    Text(
                                        text = gamePieceUnicode(piece),
                                        fontSize = 24.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (piece.isWhite) Color(0xFFFFFDF9) else Color(0xFF14110E),
                                        modifier = Modifier.graphicsLayer {
                                            this.translationX = translationX
                                            this.translationY = translationY
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

}

private fun lastMoveAt(board: BoardState, viewedPly: Int): Pair<Square, Square>? {
    if (viewedPly <= 0) return null
    val previousFen = board.fenHistory.getOrNull(viewedPly - 1) ?: return null
    val currentFen = board.fenHistory.getOrNull(viewedPly) ?: return null
    val previous = BoardState.fromFen(previousFen)
    val current = BoardState.fromFen(currentFen)
    val movedFrom = previous.pieces.entries.firstOrNull { (square, piece) ->
        current.pieceAt(square) != piece && piece.isWhite == previous.isWhiteTurn
    }?.key ?: return null
    val movingPiece = previous.pieceAt(movedFrom) ?: return null
    val movedTo = current.pieces.entries.firstOrNull { (square, piece) ->
        previous.pieceAt(square) != piece &&
            piece.isWhite == movingPiece.isWhite &&
            (piece.role == movingPiece.role || movingPiece.role == PieceRole.Pawn)
    }?.key ?: return null
    return movedFrom to movedTo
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
    capturedPieces: List<ChessPiece>,
    avatarBitmap: ImageBitmap?,
    timeLabel: String,
    isActive: Boolean,
    isUnlimited: Boolean
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f)
        ) {
            if (avatarBitmap != null) {
                Image(
                    bitmap = avatarBitmap,
                    contentDescription = "$name avatar",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                )
            } else if (name == UserPrefs.username) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(PillSurface),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = name.firstOrNull()?.uppercaseChar()?.toString() ?: "?",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = ActiveAmber
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = name,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary,
                        maxLines = 1
                    )
                    Text(text = "$rating", fontSize = 13.sp, color = TextMuted)
                }
                if (capturedPieces.isNotEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        capturedPieces.forEach { piece ->
                            Text(
                                text = gamePieceUnicode(piece),
                                fontSize = 14.sp,
                                color = ActiveAmber,
                                modifier = Modifier.padding(end = 1.dp)
                            )
                        }
                    }
                }
            }
        }

        Text(
            text = timeLabel,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = if (isActive && !isUnlimited) ActiveAmber else TextPrimary
        )
    }
}

@Composable
private fun MoveHistoryStrip(
    moves: List<String>,
    viewedPly: Int,
    onStepPly: (Int) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(PillSurface)
            .border(1.dp, PillBorder, RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = "MOVES",
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = TextMuted
        )
        if (moves.isEmpty()) {
            Text(text = "No moves yet", fontSize = 13.sp, color = TextMuted)
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                moves.forEachIndexed { index, move ->
                    val ply = index + 1
                    val moveLabel = if (index % 2 == 0) {
                        "${index / 2 + 1}. $move"
                    } else {
                        "${index / 2 + 1}... $move"
                    }
                    val selected = viewedPly == ply
                    Text(
                        text = moveLabel,
                        fontSize = 13.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) ActiveAmber else TextPrimary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (selected) ActiveAmberBg else Color.Transparent)
                            .clickable { onStepPly(ply - viewedPly) }
                            .padding(horizontal = 7.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

private fun computeCapturedPieces(
    fenHistory: List<String>,
    viewedPly: Int,
    capturerIsWhite: Boolean
): List<ChessPiece> {
    val captured = mutableListOf<ChessPiece>()
    val lastPosition = viewedPly.coerceAtMost(fenHistory.lastIndex)
    for (ply in 1..lastPosition) {
        val before = BoardState.fromFen(fenHistory[ply - 1])
        val after = BoardState.fromFen(fenHistory[ply])
        before.pieces.forEach { (square, piece) ->
            if (before.isWhiteTurn == capturerIsWhite &&
                piece.isWhite != capturerIsWhite &&
                after.pieceAt(square) != piece
            ) {
                captured.add(piece)
            }
        }
    }
    return captured.sortedByDescending { piece ->
        when (piece.role) {
            PieceRole.Queen -> 9
            PieceRole.Rook -> 5
            PieceRole.Bishop, PieceRole.Knight -> 3
            PieceRole.Pawn -> 1
            PieceRole.King -> 0
        }
    }
}
