package com.example.maiakotlin.ui.screens

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.maiakotlin.AppUiState
import com.example.maiakotlin.chess.BoardState
import com.example.maiakotlin.chess.ChessPiece
import com.example.maiakotlin.chess.PieceRole
import com.example.maiakotlin.chess.Square
import com.example.maiakotlin.engine.MaiaModelKind
import com.example.maiakotlin.ui.MaiaModelImportSection
import com.example.maiakotlin.ui.components.BoardCustomizerDialog
import com.example.maiakotlin.ui.theme.BoardThemePrefs
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipInputStream

@Composable
fun SettingsScreen(
    state: AppUiState,
    onLadderToggled: (Boolean) -> Unit,
    onImportModel: (uri: Uri, displayName: String, preferredKind: MaiaModelKind?) -> Unit = { _, _, _ -> },
    onEloChanged: (Int) -> Unit = {},
    onUnloadModel: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        BoardThemePrefs.init(context)
    }
    val boardTheme = BoardThemePrefs.currentTheme
    var showColorMixer by remember { mutableStateOf(false) }
    var pieceRevision by remember(boardTheme.pieceSetName) { mutableStateOf(0) }
    var pieceStatusText by remember(boardTheme.pieceSetName) {
        mutableStateOf(
            if (boardTheme.pieceSetName == "custom") {
                "Custom Lichess piece set active • Tap to replace"
            } else {
                "Default set (${boardTheme.pieceSetName}) • Tap to import .zip"
            }
        )
    }

    val zipPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val importedCount = importPieceSetZip(context.applicationContext, uri)
            if (importedCount > 0) {
                BoardThemePrefs.saveAndApply(context, boardTheme.copy(pieceSetName = "custom"))
                pieceRevision++
                pieceStatusText = "Imported $importedCount custom piece files (SVG/PNG)"
            } else {
                pieceStatusText = "No piece files found inside .zip (expected wp.svg..bk.svg)"
            }
        }
    }

    if (showColorMixer) {
        BoardCustomizerDialog(
            currentTheme = boardTheme,
            onThemeChanged = { updated ->
                BoardThemePrefs.saveAndApply(context, updated)
            },
            onDismiss = { showColorMixer = false }
        )
    }

    val obsidianBg = Color(0xFF0A0908)
    val amberAccent = Color(0xFFF5B041)
    val dividerColor = Color(0xFF231F1B)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(obsidianBg)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Text(
            text = "Settings",
            color = Color(0xFFF4EFEA),
            fontSize = 30.sp,
            fontWeight = FontWeight.Bold
        )

        // Live reactive mini-board preview synced with HomeScreen
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "BOARD PREVIEW",
                color = Color(0xFF9E958C),
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.4.sp
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(176.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .border(1.dp, Color(0xFF2E2822), RoundedCornerShape(16.dp))
                    .clickable { showColorMixer = true },
                contentAlignment = Alignment.Center
            ) {
                SettingsMiniBoard(
                    board = state.board,
                    lightSquare = boardTheme.lightTileColor,
                    darkSquare = boardTheme.darkTileColor,
                    pieceSetName = boardTheme.pieceSetName,
                    revision = pieceRevision,
                    modifier = Modifier
                        .size(176.dp)
                        .aspectRatio(1f)
                )
            }
        }

        // Glicko-2 Ladder toggle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text(
                    text = "Glicko-2 Ladder",
                    color = Color(0xFFF4EFEA),
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Track ratings automatically",
                    color = Color(0xFF9E958C),
                    fontSize = 13.sp
                )
            }
            Switch(
                checked = state.ladderEnabled,
                onCheckedChange = onLadderToggled,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color(0xFF14110E),
                    checkedTrackColor = amberAccent,
                    uncheckedThumbColor = Color(0xFFB7AEA4),
                    uncheckedTrackColor = Color(0xFF2B2622)
                )
            )
        }

        HorizontalDivider(color = dividerColor, thickness = 1.dp)

        // Board Tile Color Mixer row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { showColorMixer = true }
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f).padding(end = 12.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Palette,
                    contentDescription = "Board Colors",
                    tint = amberAccent,
                    modifier = Modifier.size(22.dp)
                )
                Column(modifier = Modifier.padding(start = 12.dp)) {
                    Text(
                        text = "Board Tile Colors",
                        color = Color(0xFFF4EFEA),
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Customize light & dark squares",
                        color = Color(0xFF9E958C),
                        fontSize = 13.sp
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(8.dp),
                color = Color.Transparent,
                modifier = Modifier.size(width = 44.dp, height = 28.dp)
            ) {
                Row(modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize()
                            .background(boardTheme.lightTileColor)
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize()
                            .background(boardTheme.darkTileColor)
                    )
                }
            }
        }

        HorizontalDivider(color = dividerColor, thickness = 1.dp)

        // Import Chess Pieces (.zip) row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    zipPickerLauncher.launch(
                        arrayOf(
                            "application/zip",
                            "application/x-zip-compressed",
                            "application/octet-stream",
                            "*/*"
                        )
                    )
                }
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f).padding(end = 12.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.FolderOpen,
                    contentDescription = "Import Pieces",
                    tint = amberAccent,
                    modifier = Modifier.size(22.dp)
                )
                Column(modifier = Modifier.padding(start = 12.dp)) {
                    Text(
                        text = "Import Chess Pieces",
                        color = Color(0xFFF4EFEA),
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = pieceStatusText,
                        color = Color(0xFF9E958C),
                        fontSize = 13.sp,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }

        HorizontalDivider(color = dividerColor, thickness = 1.dp)

        // Maia ONNX Model importer + Gen 1 / Maia-3 chips + adaptive Elo slider
        MaiaModelImportSection(
            activeModel = state.importedModel,
            targetElo = state.targetElo,
            isImporting = state.isImportingModel,
            statusMessage = state.modelStatusMessage,
            onImportUri = onImportModel,
            onEloChanged = onEloChanged,
            onUnloadModel = onUnloadModel
        )

        Spacer(modifier = Modifier.height(84.dp))
    }
}

