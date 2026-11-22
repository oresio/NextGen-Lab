package app.nextgen.lab

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.delay

private val LiveGreen = Color(0xFF39FF14)
private val LiveWhite = Color.White
private val LiveMuted = Color(0xFFB8BDB8)
private val LivePanel = Color(0xD9000000)

@Composable
fun LiveTvPlayerScreen(
    item: MediaEntry,
    channels: List<MediaEntry>,
    player: ExoPlayer,
    epg: EpgData?,
    providerName: String,
    onSelectChannel: (MediaEntry) -> Unit,
    onBack: () -> Unit
) {
    var controlsVisible by remember(item.url) { mutableStateOf(true) }
    var channelListVisible by remember { mutableStateOf(false) }
    var optionsVisible by remember { mutableStateOf(false) }
    var muted by remember { mutableStateOf(false) }
    var focusedId by remember { mutableStateOf(item.id) }
    var position by remember(item.url) { mutableLongStateOf(0L) }
    var duration by remember(item.url) { mutableLongStateOf(0L) }

    LaunchedEffect(item.url) {
        while (true) {
            position = player.currentPosition.coerceAtLeast(0L)
            duration = player.duration.takeIf { it > 0L } ?: 0L
            delay(500)
        }
    }
    LaunchedEffect(controlsVisible, item.url) {
        if (controlsVisible) { delay(6500); controlsVisible = false; channelListVisible = false; optionsVisible = false }
    }

    val nowNext = epg?.nowNext(item.epgId.ifBlank { item.id })
    Box(
        Modifier.fillMaxSize().background(Color.Black).focusable()
            .onKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) false
                else when (event.key) {
                    Key.Back, Key.Escape -> {
                        when {
                            optionsVisible -> optionsVisible = false
                            channelListVisible -> channelListVisible = false
                            controlsVisible -> onBack()
                            else -> controlsVisible = true
                        }
                        true
                    }
                    Key.DirectionLeft -> { controlsVisible = true; channelListVisible = true; optionsVisible = false; true }
                    Key.DirectionRight -> { controlsVisible = true; optionsVisible = true; channelListVisible = false; true }
                    Key.DirectionCenter, Key.Enter -> {
                        if (!controlsVisible) controlsVisible = true
                        else if (!channelListVisible && !optionsVisible) { if (player.isPlaying) player.pause() else player.play() }
                        true
                    }
                    else -> { controlsVisible = true; true }
                }
            }
    ) {
        AndroidView(
            factory = { ctx -> PlayerView(ctx).apply { this.player = player; useController = false; keepScreenOn = true; setShutterBackgroundColor(android.graphics.Color.BLACK) } },
            update = { it.player = player },
            modifier = Modifier.fillMaxSize()
        )

        if (controlsVisible) {
            Box(Modifier.fillMaxSize().background(LivePanel))
            Column(Modifier.align(Alignment.BottomStart).padding(start = 34.dp, bottom = 42.dp, end = 260.dp)) {
                Text(providerName.uppercase(), color = LiveMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp), modifier = Modifier.padding(vertical = 5.dp)) {
                    LiveTag("LIVE")
                    if (item.rating.isNotBlank()) LiveTag(item.rating)
                    if (item.group.isNotBlank()) LiveTag(item.group)
                }
                Text(item.title, color = LiveWhite, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("Agora: ${nowNext?.first?.title ?: "Nenhum programa encontrado"}", color = LiveWhite, fontSize = 12.sp, maxLines = 1)
                Text("A seguir: ${nowNext?.second?.title ?: "—"}", color = LiveMuted, fontSize = 11.sp, maxLines = 1)
                Spacer(Modifier.height(9.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (duration > 0L) liveTime(position) else "EM DIRETO", color = LiveWhite, fontSize = 11.sp)
                    Box(Modifier.weight(1f).padding(horizontal = 10.dp).height(3.dp).background(Color(0xFF626862), RoundedCornerShape(2.dp))) {
                        if (duration > 0L) Box(Modifier.fillMaxHeight().fillMaxWidth((position.toFloat()/duration).coerceIn(0f,1f)).background(LiveGreen))
                    }
                    Text(if (duration > 0L) liveTime(duration) else "LIVE", color = LiveWhite, fontSize = 11.sp)
                }
            }
            Row(Modifier.align(Alignment.Center), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(30.dp)) {
                LiveControl("−10", "rewind") { player.seekBack() }
                LiveControl(if (player.isPlaying) "Ⅱ" else "▶", "play") { if (player.isPlaying) player.pause() else player.play() }
                LiveControl("+10", "forward") { player.seekForward() }
            }
            Row(Modifier.align(Alignment.BottomEnd).padding(end = 34.dp, bottom = 46.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LiveControl(if (muted) "SOM OFF" else "SOM", "mute") { muted = !muted; player.volume = if (muted) 0f else 1f }
                LiveControl("OPÇÕES", "options") { optionsVisible = !optionsVisible; channelListVisible = false }
                LiveControl("CANAIS", "channels") { channelListVisible = !channelListVisible; optionsVisible = false }
            }
        }

        if (channelListVisible) {
            Column(Modifier.align(Alignment.CenterStart).fillMaxHeight().width(330.dp).background(Color(0xF20A0D0A)).padding(14.dp)) {
                Text("CANAIS", color = LiveGreen, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(channels) { channel ->
                        var focused by remember(channel.id) { mutableStateOf(false) }
                        Row(
                            Modifier.fillMaxWidth().background(if (channel.id == item.id || focused) Color(0xFF263323) else Color.Transparent, RoundedCornerShape(5.dp))
                                .border(if (channel.id == item.id || focused) 1.dp else 0.dp, if (channel.id == item.id || focused) LiveGreen else Color.Transparent, RoundedCornerShape(5.dp))
                                .onFocusChanged { focused = it.isFocused }.focusable().clickable { onSelectChannel(channel) }
                                .onKeyEvent { e -> if (e.type == KeyEventType.KeyDown && (e.key == Key.Enter || e.key == Key.DirectionCenter)) { onSelectChannel(channel); true } else false }
                                .padding(horizontal = 9.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(channel.title, color = LiveWhite, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }

        if (optionsVisible) {
            Column(Modifier.align(Alignment.CenterEnd).width(250.dp).background(Color(0xF20A0D0A), RoundedCornerShape(8.dp)).padding(16.dp)) {
                Text("OPÇÕES DO LEITOR", color = LiveGreen, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Spacer(Modifier.height(12.dp))
                LiveOption("Faixa de áudio") { optionsVisible = false }
                LiveOption("Legendas") { optionsVisible = false }
                LiveOption("Formato de imagem") { optionsVisible = false }
            }
        }
    }
}

@Composable
private fun LiveTag(label: String) {
    Text(label, color = LiveGreen, fontSize = 9.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.border(1.dp, LiveGreen, RoundedCornerShape(3.dp)).padding(horizontal = 5.dp, vertical = 3.dp))
}

@Composable
private fun LiveControl(label: String, id: String, action: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Box(Modifier.onFocusChanged { focused = it.isFocused }.focusable()
        .background(if (focused) LiveGreen else Color(0xCC171B17), RoundedCornerShape(5.dp))
        .border(1.dp, if (focused) LiveGreen else Color(0xFF697069), RoundedCornerShape(5.dp))
        .clickable { action() }
        .onKeyEvent { e -> if (e.type == KeyEventType.KeyDown && (e.key == Key.Enter || e.key == Key.DirectionCenter)) { action(); true } else false }
        .padding(horizontal = 13.dp, vertical = 9.dp), contentAlignment = Alignment.Center) {
        Text(label, color = if (focused) Color.Black else LiveWhite, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun LiveOption(label: String, action: () -> Unit) {
    Text(label, color = LiveWhite, fontSize = 12.sp, modifier = Modifier.fillMaxWidth().clickable { action() }.padding(vertical = 9.dp))
}

private fun liveTime(ms: Long): String {
    val sec = (ms.coerceAtLeast(0L) / 1000L).toInt()
    return "%02d:%02d:%02d".format(sec / 3600, (sec % 3600) / 60, sec % 60)
}
