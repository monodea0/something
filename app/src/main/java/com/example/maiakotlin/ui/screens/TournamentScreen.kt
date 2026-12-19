package com.example.maiakotlin.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.maiakotlin.TournamentController
import com.example.maiakotlin.TournamentPairing
import com.example.maiakotlin.ui.theme.*
import kotlin.math.roundToInt

@Composable
fun TournamentScreen(
    humanElo: Int,
    onBack: () -> Unit
) {
    var pairings by remember(humanElo) {
        mutableStateOf(
            TournamentController.createRoundRobin(
                humanName = "You",
                humanElo = humanElo,
                maiaElos = listOf(1100, 1300, 1500, 1700, 1900)
            )
        )
    }

    val standings = remember(pairings) {
        TournamentController.computeStandings(pairings)
    }

    val rounds = remember(pairings) {
        pairings.groupBy { it.round }.toSortedMap()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = TextPrimary
                    )
                }
                Text(
                    text = "Round-Robin",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
            }
            IconButton(
                onClick = {
                    pairings = TournamentController.createRoundRobin(
                        humanName = "You",
                        humanElo = humanElo,
                        maiaElos = listOf(1100, 1300, 1500, 1700, 1900)
                    )
                }
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Reset tournament",
                    tint = ActiveAmber
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text(
                    text = "STANDINGS",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TextMuted,
                    letterSpacing = 1.6.sp
                )
            }

            itemsIndexed(standings) { idx, s ->
                val ptsLabel = if (s.points % 1.0 == 0.0) {
                    s.points.roundToInt().toString()
                } else {
                    s.points.toString()
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (s.player.isHuman) ActiveAmberBg else PillSurface)
                        .border(
                            width = 1.dp,
                            color = if (s.player.isHuman) ActiveAmber else PillBorder,
                            shape = RoundedCornerShape(14.dp)
                        )
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "${idx + 1}.",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (idx == 0) ActiveAmber else TextMuted
                        )
                        Column {
                            Text(
                                text = s.player.name,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (s.player.isHuman) ActiveAmber else TextPrimary
                            )
                            Text(
                                text = "${s.player.elo} Elo • ${s.played} played",
                                fontSize = 11.sp,
                                color = TextMuted
                            )
                        }
                    }
                    Text(
                        text = "$ptsLabel pts",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (s.player.isHuman) ActiveAmber else TextPrimary
                    )
                }
            }

            rounds.forEach { (roundNum, roundPairings) ->
                item {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "ROUND $roundNum",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextMuted,
                        letterSpacing = 1.6.sp
                    )
                }
                itemsIndexed(roundPairings) { _, pairing ->
                    PairingCard(
                        pairing = pairing,
                        onSetResult = { result ->
                            pairings = pairings.map { p ->
                                if (p.round == pairing.round &&
                                    p.white.id == pairing.white.id &&
                                    p.black.id == pairing.black.id
                                ) {
                                    p.copy(result = result)
                                } else {
                                    p
                                }
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun PairingCard(
    pairing: TournamentPairing,
    onSetResult: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(PillSurface)
            .border(1.dp, PillBorder, RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${pairing.white.name} vs ${pairing.black.name}",
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = TextPrimary
            )
            if (pairing.result != null) {
                Text(
                    text = pairing.result,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = ActiveAmber
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("1-0", "1/2-1/2", "0-1").forEach { res ->
                val selected = pairing.result == res
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) ActiveAmberBg else ObsidianBg)
                        .border(
                            1.dp,
                            if (selected) ActiveAmber else PillBorder,
                            RoundedCornerShape(10.dp)
                        )
                        .clickable { onSetResult(res) }
                        .padding(vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (res == "1/2-1/2") "½-½" else res,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (selected) ActiveAmber else TextMuted
                    )
                }
            }
        }
    }
}