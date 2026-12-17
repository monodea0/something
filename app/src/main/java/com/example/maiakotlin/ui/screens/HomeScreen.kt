package com.example.maiakotlin.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.maiakotlin.AppUiState
import com.example.maiakotlin.chess.PlayerSide
import com.example.maiakotlin.chess.TimePreset
import com.example.maiakotlin.ui.theme.*
import kotlin.math.roundToInt

@Composable
fun HomeScreen(
    state: AppUiState,
    onSideChanged: (PlayerSide) -> Unit,
    onEloChanged: (Int) -> Unit,
    onTimePresetChanged: (TimePreset) -> Unit,
    onLadderToggled: (Boolean) -> Unit,
    onStartGame: () -> Unit
) {
    val quickPresets = listOf(
        TimePreset.Bullet1_0,
        TimePreset.Blitz3_2,
        TimePreset.Blitz5_0,
        TimePreset.Rapid10_0,
        TimePreset.Classical15_10,
        TimePreset.Unlimited
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp)
            .padding(top = 28.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(28.dp)
    ) {
        // Minimal editorial header
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "Maia",
                fontSize = 36.sp,
                fontWeight = FontWeight.Bold,
                color = TextPrimary,
                letterSpacing = (-1).sp
            )
            Text(
                text = if (state.ladderEnabled) {
                    "Ladder • ${state.playerRating.roundToInt()} Elo"
                } else {
                    "Custom • Maia ${state.targetElo}"
                },
                fontSize = 15.sp,
                color = TextMuted
            )
        }

        // Open-canvas side picker (no card box)
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = "SIDE",
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = TextMuted,
                letterSpacing = 1.6.sp
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                PlayerSide.entries.forEach { side ->
                    val selected = state.sideChoice == side
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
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
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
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
                                fontSize = 14.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (selected) ActiveAmber else TextPrimary
                            )
                        }
                    }
                }
            }
        }

        // Time control pill row
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = "TIME CONTROL",
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = TextMuted,
                letterSpacing = 1.6.sp
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                quickPresets.forEach { preset ->
                    val selected = state.timePreset == preset
                    val label = if (preset == TimePreset.Unlimited) "∞" else preset.label.replace(" ", "")
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(24.dp))
                            .background(if (selected) ActiveAmberBg else PillSurface)
                            .border(
                                width = 1.dp,
                                color = if (selected) ActiveAmber else Color.Transparent,
                                shape = RoundedCornerShape(24.dp)
                            )
                            .clickable { onTimePresetChanged(preset) }
                            .padding(horizontal = 18.dp, vertical = 12.dp)
                    ) {
                        Text(
                            text = label,
                            fontSize = 14.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (selected) ActiveAmber else TextPrimary
                        )
                    }
                }
            }
        }

        // Ladder toggle & optional slider directly on background
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Ranked Ladder",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                        color = TextPrimary
                    )
                    Text(
                        text = "Auto-match opponent to your Glicko-2",
                        fontSize = 12.sp,
                        color = TextMuted
                    )
                }
                Switch(
                    checked = state.ladderEnabled,
                    onCheckedChange = onLadderToggled,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = ObsidianBg,
                        checkedTrackColor = ActiveAmber,
                        uncheckedThumbColor = TextMuted,
                        uncheckedTrackColor = PillSurface
                    )
                )
            }

            if (!state.ladderEnabled) {
                Column(modifier = Modifier.padding(top = 6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Opponent strength", fontSize = 13.sp, color = TextMuted)
                        Text("${state.targetElo}", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = ActiveAmber)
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
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Primary amber Play pill
        Button(
            onClick = onStartGame,
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp),
            shape = RoundedCornerShape(29.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = ActiveAmber,
                contentColor = Color(0xFF1B1406)
            )
        ) {
            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                text = "Start Game",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
