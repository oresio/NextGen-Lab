package com.rflex.iptv.ui.home

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.rflex.iptv.data.*
import com.rflex.iptv.playback.youtube.RflexTmdbTrailerResolver
import com.rflex.iptv.playback.youtube.TrailerStreams
import com.rflex.iptv.ui.theme.RflexBrandLogo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private data class RflexUnifiedCard(
    val key: String,
    val title: String,
    val poster: String,
    val movie: VodStream? = null,
    val series: SeriesStream? = null
) {
    val isSeries: Boolean get() = series != null
}

/**
 * Unified home/catalog screen. Uses the app's real XtreamAccount and XtreamClient models.
 * Trailer URL resolution is injected so the existing extractor/resolver can be connected
 * without coupling the UI to a particular YouTube extraction implementation.
 */
@Composable
fun RflexUnifiedHomeScreen(
    account: XtreamAccount,
    extractTrailer: suspend (tmdbId: Int, isSeries: Boolean) -> TrailerStreams?,
    isScreenActive: Boolean = true,
    onPlayVod: (VodStream) -> Unit,
    onOpenSeriesDetails: (SeriesStream, EnrichedMediaMetadata?) -> Unit,
    onOpenLiveTv: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit
) {
    var currentTab by remember { mutableStateOf("Início") }
    var movies by remember { mutableStateOf<List<VodStream>>(emptyList()) }
    var series by remember { mutableStateOf<List<SeriesStream>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf("") }
    var focused by remember { mutableStateOf<RflexUnifiedCard?>(null) }
    var metadata by remember { mutableStateOf<EnrichedMediaMetadata?>(null) }
    var trailer by remember { mutableStateOf<TrailerStreams?>(null) }
    val metadataService = remember { RflexMetadataService() }

    LaunchedEffect(account) {
        loading = true
        loadError = ""
        try {
            val result = withContext(Dispatchers.IO) {
                XtreamClient.getVodStreams(account).take(250) to XtreamClient.getSeries(account).take(250)
            }
            movies = result.first
            series = result.second
            focused = movies.firstOrNull()?.let { RflexUnifiedCard("m${it.streamId}", it.name, it.streamIcon, movie = it) }
                ?: series.firstOrNull()?.let { RflexUnifiedCard("s${it.seriesId}", it.name, it.cover, series = it) }
        } catch (error: Exception) {
            loadError = error.message ?: "Não foi possível carregar o catálogo Xtream."
        } finally {
            loading = false
        }
    }

    val movieCards = remember(movies) { movies.map { RflexUnifiedCard("m${it.streamId}", it.name, it.streamIcon, movie = it) } }
    val seriesCards = remember(series) { series.map { RflexUnifiedCard("s${it.seriesId}", it.name, it.cover, series = it) } }
    val visible = remember(currentTab, movieCards, seriesCards) {
        when (currentTab) {
            "Filmes" -> movieCards
            "Séries" -> seriesCards
            else -> (movieCards.take(15) + seriesCards.take(15))
        }
    }

    LaunchedEffect(currentTab, visible) {
        if (focused !in visible && visible.isNotEmpty()) focused = visible.first()
    }

    LaunchedEffect(focused) {
        val card = focused ?: return@LaunchedEffect
        metadata = null
        trailer = null
        delay(550L)
        val resolved = metadataService.fetchMetadata(card.title, card.isSeries)
        metadata = resolved
        if (resolved != null) {
            trailer = runCatching { extractTrailer(resolved.tmdbId, card.isSeries) }.getOrNull()
        }
    }

    RflexHeroTrailerBanner(
        backdropUrl = metadata?.backdropUrl ?: focused?.poster,
        trailerStreamUrl = trailer?.video?.url,
        trailerAudioUrl = trailer?.audio?.url,
        isBannerActive = isScreenActive
    ) {
        Column(Modifier.fillMaxSize().padding(horizontal = 42.dp, vertical = 22.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                RflexBrandLogo()
                Spacer(Modifier.weight(1f))
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.background(Color(0x800E1B2E), CircleShape)
                        .border(1.dp, Color(0x4D38BDF8), CircleShape).padding(5.dp)) {
                    listOf("Início", "Filmes", "Séries").forEach { tab ->
                        var tabFocused by remember { mutableStateOf(false) }
                        Surface(onClick = { currentTab = tab },
                            color = when { tabFocused -> Color(0xFF00B4FF); currentTab == tab -> Color(0xFF0077FF); else -> Color.Transparent },
                            shape = CircleShape,
                            modifier = Modifier.height(38.dp).onFocusChanged { tabFocused = it.isFocused }) {
                            Box(Modifier.padding(horizontal = 17.dp), contentAlignment = Alignment.Center) {
                                Text(tab, color = Color.White, fontSize = 13.sp,
                                    fontWeight = if (currentTab == tab || tabFocused) FontWeight.Bold else FontWeight.Medium)
                            }
                        }
                    }
                }
                Spacer(Modifier.width(12.dp))
                TopAction("TV", onOpenLiveTv)
                TopAction("⌕", onOpenSearch)
                TopAction("⚙", onOpenSettings)
            }

            Spacer(Modifier.height(18.dp))
            Column(Modifier.widthIn(max = 540.dp).weight(1f), verticalArrangement = Arrangement.Center) {
                val logo = metadata?.clearLogoUrl
                if (!logo.isNullOrBlank()) AsyncImage(logo, focused?.title, Modifier.height(78.dp).widthIn(max = 360.dp), contentScale = ContentScale.Fit)
                else Text(metadata?.title ?: focused?.title ?: "Rflex", color = Color.White, fontSize = 34.sp,
                    fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    metadata?.year?.takeIf { it.isNotBlank() }?.let { InfoPill(it) }
                    InfoPill("TMDB ${metadata?.tmdbScore ?: "--"}", Color(0x3300E5FF), Color(0xFF00E5FF))
                    metadata?.imdbScore?.let { InfoPill("IMDb $it", Color(0x33F5C518), Color(0xFFF5C518)) }
                    metadata?.rottenTomatoes?.let { InfoPill("🍅 $it", Color(0x33FA320A), Color(0xFFFF6B4A)) }
                }
                Spacer(Modifier.height(12.dp))
                Text(metadata?.overview?.takeIf { it.isNotBlank() } ?: if (loading) "A carregar catálogo…" else "Seleciona um título para explorar.",
                    color = Color(0xFFCBD5E1), fontSize = 14.sp, lineHeight = 20.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    val card = focused
                    var playFocused by remember { mutableStateOf(false) }
                    Surface(onClick = {
                        when {
                            card?.movie != null -> onPlayVod(card.movie)
                            card?.series != null -> onOpenSeriesDetails(card.series, metadata)
                        }
                    }, color = if (playFocused) Color(0xFF00B4FF) else Color(0xFF0077FF), shape = CircleShape,
                        modifier = Modifier.height(44.dp).onFocusChanged { playFocused = it.isFocused }
                            .border(1.dp, Color(0x6638BDF8), CircleShape)) {
                        Box(Modifier.padding(horizontal = 22.dp), contentAlignment = Alignment.Center) {
                            Text(if (card?.isSeries == true) "▶  Detalhes da série" else "▶  Assistir", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                    var detailFocused by remember { mutableStateOf(false) }
                    Surface(onClick = { card?.series?.let { onOpenSeriesDetails(it, metadata) } },
                        color = if (detailFocused) Color(0xFF00A8FF) else Color(0x660E1B2E), shape = CircleShape,
                        modifier = Modifier.height(44.dp).onFocusChanged { detailFocused = it.isFocused }
                            .border(1.dp, Color(0x6638BDF8), CircleShape)) {
                        Box(Modifier.padding(horizontal = 22.dp), contentAlignment = Alignment.Center) {
                            Text("ⓘ  Detalhes", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            Text(when (currentTab) { "Filmes" -> "▎ Filmes"; "Séries" -> "▎ Séries"; else -> "▎ Mais vistos" },
                color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            when {
                loading -> Text("A carregar filmes e séries Xtream…", color = Color(0xFFCBD5E1))
                loadError.isNotBlank() -> Text(loadError, color = Color(0xFFFFC5A8))
                visible.isEmpty() -> Text("Não existem títulos nesta categoria.", color = Color(0xFFCBD5E1))
                else -> LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    items(visible, key = { it.key }) { item ->
                        var isFocused by remember { mutableStateOf(false) }
                        val scale by animateFloatAsState(if (isFocused) 1.07f else 1f, label = "catalog-card")
                        Surface(onClick = {
                            focused = item
                            when {
                                item.movie != null -> Unit
                                item.series != null -> Unit
                            }
                        }, modifier = Modifier.width(136.dp).height(190.dp).scale(scale)
                            .onFocusChanged { isFocused = it.isFocused; if (it.isFocused) focused = item }
                            .border(if (isFocused) 3.dp else 1.dp, if (isFocused) Color(0xFF00E5FF) else Color(0x335B7889), RoundedCornerShape(13.dp)),
                            color = Color(0xFF0E1B2E), shape = RoundedCornerShape(13.dp)) {
                            Box {
                                if (item.poster.isNotBlank()) AsyncImage(item.poster, item.title, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                                    .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.Transparent, Color(0xEE061521))))
                                    .padding(8.dp)) {
                                    Text(item.title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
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
private fun TopAction(label: String, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Surface(onClick = onClick, color = if (focused) Color(0xFF00A8FF) else Color(0x800E1B2E),
        shape = CircleShape, modifier = Modifier.size(42.dp).onFocusChanged { focused = it.isFocused }
            .border(1.dp, if (focused) Color(0xFF80E5FF) else Color(0x4D38BDF8), CircleShape)) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(label, color = Color.White, fontSize = 18.sp)
        }
    }
}

@Composable
private fun InfoPill(text: String, background: Color = Color(0x33FFFFFF), foreground: Color = Color.White) {
    Surface(color = background, shape = RoundedCornerShape(8.dp)) {
        Text(text, color = foreground, fontSize = 12.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp))
    }
}
