package com.rflex.iptv.ui.details

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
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

@Composable
fun RflexSeriesDetailsScreen(
    account: XtreamAccount,
    series: SeriesStream,
    metadata: EnrichedMediaMetadata?,
    onPlayEpisode: (List<SeriesEpisode>, SeriesEpisode) -> Unit,
    onSelectTab: (RflexMainTab) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    onBack: () -> Unit
) {
    var allEpisodes by remember(series.seriesId) { mutableStateOf<List<SeriesEpisode>>(emptyList()) }
    var isLoading by remember(series.seriesId) { mutableStateOf(true) }
    val playFocus = remember { FocusRequester() }

    LaunchedEffect(account, series.seriesId) {
        isLoading = true
        allEpisodes = withContext(Dispatchers.IO) {
            runCatching { XtreamClient.getSeriesEpisodes(account, series.seriesId) }.getOrDefault(emptyList())
        }
        isLoading = false
    }
    val seasons = remember(allEpisodes) { allEpisodes.map { it.season }.distinct().sorted() }
    var selectedSeason by remember(seasons) { mutableIntStateOf(seasons.firstOrNull() ?: 1) }
    val seasonEpisodes = remember(allEpisodes, selectedSeason) {
        allEpisodes.filter { it.season == selectedSeason }.sortedBy { it.episodeNum }
    }
    LaunchedEffect(isLoading) { if (!isLoading) runCatching { playFocus.requestFocus() } }
    BackHandler { onBack() }

    val heroShape = RoundedCornerShape(26.dp, 0.dp, 0.dp, 26.dp)
    Column(Modifier.fillMaxSize().background(RflexDeepNavy).padding(horizontal = 48.dp, vertical = 22.dp)) {
        SeriesDetailsTopHeader(onSelectTab, onOpenSearch, onOpenSettings)
        Spacer(Modifier.height(16.dp))
        Box(
            Modifier.fillMaxWidth().height(280.dp).clip(heroShape).background(RflexDeepNavy)
                .border(1.5.dp, Brush.horizontalGradient(listOf(Color(0x9938BDF8), Color(0x4D00E5FF), Color.Transparent)), heroShape)
        ) {
            val backdrop = metadata?.backdropUrl ?: series.cover
            Crossfade(backdrop, animationSpec = tween(400), label = "seriesBackdrop") { image ->
                if (!image.isNullOrBlank()) AsyncImage(image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
            Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to Color(0xF5050B14), 0.38f to Color(0xD9050B14), 0.65f to Color(0x40050B14), 1f to Color.Transparent)))
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color(0x33050B14), 0.35f to Color.Transparent, 0.88f to Color(0x99050B14), 1f to RflexDeepNavy)))
            Column(Modifier.width(520.dp).fillMaxHeight().padding(horizontal = 26.dp, vertical = 18.dp), verticalArrangement = Arrangement.Center) {
                val logo = metadata?.clearLogoUrl
                if (!logo.isNullOrBlank()) AsyncImage(logo, series.name, Modifier.height(68.dp).widthIn(max = 320.dp), contentScale = ContentScale.Fit)
                else Text(metadata?.title ?: series.name, color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    metadata?.year?.takeIf { it.isNotBlank() }?.let { SeriesTagPill(it, Color(0x33FFFFFF), Color.White) }
                    SeriesTagPill("FHD", Color(0x3338BDF8), Color(0xFF38BDF8))
                    SeriesTagPill("TMDB ${metadata?.tmdbScore ?: "--"}", Color(0x3300E5FF), Color(0xFF00E5FF))
                    metadata?.imdbScore?.let { SeriesTagPill("IMDb $it", Color(0x33F5C518), Color(0xFFF5C518)) }
                }
                Spacer(Modifier.height(10.dp))
                Text(metadata?.overview?.takeIf { it.isNotBlank() } ?: "Sem sinopse disponível para esta série.", color = Color(0xFFCBD5E1), fontSize = 13.sp, lineHeight = 18.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    val first = seasonEpisodes.firstOrNull()
                    SeriesActionButton(if (first != null) "Reproduzir T${first.season} • E${first.episodeNum}" else "Reproduzir", Icons.Rounded.PlayArrow, true, Modifier.focusRequester(playFocus)) {
                        if (first != null) onPlayEpisode(seasonEpisodes, first)
                    }
                    SeriesActionButton("Voltar", Icons.Rounded.ArrowBack, false, onClick = onBack)
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        if (isLoading) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Color(0xFF00E5FF)) }
        else SeriesSeasonAndEpisodesSection(seasons, selectedSeason, seasonEpisodes, metadata?.backdropUrl ?: series.cover, { selectedSeason = it }) { ep ->
            onPlayEpisode(seasonEpisodes, ep)
        }
    }
}

