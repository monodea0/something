package com.example.maiakotlin.ui.screens

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.maiakotlin.AppUiState
import com.example.maiakotlin.UserPrefs
import com.example.maiakotlin.rating.RatingPool
import com.example.maiakotlin.ui.components.RatingGraph
import com.example.maiakotlin.ui.theme.*
import java.io.File
import java.io.FileOutputStream
import kotlin.math.roundToInt

@Composable
fun ProfileScreen(
    state: AppUiState,
    onDeleteGame: (String) -> Unit
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        UserPrefs.init(context)
    }

    val username = UserPrefs.username
    var showNameDialog by remember { mutableStateOf(false) }
    var draftName by remember(username) { mutableStateOf(username) }

    val avatarFile = remember(context) {
        File(context.filesDir, "dea_avatar.jpg")
    }
    var refreshTick by remember { mutableIntStateOf(0) }
    var selectedPool by remember { mutableStateOf(RatingPool.Rapid) }
    var showAllGames by remember { mutableStateOf(false) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(avatarFile).use { output ->
                        input.copyTo(output)
                    }
                }
                refreshTick++
            }
        }
    }

    val customBitmap: ImageBitmap? = remember(avatarFile, refreshTick) {
        if (avatarFile.exists() && avatarFile.length() > 0L) {
            runCatching {
                BitmapFactory.decodeFile(avatarFile.absolutePath)?.asImageBitmap()
            }.getOrNull()
        } else {
            null
        }
    }

    val ratedPools = listOf(RatingPool.Bullet, RatingPool.Blitz, RatingPool.Rapid)
    val effectivePool = if (selectedPool == RatingPool.Unlimited) RatingPool.Rapid else selectedPool

    val activeRating = when {
        showAllGames -> state.rapidRating.roundToInt()
        else -> when (effectivePool) {
            RatingPool.Bullet -> state.bulletRating.roundToInt()
            RatingPool.Blitz -> state.blitzRating.roundToInt()
            RatingPool.Rapid, RatingPool.Unlimited -> state.rapidRating.roundToInt()
        }
    }
    val activeHistory = when {
        showAllGames -> state.rapidHistory
        else -> when (effectivePool) {
            RatingPool.Bullet -> state.bulletHistory
            RatingPool.Blitz -> state.blitzHistory
            RatingPool.Rapid, RatingPool.Unlimited -> state.rapidHistory
        }
    }

    val peakRating = activeHistory.maxOfOrNull { it.rating }?.roundToInt() ?: activeRating

    val poolGames = if (showAllGames) {
        state.recentGames.filter { it.pool != RatingPool.Unlimited }
    } else {
        state.recentGames.filter { it.pool == effectivePool }
    }
    val wins = poolGames.count {
        (it.title.startsWith(username) || it.title.startsWith("You")) && it.resultLabel == "1-0" ||
            (it.title.endsWith(username) || it.title.endsWith("You")) && it.resultLabel == "0-1"
    }
    val draws = poolGames.count { it.resultLabel == "1/2-1/2" }
    val losses = poolGames.count {
        (it.title.startsWith(username) || it.title.startsWith("You")) && it.resultLabel == "0-1" ||
            (it.title.endsWith(username) || it.title.endsWith("You")) && it.resultLabel == "1-0"
    }

    val medianElo = if (activeHistory.isEmpty()) {
        "—"
    } else {
        val sorted = activeHistory.map { it.rating.toInt() }.sorted()
        val mid = sorted.size / 2
        if (sorted.size % 2 == 1) {
            sorted[mid].toString()
        } else {
            ((sorted[mid - 1] + sorted[mid]) / 2.0).roundToInt().toString()
        }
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

    if (showNameDialog) {
        AlertDialog(
            onDismissRequest = { showNameDialog = false },
            containerColor = ObsidianBg,
            title = { Text("Edit username", color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = draftName,
                    onValueChange = { draftName = it },
                    singleLine = true,
                    placeholder = { Text("Dea", color = TextMuted) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        focusedBorderColor = ActiveAmber,
                        unfocusedBorderColor = PillBorder,
                        cursorColor = ActiveAmber
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        UserPrefs.updateUsername(draftName)
                        showNameDialog = false
                    }
                ) {
                    Text("Save", color = ActiveAmber, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showNameDialog = false }) {
                    Text("Cancel", color = TextMuted)
                }
            }
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 28.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(76.dp)
                        .clip(CircleShape)
                        .border(2.dp, ActiveAmber, CircleShape)
                        .padding(3.dp)
                        .clip(CircleShape)
                        .background(ActiveAmberBg)
                        .clickable {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (customBitmap != null) {
                        Image(
                            bitmap = customBitmap,
                            contentDescription = "$username avatar",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Text(
                            text = username.firstOrNull()?.uppercaseChar()?.toString() ?: "D",
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Bold,
                            color = ActiveAmber
                        )
                    }

                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(ObsidianBg.copy(alpha = 0.88f))
                            .border(1.dp, ActiveAmber, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PhotoLibrary,
                            contentDescription = "Pick avatar",
                            tint = ActiveAmber,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                draftName = username
                                showNameDialog = true
                            }
                            .padding(vertical = 2.dp)
                    ) {
                        Text(
                            text = username,
                            fontSize = 30.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary,
                            letterSpacing = (-0.5).sp
                        )
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = "Edit username",
                            tint = ActiveAmber,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Text(
                        text = "${effectivePool.displayName} • $activeRating Elo",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = ActiveAmber
                    )
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ratedPools.forEach { pool ->
                    val selected = effectivePool == pool && !showAllGames
                    val poolElo = when (pool) {
                        RatingPool.Bullet -> state.bulletRating.roundToInt()
                        RatingPool.Blitz -> state.blitzRating.roundToInt()
                        RatingPool.Rapid, RatingPool.Unlimited -> state.rapidRating.roundToInt()
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (selected) ActiveAmberBg else PillSurface)
                            .border(
                                width = 1.dp,
                                color = if (selected) ActiveAmber else PillBorder,
                                shape = RoundedCornerShape(14.dp)
                            )
                            .clickable { selectedPool = pool; showAllGames = false }
                            .padding(vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = pool.displayName,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (selected) ActiveAmber else TextMuted,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "$poolElo",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (selected) ActiveAmber else TextPrimary
                        )
                    }
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (showAllGames) ActiveAmberBg else PillSurface)
                        .border(
                            width = 1.dp,
                            color = if (showAllGames) ActiveAmber else PillBorder,
                            shape = RoundedCornerShape(14.dp)
                        )
                        .clickable { showAllGames = true }
                        .padding(vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "ALL GAMES",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (showAllGames) ActiveAmber else TextMuted,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "—",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (showAllGames) ActiveAmber else TextPrimary
                    )
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatChip(label = "WINS", value = "$wins", accent = Color(0xFF81C784), modifier = Modifier.weight(1f))
                StatChip(label = "DRAWS", value = "$draws", accent = TextPrimary, modifier = Modifier.weight(1f))
                StatChip(label = "LOSSES", value = "$losses", accent = Color(0xFFE57373), modifier = Modifier.weight(1f))
                StatChip(label = "GAMES", value = "${poolGames.size}", accent = ActiveAmber, modifier = Modifier.weight(1f))
                StatChip(label = "MEDIAN", value = medianElo, accent = ActiveAmber, modifier = Modifier.weight(1f))
                StatChip(label = "TOURNEY", value = "${state.tournamentElo}", accent = ActiveAmber, modifier = Modifier.weight(1f))
            }
        }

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
                        text = "${effectivePool.displayName.uppercase()} RATING HISTORY",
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
                RatingGraph(points = activeHistory)
            }
        }

        item {
            Text(
                text = "RECENT GAMES (${poolGames.size})",
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = TextMuted,
                letterSpacing = 1.6.sp
            )
        }

        val displayGames = poolGames
        if (displayGames.isEmpty()) {
            item {
                Text(
                    text = "No games played yet.",
                    color = TextMuted,
                    fontSize = 14.sp
                )
            }
        } else {
            items(displayGames, key = { it.id }) { game ->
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

            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp, bottom = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "UNRATED TOURNAMENTS (${state.unratedTournaments.size})",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextMuted,
                        letterSpacing = 1.6.sp
                    )
                    if (state.unratedTournaments.isEmpty()) {
                        Text(
                            text = "No unrated tournaments completed yet.",
                            color = TextMuted,
                            fontSize = 14.sp,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    } else {
                        state.unratedTournaments.forEach { record ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = record.bracketTitle,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = TextPrimary
                                    )
                                    Text(
                                        text = "${record.score} / ${record.gamesPlayed} • ${java.text.SimpleDateFormat("MMM dd, yyyy", java.util.Locale.getDefault()).format(java.util.Date(record.completedAt))}",
                                        fontSize = 12.sp,
                                        color = TextMuted
                                    )
                                }
                                Text(
                                    text = "${(record.score / record.gamesPlayed * 100).roundToInt()}%",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ActiveAmber
                                )
                            }
                            HorizontalDivider(color = PillBorder)
                        }
                    }
                }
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
            .padding(vertical = 12.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = value,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = accent,
            maxLines = 1,
            softWrap = false
        )
        Text(
            text = label,
            fontSize = 8.sp,
            fontWeight = FontWeight.SemiBold,
            color = TextMuted,
            letterSpacing = 0.6.sp,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}
