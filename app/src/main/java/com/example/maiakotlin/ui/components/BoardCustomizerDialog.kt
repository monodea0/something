package com.example.maiakotlin.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.maiakotlin.ui.theme.BoardTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BoardCustomizerDialog(
    currentTheme: BoardTheme,
    onThemeChanged: (BoardTheme) -> Unit,
    onDismiss: () -> Unit
) {
    var editingLight by remember { mutableStateOf(true) }
    var lightColor by remember { mutableStateOf(currentTheme.lightTileColor) }
    var darkColor by remember { mutableStateOf(currentTheme.darkTileColor) }

    val activeColor = if (editingLight) lightColor else darkColor

    // Quick preset palettes
    val presets = listOf(
        "Obsidian & Amber" to (Color(0xFF4A4238) to Color(0xFF231F1C)),
        "Classic Wood" to (Color(0xFFF0D9B5) to Color(0xFFB58863)),
        "Lichess Blue" to (Color(0xFFDEE3E6) to Color(0xFF8CA2AD)),
        "Tournament Green" to (Color(0xFFEEEED2) to Color(0xFF769656)),
        "Slate" to (Color(0xFFD0D5DD) to Color(0xFF475467))
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF1A1A1D),
        title = {
            Text(
                text = "Board Color Mixer",
                color = Color(0xFFF5B041),
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Live 4x2 mini board preview
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .border(1.dp, Color(0xFF333338), RoundedCornerShape(10.dp))
                ) {
                    for (col in 0 until 4) {
                        Column(modifier = Modifier.weight(1f)) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .background(if (col % 2 == 0) lightColor else darkColor)
                            )
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .background(if (col % 2 == 0) darkColor else lightColor)
                            )
                        }
                    }
                }

                // Toggle between editing Light or Dark tiles
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = editingLight,
                        onClick = { editingLight = true },
                        label = { Text("Light Tiles") },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = !editingLight,
                        onClick = { editingLight = false },
                        label = { Text("Dark Tiles") },
                        modifier = Modifier.weight(1f)
                    )
                }

                // RGB Sliders for the selected tile color
                ColorChannelSlider("R", activeColor.red, Color(0xFFE74C3C)) { r ->
                    val updated = activeColor.copy(red = r)
                    if (editingLight) lightColor = updated else darkColor = updated
                }
                ColorChannelSlider("G", activeColor.green, Color(0xFF2ECC71)) { g ->
                    val updated = activeColor.copy(green = g)
                    if (editingLight) lightColor = updated else darkColor = updated
                }
                ColorChannelSlider("B", activeColor.blue, Color(0xFF3498DB)) { b ->
                    val updated = activeColor.copy(blue = b)
                    if (editingLight) lightColor = updated else darkColor = updated
                }

                // Hex readout
                val hex = String.format(
                    "#%02X%02X%02X",
                    (activeColor.red * 255).toInt(),
                    (activeColor.green * 255).toInt(),
                    (activeColor.blue * 255).toInt()
                )
                Text(
                    text = if (editingLight) "Light: $hex" else "Dark: $hex",
                    color = Color.LightGray,
                    style = MaterialTheme.typography.bodySmall
                )

                // Preset swatches
                Text(
                    text = "Presets",
                    color = Color.Gray,
                    style = MaterialTheme.typography.labelMedium
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    presets.forEach { (_, pair) ->
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .border(1.5.dp, Color.White.copy(alpha = 0.4f), CircleShape)
                                .clickable {
                                    lightColor = pair.first
                                    darkColor = pair.second
                                }
                        ) {
                            Row(Modifier.fillMaxSize()) {
                                Box(Modifier.weight(1f).fillMaxHeight().background(pair.first))
                                Box(Modifier.weight(1f).fillMaxHeight().background(pair.second))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onThemeChanged(
                        currentTheme.copy(
                            lightTileColor = lightColor,
                            darkTileColor = darkColor
                        )
                    )
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF5B041))
            ) {
                Text("Apply", color = Color.Black, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = Color.LightGray)
            }
        }
    )
}

@Composable
private fun ColorChannelSlider(
    label: String,
    value: Float,
    tint: Color,
    onValueChange: (Float) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = label,
            color = tint,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.width(20.dp)
        )
        Slider(
            value = value,
            onValueChange = onValueChange,
            colors = SliderDefaults.colors(
                thumbColor = tint,
                activeTrackColor = tint
            ),
            modifier = Modifier.weight(1f)
        )
        Text(
            text = "${(value * 255).toInt()}",
            color = Color.LightGray,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.width(32.dp)
        )
    }
}