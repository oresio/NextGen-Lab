package com.rflex.iptv.ui.home

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusProperties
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
import com.rflex.iptv.data.EnrichedMediaMetadata
import com.rflex.iptv.data.RflexMetadataService
import com.rflex.iptv.data.SeriesStream
import com.rflex.iptv.data.VodStream
import com.rflex.iptv.data.XtreamAccount
import com.rflex.iptv.data.XtreamClient
import com.rflex.iptv.playback.youtube.TrailerStreams
import com.rflex.iptv.ui.theme.RflexBrandLogo
import com.rflex.iptv.ui.theme.RflexDeepNavy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private enum class RflexCatalogTab(val label: String, val icon: ImageVector) {
    INICIO("Início", Icons.Rounded.Home),
    TV("Tv", Icons.Rounded.LiveTv),
    FILMES("Filmes", Icons.Rounded.Movie),
    SERIES("Séries", Icons.Rounded.VideoLibrary)
}

private sealed class RflexCatalogItem {
    abstract val key: String
    abstract val title: String
    abstract val poster: String?

    data class Movie(val stream: VodStream) : RflexCatalogItem() {
        override val key: String = "vod_${stream.streamId}"
        override val title: String = stream.name
        override val poster: String? = stream.streamIcon.takeIf { it.isNotBlank() }
    }

