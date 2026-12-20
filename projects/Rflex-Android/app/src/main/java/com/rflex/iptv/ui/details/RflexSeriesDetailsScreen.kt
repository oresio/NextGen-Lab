package com.rflex.iptv.ui.details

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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PlayArrow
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.rflex.iptv.data.EnrichedMediaMetadata
import com.rflex.iptv.data.SeriesEpisode
import com.rflex.iptv.data.SeriesStream
import com.rflex.iptv.ui.components.RflexToastManager
import com.rflex.iptv.ui.components.RflexToastType
import com.rflex.iptv.ui.theme.RflexBrandLogo
import com.rflex.iptv.ui.theme.RflexDeepNavy
import com.rflex.iptv.ui.theme.rflexGlassCard

/**
 * Interface de detalhes da série baseada no desenho fornecido.
 * Usa os modelos Xtream existentes; não altera a estrutura dos dados nem o player.
 */
@Composable
fun RflexSeriesDetailsScreen(
    series: SeriesStream,
    metadata: EnrichedMediaMetadata?,
    episodes: List<SeriesEpisode>,
    onPlayEpisode: (SeriesEpisode) -> Unit,
    onBack: () -> Unit
) {
    val availableSeasons = remember(episodes) { episodes.map { it.season }.distinct().sorted() }
    var selectedSeason by remember(availableSeasons) { mutableIntStateOf(availableSeasons.firstOrNull() ?: 1) }
    val currentEpisodes = remember(selectedSeason, episodes) {
        episodes.filter { it.season == selectedSeason }.sortedBy { it.episodeNum }
    }
    var isInWatchlist by remember { mutableStateOf(false) }
    val primaryPlayFocus = remember { FocusRequester() }
    val bgImage = metadata?.backdropUrl ?: series.cover.takeIf { it.isNotBlank() } ?: metadata?.posterUrl

    LaunchedEffect(Unit) {
        runCatching { primaryPlayFocus.requestFocus() }
    }

    Box(Modifier.fillMaxSize().background(RflexDeepNavy)) {
        if (!bgImage.isNullOrBlank()) {
            AsyncImage(bgImage, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(
            listOf(Color(0xF5050B14), Color(0xCC050B14), Color(0x33050B14))
        )))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
            listOf(Color(0x99050B14), Color.Transparent, Color(0xFA050B14))
        )))

        Column(Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 26.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                var backFocused by remember { mutableStateOf(false) }
                Surface(
                    onClick = onBack,
                    color = if (backFocused) Color(0xFF00A8FF) else Color(0x660E1B2E),
                    shape = CircleShape,
                    modifier = Modifier.size(42.dp).onFocusChanged { backFocused = it.isFocused }
                        .focusable().border(1.5.dp,
                            if (backFocused) Color(0xFF80E5FF) else Color(0x4D38BDF8), CircleShape)
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Voltar", tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                }
                RflexBrandLogo()
            }

            Spacer(Modifier.height(22.dp))
            Column(Modifier.width(540.dp)) {
                val clearLogo = metadata?.clearLogoUrl
                if (!clearLogo.isNullOrBlank()) {
                    AsyncImage(clearLogo, series.name, Modifier.height(78.dp).widthIn(max = 350.dp), contentScale = ContentScale.Fit)
                } else {
                    Text(metadata?.title ?: series.name, color = Color.White, fontSize = 34.sp,
                        fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    metadata?.year?.takeIf { it.isNotBlank() }?.let { DetailTagPill(it) }
                    DetailTagPill("${availableSeasons.size} Temporadas")
                    DetailTagPill("4K", Color(0x3338BDF8), Color(0xFF38BDF8))
                    DetailTagPill("TMDB ${metadata?.tmdbScore ?: "--"}", Color(0x3300E5FF), Color(0xFF00E5FF))
                    metadata?.imdbScore?.let { DetailTagPill("IMDb $it", Color(0x33F5C518), Color(0xFFF5C518)) }
                    metadata?.rottenTomatoes?.let { DetailTagPill("🍅 $it", Color(0x33FA320A), Color(0xFFFF6B4A)) }
                }
                Spacer(Modifier.height(12.dp))
                Text(metadata?.overview?.takeIf { it.isNotBlank() } ?: "Sinopse não disponível para esta série.",
                    color = Color(0xFFCBD5E1), fontSize = 14.sp, lineHeight = 20.sp,
                    maxLines = 3, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(18.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    val firstEp = currentEpisodes.firstOrNull()
                        ?: episodes.minWithOrNull(compareBy<SeriesEpisode> { it.season }.thenBy { it.episodeNum })
                    var playFocused by remember { mutableStateOf(false) }
                    Surface(
                        onClick = {
                            if (firstEp != null) onPlayEpisode(firstEp)
                            else RflexToastManager.show("Nenhum episódio disponível nesta temporada", RflexToastType.VALIDATION)
                        },
                        color = if (playFocused) Color(0xFF00B4FF) else Color(0xFF0077FF),
                        shape = CircleShape,
                        modifier = Modifier.height(46.dp).focusRequester(primaryPlayFocus)
                            .onFocusChanged { playFocused = it.isFocused }.focusable()
                            .border(if (playFocused) 2.dp else 1.dp,
                                if (playFocused) Color(0xFF80E5FF) else Color(0x6638BDF8), CircleShape)
                    ) {
                        Row(Modifier.padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(22.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(if (firstEp != null) "Assistir T${firstEp.season}:E${firstEp.episodeNum}" else "Assistir",
                                color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    var addFocused by remember { mutableStateOf(false) }
                    Surface(
                        onClick = {
                            isInWatchlist = !isInWatchlist
                            RflexToastManager.show(
                                if (isInWatchlist) "Adicionado aos Favoritos" else "Removido dos Favoritos",
                                RflexToastType.INFO
                            )
                        },
                        color = if (addFocused) Color(0xFF00A8FF) else Color(0x660E1B2E),
                        shape = CircleShape,
                        modifier = Modifier.size(46.dp).onFocusChanged { addFocused = it.isFocused }
                            .focusable().border(if (addFocused) 2.dp else 1.dp,
                                if (addFocused) Color(0xFF80E5FF) else Color(0x6638BDF8), CircleShape)
                    ) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Icon(if (isInWatchlist) Icons.Rounded.Check else Icons.Rounded.Add,
                                "Favoritos", tint = Color.White)
                        }
                    }
                }
            }

            Spacer(Modifier.weight(1f))
            if (availableSeasons.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(availableSeasons) { seasonNum ->
                        var tabFocused by remember { mutableStateOf(false) }
                        val isSelected = selectedSeason == seasonNum
                        Surface(
                            onClick = { selectedSeason = seasonNum },
                            color = when { tabFocused -> Color(0xFF00B4FF); isSelected -> Color(0xFF0077FF); else -> Color(0x660E1B2E) },
                            shape = CircleShape,
                            modifier = Modifier.height(38.dp).onFocusChanged { tabFocused = it.isFocused }
                                .focusable().border(if (tabFocused) 2.dp else 1.dp,
                                    if (tabFocused) Color(0xFF80E5FF) else Color(0x4D38BDF8), CircleShape)
                        ) {
                            Box(Modifier.padding(horizontal = 20.dp), contentAlignment = Alignment.Center) {
                                Text("Temporada $seasonNum", color = Color.White, fontSize = 14.sp,
                                    fontWeight = if (isSelected || tabFocused) FontWeight.Bold else FontWeight.Medium)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Text("▎ Episódios", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(10.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp), contentPadding = PaddingValues(end = 48.dp)) {
                    items(currentEpisodes, key = { it.id }) { episode ->
                        var isFocused by remember { mutableStateOf(false) }
                        val scale by animateFloatAsState(if (isFocused) 1.06f else 1f, label = "epScale")
                        Column(Modifier.width(215.dp).scale(scale)) {
                            Box(
                                Modifier.fillMaxWidth().height(120.dp)
                                    .rflexGlassCard(cornerRadius = 14.dp, isFocused = isFocused)
                                    .onFocusChanged { isFocused = it.isFocused }.focusable()
                            ) {
                                Surface(onClick = { onPlayEpisode(episode) }, color = Color.Transparent, modifier = Modifier.fillMaxSize()) {
                                    Box(contentAlignment = Alignment.Center) {
                                        val image = episode.thumbnailUrl?.takeIf { it.isNotBlank() }
                                            ?: metadata?.backdropUrl ?: series.cover.takeIf { it.isNotBlank() } ?: bgImage
                                        if (!image.isNullOrBlank()) {
                                            AsyncImage(image, episode.title, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                        }
                                        Box(Modifier.size(40.dp).clip(CircleShape).background(Color(0x99050B14))
                                            .border(1.dp, Color(0x80FFFFFF), CircleShape), contentAlignment = Alignment.Center) {
                                            Icon(Icons.Rounded.PlayArrow, null, tint = Color.White)
                                        }
                                    }
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text("E${episode.episodeNum} • ${episode.title}",
                                color = if (isFocused) Color(0xFF00E5FF) else Color.White,
                                fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(episode.durationText.ifBlank { "Temporada ${episode.season}" },
                                color = Color(0xFF94A3B8), fontSize = 11.sp)
                        }
                    }
                }
            } else {
                Text("Não foram encontrados episódios para esta série.", color = Color(0xFFCBD5E1), fontSize = 15.sp)
            }
        }
    }
}

@Composable
private fun DetailTagPill(
    text: String,
    bgColor: Color = Color(0x33FFFFFF),
    textColor: Color = Color.White
) {
    Surface(color = bgColor, shape = RoundedCornerShape(8.dp)) {
        Text(text, color = textColor, fontSize = 12.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
    }
}
