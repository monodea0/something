package com.example.maiakotlin.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.maiakotlin.AppUiState
import com.example.maiakotlin.ui.theme.*

@Composable
fun SettingsScreen(
    state: AppUiState,
    onLadderToggled: (Boolean) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .statusBarsPadding()
            .padding(horizontal = 24.dp)
            .padding(top = 28.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        Text(
            text = "Settings",
            fontSize = 36.sp,
            fontWeight = FontWeight.Bold,
            color = TextPrimary,
            letterSpacing = (-1).sp
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Glicko-2 Ladder", fontSize = 16.sp, color = TextPrimary)
                Text("Track ratings automatically", fontSize = 12.sp, color = TextMuted)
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

        HorizontalDivider(color = PillBorder)

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Engine", fontSize = 16.sp, color = TextPrimary)
            Text("Maia-3 local runner (shell stub active)", fontSize = 12.sp, color = TextMuted)
        }
    }
}