@Composable
private fun SeriesDetailsTopHeader(onSelectTab: (RflexMainTab) -> Unit, onOpenSearch: () -> Unit, onOpenSettings: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        RflexBrandLogo()
        Row(Modifier.background(Color(0x800E1B2E), CircleShape).border(1.dp, Color(0x4D38BDF8), CircleShape).padding(horizontal = 8.dp, vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            RflexMainTab.values().forEach { tab ->
                var focused by remember { mutableStateOf(false) }
                val selected = tab == RflexMainTab.SERIES
                Surface(onClick = { onSelectTab(tab) }, color = if (focused) Color(0xFF00B4FF) else if (selected) Color(0xFF0077FF) else Color.Transparent, shape = CircleShape,
                    modifier = Modifier.height(38.dp).onFocusChanged { focused = it.isFocused }.focusable().border(if (focused) 1.5.dp else 0.dp, if (focused) Color(0xFF80E5FF) else Color.Transparent, CircleShape)) {
                    Row(Modifier.padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(tab.icon, null, tint = Color.White, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp))
                        Text(tab.label, color = Color.White, fontSize = 14.sp, fontWeight = if (selected || focused) FontWeight.Bold else FontWeight.Medium)
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SeriesCircleNavButton(Icons.Rounded.Search, onOpenSearch)
            SeriesCircleNavButton(Icons.Rounded.Settings, onOpenSettings)
        }
    }
}

@Composable
private fun SeriesCircleNavButton(icon: ImageVector, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Surface(onClick = onClick, color = if (focused) Color(0xFF00A8FF) else Color(0x800E1B2E), shape = CircleShape,
        modifier = Modifier.size(44.dp).onFocusChanged { focused = it.isFocused }.focusable().border(1.5.dp, if (focused) Color(0xFF80E5FF) else Color(0x4D38BDF8), CircleShape)) {
        Box(contentAlignment = Alignment.Center) { Icon(icon, null, tint = Color.White, modifier = Modifier.size(20.dp)) }
    }
}

@Composable
private fun SeriesActionButton(text: String, icon: ImageVector, isPrimary: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Surface(onClick = onClick, shape = CircleShape, color = if (focused) Color(0xFF00B4FF) else if (isPrimary) Color(0xFF0077FF) else Color(0x660E1B2E),
        modifier = modifier.height(40.dp).onFocusChanged { focused = it.isFocused }.focusable().border(if (focused) 2.dp else 1.dp, if (focused) Color(0xFF80E5FF) else Color(0x6638BDF8), CircleShape)) {
        Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = Color.White, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
            Text(text, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun SeriesSeasonAndEpisodesSection(seasons: List<Int>, selectedSeason: Int, episodes: List<SeriesEpisode>, fallbackBackdrop: String?, onSelectSeason: (Int) -> Unit, onPlayEpisode: (SeriesEpisode) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(seasons) { season ->
                    var focused by remember { mutableStateOf(false) }
                    val selected = season == selectedSeason
                    Surface(onClick = { onSelectSeason(season) }, shape = CircleShape, color = if (focused) Color(0xFF00B4FF) else if (selected) Color(0xFF0077FF) else Color(0x660E1B2E),
                        modifier = Modifier.height(36.dp).onFocusChanged { focused = it.isFocused; if (it.isFocused) onSelectSeason(season) }.focusable().border(if (focused) 2.dp else 1.dp, if (focused) Color(0xFF00E5FF) else Color(0x3338BDF8), CircleShape)) {
                        Box(Modifier.padding(horizontal = 18.dp), contentAlignment = Alignment.Center) { Text("Temporada $season", color = Color.White, fontSize = 13.sp, fontWeight = if (selected || focused) FontWeight.Bold else FontWeight.Medium) }
                    }
                }
            }
            Text("${episodes.size} Episódios", color = Color(0xFF94A3B8), fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }
        Spacer(Modifier.height(14.dp))
        Text("▎ EPISÓDIOS", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp), contentPadding = PaddingValues(end = 48.dp)) {
            items(episodes, key = { it.id }) { ep ->
                var focused by remember { mutableStateOf(false) }
                val scale by animateFloatAsState(if (focused) 1.05f else 1f, label = "episodeZoom")
                Column(Modifier.width(240.dp)) {
                    Surface(onClick = { onPlayEpisode(ep) }, color = Color(0xFF0E1B2E), shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().height(135.dp).scale(scale).onFocusChanged { focused = it.isFocused }.focusable().border(if (focused) 2.5.dp else 1.dp, if (focused) Color(0xFF00E5FF) else Color(0x26FFFFFF), RoundedCornerShape(14.dp))) {
                        Box(Modifier.fillMaxSize()) {
                            AsyncImage(ep.thumbnailUrl?.takeIf { it.isNotBlank() } ?: fallbackBackdrop, ep.title, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.5f to Color.Transparent, 1f to Color(0xCC050B14))))
                            if (ep.durationText.isNotBlank()) Surface(color = Color(0xB3050B14), shape = RoundedCornerShape(6.dp), modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp)) {
                                Text(ep.durationText, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text("${String.format("%02d", ep.episodeNum)} • ${ep.title}", color = if (focused) Color(0xFF00E5FF) else Color.White, fontSize = 13.sp, fontWeight = if (focused) FontWeight.Bold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun SeriesTagPill(text: String, bgColor: Color, textColor: Color) {
    Surface(color = bgColor, shape = RoundedCornerShape(8.dp)) {
        Text(text, color = textColor, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
    }
}
