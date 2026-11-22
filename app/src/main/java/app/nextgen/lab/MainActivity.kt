package app.nextgen.lab

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView

private val Bg = Color(0xFF080A08)
private val Panel = Color(0xFF151915)
private val Green = Color(0xFF39FF14)
private val White = Color(0xFFF4F6F4)
private val Muted = Color(0xFF9AA39A)

private data class DemoItem(val title: String, val subtitle: String, val url: String, val kind: String)
private val demos = listOf(
    DemoItem("Big Buck Bunny", "Filme de demonstração • MP4 • 10 minutos", "https://storage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4", "Filme"),
    DemoItem("Elephants Dream", "Curta de demonstração • MP4", "https://storage.googleapis.com/gtv-videos-bucket/sample/ElephantsDream.mp4", "Filme"),
    DemoItem("Sintel", "Curta de demonstração • MP4", "https://storage.googleapis.com/gtv-videos-bucket/sample/Sintel.mp4", "Filme"),
    DemoItem("HLS Test Stream", "Teste de transmissão adaptativa • HLS", "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8", "Canal de teste"),
    DemoItem("HLS Test 2", "Teste HLS alternativo", "https://test-streams.mux.dev/test_001/stream.m3u8", "Canal de teste")
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { NextGenApp() }
    }
}

@Composable
private fun NextGenApp() {
    val context = LocalContext.current
    val tabs = listOf("Pesquisar", "Início", "TV em direto", "Gravações", "Filmes", "Séries", "Configurações")
    var page by remember { mutableStateOf("Início") }
    var playing by remember { mutableStateOf<DemoItem?>(null) }
    var query by remember { mutableStateOf("") }
    var external by remember { mutableStateOf(false) }
    val player = remember { ExoPlayer.Builder(context).build() }

    DisposableEffect(Unit) { onDispose { player.release() } }

    LaunchedEffect(playing?.url, external) {
        val item = playing
        if (item != null && !external) {
            player.setMediaItem(MediaItem.fromUri(item.url))
            player.prepare()
            player.playWhenReady = true
        }
    }

    MaterialTheme {
        Surface(Modifier.fillMaxSize(), color = Bg) {
            Column(Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 18.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Next", color = White, fontSize = 27.sp, fontWeight = FontWeight.Black)
                    Text("Gen", color = Green, fontSize = 27.sp, fontWeight = FontWeight.Black)
                    Spacer(Modifier.width(26.dp))
                    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        tabs.forEach { tab ->
                            NavItem(tab, page == tab) { page = tab; playing = null }
                        }
                    }
                }
                Spacer(Modifier.height(18.dp))
                if (playing != null) {
                    PlayerScreen(
                        item = playing!!,
                        player = player,
                        onBack = { playing = null; external = false },
                        onExternal = {
                            try {
                                context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(playing!!.url), if (playing!!.url.endsWith(".m3u8")) "application/vnd.apple.mpegurl" else "video/mp4").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            } catch (_: Exception) { }
                        }
                    )
                } else {
                    when (page) {
                        "Início" -> HomePage(onPlay = { playing = it })
                        "TV em direto" -> CatalogPage("Canais de demonstração", demos.filter { it.kind == "Canal de teste" }, onPlay = { playing = it })
                        "Gravações" -> CatalogPage("Gravações de demonstração", demos.take(2), onPlay = { playing = it })
                        "Filmes" -> CatalogPage("Filmes de demonstração", demos.filter { it.kind == "Filme" }, onPlay = { playing = it })
                        "Séries" -> CatalogPage("Conteúdo episódico de demonstração", listOf(demos[0], demos[1]), onPlay = { playing = it })
                        "Pesquisar" -> {
                            Column {
                                Text("Pesquisar conteúdo", color = White, fontSize = 25.sp, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.height(12.dp))
                                BasicTextField(value = query, onValueChange = { query = it }, singleLine = true,
                                    modifier = Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(8.dp)).padding(14.dp),
                                    textStyle = androidx.compose.ui.text.TextStyle(color = White, fontSize = 17.sp),
                                    decorationBox = { inner -> if (query.isEmpty()) Text("Nome do filme, série ou stream…", color = Muted); inner() })
                                Spacer(Modifier.height(14.dp))
                                CatalogPage("Resultados", demos.filter { it.title.contains(query, true) || it.subtitle.contains(query, true) }, onPlay = { playing = it })
                            }
                        }
                        else -> XtreamSettingsPage { page = "Início" }
                    }
                }
            }
        }
    }
}

