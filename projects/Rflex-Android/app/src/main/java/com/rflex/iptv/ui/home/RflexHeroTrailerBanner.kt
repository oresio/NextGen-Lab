package com.rflex.iptv.ui.home

import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.rflex.iptv.ui.theme.RflexDeepNavy

@OptIn(UnstableApi::class)
@Composable
fun RflexHeroTrailerBanner(
    backdropUrl: String?,
    trailerStreamUrl: String?,
    trailerAudioUrl: String? = null,
    isBannerActive: Boolean = true,
    modifier: Modifier = Modifier,
    contentOverlay: @Composable BoxScope.() -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var isVideoReady by remember(trailerStreamUrl) { mutableStateOf(false) }
    var isMuted by remember { mutableStateOf(true) }
    var muteFocused by remember { mutableStateOf(false) }
    val currentBannerActive by rememberUpdatedState(isBannerActive)
    val currentTrailerUrl by rememberUpdatedState(trailerStreamUrl)

    val trailerPlayer = remember(context) {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_ONE
            volume = 0f
            playWhenReady = false
        }
    }

    LaunchedEffect(trailerStreamUrl, trailerAudioUrl, isBannerActive, trailerPlayer) {
        isVideoReady = false
        if (isBannerActive && !trailerStreamUrl.isNullOrBlank()) {
            val dataSourceFactory = DefaultDataSource.Factory(context)
            val videoSource = ProgressiveMediaSource.Factory(dataSourceFactory)
                .createMediaSource(MediaItem.fromUri(trailerStreamUrl))
            val audioUrl = trailerAudioUrl
            if (!audioUrl.isNullOrBlank()) {
                val audioSource = ProgressiveMediaSource.Factory(dataSourceFactory)
                    .createMediaSource(MediaItem.fromUri(audioUrl))
                trailerPlayer.setMediaSource(MergingMediaSource(videoSource, audioSource))
            } else {
                trailerPlayer.setMediaSource(videoSource)
            }
            trailerPlayer.prepare()
            trailerPlayer.playWhenReady = true
        } else {
            trailerPlayer.pause()
            trailerPlayer.clearMediaItems()
        }
    }

    LaunchedEffect(isMuted, trailerPlayer) {
        trailerPlayer.volume = if (isMuted) 0f else 0.5f
    }

    DisposableEffect(trailerPlayer, lifecycleOwner) {
        val lifecycleObserver = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> trailerPlayer.pause()
                Lifecycle.Event.ON_RESUME -> {
                    if (currentBannerActive && !currentTrailerUrl.isNullOrBlank()) {
                        trailerPlayer.play()
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                isVideoReady = true
            }

            override fun onPlayerError(error: PlaybackException) {
                isVideoReady = false
            }
        }
        trailerPlayer.addListener(listener)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
            trailerPlayer.removeListener(listener)
            trailerPlayer.release()
        }
    }

    val videoAlpha by animateFloatAsState(
        targetValue = if (isVideoReady && isBannerActive) 1f else 0f,
        animationSpec = tween(650),
        label = "rflexTrailerFade"
    )

    Box(modifier = modifier.background(RflexDeepNavy)) {
        if (!backdropUrl.isNullOrBlank()) {
            AsyncImage(
                model = backdropUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(0.62f)
                    .align(Alignment.CenterEnd)
            )
        }

        if (!trailerStreamUrl.isNullOrBlank()) {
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
                update = { it.player = trailerPlayer },
                modifier = Modifier.fillMaxSize().alpha(videoAlpha)
            )
        }

        Box(
            Modifier.fillMaxSize().background(
                Brush.horizontalGradient(
                    0.0f to Color(0xFA050B14),
                    0.48f to Color(0xF2050B14),
                    0.68f to Color(0xA6050B14),
                    0.84f to Color(0x33050B14),
                    1.0f to Color.Transparent
                )
            )
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    listOf(Color(0xB3050B14), Color.Transparent, Color(0x80050B14), Color(0xFA050B14))
                )
            )
        )
        contentOverlay()

        if (isVideoReady && !trailerStreamUrl.isNullOrBlank()) {
            Surface(
                onClick = { isMuted = !isMuted },
                color = if (muteFocused) Color(0xFF00A8FF) else Color(0x800E1B2E),
                shape = CircleShape,
                modifier = Modifier.align(Alignment.CenterEnd).padding(end = 48.dp).size(46.dp)
                    .focusProperties { canFocus = false }
                    .onFocusChanged { muteFocused = it.isFocused }
                    .border(
                        width = if (muteFocused) 2.dp else 1.dp,
                        color = if (muteFocused) Color(0xFF80E5FF) else Color(0x6638BDF8),
                        shape = CircleShape
                    )
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (isMuted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                        contentDescription = if (isMuted) "Ativar som do trailer" else "Silenciar trailer",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}
