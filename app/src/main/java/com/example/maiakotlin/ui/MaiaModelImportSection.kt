package com.example.maiakotlin.ui

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.maiakotlin.engine.ImportedModelInfo
import com.example.maiakotlin.engine.MaiaModelKind

/**
 * Drop-in Settings card for importing an `.onnx` Maia model via Android's
 * Storage Access Framework (SAF) file picker and adapting the Elo slider range.
 */
@Composable
fun MaiaModelImportSection(
    activeModel: ImportedModelInfo?,
    targetElo: Int,
    isImporting: Boolean,
    statusMessage: String?,
    onImportUri: (uri: Uri, displayName: String, preferredKind: MaiaModelKind?) -> Unit,
    onEloChanged: (Int) -> Unit,
    onUnloadModel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var selectedOverrideKind by remember { mutableStateOf<MaiaModelKind?>(null) }

    val pickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        val displayName = queryDisplayName(context.contentResolver, uri) ?: "model.onnx"
        onImportUri(uri, displayName, selectedOverrideKind)
    }

    val activeKind = activeModel?.kind ?: selectedOverrideKind ?: MaiaModelKind.MAIA_3
    val minElo = activeKind.minElo
    val maxElo = activeKind.maxElo
    val clampedElo = targetElo.coerceIn(minElo, maxElo)

    Card(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Maia ONNX Model",
                style = MaterialTheme.typography.titleMedium
            )

            Text(
                text = activeModel?.let {
                    "Loaded: ${it.fileName} (${it.kind.displayName}, ${it.sizeBytes / (1024 * 1024)} MB)"
                } ?: "No model imported yet (using legal-move fallback)",
                style = MaterialTheme.typography.bodyMedium
            )

            if (activeModel?.warning != null) {
                Text(
                    text = activeModel.warning,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.secondary
                )
            }

            // Optional profile selector so the user can force Gen 1 (1100-1900)
            // if a file is named vaguely (e.g. "model.onnx").
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    null to "Auto",
                    MaiaModelKind.MAIA_1 to "Gen 1 (1100–1900)",
                    MaiaModelKind.MAIA_3 to "Maia-3 (600–2600)"
                ).forEach { (kind, label) ->
                    FilterChip(
                        selected = selectedOverrideKind == kind,
                        onClick = { selectedOverrideKind = kind },
                        label = { Text(label) }
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    enabled = !isImporting,
                    onClick = { pickerLauncher.launch(arrayOf("*/*")) }
                ) {
                    Text(if (isImporting) "Importing..." else "Import .onnx")
                }

                if (activeModel != null) {
                    OutlinedButton(
                        enabled = !isImporting,
                        onClick = onUnloadModel
                    ) {
                        Text("Unload")
                    }
                }
            }

            // Elo slider automatically adapts to the loaded model's range.
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Target Elo: $clampedElo ($minElo–$maxElo)",
                    style = MaterialTheme.typography.bodyMedium
                )
                Slider(
                    value = clampedElo.toFloat(),
                    onValueChange = { onEloChanged(it.toInt()) },
                    valueRange = minElo.toFloat()..maxElo.toFloat()
                )
            }

            if (!statusMessage.isNullOrBlank()) {
                Text(
                    text = statusMessage,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

private fun queryDisplayName(resolver: android.content.ContentResolver, uri: Uri): String? {
    return resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
        }
}