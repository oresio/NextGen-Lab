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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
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
 * Series detail view backed by the Xtream models already used by Rflex.
 * Episode stream URLs are supplied by XtreamClient.getSeriesEpisodes().
 */
@Composable
fun RflexSeriesDetailsScreen(
    series: SeriesStream,
    metadata: EnrichedMediaMetadata?,
    episodes: List<SeriesEpisode>,
    onPlayEpisode: (SeriesEpisode) -> Unit,
    onBack: () -> Unit
) {
    val seasons = remember(episodes) { episodes.map { it.season }.distinct().sorted() }
    var selectedSeason by remember(seasons) { mutableIntStateOf(seasons.firstOrNull() ?: 1) }
    var inWatchlist by remember { mutableStateOf(false) }
    val seasonEpisodes = remember(episodes, selectedSeason) {
        episodes.filter { it.season == selectedSeason }.sortedBy { it.episodeNum }
    }
    val backdrop = metadata?.backdropUrl?.takeIf { it.isNotBlank() } ?: metadata?.posterUrl?.takeIf { it.isNotBlank() } ?: series.cover

    Box(Modifier.fillMaxSize().background(RflexDeepNavy)) {
        if (!backdrop.isNullOrBlank()) {
            AsyncImage(backdrop, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(Color(0xF5050B14), Color(0xCC050B14), Color(0x33050B14)))))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x99050B14), Color.Transparent, Color(0xFA050B14)))))

        Column(Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 24.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                var backFocused by remember { mutableStateOf(false) }
                Surface(
                    onClick = onBack,
                    color = if (backFocused) Color(0xFF00A8FF) else Color(0x660E1B2E),
                    shape = CircleShape,
                    modifier = Modifier.size(44.dp).onFocusChanged { backFocused = it.isFocused }
                        .border(1.5.dp, if (backFocused) Color(0xFF80E5FF) else Color(0x4D38BDF8), CircleShape)
                ) { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("‹", color = Color.White, fontSize = 30.sp)
                } }
                RflexBrandLogo()
            }

            Spacer(Modifier.height(20.dp))
            Column(Modifier.widthIn(max = 570.dp)) {
                if (!metadata?.clearLogoUrl.isNullOrBlank()) {
                    AsyncImage(metadata?.clearLogoUrl, series.name, Modifier.height(78.dp).widthIn(max = 360.dp), contentScale = ContentScale.Fit)
                } else {
                    Text(metadata?.title ?: series.name, color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Bold, maxLines = 2)
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    metadata?.year?.takeIf { it.isNotBlank() }?.let { MetaPill(it) }
                    MetaPill("${seasons.size} Temporadas")
                    MetaPill("TMDB ${metadata?.tmdbScore ?: "--}", Color(0x3300E5FF), Color(0xFF00E5FF))
                    metadata?.imdbScore?.let { MetaPill("IMDb $it", Color(0x33F5C518), Color(0xFFF5C518)) }
                    metadata?.rottenTomatoes?.let { MetaPill("🍅 $it", Color(0x33FA320A), Color(0xFFFF6B4A)) }
                }
                Spacer(Modifier.height(12.dp))
                Text(metadata?.overview?.takeIf { it.isNotBlank() } ?: "Sinopse não disponível para esta série.",
                    color = Color(0xFFCBD5E1), fontSize = 14.sp, lineHeight = 20.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    val first = seasonEpisodes.firstOrNull() ?: episodes.minWithOrNull(compareBy<SeriesEpisode> { it.season }.thenBy { it.episodeNum })
                    var playFocused by remember { mutableStateOf(false) }
                    Surface(
                        onClick = { if (first != null) onPlayEpisode(first) else RflexToastManager.show("Não existem episódios disponíveis.", RflexToastType.VALIDATION) },
                        color = if (playFocused) Color(0xFF00B4FF) else Color(0xFF0077FF),
                        shape = CircleShape,
                        modifier = Modifier.height(46.dp).onFocusChanged { playFocused = it.isFocused }
                            .border(if (playFocused) 2.dp else 1.dp, if (playFocused) Color(0xFF80E5FF) else Color(0x6638BDF8), CircleShape)
                    ) {
                        Box(Modifier.padding(horizontal = 22.dp), contentAlignment = Alignment.Center) {
                            Text(if (first != null) "▶  Assistir T${first.season}:E${first.episodeNum}" else "▶  Assistir",
                                color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    var listFocused by remember { mutableStateOf(false) }
                    Surface(onClick = {
                        inWatchlist = !inWatchlist
                        RflexToastManager.show(if (inWatchlist) "Adicionado aos Favoritos" else "Removido dos Favoritos", RflexToastType.INFO)
                    }, color = if (listFocused) Color(0xFF00A8FF) else Color(0x660E1B2E), shape = CircleShape,
                        modifier = Modifier.size(46.dp).onFocusChanged { listFocused = it.isFocused }
                            .border(1.dp, if (listFocused) Color(0xFF80E5FF) else Color(0x6638BDF8), CircleShape)) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(if (inWatchlist) "✓" else "+", color = Color.White, fontSize = 24.sp)
                        }
                    }
                }
            }

            Spacer(Modifier.weight(1f))
            if (seasons.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(seasons) { season ->
                        var focused by remember { mutableStateOf(false) }
                        val selected = selectedSeason == season
                        Surface(onClick = { selectedSeason = season },
                            color = when { focused -> Color(0xFF00B4FF); selected -> Color(0xFF0077FF); else -> Color(0x660E1B2E) },
                            shape = CircleShape,
                            modifier = Modifier.height(38.dp).onFocusChanged { focused = it.isFocused }
                                .border(if (focused) 2.dp else 1.dp, if (focused) Color(0xFF80E5FF) else Color(0x4D38BDF8), CircleShape)) {
                            Box(Modifier.padding(horizontal = 18.dp), contentAlignment = Alignment.Center) {
                                Text("Temporada $season", color = Color.White, fontSize = 13.sp,
                                    fontWeight = if (selected || focused) FontWeight.Bold else FontWeight.Medium)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Text("▎ Episódios", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(10.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    items(seasonEpisodes, key = { it.id }) { episode ->
                        var focused by remember { mutableStateOf(false) }
                        val scale by animateFloatAsState(if (focused) 1.05f else 1f, label = "episode-focus")
                        Column(Modifier.width(215.dp).scale(scale)) {
                            Surface(onClick = { onPlayEpisode(episode) },
                                modifier = Modifier.fillMaxWidth().height(120.dp).onFocusChanged { focused = it.isFocused }
                                    .rflexGlassCard(cornerRadius = 14.dp, isFocused = focused),
                                color = Color.Transparent, shape = RoundedCornerShape(14.dp)) {
                                Box(contentAlignment = Alignment.Center) {
                                    val image = backdrop ?: series.cover
                                    if (!image.isNullOrBlank()) AsyncImage(image, episode.title, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                    Box(Modifier.size(42.dp).clip(CircleShape).background(Color(0x99050B14))
                                        .border(1.dp, Color(0x80FFFFFF), CircleShape), contentAlignment = Alignment.Center) {
                                        Text("▶", color = Color.White, fontSize = 18.sp)
                                    }
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text("E${episode.episodeNum} • ${episode.title}", color = if (focused) Color(0xFF00E5FF) else Color.White,
                                fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("Temporada ${episode.season}", color = Color(0xFF94A3B8), fontSize = 11.sp)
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
private fun MetaPill(
    text: String,
    background: Color = Color(0x33FFFFFF),
    foreground: Color = Color.White
) {
    Surface(color = background, shape = RoundedCornerShape(8.dp)) {
        Text(text, color = foreground, fontSize = 12.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp))
    }
}
