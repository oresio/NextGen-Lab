package com.rflex.iptv.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

@Composable
fun RflexToastHost(modifier: Modifier = Modifier) {
    val toast = RflexToastManager.currentToast
    LaunchedEffect(toast?.id) {
        val active = toast ?: return@LaunchedEffect
        delay(active.durationMs)
        RflexToastManager.dismiss(active.id)
    }
    Box(modifier.fillMaxSize().padding(top = 72.dp, end = 42.dp), contentAlignment = Alignment.TopEnd) {
        AnimatedVisibility(visible = toast != null,
            enter = slideInVertically(initialOffsetY = { -40 }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { -40 }) + fadeOut()) {
            toast?.let { data ->
                val shape = RoundedCornerShape(36.dp)
                Row(Modifier.widthIn(min = 260.dp, max = 620.dp)
                    .shadow(16.dp, shape, ambientColor = data.type.glowColor, spotColor = data.type.glowColor)
                    .clip(shape)
                    .background(Brush.verticalGradient(listOf(Color(0xE0162B49), Color(0xF0091526))))
                    .drawBehind {
                        drawRect(Brush.radialGradient(listOf(data.type.glowColor, Color.Transparent),
                            center = Offset(42f, size.height / 2f), radius = size.width * 0.65f))
                        drawRect(Brush.verticalGradient(listOf(Color(0x38FFFFFF), Color.Transparent),
                            startY = 0f, endY = size.height * 0.45f))
                    }
                    .border(1.5.dp, Brush.verticalGradient(listOf(Color(0x80FFFFFF), data.type.borderColor)), shape)
                    .heightIn(min = 60.dp).padding(horizontal = 28.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(28.dp).background(data.type.glowColor, RoundedCornerShape(50)),
                        contentAlignment = Alignment.Center) {
                        Text(data.type.symbol, color = data.type.accentColor, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.width(14.dp))
                    Text(data.message, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 2)
                }
            }
        }
    }
}