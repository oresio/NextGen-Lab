package com.rflex.iptv.ui.search

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.rflex.iptv.data.*
import com.rflex.iptv.ui.home.RflexMainTab
import com.rflex.iptv.ui.theme.RflexBrandLogo
import com.rflex.iptv.ui.theme.RflexDeepNavy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private enum class SearchFilter(val label: String) {
    TUDO("Tudo"),
    FILMES("Filmes"),
    SERIES("Séries"),
    CANAIS("Canais TV")
}

private sealed class SearchResultItem {
    abstract val key: String
    abstract val title: String
    abstract val imageUrl: String?
    abstract val badge: String

    data class Movie(val stream: VodStream) : SearchResultItem() {
        override val key = "vod_${stream.streamId}"
        override val title = stream.name
        override val imageUrl = stream.streamIcon
        override val badge = "FILME"
    }

    data class Series(val stream: SeriesStream) : SearchResultItem() {
        override val key = "ser_${stream.seriesId}"
        override val title = stream.name
        override val imageUrl = stream.cover
        override val badge = "SÉRIE"
    }

    data class Channel(val stream: LiveChannel) : SearchResultItem() {
        override val key = "tv_${stream.streamId}"
        override val title = stream.name
        override val imageUrl = stream.streamIcon
        override val badge = "TV AO VIVO"
    }
}

