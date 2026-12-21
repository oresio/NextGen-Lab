package com.rflex.iptv.ui.home

import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.rflex.iptv.playback.youtube.TrailerStreams
import com.rflex.iptv.ui.theme.RflexDeepNavy

@OptIn(UnstableApi::class)
@Composable
fun RflexHeroTrailerBanner(
    title: String,
    backdropUrl: String?,
    clearLogoUrl: String?,
    year: String,
    tmdbScore: String,
    imdbScore: String?,
    rottenTomatoes: String?,
    overview: String,
    trailerStreams: TrailerStreams?,
    isBannerActive: Boolean = true,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var isVideoPlaying by remember(trailerStreams?.videoId) { mutableStateOf(false) }

    val trailerPlayer = remember {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_ONE
            volume = 0f
            playWhenReady = true
        }
    }

    LaunchedEffect(trailerStreams, isBannerActive) {
        isVideoPlaying = false
        trailerPlayer.stop()
        trailerPlayer.clearMediaItems()

        val videoUrl = trailerStreams?.video?.url
        if (!isBannerActive || videoUrl.isNullOrBlank()) return@LaunchedEffect

        val dataSourceFactory = DefaultHttpDataSource.Factory()
        val videoSource = ProgressiveMediaSource.Factory(dataSourceFactory)
            .createMediaSource(MediaItem.fromUri(videoUrl))

        val audioUrl = trailerStreams?.audio?.url
        if (!audioUrl.isNullOrBlank()) {
            val audioSource = ProgressiveMediaSource.Factory(dataSourceFactory)
                .createMediaSource(MediaItem.fromUri(audioUrl))
            trailerPlayer.setMediaSource(MergingMediaSource(videoSource, audioSource))
        } else {
            trailerPlayer.setMediaSource(videoSource)
        }

        trailerPlayer.prepare()
        trailerPlayer.play()
    }

    DisposableEffect(lifecycleOwner, trailerPlayer) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> trailerPlayer.pause()
                Lifecycle.Event.ON_RESUME -> if (isBannerActive && isVideoPlaying) trailerPlayer.play()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)

        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                isVideoPlaying = true
            }
            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                isVideoPlaying = false
            }
        }
        trailerPlayer.addListener(listener)

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            trailerPlayer.removeListener(listener)
            trailerPlayer.release()
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(290.dp)
            .background(RflexDeepNavy)
    ) {
        Crossfade(targetState = backdropUrl, animationSpec = tween(450), label = "heroBackdrop") { img ->
            if (!img.isNullOrBlank()) {
                AsyncImage(
                    model = img,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        0.0f to Color(0xF5050B14),
                        0.36f to Color(0xD9050B14),
                        0.62f to Color(0x33050B14),
                        1.0f to Color(0x66050B14)
                    )
                )
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to RflexDeepNavy,
                        0.15f to Color.Transparent,
                        0.75f to Color.Transparent,
                        1.0f to RflexDeepNavy
                    )
                )
        )

        Column(
            modifier = Modifier
                .width(520.dp)
                .fillMaxHeight()
                .padding(horizontal = 24.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.Center
        ) {
            if (!clearLogoUrl.isNullOrBlank()) {
                AsyncImage(
                    model = clearLogoUrl,
                    contentDescription = title,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .height(72.dp)
                        .widthIn(max = 330.dp)
                )
            } else {
                Text(
                    text = title.ifBlank { "Rflex" },
                    color = Color.White,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (year.isNotBlank()) HeroMetaBadge(year)
                HeroMetaBadge("FHD", isHighlight = true)
                HeroMetaBadge("5.1")
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("TMDB", color = Color(0xFF00E5FF), fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                    HeroScoreChip(tmdbScore)
                }

                imdbScore?.let { score ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Surface(color = Color(0xFFF5C518), shape = RoundedCornerShape(4.dp)) {
                            Text(
                                text = "IMDb",
                                color = Color.Black,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                        HeroScoreChip(score)
                    }
                }

                rottenTomatoes?.let { rt ->
                    Text(
                        text = "🍅 $rt",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = overview,
                color = Color(0xFFE2E8F0),
                fontSize = 13.sp,
                lineHeight = 18.sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(14.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    modifier = Modifier
                        .height(40.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color(0xFF0077FF), Color(0xFF00B4FF))
                            )
                        )
                        .border(1.dp, Color(0x9980E5FF), CircleShape)
                        .padding(horizontal = 22.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Assistir", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Box(
                    modifier = Modifier
                        .height(40.dp)
                        .clip(CircleShape)
                        .background(Color(0x660E1B2E))
                        .border(1.dp, Color(0x6638BDF8), CircleShape)
                        .padding(horizontal = 22.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Info, null, tint = Color.White, modifier = Modifier.size(17.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Detalhes", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        val trailerBoxShape = RoundedCornerShape(16.dp)
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 24.dp)
                .width(340.dp)
                .height(192.dp)
                .clip(trailerBoxShape)
                .background(Color(0xCC050B14))
                .border(2.dp, Color(0xFF00E5FF), trailerBoxShape)
        ) {
            if (!backdropUrl.isNullOrBlank()) {
                AsyncImage(
                    model = backdropUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            if (isVideoPlaying) {
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            player = trailerPlayer
                            useController = false
                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                            layoutParams = FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0x4D050B14)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(42.dp)
                    )
                }
            }
            Text(
                text = "Trailer",
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            )
            Surface(
                color = Color(0x99050B14),
                shape = CircleShape,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(10.dp)
                    .size(30.dp)
                    .border(1.dp, Color(0x4DFFFFFF), CircleShape)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.VolumeOff,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        content()
    }
}

@Composable
private fun HeroMetaBadge(text: String, isHighlight: Boolean = false) {
    Surface(
        color = if (isHighlight) Color.White else Color(0x660E1B2E),
        shape = RoundedCornerShape(6.dp),
        modifier = Modifier.border(
            width = 1.dp,
            color = if (isHighlight) Color.White else Color(0x4D38BDF8),
            shape = RoundedCornerShape(6.dp)
        )
    ) {
        Text(
            text = text,
            color = if (isHighlight) Color(0xFF050B14) else Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun HeroScoreChip(score: String) {
    Surface(
        color = Color(0x99050B14),
        shape = RoundedCornerShape(6.dp),
        modifier = Modifier.border(1.dp, Color(0x4D38BDF8), RoundedCornerShape(6.dp))
    ) {
        Text(
            text = score,
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
        )
    }
}
