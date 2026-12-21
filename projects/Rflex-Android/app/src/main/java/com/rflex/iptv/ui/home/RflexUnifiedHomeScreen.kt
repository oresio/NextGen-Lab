package com.rflex.iptv.ui.home

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
    SERIES("Séries", Icons.Rounded.VideoLibrary)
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
    onOpenSettings: () -> Unit
) {
    var currentTab by remember { mutableStateOf(RflexMainTab.INICIO) }
    var movies by remember { mutableStateOf<List<VodStream>>(emptyList()) }
    var series by remember { mutableStateOf<List<SeriesStream>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf("") }
    var focusedCard by remember { mutableStateOf<RflexHomeCard?>(null) }
    var heroMetadata by remember { mutableStateOf<EnrichedMediaMetadata?>(null) }
    var activeTrailer by remember { mutableStateOf<TrailerStreams?>(null) }
    val firstPosterFocus = remember { FocusRequester() }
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

    val firstRowItems = remember(currentTab, movieCards, seriesCards) {
        when (currentTab) {
            RflexMainTab.FILMES -> movieCards.take(20)
            RflexMainTab.SERIES -> seriesCards.take(20)
            else -> (movieCards.take(10) + seriesCards.take(10)).take(20)
        }
    }
    val secondRowItems = remember(currentTab, movieCards, seriesCards) {
        when (currentTab) {
            RflexMainTab.FILMES -> movieCards.drop(20).take(20).ifEmpty { movieCards.drop(10).take(20) }
            RflexMainTab.SERIES -> seriesCards.drop(20).take(20).ifEmpty { seriesCards.drop(10).take(20) }
            else -> (movieCards.drop(10).take(10) + seriesCards.drop(10).take(10)).take(20)
        }
    }

    // Ao entrar ou mudar de separador, o foco vai diretamente para o primeiro cartaz.
    LaunchedEffect(currentTab, firstRowItems.firstOrNull()?.id, isLoading) {
        val first = firstRowItems.firstOrNull()
        if (!isLoading && first != null) {
            focusedCard = first
            delay(120)
            runCatching { firstPosterFocus.requestFocus() }
        }
    }

    // O backdrop e os metadados aparecem primeiro. O trailer só é extraído após 5 segundos
    // sem mudança de cartaz; uma nova seleção cancela automaticamente esta operação.
    LaunchedEffect(focusedCard?.id, isScreenActive) {
        val card = focusedCard ?: return@LaunchedEffect
        heroMetadata = null
        activeTrailer = null
        if (!isScreenActive) return@LaunchedEffect

        val metadata = withContext(Dispatchers.IO) {
            metadataService.fetchMetadata(card.title, isSeries = card.isSeries)
        }
        heroMetadata = metadata
        delay(5_000L)

        if (isScreenActive && metadata != null) {
            activeTrailer = runCatching {
                extractTrailer(metadata.tmdbId, card.isSeries)
            }.getOrNull()
        }
    }

    RflexHeroTrailerBanner(
        backdropUrl = heroMetadata?.backdropUrl ?: focusedCard?.posterUrl,
        trailerStreamUrl = activeTrailer?.video?.url,
        trailerAudioUrl = activeTrailer?.audio?.url,
        isBannerActive = isScreenActive
    ) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Navegação superior: apenas os separadores e os ícones recebem foco.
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
                                if (tab == RflexMainTab.TV) onOpenLiveTv() else currentTab = tab
                            },
                            color = when {
                                tabFocused -> Color(0xFF00B4FF)
                                selected -> Color(0xFF0077FF)
                                else -> Color.Transparent
                            },
                            shape = CircleShape,
                            modifier = Modifier.height(38.dp).onFocusChanged { tabFocused = it.isFocused }
                                .focusable()
                        ) {
                            Row(Modifier.padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(tab.icon, null, tint = Color.White, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    tab.label,
                                    color = Color.White,
                                    fontSize = 14.sp,
                                    fontWeight = if (selected || tabFocused) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    TopIconCircle(Icons.Rounded.Search, "Pesquisar", onOpenSearch)
                    TopIconCircle(Icons.Rounded.Settings, "Definições", onOpenSettings)
                }
            }

            // Zona visual do banner. Não contém botões de ação nem recebe foco.
            Column(
                Modifier.fillMaxWidth().weight(1f),
                verticalArrangement = Arrangement.Center
            ) {
                val clearLogo = heroMetadata?.clearLogoUrl
                if (!clearLogo.isNullOrBlank()) {
                    AsyncImage(
                        model = clearLogo,
                        contentDescription = focusedCard?.title,
                        modifier = Modifier.height(76.dp).widthIn(max = 350.dp),
                        contentScale = ContentScale.Fit
                    )
                } else {
                    Text(
                        heroMetadata?.title ?: focusedCard?.title ?: "Rflex",
                        color = Color.White,
                        fontSize = 32.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    heroMetadata?.year?.takeIf { it.isNotBlank() }?.let {
                        HomeMetaChip(it, Color(0x33FFFFFF), Color.White)
                    }
                    HomeMetaChip("TMDB ${heroMetadata?.tmdbScore ?: "--"}", Color(0x3300E5FF), Color(0xFF00E5FF))
                    heroMetadata?.imdbScore?.let { HomeMetaChip("IMDb $it", Color(0x33F5C518), Color(0xFFF5C518)) }
                    heroMetadata?.rottenTomatoes?.let { HomeMetaChip("RT $it", Color(0x33FA320A), Color(0xFFFF6B4A)) }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    heroMetadata?.overview?.takeIf { it.isNotBlank() }
                        ?: if (isLoading) "A carregar catálogo…" else "Selecione um cartaz para explorar…",
                    color = Color(0xFFCBD5E1),
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Duas filas independentes. A ordem original do fornecedor é preservada:
            // a API Xtream atual não fornece contagens de visualizações nem datas de estreia.
            LazyColumn(
                modifier = Modifier.weight(1.12f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item(key = "row_popular_title") {
                    CatalogPosterRow(
                        title = when (currentTab) {
                            RflexMainTab.FILMES -> "Mais Vistos · Filmes"
                            RflexMainTab.SERIES -> "Mais Vistos · Séries"
                            else -> "Mais Vistos"
                        },
                        items = firstRowItems,
                        firstItemFocusRequester = firstPosterFocus,
                        onItemFocused = { focusedCard = it },
                        onItemClicked = { card ->
                            if (card.series != null) onOpenSeriesDetails(card.series, heroMetadata)
                            else card.vod?.let(onPlayVod)
                        }
                    )
                }
                item(key = "row_recent_title") {
                    CatalogPosterRow(
                        title = when (currentTab) {
                            RflexMainTab.FILMES -> "Recentes · Filmes"
                            RflexMainTab.SERIES -> "Recentes · Séries"
                            else -> "Recentes"
                        },
                        items = secondRowItems,
                        onItemFocused = { focusedCard = it },
                        onItemClicked = { card ->
                            if (card.series != null) onOpenSeriesDetails(card.series, heroMetadata)
                            else card.vod?.let(onPlayVod)
                        }
                    )
                }
            }

            if (loadError.isNotBlank()) {
                Text(loadError, color = Color(0xFFFFC5A8), fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun CatalogPosterRow(
    title: String,
    items: List<RflexHomeCard>,
    firstItemFocusRequester: FocusRequester? = null,
    onItemFocused: (RflexHomeCard) -> Unit,
    onItemClicked: (RflexHomeCard) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Text(title, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        if (items.isEmpty()) {
            Text("Sem títulos disponíveis.", color = Color(0xFFCBD5E1), fontSize = 12.sp)
        } else {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(start = 2.dp, end = 48.dp)
            ) {
                items(items, key = { it.id }) { card ->
                    var isFocused by remember { mutableStateOf(false) }
                    val scale by animateFloatAsState(
                        targetValue = if (isFocused) 1.06f else 1f,
                        label = "catalogPosterScale"
                    )
                    val focusModifier = if (card.id == items.firstOrNull()?.id && firstItemFocusRequester != null) {
                        Modifier.focusRequester(firstItemFocusRequester)
                    } else Modifier

                    Surface(
                        onClick = { onItemClicked(card) },
                        color = Color(0xFF0E1B2E),
                        shape = RoundedCornerShape(12.dp),
                        modifier = focusModifier.width(116.dp).height(154.dp).scale(scale)
                            .onFocusChanged {
                                isFocused = it.isFocused
                                if (it.isFocused) onItemFocused(card)
                            }
                            .focusable()
                            .border(
                                if (isFocused) 3.dp else 1.dp,
                                if (isFocused) Color(0xFF00E5FF) else Color(0x26FFFFFF),
                                RoundedCornerShape(12.dp)
                            )
                    ) {
                        if (!card.posterUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = card.posterUrl,
                                contentDescription = card.title,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(card.title, color = Color.White, maxLines = 3, overflow = TextOverflow.Ellipsis)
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
        Text(
            text,
            color = textColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}
