package com.example.maiakotlin.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.maiakotlin.AppUiState
import com.example.maiakotlin.R
import com.example.maiakotlin.ui.components.RatingGraph
import com.example.maiakotlin.ui.theme.*
import kotlin.math.roundToInt

@Composable
fun ProfileScreen(
    state: AppUiState,
    onDeleteGame: (String) -> Unit
) {
    val peakRating = state.ratingHistory.maxOfOrNull { it.rating }?.roundToInt()
        ?: state.playerRating.roundToInt()

    val wins = state.recentGames.count { game ->
        (game.title.startsWith("You") && game.resultLabel == "1-0") ||
            (game.title.endsWith("You") && game.resultLabel == "0-1")
    }
    val draws = state.recentGames.count { it.resultLabel == "1/2-1/2" }
    val losses = state.recentGames.count { game ->
        (game.title.startsWith("You") && game.resultLabel == "0-1") ||
            (game.title.endsWith("You") && game.resultLabel == "1-0")
    }

    val glassBrush = Brush.verticalGradient(
        colors = listOf(
            Color.White.copy(alpha = 0.08f),
            Color.White.copy(alpha = 0.03f)
        )
    )
    val glassBorderBrush = Brush.verticalGradient(
        colors = listOf(
            Color.White.copy(alpha = 0.18f),
            Color.White.copy(alpha = 0.04f)
        )
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 28.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp)
    ) {
        // Profile Header with Dea avatar
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .border(2.dp, ActiveAmber, CircleShape)
                        .padding(3.dp)
                        .clip(CircleShape)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.dea_avatar),
                        contentDescription = "Dea avatar",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Dea",
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary,
                        letterSpacing = (-0.5).sp
                    )
                    Text(
                        text = "Glicko-2 • ${state.playerRating.roundToInt()} Elo",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = ActiveAmber
                    )
                }
            }
        }

        // Quick W / D / L / Total Stats Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StatChip(label = "WINS", value = "$wins", accent = Color(0xFF81C784), modifier = Modifier.weight(1f))
                StatChip(label = "DRAWS", value = "$draws", accent = TextPrimary, modifier = Modifier.weight(1f))
                StatChip(label = "LOSSES", value = "$losses", accent = Color(0xFFE57373), modifier = Modifier.weight(1f))
                StatChip(label = "GAMES", value = "${state.recentGames.size}", accent = ActiveAmber, modifier = Modifier.weight(1f))
            }
        }

        // Rating Graph Card (glassmorphic)
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(glassBrush)
                    .border(1.dp, glassBorderBrush, RoundedCornerShape(20.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "RATING HISTORY",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextMuted,
                        letterSpacing = 1.6.sp
                    )
                    Text(
                        text = "Peak $peakRating",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = ActiveAmber
                    )
                }
                RatingGraph(points = state.ratingHistory)
            }
        }

        item {
            Text(
                text = "RECENT GAMES (${state.recentGames.size})",
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = TextMuted,
                letterSpacing = 1.6.sp
            )
        }

        if (state.recentGames.isEmpty()) {
            item {
                Text(
                    text = "No games played yet.",
                    color = TextMuted,
                    fontSize = 14.sp
                )
            }
        } else {
            items(state.recentGames, key = { it.id }) { game ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(game.title, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = TextPrimary)
                        Text("${game.resultLabel} • ${game.dateLabel}", fontSize = 12.sp, color = TextMuted)
                    }
                    IconButton(onClick = { onDeleteGame(game.id) }) {
                        Icon(
                            Icons.Rounded.Delete,
                            contentDescription = "Delete",
                            tint = TextMuted
                        )
                    }
                }
                HorizontalDivider(color = PillBorder)
            }
        }
    }
}

@Composable
private fun StatChip(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(PillSurface)
            .border(1.dp, PillBorder, RoundedCornerShape(16.dp))
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = value,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = accent
        )
        Text(
            text = label,
            fontSize = 9.sp,
            fontWeight = FontWeight.SemiBold,
            color = TextMuted,
            letterSpacing = 1.sp
        )
    }
}
