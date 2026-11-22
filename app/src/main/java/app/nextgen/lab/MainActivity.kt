package app.nextgen.lab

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
import coil.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.EventNote
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.launch

private val Bg = Color(0xFF080A08)
private val Panel = Color(0xFF151915)
private val Green = Color(0xFF39FF14)
private val White = Color(0xFFF4F6F4)
private val Muted = Color(0xFF9AA39A)
private val NavOrder = listOf("Início", "Filmes", "Séries", "TV", "EPG", "Playlists", "Downloads", "Pesquisa", "Atualizações", "Definições")

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { NextGenApp() }
    }
}

@Composable
private fun NextGenApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var page by remember { mutableStateOf("Início") }
    var source by remember { mutableStateOf(PlaylistRepository.saved(context).firstOrNull()) }
    var entries by remember { mutableStateOf<List<MediaEntry>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("Todas") }
    var playing by remember { mutableStateOf<MediaEntry?>(null) }
    var seriesInfo by remember { mutableStateOf<XtreamSeriesInfo?>(null) }
    var epg by remember { mutableStateOf<EpgData?>(null) }
    var selectedEpgChannel by remember { mutableStateOf("") }
    var featuredMetadata by remember { mutableStateOf<TmdbMetadata?>(null) }
    var availableUpdate by remember { mutableStateOf<AppUpdate?>(null) }
    var updateStatus by remember { mutableStateOf("Ainda não foi verificada.") }
    val player = remember { ExoPlayer.Builder(context).build().apply { trackSelectionParameters = trackSelectionParameters.buildUpon().setPreferredTextLanguages("pt-PT", "pt-BR", "en").build() } }
    DisposableEffect(Unit) { onDispose { player.release() } }

    LaunchedEffect(Unit) {
        try {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            @Suppress("DEPRECATION")
            val code = if (android.os.Build.VERSION.SDK_INT >= 28) info.longVersionCode.toInt() else info.versionCode
            availableUpdate = UpdateRepository.check(code)
            updateStatus = if (availableUpdate == null) "A aplicação já está atualizada." else "Está disponível a versão ${availableUpdate?.version}."
        } catch (e: Exception) { updateStatus = e.message ?: "Não foi possível verificar atualizações." }
    }

    LaunchedEffect(source?.id) {
        val current = source
        if (current != null) {
            loading = true; error = ""
            try { entries = PlaylistRepository.loadCatalog(current) }
            catch (e: Exception) { error = e.message ?: "Erro ao carregar catálogo"; entries = emptyList() }
            finally { loading = false }
            if (current.epgUrl.isNotBlank()) {
                try { epg = EpgRepository.load(current.epgUrl) } catch (e: Exception) { error = "Catálogo carregado; EPG: ${e.message}" }
            }
        } else entries = emptyList()
    }

    LaunchedEffect(entries) {
        val featured = entries.firstOrNull { it.kind == "Filme" } ?: entries.firstOrNull { it.kind == "Série" }
        featuredMetadata = if (featured != null) runCatching { TmdbRepository.find(featured.title, featured.kind) }.getOrNull() else null
    }

    LaunchedEffect(playing?.url) {
        playing?.let { item ->
            player.stop()
            player.setMediaItem(MediaItem.fromUri(item.url))
            player.prepare()
            player.playWhenReady = true
        }
    }

    MaterialTheme {
        Surface(Modifier.fillMaxSize(), color = Bg) {
            Column(Modifier.fillMaxSize().padding(horizontal = 26.dp, vertical = 16.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Next", color = White, fontSize = 26.sp, fontWeight = FontWeight.Black)
                    Text("Gen", color = Green, fontSize = 26.sp, fontWeight = FontWeight.Black)
                    Text(" LAB", color = White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(24.dp))
                    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        NavOrder.forEach { item -> NavItem(item, navIcon(item), page == item) { page = item; playing = null; seriesInfo = null } }
                    }
                }
                Spacer(Modifier.height(18.dp))
                when {
                    playing != null -> if (playing!!.kind == "TV") LiveTvPlayerScreen(playing!!, entries.filter { it.kind == "TV" }, player, epg, source?.name ?: "", onSelectChannel = { playing = it }, onBack = { playing = null }) else PlayerScreen(playing!!, player, { playing = null })
                    seriesInfo != null -> SeriesDetailsScreen(seriesInfo!!, onPlay = { url, title -> playing = MediaEntry(title, title, url, "", "Episódio") }, onBack = { seriesInfo = null })
                    page == "Atualizações" -> UpdatesScreen(availableUpdate, updateStatus, { availableUpdate = it }, { updateStatus = it })
                    page == "Playlists" || page == "Definições" -> XtreamSettingsPage { connected -> source = connected; page = "Início" }
                    page == "Início" -> HomeScreen(entries, source, loading, error, featuredMetadata, onOpen = { page = it }, onPlay = { playing = it })
                    page == "TV" -> CatalogScreen("Televisão", entries.filter { it.kind == "TV" }, loading, error, selectedCategory, { selectedCategory = it }, onPlay = { playing = it })
                    page == "Filmes" -> CatalogScreen("Filmes", entries.filter { it.kind == "Filme" }, loading, error, selectedCategory, { selectedCategory = it }, onPlay = { playing = it })
                    page == "Séries" -> CatalogScreen("Séries", entries.filter { it.kind == "Série" }, loading, error, selectedCategory, { selectedCategory = it }, onPlay = { item ->
                        val active = source
                        if (active != null) scope.launch { loading = true; try { seriesInfo = PlaylistRepository.loadSeriesDetails(active, item.id) } catch (e: Exception) { error = e.message ?: "Erro ao abrir série" } finally { loading = false } }
                    })
                    page == "EPG" -> EpgScreen(epg, entries.filter { it.kind == "TV" }, selectedEpgChannel, { selectedEpgChannel = it }, loading, error)
                    page == "Pesquisa" -> SearchScreen(query, { query = it }, entries.filter { it.title.contains(query, true) || it.group.contains(query, true) }, onPlay = { playing = it }, onSeries = { item ->
                        val active = source
                        if (active != null) scope.launch { try { seriesInfo = PlaylistRepository.loadSeriesDetails(active, item.id) } catch (e: Exception) { error = e.message ?: "Erro ao abrir série" } }
                    })
                    page == "Downloads" -> EmptyScreen("Downloads", "Ainda não existem downloads nesta instalação.")
                    else -> EmptyScreen("NextGen Lab", "Escolhe uma secção no menu.")
                }
            }
        }
    }
}

