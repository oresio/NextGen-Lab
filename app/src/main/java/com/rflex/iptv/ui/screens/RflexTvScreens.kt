package com.rflex.iptv.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.rflex.iptv.data.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val RflexNavy = Color(0xFF061323)
private val RflexCyan = Color(0xFF00E5FF)
private val RflexMuted = Color(0xFF94A3B8)
private val RflexPanel = Color(0xFF10243A)

private fun Modifier.rflexPanel(focused: Boolean = false) = this
    .clip(RoundedCornerShape(16.dp))
    .background(Color(0xCC10243A))
    .border(if (focused) 2.dp else 1.dp, if (focused) RflexCyan else Color(0x335E829A), RoundedCornerShape(16.dp))

/** TV guide with category rail, channel list and a real Media3 preview. */
@Composable
fun RflexLiveTvHubScreen(
    account: XtreamAccount,
    channels: List<LiveChannel>,
    onOpenFullScreenPlayer: (Int) -> Unit
) {
    val context = LocalContext.current
    val categories = listOf("Todos", "Desporto", "Notícias", "Entretenimento", "Cinema")
    var category by remember { mutableStateOf("Todos") }
    var selectedId by remember(channels) { mutableIntStateOf(channels.firstOrNull()?.streamId ?: -1) }
    var guide by remember(selectedId) { mutableStateOf<List<EpgProgramme>>(emptyList()) }
    val visible = remember(channels, category) {
        if (category == "Todos") channels else channels.filter { ch ->
            val n = ch.name.lowercase()
            when (category) {
                "Desporto" -> listOf("sport", "eleven", "dazn", "eurosport", "sports").any(n::contains)
                "Notícias" -> listOf("news", "cnn", "bbc", "sic notícias", "cmtv", "euronews").any(n::contains)
                "Cinema" -> listOf("cine", "cinema", "film", "movie", "hollywood").any(n::contains)
                else -> listOf("discovery", "history", "national geo", "mtv", "sic", "tvi", "rtp").any(n::contains)
            }
        }
    }
    LaunchedEffect(visible) {
        if (visible.none { it.streamId == selectedId }) {
            selectedId = visible.firstOrNull()?.streamId ?: -1
        }
    }
    val selected = visible.firstOrNull { it.streamId == selectedId } ?: visible.firstOrNull()
    val preview = remember { ExoPlayer.Builder(context).build() }
    LaunchedEffect(selected?.streamId) {
        guide = selected?.let { withContext(Dispatchers.IO) {
            runCatching { XtreamClient.getShortEpg(account, it.streamId, 5) }.getOrDefault(emptyList())
        } } ?: emptyList()
        selected?.let { ch ->
            preview.setMediaItem(MediaItem.fromUri(XtreamClient.buildLiveUrl(account, ch)))
            preview.prepare()
            preview.playWhenReady = true
        } ?: preview.stop()
    }
    DisposableEffect(preview) { onDispose { preview.release() } }

    Column(Modifier.fillMaxSize().background(RflexNavy).padding(horizontal = 26.dp, vertical = 16.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Rflex", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
            Text("GUIA DE TV AO VIVO", color = RflexMuted, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        }
        Spacer(Modifier.height(18.dp))
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            LazyColumn(Modifier.weight(0.18f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(categories) { item ->
                    var focused by remember { mutableStateOf(false) }
                    Surface(onClick = { category = item }, modifier = Modifier.fillMaxWidth().height(46.dp)
                        .onFocusChanged { focused = it.isFocused },
                        color = if (focused || category == item) Color(0x4438BDF8) else Color.Transparent,
                        shape = RoundedCornerShape(12.dp),
                        border = if (focused) BorderStroke(1.dp, RflexCyan) else null) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 10.dp)) {
                            if (category == item) Box(Modifier.width(4.dp).height(22.dp).background(RflexCyan, CircleShape))
                            Spacer(Modifier.width(9.dp))
                            Text(item, color = Color.White, fontSize = 14.sp, fontWeight = if (category == item) FontWeight.Bold else FontWeight.Normal)
                        }
                    }
                }
            }
            LazyColumn(Modifier.weight(0.42f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(visible, key = { it.streamId }) { ch ->
                    var focused by remember { mutableStateOf(false) }
                    Surface(onClick = { selectedId = ch.streamId; onOpenFullScreenPlayer(ch.streamId) },
                        modifier = Modifier.fillMaxWidth().onFocusChanged {
                            focused = it.isFocused
                            if (it.isFocused) selectedId = ch.streamId
                        },
                        color = if (focused || selectedId == ch.streamId) Color(0x4420BDEB) else Color(0x6610243A),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(if (focused || selectedId == ch.streamId) 2.dp else 1.dp,
                            if (focused || selectedId == ch.streamId) RflexCyan else Color(0x335E829A))) {
                        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text((channels.indexOfFirst { it.streamId == ch.streamId } + 1).toString(), color = RflexMuted, fontSize = 12.sp, modifier = Modifier.width(38.dp))
                            AsyncImage(model = ch.streamIcon, contentDescription = ch.name,
                                modifier = Modifier.size(42.dp).clip(RoundedCornerShape(8.dp)), contentScale = ContentScale.Fit)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(ch.name, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                    Text("AO VIVO", color = Color.White, fontSize = 9.sp,
                                        modifier = Modifier.background(Color(0xFFE11D48), RoundedCornerShape(4.dp)).padding(horizontal = 5.dp, vertical = 2.dp))
                                }
                                Text(if (selectedId == ch.streamId) guide.firstOrNull()?.title ?: "A carregar EPG…" else "Selecionar canal",
                                    color = RflexMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                val currentProgramme = if (selectedId == ch.streamId) guide.firstOrNull() else null
                                val progress = currentProgramme?.let { programme ->
                                    val now = System.currentTimeMillis() / 1000L
                                    if (programme.endTimestamp > programme.startTimestamp) {
                                        ((now - programme.startTimestamp).toFloat() /
                                            (programme.endTimestamp - programme.startTimestamp).toFloat()).coerceIn(0f, 1f)
                                    } else 0f
                                } ?: 0f
                                LinearProgressIndicator(progress = { progress },
                                    color = RflexCyan, trackColor = Color(0x332FFFFFF), modifier = Modifier.fillMaxWidth().height(3.dp))
                            }
                        }
                    }
                }
            }
            Column(Modifier.weight(0.40f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(18.dp))
                    .background(Color.Black).border(1.dp, RflexCyan.copy(alpha = .55f), RoundedCornerShape(18.dp))) {
                    AndroidView(factory = { ctx -> PlayerView(ctx).apply {
                        player = preview
                        useController = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    } }, modifier = Modifier.fillMaxSize())
                }
                selected?.let { ch ->
                    Column(Modifier.fillMaxWidth().weight(1f).rflexPanel().padding(18.dp),
                        verticalArrangement = Arrangement.SpaceBetween) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(ch.name, color = RflexCyan, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text(guide.firstOrNull()?.title ?: "Sem informação de programação",
                                color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold, maxLines = 2)
                            Text(guide.getOrNull(1)?.let { "A seguir: ${it.title}" } ?: "Próximo programa indisponível",
                                color = RflexMuted, fontSize = 13.sp, maxLines = 2)
                            guide.drop(2).forEach { p -> Text(p.title, color = RflexMuted, fontSize = 12.sp, maxLines = 1) }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            HubAction("Ecrã inteiro", Modifier.weight(1f)) { onOpenFullScreenPlayer(ch.streamId) }
                            HubAction("☆ Favorito", Modifier) {
                                context.getSharedPreferences("rflex_favorites", 0).edit().putBoolean(ch.streamId.toString(), true).apply()
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HubAction(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Surface(onClick = onClick, modifier = modifier.height(44.dp).onFocusChanged { focused = it.isFocused },
        color = if (focused) Color(0xFF0077FF) else Color(0x3326A7E8),
        shape = CircleShape, border = BorderStroke(1.dp, if (focused) RflexCyan else Color(0x445E829A))) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
            Text(label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
    }
}

data class RflexSearchEntry(val title: String, val posterUrl: String, val kind: String, val id: Int)

@Composable
fun RflexSearchScreen(
    entries: List<RflexSearchEntry>,
    onSelectItem: (RflexSearchEntry) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("Todos") }
    val filters = listOf("Todos", "Filmes", "Séries", "Canais TV")
    val rows = listOf("1 2 3 4 5 6 7 8 9 0", "Q W E R T Y U I O P", "A S D F G H J K L", "Z X C V B N M")
    val results = remember(query, filter, entries) {
        entries.filter { (query.isBlank() || it.title.contains(query, true)) && (filter == "Todos" || it.kind == filter) }
    }
    Column(Modifier.fillMaxSize().background(RflexNavy).padding(horizontal = 28.dp, vertical = 16.dp)) {
        Text("Rflex  /  PESQUISA", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(22.dp)) {
            Column(Modifier.weight(0.40f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth().height(52.dp).rflexPanel(true).padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("⌕", color = RflexCyan, fontSize = 25.sp)
                    Spacer(Modifier.width(10.dp))
                    Text(if (query.isBlank()) "Pesquisar filmes, séries ou canais…" else "$query|",
                        color = if (query.isBlank()) RflexMuted else Color.White, fontSize = 15.sp, maxLines = 1)
                }
                rows.forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        row.split(" ").forEach { key -> SearchKey(key, Modifier.weight(1f)) { query += key } }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SearchKey("ESPAÇO", Modifier.weight(1.3f)) { query += " " }
                    SearchKey("APAGAR", Modifier.weight(1.2f)) { query = query.dropLast(1) }
                    SearchKey("LIMPAR", Modifier.weight(1f)) { query = "" }
                }
            }
            Column(Modifier.weight(0.60f)) {
                Text(if (query.isBlank()) "Sugestões em Destaque" else "Resultados para \"$query\"",
                    color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    filters.forEach { f ->
                        var focused by remember { mutableStateOf(false) }
                        Surface(onClick = { filter = f }, modifier = Modifier.height(36.dp).onFocusChanged { focused = it.isFocused },
                            color = if (focused || filter == f) Color(0xFF0077FF) else Color(0x332FFFFFF),
                            shape = CircleShape, border = if (focused) BorderStroke(1.dp, RflexCyan) else null) {
                            Box(Modifier.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                                Text(f, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                LazyVerticalGrid(columns = GridCells.Fixed(4), horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
                    gridItems(results, key = { "${it.kind}-${it.id}" }) { entry ->
                        var focused by remember { mutableStateOf(false) }
                        Surface(onClick = { onSelectItem(entry) }, modifier = Modifier.aspectRatio(.68f)
                            .onFocusChanged { focused = it.isFocused },
                            color = RflexPanel, shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(if (focused) 3.dp else 1.dp, if (focused) RflexCyan else Color(0x335E829A))) {
                            Box {
                                AsyncImage(model = entry.posterUrl, contentDescription = entry.title,
                                    contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                Text(entry.title, color = Color.White, fontSize = 11.sp, maxLines = 2,
                                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                                        .background(Color(0xCC061323)).padding(6.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchKey(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Surface(onClick = onClick, modifier = modifier.height(43.dp).onFocusChanged { focused = it.isFocused },
        color = if (focused) Color(0xFF00A8FF) else Color(0x6620334A),
        shape = RoundedCornerShape(9.dp), border = BorderStroke(if (focused) 2.dp else 1.dp,
            if (focused) Color(0xFF80E5FF) else Color(0x335E829A))) {
        Box(contentAlignment = Alignment.Center) { Text(label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
    }
}

@Composable
fun RflexDetailsScreen(
    title: String,
    overview: String,
    backdropUrl: String,
    posterUrl: String,
    seasons: List<Int> = emptyList(),
    onPlay: (Int?) -> Unit
) {
    var season by remember(seasons) { mutableIntStateOf(seasons.firstOrNull() ?: 1) }
    Box(Modifier.fillMaxSize().background(RflexNavy)) {
        AsyncImage(model = backdropUrl, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Brush.horizontalGradient(
            listOf(Color(0xEE061323), Color(0x99061323), Color(0xCC061323)))))
        Row(Modifier.fillMaxSize().padding(42.dp), horizontalArrangement = Arrangement.spacedBy(28.dp),
            verticalAlignment = Alignment.CenterVertically) {
            AsyncImage(model = posterUrl, contentDescription = title, modifier = Modifier.width(220.dp).height(320.dp)
                .clip(RoundedCornerShape(14.dp)), contentScale = ContentScale.Crop)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(title, color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Bold)
                Text(overview, color = Color(0xFFE2E8F0), fontSize = 16.sp, maxLines = 5, overflow = TextOverflow.Ellipsis)
                if (seasons.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        seasons.forEach { value ->
                            var focused by remember { mutableStateOf(false) }
                            Surface(onClick = { season = value }, modifier = Modifier.onFocusChanged { focused = it.isFocused },
                                color = if (season == value || focused) Color(0xFF0077FF) else RflexPanel,
                                shape = RoundedCornerShape(10.dp)) {
                                Text("Temporada $value", color = Color.White, modifier = Modifier.padding(12.dp))
                            }
                        }
                    }
                    Text("Temporada selecionada: $season", color = RflexMuted, fontSize = 13.sp)
                }
                HubAction("▶  Reproduzir", Modifier.width(190.dp)) { onPlay(seasons.takeIf { it.isNotEmpty() }?.let { season }) }
            }
        }
    }
}

@Composable
fun RflexSettingsScreen(
    profileName: String,
    serverUrl: String,
    onLogout: () -> Unit
) {
    val categories = listOf("Conta Xtream", "Reprodução e Vídeo", "Áudio e Legendas",
        "Controlo Parental", "Armazenamento e Cache", "Acerca da Rflex")
    var selected by remember { mutableStateOf(categories.first()) }
    var notice by remember { mutableStateOf("") }
    Row(Modifier.fillMaxSize().background(RflexNavy).padding(28.dp), horizontalArrangement = Arrangement.spacedBy(22.dp)) {
        Column(Modifier.weight(.58f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth().rflexPanel().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(50.dp).clip(CircleShape).background(Color(0x4438BDF8)).border(1.dp, RflexCyan, CircleShape),
                    contentAlignment = Alignment.Center) {
                    Text(profileName.take(1).uppercase(), color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(profileName, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text("Ligado a: $serverUrl", color = RflexMuted, fontSize = 12.sp, maxLines = 1)
                }
            }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(categories) { item ->
                    var focused by remember { mutableStateOf(false) }
                    Surface(onClick = { selected = item; notice = "" },
                        modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused },
                        color = if (selected == item || focused) Color(0x4420BDEB) else Color(0x6610243A),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(if (focused) 2.dp else 1.dp, if (focused) RflexCyan else Color(0x335E829A))) {
                        Text(item, color = Color.White, fontSize = 15.sp, modifier = Modifier.padding(16.dp))
                    }
                }
            }
        }
        Column(Modifier.weight(.42f).fillMaxHeight().rflexPanel().padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(selected, color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Bold)
            Text(when(selected) {
                "Conta Xtream" -> "Detalhes da ligação e sessão ativa"
                "Reprodução e Vídeo" -> "Motor de reprodução Media3"
                "Áudio e Legendas" -> "Preferências de idioma e legendas"
                "Controlo Parental" -> "Bloqueio de categorias por PIN"
                "Armazenamento e Cache" -> "Cache de imagens e metadados"
                else -> "Versão e informações do sistema"
            }, color = RflexMuted, fontSize = 13.sp)
            when(selected) {
                "Conta Xtream" -> {
                    SettingsTile("Perfil ativo", profileName) {}
                    SettingsTile("Servidor", serverUrl) {}
                    SettingsTile("Terminar sessão", "Sair", true) { onLogout() }
                }
                "Reprodução e Vídeo" -> {
                    SettingsTile("Motor de vídeo", "Jetpack Media3 1.6.1") {}
                    SettingsTile("Compatibilidade", "Android 6+ / Fire OS 8") {}
                }
                "Áudio e Legendas" -> {
                    SettingsTile("Idioma preferido", "Português (Portugal)") {}
                    SettingsTile("Alternativa", "Português (Brasil) / Inglês") {}
                }
                "Armazenamento e Cache" -> SettingsTile("Limpar cache", "Libertar espaço") {
                    notice = "A limpeza de cache será ligada ao armazenamento na próxima etapa."
                }
                "Acerca da Rflex" -> SettingsTile("Rflex", "Versão da aplicação") {}
                else -> SettingsTile("Estado", "Ainda não configurado") {}
            }
            if (notice.isNotBlank()) Text(notice, color = RflexCyan, fontSize = 12.sp)
            Spacer(Modifier.weight(1f))
            Text("▲▼ Navegar   OK Selecionar   Voltar Sair", color = RflexMuted, fontSize = 11.sp)
        }
    }
}

@Composable
private fun SettingsTile(label: String, value: String, danger: Boolean = false, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Surface(onClick = onClick, modifier = Modifier.fillMaxWidth().height(52.dp).onFocusChanged { focused = it.isFocused },
        color = if (focused) Color(0xFF0077FF) else if (danger) Color(0x33FF4D4D) else Color(0x221FFFFFF),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(if (focused) 2.dp else 1.dp, if (danger) Color(0xFFFF6464) else Color(0x335E829A))) {
        Row(Modifier.fillMaxSize().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = if (danger) Color(0xFFFF9999) else Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(value, color = if (focused) Color.White else RflexCyan, fontSize = 12.sp, maxLines = 1)
        }
    }
}