    data class Series(val stream: SeriesStream) : RflexCatalogItem() {
        override val key: String = "series_${stream.seriesId}"
        override val title: String = stream.name
        override val poster: String? = stream.cover.takeIf { it.isNotBlank() }
    }
}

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
    var activeTab by remember(initialTab) {
        mutableStateOf(RflexCatalogTab.values().firstOrNull { it.label.equals(initialTab, ignoreCase = true) && it != RflexCatalogTab.TV } ?: RflexCatalogTab.INICIO)
    }
    var vodStreams by remember { mutableStateOf<List<VodStream>>(emptyList()) }
    var seriesStreams by remember { mutableStateOf<List<SeriesStream>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf("") }
    var selectedItem by remember { mutableStateOf<RflexCatalogItem?>(null) }
    var heroMetadata by remember { mutableStateOf<EnrichedMediaMetadata?>(null) }
    var trailerStreams by remember { mutableStateOf<TrailerStreams?>(null) }

    val firstPosterFocus = remember { FocusRequester() }
    val metadataService = remember { RflexMetadataService() }

    LaunchedEffect(account) {
        isLoading = true
        loadError = ""
        try {
            val result = withContext(Dispatchers.IO) {
                XtreamClient.getVodStreams(account).take(250) to
                    XtreamClient.getSeries(account).take(250)
            }
            vodStreams = result.first
            seriesStreams = result.second
        } catch (error: Exception) {
            loadError = error.message ?: "Não foi possível carregar o catálogo Xtream."
        } finally {
            isLoading = false
        }
    }

    val movieItems = remember(vodStreams) { vodStreams.map { RflexCatalogItem.Movie(it) } }
    val seriesItems = remember(seriesStreams) { seriesStreams.map { RflexCatalogItem.Series(it) } }

    // Mantém a ordem recebida do servidor. Xtream não fornece popularidade nem data de estreia.
    val firstRowItems = remember(activeTab, movieItems, seriesItems) {
        when (activeTab) {
            RflexCatalogTab.FILMES -> movieItems.take(20)
            RflexCatalogTab.SERIES -> seriesItems.take(20)
            else -> (movieItems.take(10) + seriesItems.take(10)).take(20)
        }
    }
    val secondRowItems = remember(activeTab, movieItems, seriesItems) {
        when (activeTab) {
            RflexCatalogTab.FILMES ->
                movieItems.drop(20).take(20).ifEmpty { movieItems.drop(10).take(20) }
            RflexCatalogTab.SERIES ->
                seriesItems.drop(20).take(20).ifEmpty { seriesItems.drop(10).take(20) }
            else -> (movieItems.drop(10).take(10) + seriesItems.drop(10).take(10)).take(20)
        }
    }

    // Ao mudar de separador, seleciona o primeiro cartaz e pede-lhe foco.
    LaunchedEffect(activeTab, firstRowItems.firstOrNull()?.key, isLoading) {
        val first = firstRowItems.firstOrNull()
        if (!isLoading && first != null) {
            selectedItem = first
            delay(120)
            runCatching { firstPosterFocus.requestFocus() }
        }
    }

    // Cada mudança de foco cancela a espera anterior. Só extrai o trailer após 5 segundos.
    LaunchedEffect(selectedItem?.key, isScreenActive) {
        val item = selectedItem ?: return@LaunchedEffect
        heroMetadata = null
        trailerStreams = null
        if (!isScreenActive) return@LaunchedEffect

        val isSeries = item is RflexCatalogItem.Series
        val metadata = withContext(Dispatchers.IO) {
            metadataService.fetchMetadata(item.title, isSeries = isSeries)
        }
        heroMetadata = metadata
        delay(5_000L)

        if (isScreenActive && metadata != null) {
            trailerStreams = runCatching {
                extractTrailer(metadata.tmdbId, isSeries)
            }.getOrNull()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(RflexDeepNavy)
            .padding(horizontal = 48.dp, vertical = 22.dp)
    ) {
        // Navegação superior do layout fornecido.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            RflexBrandLogo()

            Row(
                modifier = Modifier
                    .background(Color(0x800E1B2E), CircleShape)
                    .border(1.dp, Color(0x4D38BDF8), CircleShape)
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                RflexCatalogTab.values().forEach { tab ->
                    var tabFocused by remember { mutableStateOf(false) }
                    val isSelected = activeTab == tab
                    Surface(
                        onClick = {
                            if (tab == RflexCatalogTab.TV) {
                                onOpenLiveTv()
                            } else {
                                activeTab = tab
                                onTabSelected(tab.label)
                            }
                        },
                        color = when {
                            tabFocused -> Color(0xFF00B4FF)
                            isSelected -> Color(0xFF0077FF)
                            else -> Color.Transparent
                        },
                        shape = CircleShape,
                        modifier = Modifier
                            .height(38.dp)
                            .onFocusChanged { tabFocused = it.isFocused }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 18.dp)
                        ) {
                            Icon(tab.icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                tab.label,
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = if (isSelected || tabFocused) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                RflexTopNavIcon(Icons.Rounded.Search, onOpenSearch)
                RflexTopNavIcon(Icons.Rounded.Person, onOpenSettings)
            }
        }

        Spacer(Modifier.height(16.dp))

        // Banner de 290 dp do layout original. O banner existente gere o backdrop,
        // o trailer Media3 com áudio/vídeo separados e a ordem das camadas.
        val bannerShape = RoundedCornerShape(
            topStart = 26.dp,
            bottomStart = 26.dp,
            topEnd = 0.dp,
            bottomEnd = 0.dp
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(290.dp)
                .clip(bannerShape)
                .focusProperties { canFocus = false }
                .background(RflexDeepNavy)
                .border(
                    width = 1.5.dp,
                    brush = Brush.horizontalGradient(
                        0.0f to Color(0x9938BDF8),
                        0.18f to Color(0x4D00E5FF),
                        0.48f to Color.Transparent,
                        1.0f to Color.Transparent
                    ),
                    shape = bannerShape
                )
        ) {
            RflexHeroTrailerBanner(
                backdropUrl = heroMetadata?.backdropUrl ?: heroMetadata?.posterUrl ?: selectedItem?.poster,
                trailerStreamUrl = trailerStreams?.video?.url,
                trailerAudioUrl = trailerStreams?.audio?.url,
                isBannerActive = isScreenActive,
                modifier = Modifier.fillMaxSize()
            ) {
                Column(
                    modifier = Modifier
                        .width(480.dp)
                        .fillMaxHeight()
                        .padding(horizontal = 26.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.Center
                ) {
                    val clearLogo = heroMetadata?.clearLogoUrl
                    if (!clearLogo.isNullOrBlank()) {
                        AsyncImage(
                            model = clearLogo,
                            contentDescription = selectedItem?.title,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.height(72.dp).widthIn(max = 320.dp)
                        )
                    } else {
                        Text(
                            heroMetadata?.title ?: selectedItem?.title ?: "Rflex",
                            color = Color.White,
                            fontSize = 30.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(Modifier.height(8.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        heroMetadata?.year?.takeIf { it.isNotBlank() }?.let {
                            RflexBannerTag(it, Color(0x33FFFFFF), Color.White)
                        }
                        RflexBannerTag(
                            "TMDB ${heroMetadata?.tmdbScore ?: "--"}",
                            Color(0x3300E5FF),
                            Color(0xFF00E5FF)
                        )
                        heroMetadata?.imdbScore?.let {
                            RflexBannerTag("IMDb $it", Color(0x33F5C518), Color(0xFFF5C518))
                        }
                        heroMetadata?.rottenTomatoes?.let {
                            RflexBannerTag("🍅 $it", Color(0x33FA320A), Color(0xFFFF6B4A))
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    Text(
                        heroMetadata?.overview?.takeIf { it.isNotBlank() } ?: "A carregar sinopse…",
                        color = Color(0xFFCBD5E1),
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(Modifier.height(14.dp))
                    // Os elementos Assistir/Detalhes são visuais, como no layout enviado.
                    // A ação real continua nos cartões para não criar controlos sem callback.
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        RflexBannerAction("▶", "Assistir", primary = true)
                        RflexBannerAction("ⓘ", "Detalhes", primary = false)
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item(key = "catalog_most_seen") {
                RflexCatalogPosterRow(
                    title = "Mais Vistos",
                    items = firstRowItems,
                    firstItemFocusRequester = firstPosterFocus,
                    onItemFocused = { selectedItem = it },
                    onItemClicked = { item ->
                        when (item) {
                            is RflexCatalogItem.Movie -> onPlayVod(item.stream)
                            is RflexCatalogItem.Series -> onOpenSeriesDetails(
                                item.stream,
                                heroMetadata.takeIf { selectedItem?.key == item.key }
                            )
                        }
                    }
                )
            }
            item(key = "catalog_recent") {
                RflexCatalogPosterRow(
                    title = "Recentes",
                    items = secondRowItems,
                    onItemFocused = { selectedItem = it },
                    onItemClicked = { item ->
                        when (item) {
                            is RflexCatalogItem.Movie -> onPlayVod(item.stream)
                            is RflexCatalogItem.Series -> onOpenSeriesDetails(item.stream, heroMetadata)
                        }
                    }
                )
            }
            if (isLoading) {
                item { Text("A carregar catálogo…", color = Color(0xFFCBD5E1), fontSize = 13.sp) }
            }
            if (loadError.isNotBlank()) {
                item { Text(loadError, color = Color(0xFFFFC5A8), fontSize = 12.sp) }
            }
        }
    }
}

@Composable
private fun RflexCatalogPosterRow(
    title: String,
    items: List<RflexCatalogItem>,
    firstItemFocusRequester: FocusRequester? = null,
    onItemFocused: (RflexCatalogItem) -> Unit,
    onItemClicked: (RflexCatalogItem) -> Unit
) {
    Column {
        Text(title, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(end = 48.dp)
        ) {
            itemsIndexed(items, key = { _, item -> item.key }) { index, item ->
                var isFocused by remember { mutableStateOf(false) }
                val scale by animateFloatAsState(
                    targetValue = if (isFocused) 1.07f else 1f,
                    label = "rflexCatalogCardScale"
                )
                val focusModifier = if (index == 0 && firstItemFocusRequester != null) {
                    Modifier.focusRequester(firstItemFocusRequester)
                } else Modifier

                Surface(
                    onClick = { onItemClicked(item) },
                    color = Color(0xFF0E1B2E),
                    shape = RoundedCornerShape(14.dp),
                    modifier = focusModifier
                        .width(152.dp)
                        .height(224.dp)
                        .scale(scale)
                        .onFocusChanged {
                            isFocused = it.isFocused
                            if (it.isFocused) onItemFocused(item)
                        }
                        .focusable()
                        .border(
                            width = if (isFocused) 3.dp else 1.dp,
                            color = if (isFocused) Color(0xFF00E5FF) else Color(0x26FFFFFF),
                            shape = RoundedCornerShape(14.dp)
                        )
                ) {
                    if (!item.poster.isNullOrBlank()) {
                        AsyncImage(
                            model = item.poster,
                            contentDescription = item.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                item.title,
                                color = Color.White,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RflexTopNavIcon(icon: ImageVector, onClick: () -> Unit) {
    var isFocused by remember { mutableStateOf(false) }
    Surface(
        onClick = onClick,
        color = if (isFocused) Color(0xFF00A8FF) else Color(0x800E1B2E),
        shape = CircleShape,
        modifier = Modifier
            .size(44.dp)
            .onFocusChanged { isFocused = it.isFocused }
            .border(
                1.5.dp,
                if (isFocused) Color(0xFF80E5FF) else Color(0x4D38BDF8),
                CircleShape
            )
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun RflexBannerTag(text: String, bgColor: Color, textColor: Color) {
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

@Composable
private fun RflexBannerAction(symbol: String, label: String, primary: Boolean) {
    Surface(
        color = if (primary) Color(0xFF0077FF) else Color(0x660E1B2E),
        shape = CircleShape,
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            if (primary) Color(0x8080E5FF) else Color(0x6638BDF8)
        )
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
        ) {
            Text(symbol, color = Color.White, fontSize = 15.sp)
            Spacer(Modifier.width(6.dp))
            Text(label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
    }
}
