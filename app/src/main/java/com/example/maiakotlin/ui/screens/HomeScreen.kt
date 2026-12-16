package com.example.maiakotlin.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.maiakotlin.AppUiState
import com.example.maiakotlin.chess.PlayerSide
import com.example.maiakotlin.chess.TimePreset
import com.example.maiakotlin.ui.components.RatingGraph
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    state: AppUiState,
    onSideChanged: (PlayerSide) -> Unit,
    onEloChanged: (Int) -> Unit,
    onTimePresetChanged: (TimePreset) -> Unit,
    onLadderToggled: (Boolean) -> Unit,
    onStartGame: () -> Unit,
    onOpenRecentGames: () -> Unit
) {
    var timeMenuExpanded by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(title = { Text("Maia Kotlin") })
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Card(shape = RoundedCornerShape(20.dp)) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text("Your Side", style = MaterialTheme.typography.titleSmall)
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        PlayerSide.entries.forEachIndexed { index, side ->
                            SegmentedButton(
                                selected = state.sideChoice == side,
                                onClick = { onSideChanged(side) },
                                shape = SegmentedButtonDefaults.itemShape(index, PlayerSide.entries.size)
                            ) {
                                Text(side.name)
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("Glicko-2 Ladder", fontWeight = FontWeight.SemiBold)
                            Text(
                                "Rating: ${state.playerRating.roundToInt()}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Switch(
                            checked = state.ladderEnabled,
                            onCheckedChange = onLadderToggled
                        )
                    }

                    if (state.ladderEnabled) {
                        RatingGraph(points = state.ratingHistory)
                    } else {
                        Text("Maia Rating: ${state.targetElo}")
                        Slider(
                            value = state.targetElo.toFloat(),
                            onValueChange = { onEloChanged(it.roundToInt()) },
                            valueRange = 600f..2600f,
                            steps = 19
                        )
                    }

                    ExposedDropdownMenuBox(
                        expanded = timeMenuExpanded,
                        onExpandedChange = { timeMenuExpanded = !timeMenuExpanded }
                    ) {
                        OutlinedTextField(
                            value = state.timePreset.label,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Time Control") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = timeMenuExpanded) },
                            modifier = Modifier
                                .menuAnchor()
                                .fillMaxWidth()
                        )
                        ExposedDropdownMenu(
                            expanded = timeMenuExpanded,
                            onDismissRequest = { timeMenuExpanded = false }
                        ) {
                            TimePreset.entries.forEach { preset ->
                                DropdownMenuItem(
                                    text = { Text(preset.label) },
                                    onClick = {
                                        onTimePresetChanged(preset)
                                        timeMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    Button(
                        onClick = onStartGame,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Play")
                    }
                }
            }

            OutlinedButton(
                onClick = onOpenRecentGames,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                Icon(Icons.Default.History, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Recent Games (${state.recentGames.size})")
            }
        }
    }
}