private fun navIcon(label: String): ImageVector = when (label) {
    "Início" -> Icons.Filled.Home
    "Filmes" -> Icons.Filled.Movie
    "Séries" -> Icons.Filled.PlaylistPlay
    "TV" -> Icons.Filled.LiveTv
    "EPG" -> Icons.Filled.EventNote
    "Playlists" -> Icons.Filled.PlaylistPlay
    "Downloads" -> Icons.Filled.Download
    "Pesquisa" -> Icons.Filled.Search
    "Atualizações" -> Icons.Filled.SystemUpdate
    else -> Icons.Filled.Settings
}

@Composable
private fun NavItem(label: String, icon: ImageVector, selected: Boolean, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Box(Modifier.onFocusChanged { focused = it.isFocused }.focusable().clickable { onClick() }
        .background(if (selected || focused) Green else Color.Transparent, RoundedCornerShape(6.dp)).padding(horizontal = 8.dp, vertical = 9.dp)
        .onKeyEvent { e -> if (e.type == KeyEventType.KeyDown && (e.key == Key.Enter || e.key == Key.DirectionCenter)) { onClick(); true } else false },
        contentAlignment = Alignment.Center) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            androidx.compose.material3.Icon(icon, contentDescription = label, tint = if (selected || focused) Color.Black else Muted, modifier = Modifier.size(16.dp))
            Text(label, color = if (selected || focused) Color.Black else White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun HomeScreen(entries: List<MediaEntry>, source: XtreamSource?, loading: Boolean, error: String, featured: TmdbMetadata?, onOpen: (String) -> Unit, onPlay: (MediaEntry) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Text("Início", color = White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Text(source?.name ?: "Configura a tua conta Xtream Codes para começar", color = Muted, fontSize = 13.sp)
        Spacer(Modifier.height(16.dp))
        if (source == null) ActionTile("Adicionar ligação Xtream Codes", "Introduz o servidor, utilizador e palavra-passe") { onOpen("Playlists") }
        else {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SummaryTile("TV", entries.count { it.kind == "TV" }.toString(), Modifier.weight(1f)) { onOpen("TV") }
                SummaryTile("Filmes", entries.count { it.kind == "Filme" }.toString(), Modifier.weight(1f)) { onOpen("Filmes") }
                SummaryTile("Séries", entries.count { it.kind == "Série" }.toString(), Modifier.weight(1f)) { onOpen("Séries") }
            }
            Spacer(Modifier.height(18.dp))
            val hero = entries.firstOrNull { it.kind == "Filme" } ?: entries.firstOrNull { it.kind == "Série" }
            if (hero != null) {
                Box(Modifier.fillMaxWidth().height(220.dp).background(Panel, RoundedCornerShape(12.dp))) {
                    if (!featured?.backdropUrl.isNullOrBlank()) {
                        AsyncImage(model = featured?.backdropUrl, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    }
                    Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().background(Color(0xCC050705)).padding(16.dp)) {
                        if (!featured?.clearLogoUrl.isNullOrBlank()) {
                            AsyncImage(model = featured?.clearLogoUrl, contentDescription = featured?.title, contentScale = ContentScale.Fit, modifier = Modifier.width(190.dp).height(58.dp))
                        } else {
                            Text(featured?.title ?: hero.title, color = White, fontSize = 22.sp, fontWeight = FontWeight.Black, maxLines = 1)
                        }
                        val synopsis = featured?.overview?.takeIf { it.isNotBlank() } ?: hero.plot
                        if (synopsis.isNotBlank()) Text(synopsis, color = White, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        val details = listOfNotNull(featured?.year?.takeIf { it.isNotBlank() }, featured?.rating?.takeIf { it.isNotBlank() }?.let { "TMDB $it" }, hero.kind).joinToString("  •  ")
                        if (details.isNotBlank()) Text(details, color = Green, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.height(18.dp))
            }
            Text("Adicionados recentemente", color = White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) { items(entries.filter { it.kind != "Série" }.take(12)) { item -> EntryRow(item, onClick = { onPlay(item) }) } }
        }
        if (loading) Text("A carregar dados do servidor…", color = Green, modifier = Modifier.padding(top = 10.dp))
        if (error.isNotBlank()) Text(error, color = Color(0xFFFF8A80), modifier = Modifier.padding(top = 8.dp))
    }
}

@Composable
private fun SummaryTile(label: String, value: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(modifier.background(Panel, RoundedCornerShape(9.dp)).clickable { onClick() }.padding(16.dp)) {
        Text(value, color = Green, fontSize = 27.sp, fontWeight = FontWeight.Bold)
        Text(label, color = White, fontSize = 13.sp)
    }
}

@Composable
private fun ActionTile(title: String, subtitle: String, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(10.dp)).clickable { onClick() }.padding(20.dp)) {
        Text(title, color = Green, fontSize = 19.sp, fontWeight = FontWeight.Bold)
        Text(subtitle, color = Muted, fontSize = 13.sp)
    }
}

@Composable
private fun CatalogScreen(title: String, all: List<MediaEntry>, loading: Boolean, error: String, category: String, onCategory: (String) -> Unit, onPlay: (MediaEntry) -> Unit) {
    val categories = listOf("Todas") + all.map { it.group }.distinct().sorted()
    val shown = if (category == "Todas") all else all.filter { it.group == category }
    Column(Modifier.fillMaxSize()) {
        Text(title, color = White, fontSize = 27.sp, fontWeight = FontWeight.Bold)
        Text("${all.size} itens", color = Muted, fontSize = 12.sp)
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            categories.take(7).forEach { cat ->
                Text(cat, color = if (category == cat) Green else Muted, modifier = Modifier.clickable { onCategory(cat) }.padding(7.dp), fontSize = 12.sp)
            }
        }
        if (loading) Text("A carregar…", color = Green)
        if (error.isNotBlank()) Text(error, color = Color(0xFFFF8A80))
        if (shown.isEmpty() && !loading) Text("Sem conteúdo. Verifica a ligação Xtream Codes.", color = Muted, modifier = Modifier.padding(top = 18.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(7.dp)) { items(shown) { item -> EntryRow(item, onClick = { onPlay(item) }) } }
    }
}

@Composable
private fun EntryRow(item: MediaEntry, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().heightIn(min = 66.dp).background(if (focused) Color(0xFF233020) else Panel, RoundedCornerShape(8.dp))
        .border(if (focused) 2.dp else 1.dp, if (focused) Green else Color(0xFF303830), RoundedCornerShape(8.dp))
        .onFocusChanged { focused = it.isFocused }.focusable().clickable { onClick() }
        .onKeyEvent { e -> if (e.type == KeyEventType.KeyDown && (e.key == Key.Enter || e.key == Key.DirectionCenter)) { onClick(); true } else false }
        .padding(horizontal = 13.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(item.title, color = White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(item.group + if (item.rating.isNotBlank()) "  •  ${item.rating}" else "", color = Muted, fontSize = 11.sp)
        }
        Text(if (item.kind == "Série") "DETALHES" else "ASSISTIR", color = Green, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun SearchScreen(query: String, onQuery: (String) -> Unit, results: List<MediaEntry>, onPlay: (MediaEntry) -> Unit, onSeries: (MediaEntry) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Text("Pesquisa", color = White, fontSize = 27.sp, fontWeight = FontWeight.Bold)
        BasicTextField(query, onQuery, modifier = Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(8.dp)).padding(13.dp), textStyle = TextStyle(color = White, fontSize = 16.sp), decorationBox = { inner -> Box { if (query.isEmpty()) Text("Pesquisar filmes, séries ou canais…", color = Muted); inner() } })
        Spacer(Modifier.height(12.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(7.dp)) { items(results) { item -> EntryRow(item) { if (item.kind == "Série") onSeries(item) else onPlay(item) } } }
    }
}

@Composable
private fun SeriesDetailsScreen(info: XtreamSeriesInfo, onPlay: (String, String) -> Unit, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Text("‹  VOLTAR", color = Green, modifier = Modifier.clickable { onBack() }.padding(8.dp))
        Text(info.name, color = White, fontSize = 27.sp, fontWeight = FontWeight.Bold)
        Text(info.plot, color = Muted, fontSize = 13.sp)
        Spacer(Modifier.height(12.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(info.seasons) { season ->
                Text(season.name, color = Green, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                season.episodes.forEach { episode ->
                    Row(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(7.dp)).clickable { onPlay(episode.url, episode.title) }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) { Text("${episode.episodeNumber}. ${episode.title}", color = White); Text(episode.plot, color = Muted, fontSize = 11.sp, maxLines = 2) }
                        Text("ASSISTIR", color = Green, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun EpgScreen(epg: EpgData?, channels: List<MediaEntry>, selected: String, onSelected: (String) -> Unit, loading: Boolean, error: String) {
    Column(Modifier.fillMaxSize()) {
        Text("EPG", color = White, fontSize = 27.sp, fontWeight = FontWeight.Bold)
        Text("Guia de programação XMLTV associado à tua conta Xtream.", color = Muted, fontSize = 12.sp)
        if (epg == null) Text(if (loading) "A carregar EPG…" else "Configura um URL XMLTV nas definições da lista.", color = Muted, modifier = Modifier.padding(top = 16.dp))
        if (error.isNotBlank()) Text(error, color = Color(0xFFFF8A80))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(channels) { channel ->
                val id = channel.epgId.ifBlank { channel.id }
                val pair = epg?.nowNext(id)
                Column(Modifier.fillMaxWidth().background(if (selected == id) Color(0xFF233020) else Panel, RoundedCornerShape(7.dp)).clickable { onSelected(id) }.padding(12.dp)) {
                    Text(channel.title, color = White, fontWeight = FontWeight.Bold)
                    Text("Agora: ${pair?.first?.title ?: "Sem correspondência"}", color = Green, fontSize = 12.sp)
                    Text("A seguir: ${pair?.second?.title ?: "—"}", color = Muted, fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
private fun EmptyScreen(title: String, message: String) {
    Column(Modifier.fillMaxSize().background(Panel, RoundedCornerShape(10.dp)).padding(22.dp)) { Text(title, color = White, fontSize = 26.sp, fontWeight = FontWeight.Bold); Text(message, color = Muted, modifier = Modifier.padding(top = 8.dp)) }
}

