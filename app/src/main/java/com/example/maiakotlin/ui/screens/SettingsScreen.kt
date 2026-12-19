package com.example.maiakotlin.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.maiakotlin.AppUiState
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
    onExportPgnZip: () -> Unit = {}
) {
    val context = LocalContext.current
    var selectedKind by remember { mutableStateOf<MaiaModelKind?>(null) }

    val modelPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val name = uri.lastPathSegment?.substringAfterLast('/') ?: "maia_model.onnx"
            onImportModel(uri, name, selectedKind)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 28.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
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

        // Rated / Glicko-2 toggle
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(PillSurface)
                    .border(1.dp, PillBorder, RoundedCornerShape(16.dp))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Rated Ladder (Glicko-2)", fontWeight = FontWeight.SemiBold, color = TextPrimary)
                    Text("Unlimited time games stay unrated", fontSize = 12.sp, color = TextMuted)
                }
                Switch(
                    checked = state.ladderEnabled,
                    onCheckedChange = onLadderToggled
                )
            }
        }

        // PGN History ZIP Export card with custom amber pawn badge
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(ActiveAmberBg)
                    .border(1.dp, ActiveAmber, RoundedCornerShape(18.dp))
                    .clickable { onExportPgnZip() }
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(ObsidianBg)
                        .border(1.dp, ActiveAmber, RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_maia_pawn),
                        contentDescription = "Export PGN ZIP icon",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Icon(
                        imageVector = Icons.Rounded.Archive,
                        contentDescription = null,
                        tint = ActiveAmber,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(2.dp)
                            .size(15.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(ObsidianBg.copy(alpha = 0.9f))
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "Export PGN History (.zip)",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = ActiveAmber
                    )
                    Text(
                        text = "Bundle all games + all_games.pgn and share",
                        fontSize = 12.sp,
                        color = TextMuted
                    )
                }
            }
        }

        // Target Elo
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(PillSurface)
                    .border(1.dp, PillBorder, RoundedCornerShape(16.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Maia Target Elo: ${state.targetElo}", fontWeight = FontWeight.SemiBold, color = TextPrimary)
                Slider(
                    value = state.targetElo.toFloat(),
                    onValueChange = { onEloChanged(it.toInt()) },
                    valueRange = 1100f..1900f
                )
            }
        }

        // ONNX Model Import
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(PillSurface)
                    .border(1.dp, PillBorder, RoundedCornerShape(16.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Maia ONNX Model", fontWeight = FontWeight.SemiBold, color = TextPrimary)
                Text(
                    text = state.importedModel?.let { "${it.fileName} (${it.kind.displayName})" }
                        ?: "No model imported",
                    fontSize = 12.sp,
                    color = TextMuted
                )
                if (state.modelStatusMessage != null) {
                    Text(state.modelStatusMessage, fontSize = 12.sp, color = ActiveAmber)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { modelPicker.launch(arrayOf("*/*")) },
                        enabled = !state.isImportingModel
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
            }
        }
    }
}