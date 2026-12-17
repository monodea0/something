package com.example.maiakotlin.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.maiakotlin.AppUiState
import com.example.maiakotlin.ui.components.RatingGraph
import com.example.maiakotlin.ui.theme.*
import kotlin.math.roundToInt

@Composable
fun ProfileScreen(
    state: AppUiState,
    onDeleteGame: (String) -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 28.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Profile",
                    fontSize = 36.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary,
                    letterSpacing = (-1).sp
                )
                Text(
                    text = "Glicko-2 Rating: ${state.playerRating.roundToInt()}",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    color = ActiveAmber
                )
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "RATING HISTORY",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TextMuted,
                    letterSpacing = 1.6.sp
                )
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
