package com.rflex.iptv.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.rflex.iptv.data.SeriesEpisode

/** Full-screen episode playback using the stream URL returned by Xtream get_series_info. */
@Composable
fun RflexSeriesEpisodePlayer(
    episode: SeriesEpisode,
    seriesTitle: String,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val player = remember(episode.id, episode.streamUrl) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(episode.streamUrl))
            prepare()
            playWhenReady = true
        }
    }
    DisposableEffect(player) { onDispose { player.release() } }
    Column(Modifier.fillMaxSize().background(Color(0xFF050B14)).padding(18.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Surface(onClick = onBack, color = Color(0xFF10243A)) {
                Text("‹  Voltar", Modifier.padding(horizontal = 16.dp, vertical = 10.dp), color = Color.White, fontSize = 14.sp)
            }
            Spacer(Modifier.width(18.dp))
            Text("$seriesTitle  •  T${episode.season}:E${episode.episodeNum}  •  ${episode.title}",
                color = Color.White, fontSize = 16.sp, maxLines = 1)
        }
        Spacer(Modifier.height(12.dp))
        AndroidView(
            modifier = Modifier.fillMaxWidth().weight(1f).background(Color.Black),
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = true
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    this.player = player
                }
            },
            update = { it.player = player }
        )
    }
}
