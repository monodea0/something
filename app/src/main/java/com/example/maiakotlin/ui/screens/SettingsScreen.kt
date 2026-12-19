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

    var selectedKind by remember { mutableStateOf<MaiaModelKind?>(null) }
    var showColorMixer by remember { mutableStateOf(false) }
    var mixerTab by remember { mutableIntStateOf(0) } // 0 = Light Tiles, 1 = Dark Tiles

    var lightColor by remember { mutableStateOf(Color(0xFF4A4238)) }
    var darkColor by remember { mutableStateOf(Color(0xFF332D26)) }
    var pieceSetLabel by remember { mutableStateOf("Custom Lichess piece set active • Tap to replace") }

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
            pieceSetLabel = "Imported: $name • Tap to replace"
            if (onImportPieces != null) {
                onImportPieces(uri, name)
            } else {
                Toast.makeText(context, "Selected pieces: $name", Toast.LENGTH_SHORT).show()
            }
        }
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

        // Board Preview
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
                        .height(170.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(PillSurface)
                        .border(1.dp, PillBorder, RoundedCornerShape(18.dp))
                        .clickable { showColorMixer = true },
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.size(148.dp)) {
                        val tile = size.minDimension / 8f
                        for (r in 0 until 8) {
                            for (c in 0 until 8) {
                                val isLight = (r + c) % 2 == 0
                                drawRect(
                                    color = if (isLight) lightColor else darkColor,
                                    topLeft = Offset(c * tile, r * tile),
                                    size = Size(tile, tile)
                                )
                            }
                        }
                    }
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
                    .clickable { showColorMixer = true }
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
                    Box(Modifier.size(width = 24.dp, height = 28.dp).background(lightColor))
                    Box(Modifier.size(width = 24.dp, height = 28.dp).background(darkColor))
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
        val activeColor = if (mixerTab == 0) lightColor else darkColor
        val presets = listOf(
            Color(0xFF4A4238) to Color(0xFF332D26),
            Color(0xFFD9B89C) to Color(0xFF9C6F4E),
            Color(0xFFCFD8DF) to Color(0xFF6B7F8E),
            Color(0xFFE2E8CE) to Color(0xFF75915B),
            Color(0xFFD6DCE5) to Color(0xFF536275)
        )

        AlertDialog(
            onDismissRequest = { showColorMixer = false },
            containerColor = PillSurface,
            title = { Text("Board Color Mixer", color = ActiveAmber, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
                        val nr = ((r ?: activeColor.red) * 255).toInt().coerceIn(0, 255)
                        val ng = ((g ?: activeColor.green) * 255).toInt().coerceIn(0, 255)
                        val nb = ((b ?: activeColor.blue) * 255).toInt().coerceIn(0, 255)
                        val next = Color(nr, ng, nb)
                        if (mixerTab == 0) lightColor = next else darkColor = next
                    }

                    Slider(
                        value = activeColor.red,
                        onValueChange = { updateChannel(r = it) }
                    )
                    Slider(
                        value = activeColor.green,
                        onValueChange = { updateChannel(g = it) }
                    )
                    Slider(
                        value = activeColor.blue,
                        onValueChange = { updateChannel(b = it) }
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        presets.forEach { (l, d) ->
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .border(1.dp, PillBorder, CircleShape)
                                    .clickable {
                                        lightColor = l
                                        darkColor = d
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
                        onBoardColorsChanged?.invoke(lightColor, darkColor)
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