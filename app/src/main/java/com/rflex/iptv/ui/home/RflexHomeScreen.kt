package com.rflex.iptv.ui.home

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
import com.rflex.iptv.data.*
import com.rflex.iptv.playback.youtube.TrailerStreams
import com.rflex.iptv.ui.theme.RflexDeepNavy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private sealed class HomeMediaEntry {
    abstract val key: String
    abstract val title: String
    abstract val posterUrl: String?
    abstract val isSeries: Boolean

    data class Movie(val stream: VodStream) : HomeMediaEntry() {
        override val key = "vod_${stream.streamId}"
        override val title = stream.name
        override val posterUrl = stream.streamIcon
        override val isSeries = false
    }

    data class Series(val stream: SeriesStream) : HomeMediaEntry() {
        override val key = "ser_${stream.seriesId}"
        override val title = stream.name
        override val posterUrl = stream.cover
        override val isSeries = true
    }
}

@Composable
fun RflexHomeScreen(
    account: XtreamAccount,
    metadataService: RflexMetadataService,
    extractTrailer: suspend (tmdbId: Int, isSeries: Boolean) -> TrailerStreams?,
    isScreenActive: Boolean = true,
    onPlayVod: (VodStream, EnrichedMediaMetadata?) -> Unit,
    onOpenSeriesDetails: (SeriesStream, EnrichedMediaMetadata?) -> Unit
) {
    var allEntries by remember { mutableStateOf<List<HomeMediaEntry>>(emptyList()) }
    var focusedEntry by remember { mutableStateOf<HomeMediaEntry?>(null) }
    var heroMetadata by remember { mutableStateOf<EnrichedMediaMetadata?>(null) }
    var trailerStreams by remember { mutableStateOf<TrailerStreams?>(null) }

    val firstPosterFocus = remember { FocusRequester() }

    LaunchedEffect(account) {
        val loaded = withContext(Dispatchers.IO) {
            val movies = runCatching { XtreamClient.getVodStreams(account) }.getOrDefault(emptyList())
                .take(20).map { HomeMediaEntry.Movie(it) }
            val series = runCatching { XtreamClient.getSeries(account) }.getOrDefault(emptyList())
                .take(20).map { HomeMediaEntry.Series(it) }
            (movies.take(10) + series.take(10)) + (movies.drop(10) + series.drop(10))
        }
        allEntries = loaded
        if (loaded.isNotEmpty() && focusedEntry == null) {
            focusedEntry = loaded.first()
        }
    }

    val mostWatched = remember(allEntries) { allEntries.take(20) }
    val recentEntries = remember(allEntries) {
        allEntries.drop(20).take(20).ifEmpty { allEntries.reversed().take(20) }
    }

    LaunchedEffect(mostWatched) {
        if (mostWatched.isNotEmpty()) {
            runCatching { firstPosterFocus.requestFocus() }
        }
    }

    LaunchedEffect(focusedEntry?.key, isScreenActive) {
        val current = focusedEntry ?: return@LaunchedEffect
        trailerStreams = null
        if (!isScreenActive) return@LaunchedEffect

        val meta = metadataService.fetchMetadata(current.title, isSeries = current.isSeries)
        heroMetadata = meta

        delay(5000L)
        if (meta != null) {
            trailerStreams = extractTrailer(meta.tmdbId, current.isSeries)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(RflexDeepNavy)
    ) {
        RflexHeroTrailerBanner(
            title = heroMetadata?.title ?: focusedEntry?.title.orEmpty(),
            backdropUrl = heroMetadata?.backdropUrl ?: focusedEntry?.posterUrl,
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
                HomeCatalogRow(
                    title = "Mais Vistos",
                    items = mostWatched,
                    firstItemFocus = firstPosterFocus,
                    onEntryFocused = { focusedEntry = it },
                    onEntryClicked = { entry ->
                        when (entry) {
                            is HomeMediaEntry.Movie -> onPlayVod(entry.stream, heroMetadata)
                            is HomeMediaEntry.Series -> onOpenSeriesDetails(entry.stream, heroMetadata)
                        }
                    }
                )
            }
            item {
                HomeCatalogRow(
                    title = "Recentes",
                    items = recentEntries,
                    onEntryFocused = { focusedEntry = it },
                    onEntryClicked = { entry ->
                        when (entry) {
                            is HomeMediaEntry.Movie -> onPlayVod(entry.stream, heroMetadata)
                            is HomeMediaEntry.Series -> onOpenSeriesDetails(entry.stream, heroMetadata)
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun HomeCatalogRow(
    title: String,
    items: List<HomeMediaEntry>,
    firstItemFocus: FocusRequester? = null,
    onEntryFocused: (HomeMediaEntry) -> Unit,
    onEntryClicked: (HomeMediaEntry) -> Unit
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
            itemsIndexed(items, key = { _, item -> item.key }) { index, entry ->
                var isFocused by remember { mutableStateOf(false) }
                val scale by animateFloatAsState(
                    targetValue = if (isFocused) 1.07f else 1.0f,
                    label = "homeCardScale"
                )
                val focusMod = if (index == 0 && firstItemFocus != null) {
                    Modifier.focusRequester(firstItemFocus)
                } else {
                    Modifier
                }

                Surface(
                    onClick = { onEntryClicked(entry) },
                    color = Color(0xFF0E1B2E),
                    shape = RoundedCornerShape(14.dp),
                    modifier = focusMod
                        .width(152.dp)
                        .height(224.dp)
                        .scale(scale)
                        .onFocusChanged {
                            isFocused = it.isFocused
                            if (it.isFocused) onEntryFocused(entry)
                        }
                        .focusable()
                        .border(
                            width = if (isFocused) 3.dp else 1.dp,
                            color = if (isFocused) Color(0xFF00E5FF) else Color(0x26FFFFFF),
                            shape = RoundedCornerShape(14.dp)
                        )
                ) {
                    AsyncImage(
                        model = entry.posterUrl,
                        contentDescription = entry.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }
}
