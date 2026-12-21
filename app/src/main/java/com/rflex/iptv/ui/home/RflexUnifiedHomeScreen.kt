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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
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
import com.rflex.iptv.playback.youtube.TrailerStreams
import com.rflex.iptv.ui.theme.RflexBrandLogo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

enum class RflexMainTab(val label: String, val icon: ImageVector) {
    INICIO("Início", Icons.Rounded.Home),
    TV("Tv", Icons.Rounded.LiveTv),
    FILMES("Filmes", Icons.Rounded.Movie),
    SERIES("Series", Icons.Rounded.VideoLibrary)
}

private data class RflexHomeCard(
    val id: String,
    val title: String,
    val posterUrl: String?,
    val isSeries: Boolean,
    val vod: VodStream? = null,
    val series: SeriesStream? = null
)

@Composable
fun RflexUnifiedHomeScreen(
    account: XtreamAccount,
    extractTrailer: suspend (tmdbId: Int, isSeries: Boolean) -> TrailerStreams?,
    isScreenActive: Boolean = true,
    onPlayVod: (VodStream) -> Unit,
    onOpenSeriesDetails: (SeriesStream, EnrichedMediaMetadata?) -> Unit,
    onOpenLiveTv: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    initialTab: String = "Início",
    onTabSelected: (String) -> Unit = {}
) {
    var currentTab by remember(initialTab) {
        mutableStateOf(RflexMainTab.values().firstOrNull { it.label.equals(initialTab, ignoreCase = true) } ?: RflexMainTab.INICIO)
    }
    var movies by remember { mutableStateOf<List<VodStream>>(emptyList()) }
    var series by remember { mutableStateOf<List<SeriesStream>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf("") }
    var focusedCard by remember { mutableStateOf<RflexHomeCard?>(null) }
    var heroMetadata by remember { mutableStateOf<EnrichedMediaMetadata?>(null) }
    var metadataError by remember { mutableStateOf<String?>(null) }
    var activeTrailer by remember { mutableStateOf<TrailerStreams?>(null) }
    val watchButtonFocus = remember { FocusRequester() }
    val metadataService = remember { RflexMetadataService() }

    LaunchedEffect(account) {
        isLoading = true
        loadError = ""
        try {
            val result = withContext(Dispatchers.IO) {
                XtreamClient.getVodStreams(account).take(250) to XtreamClient.getSeries(account).take(250)
            }
            movies = result.first
            series = result.second
            focusedCard = movies.firstOrNull()?.let {
                RflexHomeCard("movie_${it.streamId}", it.name, it.streamIcon, false, vod = it)
            } ?: series.firstOrNull()?.let {
                RflexHomeCard("series_${it.seriesId}", it.name, it.cover, true, series = it)
            }
            runCatching { watchButtonFocus.requestFocus() }
        } catch (error: Exception) {
            loadError = error.message ?: "Não foi possível carregar o catálogo Xtream."
        } finally {
            isLoading = false
        }
    }

    val movieCards = remember(movies) {
        movies.map { RflexHomeCard("movie_${it.streamId}", it.name, it.streamIcon, false, vod = it) }
    }
    val seriesCards = remember(series) {
        series.map { RflexHomeCard("series_${it.seriesId}", it.name, it.cover, true, series = it) }
    }
    val displayedItems = remember(currentTab, movieCards, seriesCards) {
        when (currentTab) {
            RflexMainTab.FILMES -> movieCards
            RflexMainTab.SERIES -> seriesCards
            else -> movieCards.take(15) + seriesCards.take(15)
        }
    }

    LaunchedEffect(currentTab, displayedItems) {
        if (displayedItems.isNotEmpty() && focusedCard !in displayedItems) focusedCard = displayedItems.first()
    }

    LaunchedEffect(focusedCard) {
        val card = focusedCard ?: return@LaunchedEffect
        heroMetadata = null
        metadataError = null
        activeTrailer = null
        delay(550L)
        val meta = metadataService.fetchMetadata(card.title, isSeries = card.isSeries)
        heroMetadata = meta
        metadataError = if (meta == null) metadataService.lastError else null
        if (meta != null) activeTrailer = runCatching {
            extractTrailer(meta.tmdbId, card.isSeries)
        }.getOrNull()
    }

    RflexHeroTrailerBanner(
        title = heroMetadata?.title ?: focusedCard?.title.orEmpty(),
        backdropUrl = heroMetadata?.backdropUrl,
        clearLogoUrl = heroMetadata?.clearLogoUrl,
        year = heroMetadata?.year.orEmpty(),
        tmdbScore = heroMetadata?.tmdbScore ?: "--",
        imdbScore = heroMetadata?.imdbScore,
        rottenTomatoes = heroMetadata?.rottenTomatoes,
        overview = heroMetadata?.overview.orEmpty(),
        trailerStreams = activeTrailer,
        isBannerActive = isScreenActive
    ) {
        Column(Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 26.dp)) {
            // Barra superior: logótipo, separadores com ícones, pesquisa e definições.
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                RflexBrandLogo()
                Row(
                    Modifier.background(Color(0x800E1B2E), CircleShape)
                        .border(1.dp, Color(0x4D38BDF8), CircleShape)
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    RflexMainTab.values().forEach { tab ->
                        var tabFocused by remember { mutableStateOf(false) }
                        val selected = currentTab == tab
                        Surface(
                            onClick = {
                                if (tab == RflexMainTab.TV) onOpenLiveTv() else {
                                    currentTab = tab
                                    onTabSelected(tab.label)
                                }
                            },
                            color = when {
                                tabFocused -> Color(0xFF00B4FF)
                                selected -> Color(0xFF0077FF)
                                else -> Color.Transparent
                            },
                            shape = CircleShape,
                            modifier = Modifier.height(38.dp).onFocusChanged { tabFocused = it.isFocused }.focusable()
                        ) {
                            Row(Modifier.padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(tab.icon, null, tint = Color.White, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(tab.label, color = Color.White, fontSize = 14.sp,
                                    fontWeight = if (selected || tabFocused) FontWeight.Bold else FontWeight.Medium)
                            }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    TopIconCircle(Icons.Rounded.Search, "Pesquisar", onOpenSearch)
                    TopIconCircle(Icons.Rounded.Settings, "Definições", onOpenSettings)
                }
            }

            Spacer(Modifier.height(26.dp))

            // Hero com a mesma coluna e hierarquia visual do componente fornecido.
            Column(
                Modifier.width(520.dp).weight(1f),
                verticalArrangement = Arrangement.Center
            ) {
                val clearLogo = heroMetadata?.clearLogoUrl
                if (!clearLogo.isNullOrBlank()) {
                    AsyncImage(clearLogo, focusedCard?.title, Modifier.height(82.dp).widthIn(max = 360.dp),
                        contentScale = ContentScale.Fit)
                } else {
                    Text(heroMetadata?.title ?: focusedCard?.title ?: "Rflex", color = Color.White,
                        fontSize = 34.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    val tmdbScore = heroMetadata?.tmdbScore?.toString() ?: "--"
                    val imdbScore = heroMetadata?.imdbScore
                    val rottenScore = heroMetadata?.rottenTomatoes
                    heroMetadata?.year?.takeIf { it.isNotBlank() }?.let { year ->
                        HomeMetaChip(year, Color(0x33FFFFFF), Color.White)
                    }
                    HomeMetaChip("TMDB " + tmdbScore, Color(0x3300E5FF), Color(0xFF00E5FF))
                    imdbScore?.let { score -> HomeMetaChip("IMDb " + score, Color(0x33F5C518), Color(0xFFF5C518)) }
                    rottenScore?.let { score -> HomeMetaChip("RT " + score, Color(0x33FA320A), Color(0xFFFF6B4A)) }
                }
                Spacer(Modifier.height(12.dp))
                Text(heroMetadata?.overview?.takeIf { it.isNotBlank() }
                    ?: if (isLoading) "A carregar catálogo…" else "Sinopse não disponível.",
                    color = Color(0xFFCBD5E1), fontSize = 14.sp, lineHeight = 20.sp,
                    maxLines = 3, overflow = TextOverflow.Ellipsis)
                if (!metadataError.isNullOrBlank()) {
                    Text("TMDB: $metadataError", color = Color(0xFFFFB4A2),
                        fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.height(20.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    var watchFocused by remember { mutableStateOf(false) }
                    Surface(
                        onClick = {
                            val card = focusedCard
                            if (card?.series != null) onOpenSeriesDetails(card.series, heroMetadata)
                            else card?.vod?.let(onPlayVod)
                        },
                        color = if (watchFocused) Color(0xFF00B4FF) else Color(0xFF0077FF),
                        shape = CircleShape,
                        modifier = Modifier.height(46.dp).focusRequester(watchButtonFocus)
                            .onFocusChanged { watchFocused = it.isFocused }.focusable()
                            .border(if (watchFocused) 2.dp else 1.dp,
                                if (watchFocused) Color(0xFF80E5FF) else Color(0x6638BDF8), CircleShape)
                    ) {
                        Row(Modifier.padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(22.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Assistir", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    var detailsFocused by remember { mutableStateOf(false) }
                    Surface(
                        onClick = { focusedCard?.series?.let { onOpenSeriesDetails(it, heroMetadata) } },
                        color = if (detailsFocused) Color(0xFF00B4FF) else Color(0x660E1B2E),
                        shape = CircleShape,
                        modifier = Modifier.height(46.dp).onFocusChanged { detailsFocused = it.isFocused }.focusable()
                            .border(if (detailsFocused) 2.dp else 1.dp,
                                if (detailsFocused) Color(0xFF80E5FF) else Color(0x6638BDF8), CircleShape)
                    ) {
                        Row(Modifier.padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Info, null, tint = Color.White, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Detalhes", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            val sectionTitle = when (currentTab) {
                RflexMainTab.FILMES -> "▎ Filmes Populares"
                RflexMainTab.SERIES -> "▎ Séries em Alta"
                else -> "▎ Mais Vistos"
            }
            Text(sectionTitle, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            when {
                isLoading -> Text("A carregar filmes e séries Xtream…", color = Color(0xFFCBD5E1))
                loadError.isNotBlank() -> Text(loadError, color = Color(0xFFFFC5A8))
                displayedItems.isEmpty() -> Text("Não existem títulos nesta categoria.", color = Color(0xFFCBD5E1))
                else -> LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp),
                    contentPadding = PaddingValues(end = 48.dp)) {
                    items(displayedItems.take(35), key = { it.id }) { card ->
                        var isFocused by remember { mutableStateOf(false) }
                        val scale by animateFloatAsState(if (isFocused) 1.08f else 1f, label = "cardScale")
                        Surface(
                            onClick = {
                                focusedCard = card
                                if (card.series != null) onOpenSeriesDetails(card.series, heroMetadata)
                                else card.vod?.let(onPlayVod)
                            },
                            color = Color(0xFF0E1B2E),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.width(134.dp).height(194.dp).scale(scale)
                                .onFocusChanged {
                                    isFocused = it.isFocused
                                    if (it.isFocused) focusedCard = card
                                }.focusable()
                                .border(if (isFocused) 3.dp else 1.dp,
                                    if (isFocused) Color(0xFF00E5FF) else Color(0x26FFFFFF),
                                    RoundedCornerShape(14.dp))
                        ) {
                            if (!card.posterUrl.isNullOrBlank()) {
                                AsyncImage(card.posterUrl, card.title, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TopIconCircle(icon: ImageVector, description: String, onClick: () -> Unit) {
    var isFocused by remember { mutableStateOf(false) }
    Surface(
        onClick = onClick,
        color = if (isFocused) Color(0xFF00A8FF) else Color(0x800E1B2E),
        shape = CircleShape,
        modifier = Modifier.size(44.dp).onFocusChanged { isFocused = it.isFocused }.focusable()
            .border(1.5.dp, if (isFocused) Color(0xFF80E5FF) else Color(0x4D38BDF8), CircleShape)
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Icon(icon, description, tint = Color.White, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun HomeMetaChip(text: String, bgColor: Color, textColor: Color) {
    Surface(color = bgColor, shape = RoundedCornerShape(8.dp)) {
        Text(text, color = textColor, fontSize = 12.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
    }
}
