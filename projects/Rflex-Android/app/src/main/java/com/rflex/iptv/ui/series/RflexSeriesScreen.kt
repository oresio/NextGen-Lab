package com.rflex.iptv.ui.series

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.rflex.iptv.data.EnrichedMediaMetadata
import com.rflex.iptv.data.RflexMetadataService
import com.rflex.iptv.data.SeriesStream
import com.rflex.iptv.data.XtreamAccount
import com.rflex.iptv.data.XtreamClient
import com.rflex.iptv.playback.youtube.TrailerStreams
import com.rflex.iptv.ui.home.RflexHeroTrailerBanner
import com.rflex.iptv.ui.theme.RflexDeepNavy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
fun RflexSeriesScreen(
    account: XtreamAccount,
    metadataService: RflexMetadataService,
    extractTrailer: suspend (tmdbId: Int, isSeries: Boolean) -> TrailerStreams?,
    isScreenActive: Boolean = true,
    onOpenSeriesDetails: (SeriesStream, EnrichedMediaMetadata?) -> Unit
) {
    var seriesList by remember { mutableStateOf<List<SeriesStream>>(emptyList()) }
    var focusedSeries by remember { mutableStateOf<SeriesStream?>(null) }
    var heroMetadata by remember { mutableStateOf<EnrichedMediaMetadata?>(null) }
    var trailerStreams by remember { mutableStateOf<TrailerStreams?>(null) }

    val firstPosterFocus = remember { FocusRequester() }

    LaunchedEffect(account) {
        val loaded = withContext(Dispatchers.IO) {
            runCatching { XtreamClient.getSeries(account) }.getOrDefault(emptyList())
        }
        seriesList = loaded
        if (loaded.isNotEmpty() && focusedSeries == null) {
            focusedSeries = loaded.first()
        }
    }

    val mostWatched = remember(seriesList) { seriesList.take(20) }
    val recentSeries = remember(seriesList) {
        seriesList.drop(20).take(20).ifEmpty { seriesList.reversed().take(20) }
    }

    LaunchedEffect(mostWatched) {
        if (mostWatched.isNotEmpty()) {
            runCatching { firstPosterFocus.requestFocus() }
        }
    }

    LaunchedEffect(focusedSeries?.seriesId, isScreenActive) {
        val current = focusedSeries ?: return@LaunchedEffect
        trailerStreams = null
        if (!isScreenActive) return@LaunchedEffect

        val meta = metadataService.fetchMetadata(current.name, isSeries = true)
        heroMetadata = meta

        delay(5000L)
        if (meta != null) {
            trailerStreams = extractTrailer(meta.tmdbId, true)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(RflexDeepNavy)
    ) {
        RflexHeroTrailerBanner(
            title = heroMetadata?.title ?: focusedSeries?.name.orEmpty(),
            backdropUrl = heroMetadata?.backdropUrl ?: focusedSeries?.cover,
            clearLogoUrl = heroMetadata?.clearLogoUrl,
            year = heroMetadata?.year.orEmpty(),
            tmdbScore = heroMetadata?.tmdbScore ?: "--",
            imdbScore = heroMetadata?.imdbScore,
            rottenTomatoes = heroMetadata?.rottenTomatoes,
            overview = heroMetadata?.overview ?: "A carregar sinopse...",
            trailerStreams = trailerStreams,
            isBannerActive = isScreenActive
        )

        Spacer(modifier = Modifier.height(14.dp))

        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = PaddingValues(bottom = 24.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            item {
                SeriesCatalogRow(
                    title = "Mais Vistos",
                    items = mostWatched,
                    firstItemFocus = firstPosterFocus,
                    onSeriesFocused = { focusedSeries = it },
                    onSeriesClicked = { onOpenSeriesDetails(it, heroMetadata) }
                )
            }
            item {
                SeriesCatalogRow(
                    title = "Recentes",
                    items = recentSeries,
                    onSeriesFocused = { focusedSeries = it },
                    onSeriesClicked = { onOpenSeriesDetails(it, heroMetadata) }
                )
            }
        }
    }
}

@Composable
private fun SeriesCatalogRow(
    title: String,
    items: List<SeriesStream>,
    firstItemFocus: FocusRequester? = null,
    onSeriesFocused: (SeriesStream) -> Unit,
    onSeriesClicked: (SeriesStream) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "▎ $title",
            color = Color.White,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 24.dp)
        )
        Spacer(modifier = Modifier.height(10.dp))

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(horizontal = 24.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            itemsIndexed(items, key = { _, item -> item.seriesId }) { index, series ->
                var isFocused by remember { mutableStateOf(false) }
                val scale by animateFloatAsState(
                    targetValue = if (isFocused) 1.07f else 1.0f,
                    label = "seriesCardScale"
                )
                val focusMod = if (index == 0 && firstItemFocus != null) {
                    Modifier.focusRequester(firstItemFocus)
                } else {
                    Modifier
                }

                Surface(
                    onClick = { onSeriesClicked(series) },
                    color = Color(0xFF0E1B2E),
                    shape = RoundedCornerShape(14.dp),
                    modifier = focusMod
                        .width(152.dp)
                        .height(224.dp)
                        .scale(scale)
                        .onFocusChanged {
                            isFocused = it.isFocused
                            if (it.isFocused) onSeriesFocused(series)
                        }
                        .focusable()
                        .border(
                            width = if (isFocused) 3.dp else 1.dp,
                            color = if (isFocused) Color(0xFF00E5FF) else Color(0x26FFFFFF),
                            shape = RoundedCornerShape(14.dp)
                        )
                ) {
                    AsyncImage(
                        model = series.cover,
                        contentDescription = series.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }
}
