package com.example.maiakotlin.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.maiakotlin.AppUiState
import com.example.maiakotlin.AppViewModel
import com.example.maiakotlin.R
import com.example.maiakotlin.chess.BoardState
import com.example.maiakotlin.chess.ChessPiece
import com.example.maiakotlin.chess.PieceRole
import com.example.maiakotlin.chess.Square
import com.example.maiakotlin.engine.MaiaModelKind
import com.example.maiakotlin.ui.theme.*

@Composable
fun SettingsScreen(
    state: AppUiState,
    onLadderToggled: (Boolean) -> Unit,
    onImportModel: (Uri, String, MaiaModelKind?) -> Unit,
    onEloChanged: (Int) -> Unit,
    onUnloadModel: () -> Unit,
    onExportPgnZip: (() -> Unit)? = null,
    onBoardColorsChanged: ((Color, Color) -> Unit)? = null,
    onImportPieces: ((Uri, String) -> Unit)? = null
) {
    val context = LocalContext.current
    val vm: AppViewModel = viewModel()

    LaunchedEffect(Unit) {
        BoardThemePrefs.init(context)
    }

    val theme = BoardThemePrefs.currentTheme
    val pieceRevision = BoardThemePrefs.pieceRevision
    val pieceSetLabel = BoardThemePrefs.pieceSetLabel

    var selectedKind by remember { mutableStateOf<MaiaModelKind?>(null) }
    var showColorMixer by remember { mutableStateOf(false) }
    var mixerTab by remember { mutableIntStateOf(0) } // 0 = Light Tiles, 1 = Dark Tiles

    // Draft colors inside the mixer dialog, synced from BoardThemePrefs when opened
    var draftLight by remember { mutableStateOf(theme.lightTileColor) }
    var draftDark by remember { mutableStateOf(theme.darkTileColor) }

    val previewBoard = remember { BoardState.initial() }
    val customBitmaps = remember(theme.pieceSetName, pieceRevision) {
        BoardThemePrefs.loadAllCustomPieceBitmaps(context, sizePx = 128)
    }

    val exportZipAction = onExportPgnZip ?: {
        val zipFile = vm.exportPgnHistoryZip(context)
        if (zipFile == null || !zipFile.exists()) {
            Toast.makeText(context, "No PGNs to export", Toast.LENGTH_SHORT).show()
        } else {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                zipFile
            )
            val share = Intent(Intent.ACTION_SEND).apply {
                type = "application/zip"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(share, "Share PGN History ZIP"))
        }
    }

    val modelPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val name = uri.lastPathSegment?.substringAfterLast('/') ?: "maia_model.onnx"
            onImportModel(uri, name, selectedKind)
        }
    }

    val piecePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val name = uri.lastPathSegment?.substringAfterLast('/') ?: "pieces.zip"
            val result = BoardThemePrefs.importPieceSetFromUri(context, uri, name)
            Toast.makeText(context, result.message, Toast.LENGTH_SHORT).show()
            onImportPieces?.invoke(uri, name)
        }
    }

    fun openMixer() {
        draftLight = BoardThemePrefs.currentTheme.lightTileColor
        draftDark = BoardThemePrefs.currentTheme.darkTileColor
        mixerTab = 0
        showColorMixer = true
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_maia_pawn),
                    contentDescription = "Maia Pawn",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .border(1.dp, ActiveAmber, RoundedCornerShape(10.dp))
                )
                Text(
                    text = "Settings",
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
            }
        }

        // Board Preview (shares BoardThemePrefs colors & custom pieces with HomeScreen & ChessBoardView)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "BOARD PREVIEW",
                    fontSize = 11.sp,
                    letterSpacing = 1.2.sp,
                    color = TextMuted
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(184.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(PillSurface)
                        .border(1.dp, PillBorder, RoundedCornerShape(18.dp))
                        .clickable { openMixer() },
                    contentAlignment = Alignment.Center
                ) {
                    SettingsMiniBoard(
                        board = previewBoard,
                        lightSquare = theme.lightTileColor,
                        darkSquare = theme.darkTileColor,
                        customBitmaps = customBitmaps,
                        modifier = Modifier.size(160.dp)
                    )
                }
            }
        }

        // Glicko-2 Ladder
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(PillSurface)
                    .border(1.dp, PillBorder, RoundedCornerShape(16.dp))
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Glicko-2 Ladder", fontWeight = FontWeight.SemiBold, color = TextPrimary)
                    Text("Track ratings automatically", fontSize = 12.sp, color = TextMuted)
                }
                Switch(
                    checked = state.ladderEnabled,
                    onCheckedChange = onLadderToggled
                )
            }
        }

        // Board Tile Colors
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(PillSurface)
                    .border(1.dp, PillBorder, RoundedCornerShape(16.dp))
                    .clickable { openMixer() }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Icon(Icons.Rounded.Palette, contentDescription = null, tint = ActiveAmber)
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text("Board Tile Colors", fontWeight = FontWeight.SemiBold, color = TextPrimary)
                    Text("Customize light & dark squares", fontSize = 12.sp, color = TextMuted)
                }
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .border(1.dp, PillBorder, RoundedCornerShape(8.dp))
                ) {
                    Box(Modifier.size(width = 24.dp, height = 28.dp).background(theme.lightTileColor))
                    Box(Modifier.size(width = 24.dp, height = 28.dp).background(theme.darkTileColor))
                }
            }
        }

        // Import Chess Pieces (SVG, PNG, ZIP, etc.)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(PillSurface)
                    .border(1.dp, PillBorder, RoundedCornerShape(16.dp))
                    .clickable {
                        piecePicker.launch(
                            arrayOf(
                                "image/svg+xml",
                                "image/png",
                                "application/zip",
                                "*/*"
                            )
                        )
                    }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Icon(Icons.Rounded.Folder, contentDescription = null, tint = ActiveAmber)
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text("Import Chess Pieces", fontWeight = FontWeight.SemiBold, color = TextPrimary)
                    Text(pieceSetLabel, fontSize = 12.sp, color = TextMuted)
                }
                if (theme.pieceSetName == "custom") {
                    TextButton(
                        onClick = {
                            BoardThemePrefs.resetToDefaultPieces(context)
                            Toast.makeText(context, "Reset to default pieces", Toast.LENGTH_SHORT).show()
                        }
                    ) {
                        Text("Reset", color = ActiveAmber, fontSize = 12.sp)
                    }
                }
            }
        }

        // Export PGN History (.zip)
        item {
            Button(
                onClick = exportZipAction,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ActiveAmberBg,
                    contentColor = ActiveAmber
                )
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_maia_pawn),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(24.dp)
                        .clip(RoundedCornerShape(6.dp))
                )
                Spacer(Modifier.width(10.dp))
                Text("Export PGN History (.zip)", fontWeight = FontWeight.Bold)
            }
        }

        // Maia ONNX Model
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(PillSurface)
                    .border(1.dp, PillBorder, RoundedCornerShape(16.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Maia ONNX Model", fontWeight = FontWeight.SemiBold, color = TextPrimary)
                Text(
                    text = state.importedModel?.let { "${it.fileName} (${it.kind.displayName})" }
                        ?: "No Maia model installed — import a .onnx file to play",
                    fontSize = 12.sp,
                    color = TextMuted
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(null to "Auto", MaiaModelKind.MAIA_1 to "Maia-1", MaiaModelKind.MAIA_3 to "Maia-3")
                        .forEach { (kind, label) ->
                            val active = selectedKind == kind
                            FilterChip(
                                selected = active,
                                onClick = { selectedKind = kind },
                                label = { Text(label) }
                            )
                        }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { modelPicker.launch(arrayOf("*/*")) },
                        enabled = !state.isImportingModel,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ActiveAmber,
                            contentColor = ObsidianBg
                        )
                    ) {
                        Icon(Icons.Rounded.FileOpen, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(if (state.isImportingModel) "Importing..." else "Import .onnx")
                    }
                    if (state.importedModel != null) {
                        OutlinedButton(onClick = onUnloadModel) {
                            Text("Unload")
                        }
                    }
                }

                Text(
                    text = "Maia Target Elo: ${state.targetElo}",
                    fontSize = 13.sp,
                    color = TextPrimary
                )
                Slider(
                    value = state.targetElo.toFloat(),
                    onValueChange = { onEloChanged(it.toInt()) },
                    valueRange = 1100f..1900f
                )
            }
        }
    }

    if (showColorMixer) {
        val activeColor = if (mixerTab == 0) draftLight else draftDark
        val presets = listOf(
            Color(0xFF4A4238) to Color(0xFF231F1C),
            Color(0xFFF0D9B5) to Color(0xFFB58863),
            Color(0xFFDEE3E6) to Color(0xFF8CA2AD),
            Color(0xFFEEEED2) to Color(0xFF769656),
            Color(0xFFD0D5DD) to Color(0xFF475467)
        )

        AlertDialog(
            onDismissRequest = { showColorMixer = false },
            containerColor = PillSurface,
            title = { Text("Board Color Mixer", color = ActiveAmber, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(64.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .border(1.dp, PillBorder, RoundedCornerShape(10.dp))
                    ) {
                        val cols = 8
                        val rows = 2
                        val w = size.width / cols
                        val h = size.height / rows
                        for (r in 0 until rows) {
                            for (c in 0 until cols) {
                                val isLight = (r + c) % 2 == 0
                                drawRect(
                                    color = if (isLight) draftLight else draftDark,
                                    topLeft = Offset(c * w, r * h),
                                    size = Size(w, h)
                                )
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Light Tiles", "Dark Tiles").forEachIndexed { idx, label ->
                            Button(
                                onClick = { mixerTab = idx },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (mixerTab == idx) ActiveAmber else ObsidianBg,
                                    contentColor = if (mixerTab == idx) ObsidianBg else TextPrimary
                                )
                            ) {
                                Text(label, maxLines = 1)
                            }
                        }
                    }

                    fun updateChannel(r: Float? = null, g: Float? = null, b: Float? = null) {
                        val next = Color(
                            red = (r ?: activeColor.red).coerceIn(0f, 1f),
                            green = (g ?: activeColor.green).coerceIn(0f, 1f),
                            blue = (b ?: activeColor.blue).coerceIn(0f, 1f)
                        )
                        if (mixerTab == 0) draftLight = next else draftDark = next
                    }

                    Slider(value = activeColor.red, onValueChange = { updateChannel(r = it) })
                    Slider(value = activeColor.green, onValueChange = { updateChannel(g = it) })
                    Slider(value = activeColor.blue, onValueChange = { updateChannel(b = it) })

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        presets.forEach { (l, d) ->
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .border(1.dp, PillBorder, CircleShape)
                                    .clickable {
                                        draftLight = l
                                        draftDark = d
                                    }
                            ) {
                                Row(Modifier.fillMaxSize()) {
                                    Box(Modifier.weight(1f).fillMaxHeight().background(l))
                                    Box(Modifier.weight(1f).fillMaxHeight().background(d))
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val updated = BoardThemePrefs.currentTheme.copy(
                            lightTileColor = draftLight,
                            darkTileColor = draftDark
                        )
                        BoardThemePrefs.saveAndApply(context, updated)
                        onBoardColorsChanged?.invoke(draftLight, draftDark)
                        showColorMixer = false
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ActiveAmber,
                        contentColor = ObsidianBg
                    )
                ) {
                    Text("Apply")
                }
            },
            dismissButton = {
                TextButton(onClick = { showColorMixer = false }) {
                    Text("Cancel", color = TextPrimary)
                }
            }
        )
    }
}

