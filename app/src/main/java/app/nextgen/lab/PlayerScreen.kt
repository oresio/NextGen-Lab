package app.nextgen.lab

import android.graphics.BitmapFactory
import android.widget.ImageView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.media3.ui.TrackSelectionDialogBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.net.URL

private val PlayerGreen = Color(0xFF39FF14)
private val PlayerWhite = Color(0xFFFFFFFF)
private val PlayerMuted = Color(0xFFB8BDB8)
private val PlayerPanel = Color(0xD9000000)

@Composable
fun PlayerScreen(item: MediaEntry, exoPlayer: ExoPlayer, onBack: () -> Unit) {
    val context = LocalContext.current
    var controlsVisible by remember(item.url) { mutableStateOf(true) }
    var position by remember(item.url) { mutableLongStateOf(0L) }
    var duration by remember(item.url) { mutableLongStateOf(0L) }
    var resizeMode by remember(item.url) { mutableIntStateOf(AspectRatioFrameLayout.RESIZE_MODE_FIT) }
    var focusedAction by remember { mutableStateOf("") }

    LaunchedEffect(item.url, controlsVisible) {
        while (true) {
            position = exoPlayer.currentPosition.coerceAtLeast(0L)
            duration = exoPlayer.duration.takeIf { it > 0L } ?: 0L
            delay(500)
        }
    }
    LaunchedEffect(controlsVisible, item.url) {
        if (controlsVisible) {
            delay(6500)
            controlsVisible = false
        }
    }

    Box(
        Modifier.fillMaxSize().background(Color.Black).focusable()
            .onKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown) {
                    if (!controlsVisible) controlsVisible = true
                    else if (event.key == Key.Back || event.key == Key.Escape) { onBack(); true }
                    else false
                } else false
            }
    ) {
        AndroidView(
            factory = { ctx -> PlayerView(ctx).apply {
                player = exoPlayer
                useController = false
                resizeMode = resizeMode
                keepScreenOn = true
                setShutterBackgroundColor(android.graphics.Color.BLACK)
            } },
            update = { view -> view.player = exoPlayer; view.resizeMode = resizeMode },
            modifier = Modifier.fillMaxSize().clickable { controlsVisible = !controlsVisible }
        )

        if (controlsVisible) {
            Column(
                Modifier.fillMaxSize().background(PlayerPanel).padding(horizontal = 34.dp, vertical = 22.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                    PlayerAction("‹  VOLTAR", "back", focusedAction, { focusedAction = it }) { onBack() }
                    Spacer(Modifier.width(22.dp))
                    Column(Modifier.weight(1f)) {
                        Text(item.title, color = PlayerWhite, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        Text(item.kind, color = PlayerMuted, fontSize = 12.sp)
                    }
                    PlayerAction("ÁUDIO", "audio", focusedAction, { focusedAction = it }) {
                        TrackSelectionDialogBuilder(context, "Faixa de áudio", exoPlayer, C.TRACK_TYPE_AUDIO).build().show()
                    }
                    Spacer(Modifier.width(8.dp))
                    PlayerAction("LEGENDAS", "subs", focusedAction, { focusedAction = it }) {
                        TrackSelectionDialogBuilder(context, "Legendas", exoPlayer, C.TRACK_TYPE_TEXT).build().show()
                    }
                    Spacer(Modifier.width(8.dp))
                    PlayerAction("VÍDEO", "video", focusedAction, { focusedAction = it }) {
                        TrackSelectionDialogBuilder(context, "Qualidade de vídeo", exoPlayer, C.TRACK_TYPE_VIDEO).build().show()
                    }
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    PlayerAction("−10 s", "rewind", focusedAction, { focusedAction = it }) { exoPlayer.seekBack(); controlsVisible = true }
                    Spacer(Modifier.width(28.dp))
                    PlayerAction(if (exoPlayer.isPlaying) "PAUSAR" else "REPRODUZIR", "play", focusedAction, { focusedAction = it }) {
                        if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                        controlsVisible = true
                    }
                    Spacer(Modifier.width(28.dp))
                    PlayerAction("+10 s", "forward", focusedAction, { focusedAction = it }) { exoPlayer.seekForward(); controlsVisible = true }
                }

                Column(Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(formatPlayerTime(position), color = PlayerWhite, fontSize = 12.sp)
                        Slider(
                            value = if (duration > 0L) position.coerceIn(0L, duration).toFloat() else 0f,
                            onValueChange = { position = it.toLong(); controlsVisible = true },
                            onValueChangeFinished = { exoPlayer.seekTo(position) },
                            valueRange = 0f..(duration.coerceAtLeast(1L).toFloat()),
                            modifier = Modifier.weight(1f).padding(horizontal = 12.dp)
                        )
                        Text(formatPlayerTime(duration), color = PlayerWhite, fontSize = 12.sp)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        PlayerAction(
                            when (resizeMode) {
                                AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> "FORMATO: ZOOM"
                                AspectRatioFrameLayout.RESIZE_MODE_FILL -> "FORMATO: ESTICAR"
                                else -> "FORMATO: ORIGINAL"
                            }, "ratio", focusedAction, { focusedAction = it }
                        ) {
                            resizeMode = when (resizeMode) {
                                AspectRatioFrameLayout.RESIZE_MODE_FIT -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                                else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerAction(
    label: String,
    id: String,
    focused: String,
    onFocused: (String) -> Unit,
    action: () -> Unit
) {
    val isFocused = focused == id
    Box(
        Modifier.onFocusChanged { if (it.isFocused) onFocused(id) }
            .focusable()
            .border(if (isFocused) 2.dp else 1.dp, if (isFocused) PlayerGreen else Color(0xFF667066), RoundedCornerShape(7.dp))
            .background(if (isFocused) PlayerGreen else Color(0xFF202520), RoundedCornerShape(7.dp))
            .clickable { action() }
            .onKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && (event.key == Key.Enter || event.key == Key.DirectionCenter)) {
                    action(); true
                } else false
            }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = if (isFocused) Color.Black else PlayerWhite, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

private fun formatPlayerTime(ms: Long): String {
    val total = (ms.coerceAtLeast(0L) / 1000L).toInt()
    return "%02d:%02d:%02d".format(total / 3600, (total % 3600) / 60, total % 60)
}