@Composable
private fun NavItem(text: String, selected: Boolean, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Box(Modifier.padding(vertical = 4.dp).background(if (selected || focused) Green else Color.Transparent, RoundedCornerShape(7.dp))
        .onFocusChanged { focused = it.isFocused }.focusable().clickable { onClick() }
        .onKeyEvent { e -> if (e.type == KeyEventType.KeyDown && (e.key == Key.Enter || e.key == Key.DirectionCenter)) { onClick(); true } else false }
        .padding(horizontal = 10.dp, vertical = 9.dp), contentAlignment = Alignment.Center) {
        Text(text, color = if (selected || focused) Color.Black else White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun HomePage(onPlay: (DemoItem) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().weight(1f).background(Panel, RoundedCornerShape(12.dp)).padding(28.dp)) {
            Column(Modifier.align(Alignment.CenterStart).widthIn(max = 620.dp)) {
                Text("CENTRO DE TESTES", color = Green, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(10.dp))
                Text("NextGen Lab", color = White, fontSize = 34.sp, fontWeight = FontWeight.Bold)
                Text("Catálogo e reprodução de vídeo para testar a experiência completa.", color = Muted, fontSize = 16.sp)
                Spacer(Modifier.height(16.dp))
                ActionButton("Testar leitor HLS", onClick = { onPlay(demos[3]) })
                Spacer(Modifier.height(8.dp))
                ActionButton("Reproduzir Big Buck Bunny", onClick = { onPlay(demos[0]) })
            }
        }
        Spacer(Modifier.height(16.dp))
        Text("Conteúdos disponíveis para teste", color = White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            demos.take(4).forEach { DemoCard(it, Modifier.weight(1f)) { onPlay(it) } }
        }
    }
}

@Composable
private fun CatalogPage(title: String, items: List<DemoItem>, onPlay: (DemoItem) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Text(title, color = White, fontSize = 27.sp, fontWeight = FontWeight.Bold)
        Text("Fontes públicas de demonstração. Não são canais comerciais.", color = Muted, fontSize = 13.sp)
        Spacer(Modifier.height(14.dp))
        if (items.isEmpty()) Text("Não foram encontrados resultados.", color = Muted)
        else LazyColumn(verticalArrangement = Arrangement.spacedBy(9.dp)) {
            items(items) { item -> DemoCard(item, Modifier.fillMaxWidth()) { onPlay(item) } }
        }
    }
}

@Composable
private fun DemoCard(item: DemoItem, modifier: Modifier = Modifier, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Row(modifier.heightIn(min = 76.dp).background(if (focused) Color(0xFF243020) else Panel, RoundedCornerShape(9.dp))
        .border(if (focused) 2.dp else 1.dp, if (focused) Green else Color(0xFF303830), RoundedCornerShape(9.dp))
        .onFocusChanged { focused = it.isFocused }.focusable().clickable { onClick() }
        .onKeyEvent { e -> if (e.type == KeyEventType.KeyDown && (e.key == Key.Enter || e.key == Key.DirectionCenter)) { onClick(); true } else false }
        .padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(48.dp).background(Color(0xFF263126), RoundedCornerShape(7.dp)), contentAlignment = Alignment.Center) {
            Text(if (item.kind == "Canal de teste") "▶" else "▶", color = Green, fontSize = 22.sp)
        }
        Spacer(Modifier.width(13.dp))
        Column(Modifier.weight(1f)) {
            Text(item.title, color = White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text(item.subtitle, color = Muted, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Text("ASSISTIR", color = Green, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ActionButton(label: String, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Box(Modifier.widthIn(min = 190.dp).background(if (focused) Green else Color(0xFF202820), RoundedCornerShape(8.dp))
        .onFocusChanged { focused = it.isFocused }.focusable().clickable { onClick() }
        .onKeyEvent { e -> if (e.type == KeyEventType.KeyDown && (e.key == Key.Enter || e.key == Key.DirectionCenter)) { onClick(); true } else false }
        .padding(horizontal = 16.dp, vertical = 11.dp)) {
        Text(label, color = if (focused) Color.Black else White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
    }
}

@Composable
private fun PlayerScreen(item: DemoItem, player: ExoPlayer, onBack: () -> Unit, onExternal: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("‹  VOLTAR", color = Green, modifier = Modifier.clickable { onBack() }.focusable().padding(8.dp))
            Spacer(Modifier.width(14.dp))
            Column {
                Text(item.title, color = White, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                Text(item.subtitle, color = Muted, fontSize = 12.sp)
            }
        }
        Spacer(Modifier.height(10.dp))
        AndroidView(
            modifier = Modifier.fillMaxWidth().weight(1f).background(Color.Black),
            factory = { ctx -> PlayerView(ctx).apply {
                this.player = player
                useController = true
                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                controllerAutoShow = true
                keepScreenOn = true
            } },
            update = { it.player = player }
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ActionButton("Reiniciar", onClick = { player.seekTo(0); player.play() })
            ActionButton("Leitor externo", onClick = onExternal)
            ActionButton("Voltar ao catálogo", onClick = onBack)
        }
    }
}

@Composable
private fun SettingsPage() {
    Column(Modifier.fillMaxSize().background(Panel, RoundedCornerShape(12.dp)).padding(24.dp)) {
        Text("Configurações", color = White, fontSize = 27.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        Text("Versão 0.0.3 • Build de testes com assinatura release", color = Green, fontSize = 14.sp)
        Spacer(Modifier.height(12.dp))
        Text("Leitor interno: AndroidX Media3 / ExoPlayer", color = White, fontSize = 15.sp)
        Text("Formatos preparados: MP4 e HLS (M3U8)", color = Muted, fontSize = 13.sp)
        Spacer(Modifier.height(10.dp))
        Text("Fontes de demonstração públicas. A disponibilidade depende da ligação à Internet e do servidor de origem.", color = Muted, fontSize = 13.sp)
        Spacer(Modifier.height(10.dp))
        Text("Esta versão não inclui playlists privadas, EPG comercial, contas ou canais licenciados.", color = Muted, fontSize = 13.sp)
    }
}
