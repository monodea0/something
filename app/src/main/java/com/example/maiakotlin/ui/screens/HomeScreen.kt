package com.example.maiakotlin.ui.screens

import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.maiakotlin.AppUiState
import com.example.maiakotlin.chess.*
import com.example.maiakotlin.ui.theme.*
import java.io.File
import kotlin.math.roundToInt

@Composable
fun HomeScreen(
    state: AppUiState,
    onSideChanged: (PlayerSide) -> Unit,
    onEloChanged: (Int) -> Unit,
    onTimePresetChanged: (TimePreset) -> Unit,
    onLadderToggled: (Boolean) -> Unit,
    onStartGame: () -> Unit,
    onOpenAnalysis: () -> Unit = {}
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        BoardThemePrefs.init(context)
    }
    val boardTheme = BoardThemePrefs.currentTheme

    val quickPresets = listOf(
        TimePreset.Bullet1_0,
        TimePreset.Blitz3_2,
        TimePreset.Blitz5_0,
        TimePreset.Rapid10_0,
        TimePreset.Classical15_10,
        TimePreset.Unlimited
    )

    var previewedGameId by remember { mutableStateOf<String?>(null) }
    val previewedGame = state.recentGames.find { it.id == previewedGameId }
    val miniBoardState = remember(previewedGame?.fen) {
        if (previewedGame != null) {
            runCatching { BoardState.fromFen(previewedGame.fen) }.getOrElse { BoardState.initial() }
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
        // Header + Clickable Rated / Unrated pill
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Maia",
                    fontSize = 34.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary,
                    letterSpacing = (-1).sp
                )
                Text(
                    text = if (state.ladderEnabled) {
                        "Glicko-2 • ${state.playerRating.roundToInt()}"
                    } else {
                        "Custom • ${state.targetElo}"
                    },
                    fontSize = 13.sp,
                    color = TextMuted
                )
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(24.dp))
                    .background(if (state.ladderEnabled) ActiveAmberBg else PillSurface)
                    .border(
                        width = 1.dp,
                        color = if (state.ladderEnabled) ActiveAmber else PillBorder,
                        shape = RoundedCornerShape(24.dp)
                    )
                    .clickable { onLadderToggled(!state.ladderEnabled) }
                    .padding(horizontal = 18.dp, vertical = 10.dp)
            ) {
                Text(
                    text = if (state.ladderEnabled) "Rated" else "Unrated",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (state.ladderEnabled) ActiveAmber else TextPrimary
                )
            }
        }

        // Expanding slider when switched to Unrated
        AnimatedVisibility(
            visible = !state.ladderEnabled,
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

        // Side Selector Row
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

        // Split Row: Vertical Glassmorphic Time Controls + Mini Board & Analysis Button
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.Top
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

            // Right side: Clean Mini Board (no play button overlay) + Analysis button below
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
                        text = if (previewedGame != null) "END PREVIEW" else "TAP TO PLAY",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (previewedGame != null) ActiveAmber else TextMuted,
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
                        .clip(RoundedCornerShape(16.dp))
                        .border(
                            width = 1.5.dp,
                            color = if (previewedGame != null) ActiveAmber.copy(alpha = 0.7f) else PillBorder,
                            shape = RoundedCornerShape(16.dp)
                        )
                        .clickable { onStartGame() }
                ) {
                    MiniBoardPreview(
                        board = miniBoardState,
                        flipped = state.sideChoice == PlayerSide.Black,
                        lightSquare = boardTheme.lightTileColor,
                        darkSquare = boardTheme.darkTileColor,
                        pieceSetName = boardTheme.pieceSetName
                    )
                }

                if (previewedGame != null) {
                    Text(
                        text = "${previewedGame.title} • ${previewedGame.resultLabel}",
                        fontSize = 12.sp,
                        color = TextMuted
                    )
                }

                // Placeholder Analysis button filling the space under the mini board
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(glassBrush)
                        .border(1.dp, glassBorderBrush, RoundedCornerShape(16.dp))
                        .clickable { onOpenAnalysis() },
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Analytics,
                            contentDescription = "Analysis",
                            tint = ActiveAmber,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Analysis",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TextPrimary
                        )
                    }
                }
            }
        }

        // Game History Section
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

@Composable
private fun MiniBoardPreview(
    board: BoardState,
    flipped: Boolean,
    lightSquare: Color,
    darkSquare: Color,
    pieceSetName: String
) {
    val context = LocalContext.current
    val customBitmaps = remember(pieceSetName) {
        if (pieceSetName == "custom") loadCustomPieceBitmaps(context.filesDir) else emptyMap()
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
                            val code = pieceCode(piece)
                            val customBitmap = customBitmaps[code]
                            if (customBitmap != null) {
                                Image(
                                    bitmap = customBitmap,
                                    contentDescription = code,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(2.dp)
                                )
                            } else {
                                Text(
                                    text = miniPieceUnicode(piece),
                                    fontSize = 14.sp,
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

private fun pieceCode(piece: ChessPiece): String {
    val side = if (piece.isWhite) "w" else "b"
    val role = when (piece.role) {
        PieceRole.King -> "k"
        PieceRole.Queen -> "q"
        PieceRole.Rook -> "r"
        PieceRole.Bishop -> "b"
        PieceRole.Knight -> "n"
        PieceRole.Pawn -> "p"
    }
    return "$side$role"
}

private fun loadCustomPieceBitmaps(filesDir: File): Map<String, ImageBitmap> {
    val dir = File(filesDir, "piece_sets/custom")
    if (!dir.exists() || !dir.isDirectory) return emptyMap()
    val codes = listOf("wk", "wq", "wr", "wb", "wn", "wp", "bk", "bq", "br", "bb", "bn", "bp")
    val extensions = listOf("png", "webp", "jpg")
    val result = mutableMapOf<String, ImageBitmap>()
    for (code in codes) {
        for (ext in extensions) {
            val file = File(dir, "$code.$ext")
            if (file.exists()) {
                val bmp = runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
                if (bmp != null) {
                    result[code] = bmp.asImageBitmap()
                    break
                }
            }
        }
    }
    return result
}

private fun miniPieceUnicode(piece: ChessPiece): String = when (piece.role) {
    PieceRole.King -> if (piece.isWhite) "♔" else "♚"
    PieceRole.Queen -> if (piece.isWhite) "♕" else "♛"
    PieceRole.Rook -> if (piece.isWhite) "♖" else "♜"
    PieceRole.Bishop -> if (piece.isWhite) "♗" else "♝"
    PieceRole.Knight -> if (piece.isWhite) "♘" else "♞"
    PieceRole.Pawn -> if (piece.isWhite) "♙" else "♟"
}