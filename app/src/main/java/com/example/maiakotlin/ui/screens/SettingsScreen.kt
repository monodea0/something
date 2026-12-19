package com.example.maiakotlin.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.maiakotlin.AppViewModel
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
    onExportPgnZip: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val vm: AppViewModel = viewModel()
    var selectedKind by remember { mutableStateOf<MaiaModelKind?>(null) }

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

        // Simple PGN History ZIP Export button with pawn icon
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