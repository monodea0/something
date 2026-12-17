package com.example.maiakotlin.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import com.example.maiakotlin.ui.theme.ActiveAmber
import com.example.maiakotlin.ui.theme.ActiveAmberBg
import com.example.maiakotlin.ui.theme.PillSurface
import com.example.maiakotlin.ui.theme.TextMuted

enum class NavTab {
    Play,
    Profile,
    Settings
}

val ChessPawnIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "ChessPawn",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(
            fill = SolidColor(Color.Black),
            stroke = null,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            // Head
            moveTo(12f, 3f)
            curveTo(10.07f, 3f, 8.5f, 4.57f, 8.5f, 6.5f)
            curveTo(8.5f, 8.03f, 9.48f, 9.33f, 10.85f, 9.8f)
            lineTo(9.5f, 11f)
            lineTo(10.2f, 11.7f)
            lineTo(8.5f, 17f)
            lineTo(6.5f, 18.5f)
            lineTo(6.5f, 20.5f)
            lineTo(17.5f, 20.5f)
            lineTo(17.5f, 18.5f)
            lineTo(15.5f, 17f)
            lineTo(13.8f, 11.7f)
            lineTo(14.5f, 11f)
            lineTo(13.15f, 9.8f)
            curveTo(14.52f, 9.33f, 15.5f, 8.03f, 15.5f, 6.5f)
            curveTo(15.5f, 4.57f, 13.93f, 3f, 12f, 3f)
            close()
        }
    }.build()
}

@Composable
fun FloatingNavBar(
    selectedTab: NavTab,
    onTabSelected: (NavTab) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(bottom = 18.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(32.dp),
            color = PillSurface,
            tonalElevation = 0.dp,
            shadowElevation = 10.dp
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                NavIconButton(
                    icon = ChessPawnIcon,
                    contentDescription = "Play",
                    selected = selectedTab == NavTab.Play,
                    onClick = { onTabSelected(NavTab.Play) }
                )
                NavIconButton(
                    icon = Icons.Rounded.Person,
                    contentDescription = "Profile",
                    selected = selectedTab == NavTab.Profile,
                    onClick = { onTabSelected(NavTab.Profile) }
                )
                NavIconButton(
                    icon = Icons.Rounded.Settings,
                    contentDescription = "Settings",
                    selected = selectedTab == NavTab.Settings,
                    onClick = { onTabSelected(NavTab.Settings) }
                )
            }
        }
    }
}

@Composable
private fun NavIconButton(
    icon: ImageVector,
    contentDescription: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(if (selected) ActiveAmberBg else Color.Transparent)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (selected) ActiveAmber else TextMuted,
            modifier = Modifier.size(24.dp)
        )
    }
}
