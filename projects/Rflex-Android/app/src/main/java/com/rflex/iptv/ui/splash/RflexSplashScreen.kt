package com.rflex.iptv.ui.splash

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rflex.iptv.ui.theme.RflexDeepNavy
import com.rflex.iptv.ui.theme.RflexLogoMark
import kotlinx.coroutines.delay

@Composable
fun RflexSplashScreen(onSplashFinished: () -> Unit) {
    val infiniteTransition = rememberInfiniteTransition(label = "splashLoader")
    val loaderOffset by infiniteTransition.animateFloat(
        initialValue = -0.4f,
        targetValue = 1.4f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "loaderOffset"
    )
    LaunchedEffect(Unit) {
        delay(2500L)
        onSplashFinished()
    }
    Box(
        modifier = Modifier.fillMaxSize().background(
            Brush.radialGradient(listOf(Color(0xFF0C2342), Color(0xFF071324), RflexDeepNavy))
        ),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            RflexLogoMark(modifier = Modifier.width(110.dp).height(110.dp))
            Spacer(modifier = Modifier.height(18.dp))
            Text("Rflex", color = Color.White, fontSize = 46.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
            Text(
                "Rflex",
                color = Color(0xFF38BDF8),
                fontSize = 46.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.sp,
                modifier = Modifier.graphicsLayer { scaleY = -0.65f }.alpha(0.18f)
            )
            Spacer(modifier = Modifier.height(24.dp))
            Box(
                modifier = Modifier.width(280.dp).height(6.dp).clip(CircleShape)
                    .background(Color(0x330E1B2E)).border(1.dp, Color(0x4D38BDF8), CircleShape)
            ) {
                Box(
                    modifier = Modifier.fillMaxHeight().fillMaxWidth(0.42f)
                        .graphicsLayer { translationX = loaderOffset * 280.dp.toPx() }
                        .clip(CircleShape)
                        .background(
                            Brush.horizontalGradient(listOf(Color.Transparent, Color(0xFF00E5FF), Color(0xFF80F5FF), Color.Transparent))
                        )
                )
            }
        }
    }
}
