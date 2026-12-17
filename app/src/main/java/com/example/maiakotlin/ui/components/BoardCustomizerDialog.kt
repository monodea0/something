package com.example.maiakotlin.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
    val amberAccent = Color(0xFFF5B041)

    val presets = listOf(
        Color(0xFF4A4238) to Color(0xFF231F1C),
        Color(0xFFF0D9B5) to Color(0xFFB58863),
        Color(0xFFDEE3E6) to Color(0xFF8CA2AD),
        Color(0xFFEEEED2) to Color(0xFF769656),
        Color(0xFFD0D5DD) to Color(0xFF475467)
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF161310),
        title = {
            Text(
                text = "Board Color Mixer",
                color = amberAccent,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .border(1.dp, Color(0xFF2E2822), RoundedCornerShape(10.dp))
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

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = editingLight,
                        onClick = { editingLight = true },
                        label = { Text("Light Tiles") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = amberAccent,
                            selectedLabelColor = Color(0xFF14110E)
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = !editingLight,
                        onClick = { editingLight = false },
                        label = { Text("Dark Tiles") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = amberAccent,
                            selectedLabelColor = Color(0xFF14110E)
                        ),
                        modifier = Modifier.weight(1f)
                    )
                }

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

                val hex = String.format(
                    "#%02X%02X%02X",
                    (activeColor.red * 255).toInt(),
                    (activeColor.green * 255).toInt(),
                    (activeColor.blue * 255).toInt()
                )
                Text(
                    text = if (editingLight) "Light: $hex" else "Dark: $hex",
                    color = Color(0xFFBCB3A8),
                    style = MaterialTheme.typography.bodySmall
                )

                Text(
                    text = "Presets",
                    color = Color(0xFF8E857B),
                    style = MaterialTheme.typography.labelMedium
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    presets.forEach { (lCol, dCol) ->
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .border(1.5.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                                .clickable {
                                    lightColor = lCol
                                    darkColor = dCol
                                }
                        ) {
                            Row(Modifier.fillMaxSize()) {
                                Box(Modifier.weight(1f).fillMaxHeight().background(lCol))
                                Box(Modifier.weight(1f).fillMaxHeight().background(dCol))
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
                colors = ButtonDefaults.buttonColors(containerColor = amberAccent)
            ) {
                Text("Apply", color = Color(0xFF14110E), fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = Color(0xFFBCB3A8))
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
            color = Color(0xFFBCB3A8),
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.width(32.dp)
        )
    }
}