@Composable
private fun SettingsMiniBoard(
    board: BoardState,
    lightSquare: Color,
    darkSquare: Color,
    pieceSetName: String,
    revision: Int,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val customBitmaps = remember(pieceSetName, revision) {
        if (pieceSetName == "custom") loadSettingsCustomPieceBitmaps(context.filesDir) else emptyMap()
    }

    Column(modifier = modifier) {
        for (row in 0..7) {
            val rank = 7 - row
            Row(modifier = Modifier.weight(1f)) {
                for (col in 0..7) {
                    val sq = Square(col, rank)
                    val isLight = (col + rank) % 2 == 1
                    val piece = board.pieceAt(sq)

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .background(if (isLight) lightSquare else darkSquare),
                        contentAlignment = Alignment.Center
                    ) {
                        if (piece != null) {
                            val code = settingsPieceCode(piece)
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
                                    text = settingsPieceUnicode(piece),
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

private fun settingsPieceCode(piece: ChessPiece): String {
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

private fun loadSettingsCustomPieceBitmaps(filesDir: File): Map<String, ImageBitmap> {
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

private fun settingsPieceUnicode(piece: ChessPiece): String = when (piece.role) {
    PieceRole.King -> if (piece.isWhite) "♔" else "♚"
    PieceRole.Queen -> if (piece.isWhite) "♕" else "♛"
    PieceRole.Rook -> if (piece.isWhite) "♖" else "♜"
    PieceRole.Bishop -> if (piece.isWhite) "♗" else "♝"
    PieceRole.Knight -> if (piece.isWhite) "♘" else "♞"
    PieceRole.Pawn -> if (piece.isWhite) "♙" else "♟"
}

private fun importPieceSetZip(context: android.content.Context, zipUri: Uri): Int {
    val destDir = File(context.filesDir, "piece_sets/custom").apply {
        if (exists()) deleteRecursively()
        mkdirs()
    }
    var imported = 0
    val supportedExtensions = listOf(".svg", ".png", ".webp", ".jpg")

    runCatching {
        context.contentResolver.openInputStream(zipUri)?.use { inputStream ->
            ZipInputStream(inputStream).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory) {
                        val lower = File(entry.name).name.lowercase()
                        if (supportedExtensions.any { lower.endsWith(it) }) {
                            val outFile = File(destDir, lower)
                            FileOutputStream(outFile).use { out ->
                                zip.copyTo(out)
                            }
                            imported++
                        }
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }
        }
    }
    return imported
}