@Composable
private fun SettingsMiniBoard(
    board: BoardState,
    lightSquare: Color,
    darkSquare: Color,
    customBitmaps: Map<ChessPiece, ImageBitmap>,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        for (row in 0..7) {
            val rank = 7 - row
            Row(modifier = Modifier.weight(1f)) {
                for (col in 0..7) {
                    val file = col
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
                            val bmp = customBitmaps[piece]
                            if (bmp != null) {
                                Image(
                                    bitmap = bmp,
                                    contentDescription = "${if (piece.isWhite) "White" else "Black"} ${piece.role.name}",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(1.dp)
                                )
                            } else {
                                Text(
                                    text = settingsPieceUnicode(piece),
                                    fontSize = 13.sp,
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

private fun settingsPieceUnicode(piece: ChessPiece): String = when (piece.role) {
    PieceRole.King -> if (piece.isWhite) "♔" else "♚"
    PieceRole.Queen -> if (piece.isWhite) "♕" else "♛"
    PieceRole.Rook -> if (piece.isWhite) "♖" else "♜"
    PieceRole.Bishop -> if (piece.isWhite) "♗" else "♝"
    PieceRole.Knight -> if (piece.isWhite) "♘" else "♞"
    PieceRole.Pawn -> if (piece.isWhite) "♙" else "♟"
}