@Composable
fun RflexSearchScreen(
    account: XtreamAccount,
    onPlayVod: (VodStream) -> Unit,
    onOpenSeriesDetails: (SeriesStream) -> Unit,
    onPlayLiveChannel: (List<LiveChannel>, LiveChannel) -> Unit,
    onSelectTab: (RflexMainTab) -> Unit,
    onOpenSettings: () -> Unit,
    onBack: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    var activeFilter by remember { mutableStateOf(SearchFilter.TUDO) }
    var movies by remember { mutableStateOf<List<VodStream>>(emptyList()) }
    var series by remember { mutableStateOf<List<SeriesStream>>(emptyList()) }
    var channels by remember { mutableStateOf<List<LiveChannel>>(emptyList()) }
    val firstKeyFocus = remember { FocusRequester() }

    LaunchedEffect(account) {
        withContext(Dispatchers.IO) {
            movies = runCatching { XtreamClient.getVodStreams(account) }.getOrDefault(emptyList())
            series = runCatching { XtreamClient.getSeries(account) }.getOrDefault(emptyList())
            channels = runCatching { XtreamClient.getLiveChannels(account) }.getOrDefault(emptyList())
        }
    }

    LaunchedEffect(Unit) {
        runCatching { firstKeyFocus.requestFocus() }
    }

    val results = remember(query, activeFilter, movies, series, channels) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return@remember emptyList()
        val list = mutableListOf<SearchResultItem>()
        if (activeFilter == SearchFilter.TUDO || activeFilter == SearchFilter.FILMES) {
            list += movies.filter { it.name.lowercase().contains(q) }.take(40).map { SearchResultItem.Movie(it) }
        }
        if (activeFilter == SearchFilter.TUDO || activeFilter == SearchFilter.SERIES) {
            list += series.filter { it.name.lowercase().contains(q) }.take(40).map { SearchResultItem.Series(it) }
        }
        if (activeFilter == SearchFilter.TUDO || activeFilter == SearchFilter.CANAIS) {
            list += channels.filter { it.name.lowercase().contains(q) }.take(40).map { SearchResultItem.Channel(it) }
        }
        list
    }

    BackHandler { onBack() }

    Column(
        modifier = Modifier.fillMaxSize().background(RflexDeepNavy).padding(horizontal = 48.dp, vertical = 22.dp)
    ) {
        SearchTopHeader(onSelectTab = onSelectTab, onOpenSettings = onOpenSettings)
        Spacer(modifier = Modifier.height(18.dp))
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            SearchOnScreenKeyboard(
                query = query,
                firstKeyFocus = firstKeyFocus,
                onAppendChar = { query += it },
                onBackspace = { if (query.isNotEmpty()) query = query.dropLast(1) },
                onClear = { query = "" }
            )
            Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SearchFilter.values().forEach { filter ->
                            var focused by remember { mutableStateOf(false) }
                            val isSelected = activeFilter == filter
                            Surface(
                                onClick = { activeFilter = filter },
                                shape = CircleShape,
                                color = when {
                                    focused -> Color(0xFF00B4FF)
                                    isSelected -> Color(0xFF0077FF)
                                    else -> Color(0x660E1B2E)
                                },
                                modifier = Modifier.height(36.dp)
                                    .onFocusChanged { focused = it.isFocused }
                                    .focusable()
                                    .border(
                                        width = if (focused) 2.dp else 1.dp,
                                        color = if (focused) Color(0xFF00E5FF) else Color(0x3338BDF8),
                                        shape = CircleShape
                                    )
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 16.dp)) {
                                    Text(
                                        text = filter.label,
                                        color = Color.White,
                                        fontSize = 13.sp,
                                        fontWeight = if (isSelected || focused) FontWeight.Bold else FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }
                    Text(
                        text = if (query.isBlank()) "Digite para pesquisar" else "${results.size} resultados",
                        color = Color(0xFF94A3B8),
                        fontSize = 13.sp
                    )
                }
                Spacer(modifier = Modifier.height(14.dp))
                if (query.isBlank()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = "Use o teclado QWERTY à esquerda para procurar filmes, séries ou canais",
                            color = Color(0xFF94A3B8),
                            fontSize = 15.sp
                        )
                    }
                } else if (results.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = "Nenhum resultado encontrado para \"$query\"",
                            color = Color(0xFFCBD5E1),
                            fontSize = 15.sp
                        )
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 150.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(results, key = { it.key }) { item ->
                            SearchResultCard(item = item) {
                                when (item) {
                                    is SearchResultItem.Movie -> onPlayVod(item.stream)
                                    is SearchResultItem.Series -> onOpenSeriesDetails(item.stream)
                                    is SearchResultItem.Channel -> onPlayLiveChannel(channels, item.stream)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchTopHeader(
    onSelectTab: (RflexMainTab) -> Unit,
    onOpenSettings: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        RflexBrandLogo()
        Row(
            modifier = Modifier.background(Color(0x800E1B2E), CircleShape)
                .border(1.dp, Color(0x4D38BDF8), CircleShape)
                .padding(horizontal = 8.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            RflexMainTab.values().forEach { tab ->
                var focused by remember { mutableStateOf(false) }
                Surface(
                    onClick = { onSelectTab(tab) },
                    color = if (focused) Color(0xFF00B4FF) else Color.Transparent,
                    shape = CircleShape,
                    modifier = Modifier.height(38.dp).onFocusChanged { focused = it.isFocused }.focusable()
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 18.dp)) {
                        Icon(tab.icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(tab.label, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SearchCircleBtn(Icons.Rounded.Search, isActive = true, onClick = {})
            SearchCircleBtn(Icons.Rounded.Person, isActive = false, onClick = onOpenSettings)
        }
    }
}

@Composable
private fun SearchCircleBtn(icon: ImageVector, isActive: Boolean, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        onClick = onClick,
        color = if (focused || isActive) Color(0xFF0077FF) else Color(0x800E1B2E),
        shape = CircleShape,
        modifier = Modifier.size(44.dp).onFocusChanged { focused = it.isFocused }.focusable()
            .border(
                width = 1.5.dp,
                color = if (focused || isActive) Color(0xFF00E5FF) else Color(0x4D38BDF8),
                shape = CircleShape
            )
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun SearchOnScreenKeyboard(
    query: String,
    firstKeyFocus: FocusRequester,
    onAppendChar: (String) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit
) {
    val qwertyRows = remember {
        listOf(
            listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0"),
            listOf("Q", "W", "E", "R", "T", "Y", "U", "I", "O", "P"),
            listOf("A", "S", "D", "F", "G", "H", "J", "K", "L", "Ç"),
            listOf("Z", "X", "C", "V", "B", "N", "M", "⌫")
        )
    }
    Column(
        modifier = Modifier.width(440.dp).fillMaxHeight().clip(RoundedCornerShape(20.dp))
            .background(Color(0x800E1B2E))
            .border(1.dp, Color(0x4D38BDF8), RoundedCornerShape(20.dp))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(12.dp))
                .background(Color(0xCC050B14))
                .border(1.5.dp, Color(0xFF00E5FF), RoundedCornerShape(12.dp))
                .padding(horizontal = 14.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Text(
                text = if (query.isEmpty()) "Pesquisar..." else "$query|",
                color = if (query.isEmpty()) Color(0xFF64748B) else Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            qwertyRows.forEachIndexed { rIdx, rowKeys ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    rowKeys.forEachIndexed { cIdx, keyLabel ->
                        var focused by remember { mutableStateOf(false) }
                        val isBackspace = keyLabel == "⌫"
                        val mod = if (rIdx == 1 && cIdx == 0) Modifier.focusRequester(firstKeyFocus) else Modifier
                        Surface(
                            onClick = { if (isBackspace) onBackspace() else onAppendChar(keyLabel) },
                            color = when {
                                focused -> Color(0xFF00B4FF)
                                isBackspace -> Color(0x660E1B2E)
                                else -> Color(0x99050B14)
                            },
                            shape = RoundedCornerShape(8.dp),
                            modifier = mod.weight(if (isBackspace) 1.5f else 1f).height(42.dp)
                                .onFocusChanged { focused = it.isFocused }.focusable()
                                .border(
                                    width = if (focused) 2.dp else 1.dp,
                                    color = if (focused) Color(0xFF80E5FF) else Color(0x26FFFFFF),
                                    shape = RoundedCornerShape(8.dp)
                                )
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(keyLabel, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            KeyboardActionKey(text = "Espaço", modifier = Modifier.weight(2.2f)) { onAppendChar(" ") }
            KeyboardActionKey(text = "Limpar", modifier = Modifier.weight(1f)) { onClear() }
        }
    }
}

@Composable
private fun KeyboardActionKey(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        onClick = onClick,
        color = if (focused) Color(0xFF0077FF) else Color(0x66050B14),
        shape = RoundedCornerShape(10.dp),
        modifier = modifier.height(38.dp).onFocusChanged { focused = it.isFocused }.focusable()
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) Color(0xFF00E5FF) else Color(0x3338BDF8),
                shape = RoundedCornerShape(10.dp)
            )
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(text = text, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun SearchResultCard(item: SearchResultItem, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Column {
        Surface(
            onClick = onClick,
            color = Color(0xFF0E1B2E),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().height(210.dp)
                .onFocusChanged { focused = it.isFocused }.focusable()
                .border(
                    width = if (focused) 2.5.dp else 1.dp,
                    color = if (focused) Color(0xFF00E5FF) else Color(0x26FFFFFF),
                    shape = RoundedCornerShape(14.dp)
                )
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                AsyncImage(
                    model = item.imageUrl,
                    contentDescription = item.title,
                    contentScale = if (item is SearchResultItem.Channel) ContentScale.Fit else ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().padding(if (item is SearchResultItem.Channel) 18.dp else 0.dp)
                )
                Surface(
                    color = Color(0xCC050B14),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier.padding(8.dp).align(Alignment.TopStart)
                ) {
                    Text(
                        text = item.badge,
                        color = Color(0xFF00E5FF),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = item.title,
            color = if (focused) Color(0xFF00E5FF) else Color.White,
            fontSize = 13.sp,
            fontWeight = if (focused) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
