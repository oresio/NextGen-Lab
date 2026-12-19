package com.rflex.iptv.playback

import android.view.ViewGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.rflex.iptv.playback.youtube.TrailerStreams

/**
 * Inline, controls-free trailer surface. Place this as the first child of the banner Box
 * so title, metadata, synopsis and actions are composed above it.
 */
@OptIn(UnstableApi::class)
@Composable
fun RflexTrailerPlayer(
    streams: TrailerStreams,
    modifier: Modifier = Modifier,
    volume: Float = 0.5f
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val player = remember(streams.video.url, streams.audio?.url) {
        ExoPlayer.Builder(context).build().apply {
            this.volume = volume.coerceIn(0f, 1f)
            repeatMode = ExoPlayer.REPEAT_MODE_OFF
            playWhenReady = true
            val dataSourceFactory = DefaultDataSource.Factory(context)
            val videoSource = ProgressiveMediaSource.Factory(dataSourceFactory)
                .createMediaSource(MediaItem.fromUri(requireNotNull(streams.video.url)))
            val audioUrl = streams.audio?.url
            if (audioUrl != null) {
                val audioSource = ProgressiveMediaSource.Factory(dataSourceFactory)
                    .createMediaSource(MediaItem.fromUri(audioUrl))
                setMediaSource(MergingMediaSource(videoSource, audioSource))
            } else {
                setMediaSource(videoSource)
            }
            prepare()
        }
    }

    DisposableEffect(player) {
        onDispose { player.release() }
    }

    AndroidView(
        modifier = modifier,
        factory = { viewContext ->
            PlayerView(viewContext).apply {
                useController = false
                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
                player = this@RflexTrailerPlayer.player
            }
        },
        update = { it.player = player }
    )
}
