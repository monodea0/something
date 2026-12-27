package com.example.maiakotlin.ui.screens

import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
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
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.delay

private data class BoardArrow(
    val from: Square,
    val to: Square,
    val color: Color
)

private val ArrowPalette = listOf(
    Color(0xE0E5A93C), // Amber
    Color(0xD965B88A), // Muted green
    Color(0xD96C9BD2)  // Slate blue
)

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

    val hudAlpha = remember { Animatable(0f) }
    val hudOffsetY = remember { Animatable(10f) }
    LaunchedEffect(Unit) {
        delay(60)
        hudAlpha.animateTo(1f, tween(durationMillis = 220, easing = FastOutSlowInEasing))
    }
    LaunchedEffect(Unit) {
        delay(60)
        hudOffsetY.animateTo(0f, tween(durationMillis = 240, easing = FastOutSlowInEasing))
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

    val topName = when {
        state.spectatorMode -> if (topIsWhite) "Maia (${state.spectatorWhiteElo})" else "Maia (${state.spectatorBlackElo})"
        topIsWhite == humanIsWhite -> username
        else -> "Maia (${state.targetElo})"
    }
    val bottomName = when {
        state.spectatorMode -> if (bottomIsWhite) "Maia (${state.spectatorWhiteElo})" else "Maia (${state.spectatorBlackElo})"
        bottomIsWhite == humanIsWhite -> username
        else -> "Maia (${state.targetElo})"
    }

    val topRating = when {
        state.spectatorMode -> if (topIsWhite) state.spectatorWhiteElo else state.spectatorBlackElo
        topIsWhite == humanIsWhite -> state.playerRating.roundToInt()
        else -> state.targetElo
    }
    val bottomRating = when {
        state.spectatorMode -> if (bottomIsWhite) state.spectatorWhiteElo else state.spectatorBlackElo
        bottomIsWhite == humanIsWhite -> state.playerRating.roundToInt()
        else -> state.targetElo
    }

    val topActive = state.board.isWhiteTurn == topIsWhite
    val bottomActive = state.board.isWhiteTurn == bottomIsWhite
    val topCaptured = remember(state.board.fenHistory, state.viewedPly, topIsWhite) {
        computeCapturedPieces(state.board.fenHistory, state.viewedPly, topIsWhite)
    }
    val bottomCaptured = remember(state.board.fenHistory, state.viewedPly, bottomIsWhite) {
        computeCapturedPieces(state.board.fenHistory, state.viewedPly, bottomIsWhite)
    }
    val topTime = if (state.timePreset.initialMillis <= 0L || state.spectatorMode) {
        "∞"
    } else {
        ClockState.formatClockMillis(if (topIsWhite) state.whiteTimeMillis else state.blackTimeMillis)
    }
    val bottomTime = if (state.timePreset.initialMillis <= 0L || state.spectatorMode) {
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
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .graphicsLayer {
                    alpha = hudAlpha.value
                    translationY = -hudOffsetY.value
                },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                IconButton(onClick = onNavigateHome) {
                    Icon(Icons.Rounded.Home, contentDescription = "Home", tint = TextPrimary)
                }
                Text(
                    text = if (state.spectatorMode) {
                        "Bot Battle ${state.spectatorWhiteElo} vs ${state.spectatorBlackElo}"
                    } else {
                        "Maia ${state.targetElo}"
                    },
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                IconButton(onClick = onFlipBoard) {
                    Icon(Icons.Rounded.SwapVert, contentDescription = "Flip board", tint = TextPrimary)
                }
                if (!state.spectatorMode) {
                    IconButton(onClick = onOfferDraw) {
                        Icon(Icons.Rounded.Handshake, contentDescription = "Offer draw", tint = TextPrimary)
                    }
                    IconButton(onClick = onResign) {
                        Icon(Icons.Rounded.Flag, contentDescription = "Resign", tint = TextPrimary)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        FloatingPlayerClockRow(
            name = topName,
            rating = topRating,
            capturedPieces = topCaptured,
            avatarBitmap = if (!state.spectatorMode && topIsWhite == humanIsWhite) avatarBitmap else null,
            timeLabel = topTime,
            isActive = topActive,
            isUnlimited = state.timePreset.initialMillis <= 0L || state.spectatorMode,
            hudAlpha = hudAlpha.value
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
                                tween(durationMillis = 360, easing = FastOutSlowInEasing)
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
                lastMove = lastMoveAt(state.board, state.viewedPly, state.board.ply),
                animationKey = state.viewedPly,
                viewedPly = state.viewedPly,
                boardPly = state.board.ply,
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
            avatarBitmap = if (!state.spectatorMode && bottomIsWhite == humanIsWhite) avatarBitmap else null,
            timeLabel = bottomTime,
            isActive = bottomActive,
            isUnlimited = state.timePreset.initialMillis <= 0L || state.spectatorMode,
            hudAlpha = hudAlpha.value
        )

        Spacer(modifier = Modifier.weight(1f))

        MoveHistoryStrip(
            moves = state.board.moveHistory,
            viewedPly = state.viewedPly,
            onStepPly = onStepPly,
            hudAlpha = hudAlpha.value
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 28.dp, vertical = 14.dp)
                .graphicsLayer {
                    alpha = hudAlpha.value
                    translationY = hudOffsetY.value
                },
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
            IconButton(enabled = !state.spectatorMode, onClick = onTakeback) {
                Icon(
                    Icons.AutoMirrored.Rounded.Undo,
                    contentDescription = "Takeback",
                    tint = if (!state.spectatorMode) TextPrimary else TextMuted
                )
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

    if (state.gameResult != null && !state.gameActive && !state.spectatorMode) {
        GameOverOverlay(
            state = state,
            onClose = onNavigateHome,
            animatedVisibilityScope = animatedVisibilityScope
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
    viewedPly: Int,
    boardPly: Int,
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

    val boardEntrance = remember { Animatable(0.97f) }
    LaunchedEffect(Unit) {
        boardEntrance.animateTo(1f, tween(durationMillis = 240, easing = FastOutSlowInEasing))
    }

    val moveProgress = remember(animationKey, lastMove) {
        Animatable(if (lastMove != null && animationKey > 0) 0f else 1f)
    }
    LaunchedEffect(animationKey, lastMove) {
        if (lastMove != null && animationKey > 0) {
            val duration = if (viewedPly == boardPly) 170 else 130
            moveProgress.animateTo(
                1f,
                animationSpec = tween(durationMillis = duration, easing = FastOutSlowInEasing)
            )
        } else {
            moveProgress.snapTo(1f)
        }
    }

    var dragStartSquare by remember { mutableStateOf<Square?>(null) }
    var dragPointerOffset by remember { mutableStateOf<Offset?>(null) }
    var lingeringArrows by remember { mutableStateOf<List<BoardArrow>>(emptyList()) }
    var arrowColorIndex by remember { mutableStateOf(0) }

    val legalTargets = remember(selectedSquare, board, viewedPly) {
        if (selectedSquare == null) emptySet()
        else ChessRules.generateLegalMovesFrom(board, selectedSquare)
            .asSequence()
            .map { it.to }
            .toSet()
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                scaleX = boardEntrance.value
                scaleY = boardEntrance.value
            }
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
                .graphicsLayer { clip = true }
                .pointerInput(board, flipped, viewedPly) {
                    detectDragGestures(
                        onDragStart = { startOffset ->
                            dragStartSquare = offsetToSquare(startOffset)
                            dragPointerOffset = startOffset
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
                                val existingIdx = lingeringArrows.indexOfFirst { it.from == startSq && it.to == endSq }
                                lingeringArrows = if (existingIdx >= 0) {
                                    lingeringArrows.filterIndexed { idx, _ -> idx != existingIdx }
                                } else {
                                    val color = ArrowPalette[arrowColorIndex % ArrowPalette.size]
                                    arrowColorIndex = (arrowColorIndex + 1) % ArrowPalette.size
                                    lingeringArrows + BoardArrow(startSq, endSq, color)
                                }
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
                        val isSelected = selectedSquare == sq
                        val isPremoveFrom = premoveFrom == sq
                        val isPremoveTo = premoveTo == sq
                        val isLastMoveFrom = lastMove?.first == sq
                        val isLastMoveTo = lastMove?.second == sq
                        val isLegalTarget = sq in legalTargets
                        val piece = board.pieceAt(sq)
                        val moveFromColumn = lastMove?.first?.let { if (flipped) 7 - it.file else it.file }
                        val moveFromRow = lastMove?.first?.let { if (flipped) it.rank else 7 - it.rank }
                        val moveToColumn = lastMove?.second?.let { if (flipped) 7 - it.file else it.file }
                        val moveToRow = lastMove?.second?.let { if (flipped) it.rank else 7 - it.rank }
                        val selectedProgress by animateFloatAsState(
                            targetValue = if (isSelected) 1f else 0f,
                            animationSpec = tween(durationMillis = 90, easing = FastOutSlowInEasing),
                            label = "selected-square"
                        )
                        val legalProgress by animateFloatAsState(
                            targetValue = if (isLegalTarget) 1f else 0f,
                            animationSpec = tween(durationMillis = 110, easing = FastOutSlowInEasing),
                            label = "legal-move-dot"
                        )

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .background(if (isLight) lightSquare else darkSquare)
                                .clickable {
                                    lingeringArrows = emptyList()
                                    onSquareTap(sq)
                                }
                                .zIndex(if (isLastMoveTo) 1f else 0f),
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
                                        .graphicsLayer { alpha = selectedProgress }
                                        .background(ActiveAmber.copy(alpha = 0.24f * selectedProgress))
                                        .border(2.dp, ActiveAmber.copy(alpha = selectedProgress), RoundedCornerShape(0.dp))
                                )
                                isLastMoveFrom || isLastMoveTo -> Box(Modifier.fillMaxSize().background(ActiveAmber.copy(alpha = 0.18f)))
                            }
                            if (isLegalTarget) {
                                Box(
                                    modifier = Modifier
                                        .size(16.dp)
                                        .graphicsLayer {
                                            alpha = legalProgress
                                            scaleX = 0.4f + (0.6f * legalProgress)
                                            scaleY = 0.4f + (0.6f * legalProgress)
                                        }
                                        .clip(CircleShape)
                                        .background(Color(0x886F6A63))
                                        .zIndex(2f)
                                )
                            }
                            if (piece != null) {
                                val pieceModifier = Modifier
                                    .fillMaxSize()
                                    .padding(2.dp)
                                    .graphicsLayer {
                                        if (isLastMoveTo && moveFromColumn != null && moveToColumn != null) {
                                            this.translationX =
                                                (moveFromColumn - moveToColumn) * cellSizePx * (1f - moveProgress.value)
                                        }
                                        if (isLastMoveTo && moveFromRow != null && moveToRow != null) {
                                            this.translationY =
                                                (moveFromRow - moveToRow) * cellSizePx * (1f - moveProgress.value)
                                        }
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
                                        modifier = pieceModifier
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Overlay sits outside the Column so it aligns strictly with the 8x8 board bounds.
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .zIndex(20f)
        ) {
            val strokeWidth = cellSizePx * 0.16f
            val headLen = cellSizePx * 0.42f
            val headAngle = Math.toRadians(30.0).toFloat()

            fun drawArrow(startCenter: Offset, endCenter: Offset, color: Color) {
                val dx = endCenter.x - startCenter.x
                val dy = endCenter.y - startCenter.y
                if (dx * dx + dy * dy <= (cellSizePx * 0.25f) * (cellSizePx * 0.25f)) return
                drawLine(
                    color = color,
                    start = startCenter,
                    end = endCenter,
                    strokeWidth = strokeWidth,
                    cap = StrokeCap.Round
                )
                val angle = atan2(dy, dx)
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
                drawPath(headPath, color = color)
            }

            lingeringArrows.forEach { arrow ->
                drawArrow(squareCenter(arrow.from), squareCenter(arrow.to), arrow.color)
            }

            val startSq = dragStartSquare
            val pointer = dragPointerOffset
            if (startSq != null && pointer != null) {
                val targetSq = offsetToSquare(pointer)
                val endCenter = if (targetSq != null && targetSq != startSq) squareCenter(targetSq) else pointer
                val previewColor = ArrowPalette[arrowColorIndex % ArrowPalette.size]
                drawArrow(squareCenter(startSq), endCenter, previewColor)
            }
        }
    }
}

private fun lastMoveAt(board: BoardState, viewedPly: Int, boardPly: Int): Pair<Square, Square>? {
    if (viewedPly <= 0) return null
    val movePly = if (viewedPly < boardPly) viewedPly + 1 else viewedPly
    val previousFen = board.fenHistory.getOrNull(movePly - 1) ?: return null
    val currentFen = board.fenHistory.getOrNull(movePly) ?: return null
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
    return if (viewedPly < boardPly) movedTo to movedFrom else movedFrom to movedTo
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
    isUnlimited: Boolean,
    hudAlpha: Float
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .graphicsLayer { alpha = hudAlpha },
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
    onStepPly: (Int) -> Unit,
    hudAlpha: Float
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(PillSurface)
            .border(1.dp, PillBorder, RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .graphicsLayer { alpha = hudAlpha },
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = "MOVES",
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = TextMuted
        )
        AnimatedVisibility(visible = moves.isEmpty()) {
            Text(text = "No moves yet", fontSize = 13.sp, color = TextMuted)
        }
        if (moves.isNotEmpty()) {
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
                    val chipProgress = remember(moveLabel) { Animatable(0f) }
                    LaunchedEffect(moveLabel) {
                        chipProgress.animateTo(
                            1f,
                            animationSpec = tween(durationMillis = 140, easing = FastOutSlowInEasing)
                        )
                    }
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
                            .graphicsLayer {
                                alpha = chipProgress.value
                                scaleX = 0.9f + (0.1f * chipProgress.value)
                                scaleY = 0.9f + (0.1f * chipProgress.value)
                            }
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

@Composable
private fun GameOverOverlay(
    state: AppUiState,
    onClose: () -> Unit,
    animatedVisibilityScope: AnimatedVisibilityScope
) {
    val result = state.gameResult ?: return
    val isDraw = result == GameResult.Draw

    val playerWon: Boolean? = when (result) {
        GameResult.WhiteWins -> if (state.playerIsWhite) true else false
        GameResult.BlackWins -> if (!state.playerIsWhite) true else false
        GameResult.Draw -> null
    }

    val losingSideIsWhite = if (isDraw) false else (state.playerIsWhite != (playerWon == true))
    val losingKingChar = if (losingSideIsWhite) "♔" else "♚"
    val losingKingColor = if (losingSideIsWhite) Color(0xFFFFFDF9) else Color(0xFF14110E)

    val resultText = when {
        isDraw -> "Draw"
        playerWon == true -> "You Win!"
        else -> "You Lose!"
    }
    val resultColor = when {
        isDraw -> ActiveAmber
        playerWon == true -> Color(0xFF72C98B)
        else -> Color(0xFFE05252)
    }

    val previousElo = state.previousPlayerRating.roundToInt()
    val updatedElo = state.playerRating.roundToInt()
    val eloChanged = previousElo != updatedElo

    val arrowScale by animateFloatAsState(
        targetValue = if (eloChanged) 1.3f else 1.0f,
        animationSpec = tween(durationMillis = 600, easing = FastOutSlowInEasing),
        label = "elo-arrow"
    )

    AnimatedVisibility(
        visible = true,
        enter = fadeIn(animationSpec = tween(durationMillis = 400)),
        exit = fadeOut(animationSpec = tween(durationMillis = 300))
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.55f))
                .zIndex(200f),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = resultText,
                    fontSize = 34.sp,
                    fontWeight = FontWeight.Bold,
                    color = resultColor
                )

                if (!isDraw) {
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = losingKingChar,
                        fontSize = 96.sp,
                        color = losingKingColor,
                        modifier = Modifier.graphicsLayer(rotationZ = 90f)
                    )
                    Text(
                        text = "Losing king down",
                        fontSize = 13.sp,
                        color = TextMuted
                    )
                }

                Spacer(modifier = Modifier.height(32.dp))

                Row(
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(horizontalAlignment = Alignment.End) {
                        Text(text = "Maia", fontSize = 14.sp, color = TextMuted)
                        Text(
                            text = "${state.targetElo}",
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                    }

                    Spacer(modifier = Modifier.width(10.dp))

                    Text(
                        text = "→",
                        fontSize = 30.sp,
                        color = ActiveAmber,
                        modifier = Modifier
                            .graphicsLayer { scaleX = arrowScale; scaleY = arrowScale }
                            .padding(vertical = 4.dp)
                    )

                    Spacer(modifier = Modifier.width(10.dp))

                    Column(horizontalAlignment = Alignment.Start) {
                        Text(text = "You", fontSize = 14.sp, color = TextMuted)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "$previousElo",
                                fontSize = 22.sp,
                                color = if (eloChanged) TextMuted else TextPrimary
                            )
                            Text(
                                text = " → $updatedElo",
                                fontSize = 22.sp,
                                fontWeight = if (eloChanged) FontWeight.Bold else FontWeight.Normal,
                                color = if (eloChanged) ActiveAmber else TextPrimary
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(40.dp))

                Button(
                    onClick = onClose,
                    modifier = Modifier.width(120.dp)
                ) {
                    Text("Back to Menu", color = TextPrimary)
                }
            }
        }
    }
}
