package com.rflex.iptv.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val RflexDeepNavy = Color(0xFF050B14)
val RflexGlassTop = Color(0xCC152B49)
val RflexGlassBottom = Color(0xE6081322)
val RflexCyanGlow = Color(0xFF00E5FF)
val RflexElectricBlue = Color(0xFF0077FF)

@Composable
fun RflexLogoMark(modifier: Modifier = Modifier.size(40.dp)) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0x5500E5FF), Color(0x1A0077FF), Color.Transparent),
                center = Offset(w * 0.48f, h * 0.5f),
                radius = w * 0.65f
            ),
            radius = w * 0.65f,
            center = Offset(w * 0.48f, h * 0.5f)
        )
        val outerRPath = Path().apply {
            moveTo(w * 0.18f, h * 0.14f)
            lineTo(w * 0.62f, h * 0.14f)
            quadraticTo(w * 0.86f, h * 0.14f, w * 0.86f, h * 0.38f)
            quadraticTo(w * 0.86f, h * 0.56f, w * 0.66f, h * 0.60f)
            lineTo(w * 0.88f, h * 0.86f)
            lineTo(w * 0.66f, h * 0.86f)
            lineTo(w * 0.47f, h * 0.62f)
            lineTo(w * 0.35f, h * 0.62f)
            lineTo(w * 0.35f, h * 0.86f)
            lineTo(w * 0.18f, h * 0.86f)
            close()
        }
        drawPath(
            path = outerRPath,
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFF80F5FF), Color(0xFF00C2FF), Color(0xFF0066FF)),
                start = Offset(0f, 0f), end = Offset(w, h)
            )
        )
        drawPath(path = outerRPath, color = Color(0xB3FFFFFF), style = Stroke(width = w * 0.025f))
        val playCutout = Path().apply {
            moveTo(w * 0.40f, h * 0.27f)
            lineTo(w * 0.65f, h * 0.38f)
            lineTo(w * 0.40f, h * 0.49f)
            close()
        }
        drawPath(path = playCutout, color = RflexDeepNavy)
        drawPath(path = playCutout, color = Color(0x8000E5FF), style = Stroke(width = w * 0.02f))
    }
}

@Composable
fun RflexBrandLogo(
    iconSize: Dp = 36.dp,
    fontSize: TextUnit = 24.sp,
    modifier: Modifier = Modifier
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier) {
        RflexLogoMark(modifier = Modifier.size(iconSize))
        Spacer(modifier = Modifier.width(12.dp))
        Text("Rflex", color = Color.White, fontSize = fontSize, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.5.sp)
    }
}

@Composable
fun RflexBrandHeader(
    iconSize: Dp = 36.dp,
    fontSize: TextUnit = 24.sp,
    modifier: Modifier = Modifier
) = RflexBrandLogo(iconSize = iconSize, fontSize = fontSize, modifier = modifier)

fun Modifier.rflexGlassCard(
    cornerRadius: Dp = 20.dp,
    isFocused: Boolean = false
): Modifier = composed {
    val shape = RoundedCornerShape(cornerRadius)
    val borderBrush = if (isFocused) {
        Brush.verticalGradient(listOf(Color.White, Color(0xFF00E5FF)))
    } else {
        Brush.verticalGradient(listOf(Color(0x55FFFFFF), Color(0x3338BDF8)))
    }
    this
        .shadow(
            elevation = if (isFocused) 20.dp else 10.dp,
            shape = shape,
            ambientColor = if (isFocused) Color(0x6600E5FF) else Color(0x33000000),
            spotColor = if (isFocused) Color(0x8000E5FF) else Color(0x33000000)
        )
        .clip(shape)
        .background(Brush.verticalGradient(listOf(RflexGlassTop, RflexGlassBottom)))
        .drawBehind {
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0x2EFFFFFF), Color.Transparent),
                    startY = 0f,
                    endY = size.height * 0.35f
                )
            )
        }
        .border(width = if (isFocused) 2.dp else 1.2.dp, brush = borderBrush, shape = shape)
}
