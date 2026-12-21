package com.rflex.iptv.ui.movies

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
import com.rflex.iptv.data.VodStream
import com.rflex.iptv.data.XtreamAccount
import com.rflex.iptv.data.XtreamClient
import com.rflex.iptv.playback.youtube.TrailerStreams
import com.rflex.iptv.ui.home.RflexHeroTrailerBanner
import com.rflex.iptv.ui.theme.RflexDeepNavy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
fun RflexMoviesScreen(
    account: XtreamAccount,
    metadataService: RflexMetadataService,
    extractTrailer: suspend (tmdbId: Int, isSeries: Boolean) -> TrailerStreams?,
    isScreenActive: Boolean = true,
    onPlayVod: (VodStream, EnrichedMediaMetadata?) -> Unit
) {
    var moviesList by remember { mutableStateOf<List<VodStream>>(emptyList()) }
    var focusedMovie by remember { mutableStateOf<VodStream?>(null) }
    var heroMetadata by remember { mutableStateOf<EnrichedMediaMetadata?>(null) }
    var trailerStreams by remember { mutableStateOf<TrailerStreams?>(null) }

    val firstPosterFocus = remember { FocusRequester() }

    LaunchedEffect(account) {
        val loaded = withContext(Dispatchers.IO) {
            runCatching { XtreamClient.getVodStreams(account) }.getOrDefault(emptyList())
        }
        moviesList = loaded
        if (loaded.isNotEmpty() && focusedMovie == null) {
            focusedMovie = loaded.first()
        }
    }

    val mostWatched = remember(moviesList) { moviesList.take(20) }
    val recentMovies = remember(moviesList) {
        moviesList.drop(20).take(20).ifEmpty { moviesList.reversed().take(20) }
    }

    LaunchedEffect(mostWatched) {
        if (mostWatched.isNotEmpty()) {
            runCatching { firstPosterFocus.requestFocus() }
        }
    }

    LaunchedEffect(focusedMovie?.streamId, isScreenActive) {
        val current = focusedMovie ?: return@LaunchedEffect
        trailerStreams = null
        if (!isScreenActive) return@LaunchedEffect

        val meta = metadataService.fetchMetadata(current.name, isSeries = false)
        heroMetadata = meta

        delay(5000L)
        if (meta != null) {
            trailerStreams = extractTrailer(meta.tmdbId, false)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(RflexDeepNavy)
    ) {
        RflexHeroTrailerBanner(
            title = heroMetadata?.title ?: focusedMovie?.name.orEmpty(),
            backdropUrl = heroMetadata?.backdropUrl ?: focusedMovie?.streamIcon,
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
                MoviesCatalogRow(
                    title = "Mais Vistos",
                    items = mostWatched,
                    firstItemFocus = firstPosterFocus,
                    onMovieFocused = { focusedMovie = it },
                    onMovieClicked = { onPlayVod(it, heroMetadata) }
                )
            }
            item {
                MoviesCatalogRow(
                    title = "Recentes",
                    items = recentMovies,
                    onMovieFocused = { focusedMovie = it },
                    onMovieClicked = { onPlayVod(it, heroMetadata) }
                )
            }
        }
    }
}

@Composable
private fun MoviesCatalogRow(
    title: String,
    items: List<VodStream>,
    firstItemFocus: FocusRequester? = null,
    onMovieFocused: (VodStream) -> Unit,
    onMovieClicked: (VodStream) -> Unit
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
            itemsIndexed(items, key = { _, item -> item.streamId }) { index, movie ->
                var isFocused by remember { mutableStateOf(false) }
                val scale by animateFloatAsState(
                    targetValue = if (isFocused) 1.07f else 1.0f,
                    label = "movieCardScale"
                )
                val focusMod = if (index == 0 && firstItemFocus != null) {
                    Modifier.focusRequester(firstItemFocus)
                } else {
                    Modifier
                }

                Surface(
                    onClick = { onMovieClicked(movie) },
                    color = Color(0xFF0E1B2E),
                    shape = RoundedCornerShape(14.dp),
                    modifier = focusMod
                        .width(152.dp)
                        .height(224.dp)
                        .scale(scale)
                        .onFocusChanged {
                            isFocused = it.isFocused
                            if (it.isFocused) onMovieFocused(movie)
                        }
                        .focusable()
                        .border(
                            width = if (isFocused) 3.dp else 1.dp,
                            color = if (isFocused) Color(0xFF00E5FF) else Color(0x26FFFFFF),
                            shape = RoundedCornerShape(14.dp)
                        )
                ) {
                    AsyncImage(
                        model = movie.streamIcon,
                        contentDescription = movie.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }
}
