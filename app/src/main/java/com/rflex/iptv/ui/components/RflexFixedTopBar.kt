package com.rflex.iptv.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rflex.iptv.ui.home.RflexMainTab
import com.rflex.iptv.ui.theme.RflexBrandLogo
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun RflexFixedTopBar(
    activeTab: RflexMainTab?,
    isSearchActive: Boolean = false,
    isSettingsActive: Boolean = false,
    onSelectTab: (RflexMainTab) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    var currentTime by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        val formatter = SimpleDateFormat("HH:mm", Locale.getDefault())
        while (true) {
            currentTime = formatter.format(Date())
            delay(1000L)
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        RflexBrandLogo()

        Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(
                    Brush.horizontalGradient(
                        0.0f to Color(0xB3081626),
                        0.5f to Color(0xCC0E1B2E),
                        1.0f to Color(0xB3081626)
                    )
                )
                .border(
                    width = 1.dp,
                    brush = Brush.horizontalGradient(
                        0.0f to Color(0x4D38BDF8),
                        0.5f to Color(0x8000E5FF),
                        1.0f to Color(0x4D38BDF8)
                    ),
                    shape = CircleShape
                )
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            RflexMainTab.entries.forEach { tab ->
                val isSelected = activeTab == tab && !isSearchActive && !isSettingsActive
                val tabIcon = remember(tab) {
                    when (tab) {
                        RflexMainTab.INICIO -> Icons.Rounded.Home
                        RflexMainTab.TV -> Icons.Rounded.LiveTv
                        RflexMainTab.FILMES -> Icons.Rounded.Movie
                        RflexMainTab.SERIES -> Icons.Rounded.VideoLibrary
                    }
                }

                TopBarTabPill(
                    label = tab.label,
                    icon = tabIcon,
                    isSelected = isSelected,
                    onClick = { onSelectTab(tab) }
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            TopBarCapsuleCircleIcon(
                icon = Icons.Rounded.Search,
                isSelected = isSearchActive,
                onClick = onOpenSearch
            )

            TopBarCapsuleCircleIcon(
                icon = Icons.Rounded.Person,
                isSelected = isSettingsActive,
                onClick = onOpenSettings
            )
        }

        Text(
            text = currentTime,
            color = Color.White,
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.5.sp
        )
    }
}

@Composable
private fun TopBarTabPill(
    label: String,
    icon: ImageVector,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val highlighted = isSelected || isFocused

    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = when {
            isFocused -> Color(0xFF00B4FF)
            isSelected -> Color(0xFF0077FF)
            else -> Color.Transparent
        },
        modifier = Modifier
            .height(40.dp)
            .onFocusChanged { isFocused = it.isFocused }
            .focusable()
            .border(
                width = if (highlighted) 1.5.dp else 0.dp,
                color = if (isFocused) Color(0xFF00E5FF) else if (isSelected) Color(0x9980E5FF) else Color.Transparent,
                shape = CircleShape
            )
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 20.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = Color.White,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = label,
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = if (highlighted) FontWeight.Bold else FontWeight.Medium
            )
        }
    }
}

@Composable
private fun TopBarCapsuleCircleIcon(
    icon: ImageVector,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val highlighted = isSelected || isFocused

    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = when {
            isFocused -> Color(0xFF00B4FF)
            isSelected -> Color(0xFF0077FF)
            else -> Color(0x66050B14)
        },
        modifier = Modifier
            .size(40.dp)
            .onFocusChanged { isFocused = it.isFocused }
            .focusable()
            .border(
                width = if (highlighted) 1.5.dp else 1.dp,
                color = if (highlighted) Color(0xFF00E5FF) else Color(0x4D38BDF8),
                shape = CircleShape
            )
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
