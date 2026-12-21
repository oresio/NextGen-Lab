package com.rflex.iptv

import android.os.Bundle
import android.os.Build
import android.app.Activity
import android.app.PictureInPictureParams
import android.util.Rational
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.material3.Slider
import androidx.compose.foundation.clickable
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.C
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import coil.compose.AsyncImage
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.rflex.iptv.ui.components.RflexToastHost
import com.rflex.iptv.ui.components.RflexToastManager
import com.rflex.iptv.ui.components.RflexToastType
import com.rflex.iptv.ui.theme.RflexBrandLogo
import com.rflex.iptv.ui.theme.rflexGlassCard
import com.rflex.iptv.ui.home.RflexHeroTrailerBanner
import com.rflex.iptv.ui.components.RflexFixedTopBar
import com.rflex.iptv.ui.home.RflexMainTab
import com.rflex.iptv.ui.home.RflexHomeScreen
import com.rflex.iptv.ui.movies.RflexMoviesScreen
import com.rflex.iptv.ui.series.RflexSeriesScreen
import com.rflex.iptv.ui.search.RflexSearchScreen
import com.rflex.iptv.ui.livetv.RflexLiveTvScreen
import com.rflex.iptv.ui.player.RflexLiveTvPlayerScreen
import com.rflex.iptv.data.XtreamClient

private val Night = Color(0xFF061521)
private val Panel = Color(0xD91B3040)
private val Panel2 = Color(0xB9273D4D)
private val Cyan = Color(0xFF19D8F5)
private val Blue = Color(0xFF087CF0)
private val Muted = Color(0xFFA8BBC8)

@Composable
private fun GlassPanel(modifier: Modifier = Modifier, radius: Int = 20, content: @Composable BoxScope.() -> Unit) {
    val shape = RoundedCornerShape(radius.dp)
    Box(
        modifier
            .shadow(30.dp, shape, ambientColor = Color(0x9900D4FF), spotColor = Color(0xCC007FBF))
            .clip(shape)
            .background(Brush.linearGradient(
                colorStops = arrayOf(
                    0.0f to Color(0xE66FA9C0),
                    0.16f to Color(0xCC315E76),
                    0.48f to Color(0xC516354A),
                    0.82f to Color(0xE9091B2C),
                    1.0f to Color(0xF0061423)
                ),
                start = Offset(0f, 0f), end = Offset(900f, 620f)
            ))
            .drawBehind {
                // Broad reflected light from the upper-left glass edge.
                drawRect(Brush.linearGradient(
                    colors = listOf(Color(0x66FFFFFF), Color(0x22C9F5FF), Color.Transparent),
                    start = Offset(0f, 0f), end = Offset(size.width * 0.78f, size.height * 0.48f)
                ))
                // Narrow diagonal specular streaks give the glass a visible polished reflection.
                drawRect(Brush.linearGradient(
                    colors = listOf(Color.Transparent, Color(0x00FFFFFF), Color(0x33FFFFFF), Color(0x12B9F4FF), Color.Transparent),
                    start = Offset(size.width * 0.08f, 0f), end = Offset(size.width * 0.58f, size.height)
                ))
                drawRect(Brush.linearGradient(
                    colors = listOf(Color.Transparent, Color(0x18FFFFFF), Color.Transparent),
                    start = Offset(size.width * 0.62f, 0f), end = Offset(size.width * 0.94f, size.height)
                ))
                // Inner top bevel and illuminated lower/side rims.
                drawLine(Color(0xDDFFFFFF), Offset(22f, 1.5f), Offset(size.width - 22f, 1.5f), 1.7f)
                drawLine(Color(0x668DEBFF), Offset(12f, 5f), Offset(12f, size.height - 12f), 1.1f)
                drawLine(Color(0x668DEBFF), Offset(size.width - 12f, 5f), Offset(size.width - 12f, size.height - 12f), 1.1f)
                drawLine(Color(0xCC39DFFF), Offset(18f, size.height - 2f), Offset(size.width - 18f, size.height - 2f), 1.4f)
            }
            .border(BorderStroke(1.dp, Brush.verticalGradient(
                listOf(Color(0xF0FFFFFF), Color(0x8878E8FF), Color(0x553B6F8C), Color(0xAA4A9AB8))
            )), shape),
        content = content
    )
}
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Android TV / Google TV / Fire TV: fullscreen de janela, sem lógica de
        // barras de navegação móveis ou comportamento dependente de gestos.
        window.setFlags(
            android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN,
            android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN
        )
        setContent { RflexLaunch() }
    }
}

@Composable
private fun RflexLaunch() {
    val context = androidx.compose.ui.platform.LocalContext.current
    var hasList by remember { mutableStateOf(context.getSharedPreferences("rflex", 0).getBoolean("has_list", false)) }
    var showApp by remember { mutableStateOf(false) }
    var showAddList by remember { mutableStateOf(false) }
    var showSplash by remember { mutableStateOf(hasList) }
    LaunchedEffect(hasList) {
        if (hasList && !showApp) {
            delay(3000)
            showSplash = false
        }
    }
    when {
        !hasList && !showAddList -> RflexSplash(hasList = false, onAddList = { showAddList = true })
        !hasList -> AddListScreen(onSuccess = { hasList = true; showApp = true })
        showSplash -> RflexSplash(hasList = true, onAddList = {})
        else -> RflexApp(initialPage = "Início")
    }
}

@Composable
private fun RflexSplash(hasList: Boolean, onAddList: () -> Unit) {
    val transition = rememberInfiniteTransition(label = "rflex-splash")
    val glow by transition.animateFloat(
        initialValue = 0.38f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1150, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "logo-glow"
    )
    val sweep by transition.animateFloat(
        initialValue = -500f, targetValue = 1500f,
        animationSpec = infiniteRepeatable(tween(2600, easing = FastOutSlowInEasing)),
        label = "glass-sweep"
    )
    val progress by animateFloatAsState(
        targetValue = 1f, animationSpec = tween(2800, easing = FastOutSlowInEasing),
        label = "splash-progress"
    )
    Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(Color(0xFF15364F), Color(0xFF061323), Color(0xFF020812))))) {
        Box(Modifier.fillMaxSize().background(Brush.linearGradient(
            listOf(Color.Transparent, Color(0x2257DFFF), Color.Transparent),
            start = androidx.compose.ui.geometry.Offset(sweep, 0f),
            end = androidx.compose.ui.geometry.Offset(sweep + 520f, 900f)
        )))
        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            RflexBrandLogo(iconSize = 116.dp, fontSize = 54.sp, modifier = Modifier.graphicsLayer { alpha = glow })
            if (hasList) {
                Spacer(Modifier.height(38.dp))
                Box(Modifier.width(420.dp).height(10.dp)
                    .background(Color(0x554D7186), RoundedCornerShape(20.dp))
                    .border(1.dp, Color(0xAA70D8F4), RoundedCornerShape(20.dp)).padding(2.dp),
                    contentAlignment = Alignment.CenterStart) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(progress)
                        .background(Brush.horizontalGradient(listOf(Color(0xFF087CF0), Color(0xFF00E5FF))), RoundedCornerShape(20.dp)))
                }
                Spacer(Modifier.height(16.dp))
                Text("A carregar a sua lista…", color = Color(0xFFB8D5E7), fontSize = 18.sp)
            } else {
                Spacer(Modifier.height(24.dp))
                Text("Adicione uma lista IPTV para começar", color = Color(0xFFB8D5E7), fontSize = 18.sp)
                Spacer(Modifier.height(20.dp))
                Surface(onClick = onAddList, shape = RoundedCornerShape(28.dp),
                    color = Color(0x5535C9ED), border = BorderStroke(1.5.dp, Cyan)) {
                    Text("+", Modifier.padding(horizontal = 34.dp, vertical = 8.dp),
                        color = Color.White, fontSize = 42.sp, fontWeight = FontWeight.Light)
                }
            }
        }
    }
}
@Composable
private fun RflexApp(initialPage: String = "Início") {
    val context = LocalContext.current
    var page by remember { mutableStateOf(initialPage) }
    var account by remember { mutableStateOf<com.rflex.iptv.data.XtreamAccount?>(null) }
    var selectedSeries by remember { mutableStateOf<com.rflex.iptv.data.SeriesStream?>(null) }
    var selectedSeriesMetadata by remember { mutableStateOf<com.rflex.iptv.data.EnrichedMediaMetadata?>(null) }
    var seriesEpisodes by remember { mutableStateOf<List<com.rflex.iptv.data.SeriesEpisode>>(emptyList()) }
    var selectedEpisode by remember { mutableStateOf<com.rflex.iptv.data.SeriesEpisode?>(null) }
    var selectedMovie by remember { mutableStateOf<com.rflex.iptv.data.VodStream?>(null) }
    var selectedLiveChannel by remember { mutableStateOf<com.rflex.iptv.data.LiveChannel?>(null) }
    var selectedLiveChannels by remember { mutableStateOf<List<com.rflex.iptv.data.LiveChannel>>(emptyList()) }
    var seriesLoading by remember { mutableStateOf(false) }
    var seriesError by remember { mutableStateOf("") }
    val metadataService = remember { com.rflex.iptv.data.RflexMetadataService() }
    val trailerResolver = remember { com.rflex.iptv.playback.youtube.RflexTmdbTrailerResolver() }

    BackHandler(enabled = page != "Início" && page != "Adicionar lista" && page != "Detalhes da série") {
        page = when (page) {
            "Player episódio" -> "Detalhes da série"
            "Player TV" -> "TV"
            "Player VOD" -> "Início"
            else -> "Início"
        }
    }

    LaunchedEffect(Unit) {
        runCatching {
            val master = MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
            val prefs = EncryptedSharedPreferences.create(context, "rflex_secure", master,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM)
            account = com.rflex.iptv.data.XtreamAccount(
                prefs.getString("server", "") ?: "",
                prefs.getString("username", "") ?: "",
                prefs.getString("password", "") ?: "",
                prefs.getString("list_name", "Lista") ?: "Lista"
            ).takeIf { it.server.isNotBlank() }
        }
    }

    LaunchedEffect(selectedSeries?.seriesId) {
        val series = selectedSeries ?: return@LaunchedEffect
        val credentials = account ?: return@LaunchedEffect
        seriesLoading = true
        seriesError = ""
        seriesEpisodes = emptyList()
        try {
            val results = withContext(Dispatchers.IO) {
                XtreamClient.getSeriesEpisodes(credentials, series.seriesId)
            }
            seriesEpisodes = results
            if (selectedSeriesMetadata == null) {
                selectedSeriesMetadata = metadataService.fetchMetadata(series.name, isSeries = true)
            }
            if (results.isEmpty()) seriesError = "O servidor não devolveu episódios para esta série."
        } catch (error: Exception) {
            seriesError = error.message ?: "Não foi possível carregar os episódios."
        } finally {
            seriesLoading = false
        }
    }

    fun selectTab(tab: RflexMainTab) {
        page = when (tab) {
            RflexMainTab.INICIO -> "Início"
            RflexMainTab.TV -> "TV"
            RflexMainTab.FILMES -> "Filmes"
            RflexMainTab.SERIES -> "Séries"
        }
    }

    MaterialTheme {
        Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF071521), Color(0xFF09283A), Night)))) {
            when {
                page in setOf("Início", "Filmes", "Séries") && account != null -> {
                    Column(Modifier.fillMaxSize()) {
                        RflexFixedTopBar(
                            activeTab = when (page) {
                                "Início" -> RflexMainTab.INICIO
                                "Filmes" -> RflexMainTab.FILMES
                                "Séries" -> RflexMainTab.SERIES
                                else -> null
                            },
                            onSelectTab = ::selectTab,
                            onOpenSearch = { page = "Pesquisar" },
                            onOpenSettings = { page = "Perfil" }
                        )
                        Box(Modifier.fillMaxSize().weight(1f)) {
                            when (page) {
                                "Início" -> RflexHomeScreen(
                                    account = account!!,
                                    metadataService = metadataService,
                                    extractTrailer = { tmdbId, isSeries -> trailerResolver.resolve(tmdbId, isSeries) },
                                    isScreenActive = true,
                                    onPlayVod = { movie, metadata ->
                                        selectedMovie = movie
                                        page = "Player VOD"
                                    },
                                    onOpenSeriesDetails = { series, metadata ->
                                        selectedSeries = series
                                        selectedSeriesMetadata = metadata
                                        page = "Detalhes da série"
                                    }
                                )
                                "Filmes" -> RflexMoviesScreen(
                                    account = account!!,
                                    metadataService = metadataService,
                                    extractTrailer = { tmdbId, isSeries -> trailerResolver.resolve(tmdbId, isSeries) },
                                    isScreenActive = true,
                                    onPlayVod = { movie, metadata ->
                                        selectedMovie = movie
                                        page = "Player VOD"
                                    }
                                )
                                "Séries" -> RflexSeriesScreen(
                                    account = account!!,
                                    metadataService = metadataService,
                                    extractTrailer = { tmdbId, isSeries -> trailerResolver.resolve(tmdbId, isSeries) },
                                    isScreenActive = true,
                                    onOpenSeriesDetails = { series, metadata ->
                                        selectedSeries = series
                                        selectedSeriesMetadata = metadata
                                        page = "Detalhes da série"
                                    }
                                )
                            }
                        }
                    }
                }
                page == "Início" -> AddListScreen(onSuccess = { page = "Início" })
                page == "Detalhes da série" && selectedSeries != null -> {
                    if (seriesLoading && seriesEpisodes.isEmpty()) {
                        Text("A carregar temporadas e episódios…", Modifier.padding(32.dp), color = Color.White)
                    } else {
                        com.rflex.iptv.ui.details.RflexSeriesDetailsScreen(
                            account = account!!,
                            series = selectedSeries!!,
                            metadata = selectedSeriesMetadata,
                            onPlayEpisode = { episodes, episode ->
                                seriesEpisodes = episodes
                                selectedEpisode = episode
                                page = "Player episódio"
                            },
                            onSelectTab = ::selectTab,
                            onOpenSearch = { page = "Pesquisar" },
                            onOpenSettings = { page = "Perfil" },
                            onBack = { page = "Início" }
                        )
                        if (seriesError.isNotBlank()) {
                            Text(seriesError, Modifier.align(Alignment.BottomStart).padding(24.dp), color = Color(0xFFFFC5A8))
                        }
                    }
                }
                page == "Player TV" && selectedLiveChannel != null && account != null -> {
                    RflexLiveTvPlayerScreen(
                        account = account!!,
                        channels = selectedLiveChannels.ifEmpty { listOf(selectedLiveChannel!!) },
                        initialChannel = selectedLiveChannel!!,
                        onBack = { page = "TV" }
                    )
                }
                page == "Player episódio" && selectedEpisode != null && selectedSeries != null -> {
                    com.rflex.iptv.ui.player.RflexSeriesEdgeToEdgePlayer(
                        episode = selectedEpisode!!,
                        seriesTitle = selectedSeries!!.name,
                        episodes = seriesEpisodes,
                        metadata = selectedSeriesMetadata,
                        onSelectEpisode = { selectedEpisode = it },
                        onBack = { page = "Detalhes da série" }
                    )
                }
                page == "Player VOD" && selectedMovie != null && account != null -> {
                    VodPlayer(account!!, selectedMovie!!, fullScreen = true, onBack = { page = "Início" })
                }
                else -> {
                    Column(Modifier.fillMaxSize()) {
                        when (page) {
                            "TV" -> {
                                val currentAccount = account
                                if (currentAccount != null) {
                                    RflexLiveTvScreen(
                                        account = currentAccount,
                                        onOpenFullscreenChannel = { channels, channel ->
                                            selectedLiveChannels = channels
                                            selectedLiveChannel = channel
                                            page = "Player TV"
                                        },
                                        onSelectTab = ::selectTab,
                                        onOpenSearch = { page = "Pesquisar" },
                                        onOpenSettings = { page = "Perfil" }
                                    )
                                } else Text("Conta Xtream indisponível.", color = Color.White)
                            }
                            "Pesquisar" -> {
                                val currentAccount = account
                                if (currentAccount != null) {
                                    RflexSearchScreen(
                                        account = currentAccount,
                                        onPlayVod = { movie ->
                                            selectedMovie = movie
                                            page = "Player VOD"
                                        },
                                        onOpenSeriesDetails = { series ->
                                            selectedSeries = series
                                            selectedSeriesMetadata = null
                                            page = "Detalhes da série"
                                        },
                                        onPlayLiveChannel = { channels, channel ->
                                            selectedLiveChannels = channels
                                            selectedLiveChannel = channel
                                            page = "Player TV"
                                        },
                                        onSelectTab = ::selectTab,
                                        onOpenSettings = { page = "Perfil" },
                                        onBack = { page = "Início" }
                                    )
                                } else Text("Conta Xtream indisponível.", color = Color.White)
                            }
                            "Perfil" -> {
                                val currentAccount = account
                                if (currentAccount != null) {
                                    com.rflex.iptv.ui.settings.RflexSettingsScreen(
                                        account = currentAccount,
                                        onRefreshPlaylist = { page = "Início" },
                                        onSwitchAccount = {
                                            context.getSharedPreferences("rflex", 0).edit().putBoolean("has_list", false).apply()
                                            context.getSharedPreferences("rflex_secure", 0).edit().clear().apply()
                                            account = null
                                            page = "Adicionar lista"
                                        },
                                        onLogout = {
                                            context.getSharedPreferences("rflex", 0).edit().putBoolean("has_list", false).apply()
                                            context.getSharedPreferences("rflex_secure", 0).edit().clear().apply()
                                            account = null
                                            page = "Adicionar lista"
                                        },
                                        onClearCache = { metadataService.clearCache() },
                                        onSelectTab = ::selectTab,
                                        onOpenSearch = { page = "Pesquisar" },
                                        onBack = { page = "Início" }
                                    )
                                } else Text("Conta Xtream indisponível.", color = Color.White)
                            }
                            "Adicionar lista" -> AddListScreen(onSuccess = { page = "Início" })
                            else -> Text("Ecrã não disponível.", color = Color.White)
                        }
                    }
                }
            }
            RflexToastHost()
        }
    }
}

@Composable
private fun Header(selected: String, onSelect: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(62.dp)
            .background(Brush.horizontalGradient(listOf(Color(0xB83C7892), Color(0xD9081B2B))), RoundedCornerShape(28.dp))
            .shadow(14.dp, RoundedCornerShape(28.dp), ambientColor = Color(0x5500D4FF))
            .border(BorderStroke(1.dp, Brush.verticalGradient(listOf(Color(0x99FFFFFF), Color(0x5538C9E8)))), RoundedCornerShape(28.dp))
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RflexBrandLogo(iconSize = 32.dp, fontSize = 22.sp)
        Spacer(Modifier.width(6.dp))
        Text("IPTV", color = Cyan, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.width(34.dp))
        listOf("Início", "TV", "Filmes", "Séries").forEach { item -> NavItem(item, selected == item) { onSelect(item) } }
        Spacer(Modifier.weight(1f))
        NavItem("⌕", selected == "Pesquisar") { onSelect("Pesquisar") }
        NavItem("♙", selected == "Perfil") { onSelect("Perfil") }
        Spacer(Modifier.width(12.dp))
        Text("13:42", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun NavItem(label: String, active: Boolean, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Surface(onClick = onClick, modifier = Modifier.padding(horizontal = 4.dp).onFocusChanged { focused = it.isFocused },
        shape = RoundedCornerShape(12.dp), color = if (focused) Blue.copy(alpha = 0.78f) else Color.Transparent,
        border = if (focused) BorderStroke(1.dp, Cyan) else null) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(label, Modifier.padding(horizontal = 17.dp, vertical = 7.dp), color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Box(Modifier.width(42.dp).height(3.dp).background(if (active) Cyan else Color.Transparent, RoundedCornerShape(2.dp)))
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(4.dp).height(25.dp).background(Cyan, RoundedCornerShape(3.dp)))
        Spacer(Modifier.width(10.dp))
        Text(text, color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Bold)
    }
}

private data class FeaturedContent(
    val title: String, val logo: String, val year: String, val details: String,
    val rating: String, val synopsis: String, val background: List<Color>
)

private fun featuredContent(title: String): FeaturedContent {
    val items = mapOf(
        "Dune: Parte Dois" to FeaturedContent("Dune: Parte Dois", "D U N E", "2024", "Ação   Ficção Científica   4K   Dolby Atmos", "TMDB  8.7     IMDb  8.6", "Paul Atreides une-se a Chani e aos Fremen numa jornada de vingança contra os conspiradores que destruíram a sua família.", listOf(Color(0xFF8A6948), Color(0xFF334B56), Color(0xFF071521))),
        "The Batman" to FeaturedContent("The Batman", "THE BATMAN", "2022", "Crime   Drama   4K", "TMDB  7.8     IMDb  7.8", "Batman investiga a corrupção em Gotham e enfrenta um assassino que deixa pistas enigmáticas.", listOf(Color(0xFF513D3B), Color(0xFF263B4B), Color(0xFF071521))),
        "Oppenheimer" to FeaturedContent("Oppenheimer", "OPPENHEIMER", "2023", "Drama   História   4K", "TMDB  8.1     IMDb  8.3", "A história de J. Robert Oppenheimer e do desenvolvimento da primeira bomba atómica.", listOf(Color(0xFF9A5730), Color(0xFF39404A), Color(0xFF071521))),
        "Blade Runner 2049" to FeaturedContent("Blade Runner 2049", "BLADE RUNNER 2049", "2017", "Ficção Científica   4K", "TMDB  7.6     IMDb  8.0", "Um blade runner descobre um segredo que o leva a procurar Rick Deckard.", listOf(Color(0xFF8C452F), Color(0xFF344A5C), Color(0xFF071521))),
        "Interstellar" to FeaturedContent("Interstellar", "INTERSTELLAR", "2014", "Ficção Científica   4K", "TMDB  8.5     IMDb  8.7", "Uma equipa de exploradores viaja para além desta galáxia em busca de um futuro para a humanidade.", listOf(Color(0xFF6D777D), Color(0xFF293C4A), Color(0xFF071521))),
        "Matrix" to FeaturedContent("Matrix", "MATRIX", "1999", "Ação   Ficção Científica", "TMDB  8.2     IMDb  8.7", "Um programador descobre que a realidade que conhece é uma simulação.", listOf(Color(0xFF31574C), Color(0xFF1D3440), Color(0xFF071521))),
        "The Last of Us" to FeaturedContent("The Last of Us", "THE LAST OF US", "2024", "Drama   Ficção Científica   FHD   5.1", "TMDB  8.8     IMDb  8.9", "Vinte anos após a destruição da civilização moderna, Joel é contratado para contrabandear Ellie numa jornada pelos Estados Unidos abandonados.", listOf(Color(0xFF65705C), Color(0xFF344B4D), Color(0xFF071521))),
        "House of the Dragon" to FeaturedContent("House of the Dragon", "HOUSE OF THE DRAGON", "2022", "Drama   Fantasia   4K", "TMDB  8.4     IMDb  8.3", "A história da Casa Targaryen e da guerra civil que ficou conhecida como Dança dos Dragões.", listOf(Color(0xFF76513F), Color(0xFF33404B), Color(0xFF071521))),
        "Shogun" to FeaturedContent("Shogun", "SHOGUN", "2024", "Drama   Aventura   FHD", "TMDB  8.6     IMDb  8.7", "No Japão feudal, um marinheiro inglês e um poderoso senhor enfrentam uma disputa pelo poder.", listOf(Color(0xFF8C4B3E), Color(0xFF35464B), Color(0xFF071521))),
        "Stranger Things" to FeaturedContent("Stranger Things", "STRANGER THINGS", "2022", "Drama   Mistério   FHD", "TMDB  8.6     IMDb  8.7", "Um grupo de amigos enfrenta forças sobrenaturais e segredos numa pequena cidade.", listOf(Color(0xFF753B43), Color(0xFF29394A), Color(0xFF071521))),
        "The Boys" to FeaturedContent("The Boys", "THE BOYS", "2024", "Ação   Drama   FHD", "TMDB  8.5     IMDb  8.7", "Um grupo tenta expor super-heróis corruptos que abusam dos seus poderes.", listOf(Color(0xFF6C4A42), Color(0xFF283C4C), Color(0xFF071521))),
        "Fallout" to FeaturedContent("Fallout", "FALLOUT", "2024", "Ação   Ficção Científica   4K", "TMDB  8.3     IMDb  8.4", "Num futuro pós-apocalíptico, habitantes de abrigos subterrâneos descobrem o mundo exterior.", listOf(Color(0xFF9A7A36), Color(0xFF39464A), Color(0xFF071521)))
    )
    return items[title] ?: items.getValue("Dune: Parte Dois").copy(title = title, logo = title.uppercase(), synopsis = "Explore $title no catálogo Rflex IPTV.")
}

@Composable
private fun HomeScreen(selected: FeaturedContent, onSelect: (FeaturedContent) -> Unit) {
    val context = LocalContext.current
    var movies by remember { mutableStateOf<List<com.rflex.iptv.data.VodStream>>(emptyList()) }
    var series by remember { mutableStateOf<List<com.rflex.iptv.data.SeriesStream>>(emptyList()) }
    var backdrop by remember(selected.title) { mutableStateOf("") }
    LaunchedEffect(Unit) {
        try {
            val master = MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
            val prefs = EncryptedSharedPreferences.create(context, "rflex_secure", master,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM)
            val account = com.rflex.iptv.data.XtreamAccount(
                prefs.getString("server", "") ?: "", prefs.getString("username", "") ?: "",
                prefs.getString("password", "") ?: "", prefs.getString("list_name", "Lista") ?: "Lista")
            if (account.server.isNotBlank()) {
                val result = withContext(Dispatchers.IO) {
                    Pair(com.rflex.iptv.data.XtreamClient.getVodStreams(account).take(30),
                        com.rflex.iptv.data.XtreamClient.getSeries(account).take(30))
                }
                movies = result.first
                series = result.second
            }
        } catch (_: Exception) { }
    }
    LaunchedEffect(selected.title) {
        backdrop = withContext(Dispatchers.IO) {
            com.rflex.iptv.data.TmdbClient.findMovie(selected.title)?.backdropUrl.orEmpty()
        }
    }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        BannerHero(selected, backdrop)
        if (movies.isNotEmpty()) {
            SectionTitle("Filmes")
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(movies) { item -> HomeArtworkTile(item.name, item.streamIcon, true) { onSelect(featuredContent(item.name)) } }
            }
        } else {
            PosterRow("Mais Vistos", listOf("Dune: Parte Dois", "The Batman", "Oppenheimer", "The Last of Us", "Blade Runner 2049"), selected.title, onSelect)
        }
        if (series.isNotEmpty()) {
            SectionTitle("Séries")
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(series) { item -> HomeArtworkTile(item.name, item.cover, true) { onSelect(featuredContent(item.name)) } }
            }
        }
    }
}

@Composable
private fun HomeArtworkTile(title: String, imageUrl: String, landscape: Boolean, onSelect: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Surface(onClick = onSelect, modifier = Modifier.width(if (landscape) 220.dp else 150.dp)
        .height(if (landscape) 124.dp else 214.dp).rflexGlassCard(cornerRadius = 10.dp, isFocused = focused).onFocusChanged { focused = it.isFocused },
        color = Color.Transparent, shape = RoundedCornerShape(10.dp),
        border = BorderStroke(if (focused) 2.dp else 1.dp, if (focused) Cyan else Color(0x665B7889))) {
        Box {
            if (imageUrl.isNotBlank()) AsyncImage(model = imageUrl, contentDescription = title,
                modifier = Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xE8061521))))
                .padding(8.dp)) {
                Text(title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 2)
            }
        }
    }
}

@Composable
private fun BannerHero(content: FeaturedContent, backdropUrl: String = "") {
    RflexHeroTrailerBanner(
        title = content.title,
        backdropUrl = backdropUrl.takeIf { it.isNotBlank() },
        clearLogoUrl = null,
        year = content.year,
        tmdbScore = content.rating.substringAfter("TMDB", "").substringBefore("IMDb").trim().ifBlank { "--" },
        imdbScore = content.rating.substringAfter("IMDb", "").trim().takeIf { it.isNotBlank() },
        rottenTomatoes = null,
        overview = content.synopsis,
        trailerStreams = null,
        isBannerActive = true,
        modifier = Modifier.fillMaxWidth().height(330.dp).clip(RoundedCornerShape(18.dp))
    ) {
        Column(
            Modifier.fillMaxHeight().fillMaxWidth(0.66f)
                .padding(start = 22.dp, top = 24.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Text(content.logo, color = Color.White, fontSize = 38.sp, fontWeight = FontWeight.Light, maxLines = 1)
            Text("${content.year}   ${content.details}", color = Muted, fontSize = 14.sp)
            Spacer(Modifier.height(12.dp))
            Text(content.rating, color = Cyan, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Text(content.synopsis, color = Color.White, fontSize = 16.sp, maxLines = 3)
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ActionPill("▶  Assistir", true)
                ActionPill("ⓘ  Detalhes", false)
            }
        }
    }
}
@Composable
private fun PosterRow(title: String, names: List<String>, selectedTitle: String, onSelect: (FeaturedContent) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle(title)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(names) { name -> PosterTile(name, selectedTitle == name) { onSelect(featuredContent(name)) } }
        }
    }
}

@Composable
private fun PosterTile(name: String, selected: Boolean, onSelect: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Surface(onClick = onSelect, modifier = Modifier.width(236.dp).height(132.dp).onFocusChanged {
        focused = it.isFocused
        if (it.isFocused) onSelect()
    }, shape = RoundedCornerShape(12.dp), color = Color.Transparent,
        border = BorderStroke(if (focused || selected) 3.dp else 1.dp, if (focused || selected) Cyan else Color(0x885B7889))) {
        Box(Modifier.background(Brush.verticalGradient(listOf(Color(0xFF31566A), Color(0xFF101E2B), Color(0xFF050D16)))), contentAlignment = Alignment.BottomStart) {
            Text(name, Modifier.fillMaxWidth().background(Color(0x9906111B)).padding(8.dp), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun ActionPill(text: String, primary: Boolean) {
    var focused by remember { mutableStateOf(false) }
    Surface(onClick = {}, modifier = Modifier.onFocusChanged { focused = it.isFocused }, shape = RoundedCornerShape(22.dp),
        color = if (primary || focused) Blue else Panel2,
        border = BorderStroke(if (focused) 2.dp else 1.dp, if (primary || focused) Cyan else Color(0x885B7889))) {
        Text(text, Modifier.padding(horizontal = 20.dp, vertical = 10.dp), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun SeriesScreen() {
    val context = LocalContext.current
    var series by remember { mutableStateOf<List<com.rflex.iptv.data.SeriesStream>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        try {
            val master = MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
            val prefs = EncryptedSharedPreferences.create(context, "rflex_secure", master,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM)
            val account = com.rflex.iptv.data.XtreamAccount(
                prefs.getString("server", "") ?: "", prefs.getString("username", "") ?: "",
                prefs.getString("password", "") ?: "", prefs.getString("list_name", "Lista") ?: "Lista")
            if (account.server.isBlank()) error = "Adiciona primeiro uma lista Xtream."
            else {
                series = withContext(Dispatchers.IO) { com.rflex.iptv.data.XtreamClient.getSeries(account) }
                if (series.isEmpty()) error = "A lista não devolveu séries."
            }
        } catch (e: Exception) { error = e.message ?: "Falha ao carregar séries." }
        loading = false
    }
    val filtered = remember(series, query) { series.filter { it.name.contains(query, true) } }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionTitle("Séries")
        InputField("Pesquisar séries", query, { query = it }, "Título da série")
        when {
            loading -> Text("A carregar séries Xtream…", color = Muted)
            error.isNotBlank() -> Text(error, color = Color(0xFFFFC5A8))
            else -> {
                Text("${filtered.size} séries disponíveis", color = Muted, fontSize = 13.sp)
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(150.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    gridItems(filtered) { item ->
                        var focused by remember { mutableStateOf(false) }
                        Surface(onClick = { }, modifier = Modifier.height(230.dp).onFocusChanged { focused = it.isFocused },
                            color = Color.Transparent, shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(if (focused) 2.dp else 1.dp, if (focused) Cyan else Color(0x555B7889))) {
                            Box {
                                if (item.cover.isNotBlank()) AsyncImage(model = item.cover, contentDescription = item.name,
                                    modifier = Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
                                Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xEE061521))))
                                    .padding(9.dp)) {
                                    Text(item.name, color = Color.White, fontWeight = FontWeight.Bold, maxLines = 2)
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
private fun CatalogScreen(title: String, items: List<String>, selectedTitle: String, onSelect: (String) -> Unit) {
    val selected = featuredContent(selectedTitle)
    Column(Modifier.fillMaxSize().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        BannerHero(selected)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionTitle(title)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) { items(items) { name -> PosterTile(name, selectedTitle == name) { onSelect(name) } } }
        }
    }
}

@Composable
private fun VodScreen() {
    val context = LocalContext.current
    var streams by remember { mutableStateOf<List<com.rflex.iptv.data.VodStream>>(emptyList()) }
    var artwork by remember { mutableStateOf<Map<Int, com.rflex.iptv.data.TmdbMovie>>(emptyMap()) }
    var selected by remember { mutableStateOf<com.rflex.iptv.data.VodStream?>(null) }
    var account by remember { mutableStateOf<com.rflex.iptv.data.XtreamAccount?>(null) }
    var loading by remember { mutableStateOf(true) }
    var artworkLoading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        try {
            val master = MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
            val prefs = EncryptedSharedPreferences.create(context, "rflex_secure", master,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM)
            val saved = com.rflex.iptv.data.XtreamAccount(
                prefs.getString("server", "") ?: "", prefs.getString("username", "") ?: "",
                prefs.getString("password", "") ?: "", prefs.getString("list_name", "Lista") ?: "Lista")
            account = saved
            if (saved.server.isBlank()) error = "Adiciona primeiro uma lista Xtream."
            else {
                streams = withContext(Dispatchers.IO) { com.rflex.iptv.data.XtreamClient.getVodStreams(saved) }
                if (streams.isEmpty()) error = "A lista não devolveu filmes VOD."
                else selected = streams.first()
            }
        } catch (e: Exception) { error = e.message ?: "Falha ao carregar VOD." }
        loading = false
    }

    LaunchedEffect(streams) {
        if (streams.isNotEmpty()) {
            artworkLoading = true
            val resolved = withContext(Dispatchers.IO) {
                streams.take(100).mapNotNull { stream ->
                    com.rflex.iptv.data.TmdbClient.findMovie(stream.name)?.let { stream.streamId to it }
                }.toMap()
            }
            artwork = resolved
            artworkLoading = false
        }
    }

    val filtered = remember(streams, query) { streams.filter { it.name.contains(query, true) } }
    val current = selected?.let { artwork[it.streamId] }
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(Modifier.weight(1.05f).fillMaxHeight().shadow(18.dp, RoundedCornerShape(20.dp), ambientColor = Color(0x5500D4FF))
            .clip(RoundedCornerShape(20.dp))
            .background(Brush.verticalGradient(listOf(Color(0xB83C7892), Color(0xA9143045), Color(0xD9081B2B))))
            .drawBehind {
                drawRect(Brush.verticalGradient(colors = listOf(Color(0x33FFFFFF), Color.Transparent), startY = 0f, endY = size.height * 0.4f))
                drawLine(Color(0x778DEBFF), Offset(18f, 1f), Offset(size.width - 18f, 1f), 1.2f)
            }
            .border(BorderStroke(1.dp, Brush.verticalGradient(listOf(Color(0xAAFFFFFF), Color(0x5548D8F4)))), RoundedCornerShape(20.dp))
            .padding(14.dp)) {
            SectionTitle("Filmes")
            InputField("Pesquisar", query, { query = it }, "Título do filme")
            when {
                loading -> Text("A carregar filmes da lista…", color = Muted)
                error.isNotBlank() -> Text(error, color = Color(0xFFFFC5A8), fontSize = 15.sp)
                filtered.isEmpty() -> Text("Não foram encontrados filmes.", color = Muted)
                else -> {
                    Text(if (artworkLoading) "A procurar capas no TMDB…" else "${filtered.size} títulos", color = Muted, fontSize = 13.sp)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(vertical = 8.dp)) {
                        items(filtered) { movie ->
                            val meta = artwork[movie.streamId]
                            var focused by remember { mutableStateOf(false) }
                            Surface(onClick = { selected = movie },
                                modifier = Modifier.width(150.dp).height(222.dp).onFocusChanged { focused = it.isFocused },
                                shape = RoundedCornerShape(12.dp), color = Color(0xAA172B3B),
                                border = BorderStroke(if (focused || selected?.streamId == movie.streamId) 3.dp else 1.dp,
                                    if (focused || selected?.streamId == movie.streamId) Cyan else Color(0x775B8294))) {
                                Box {
                                    if (!meta?.posterUrl.isNullOrBlank()) {
                                        AsyncImage(model = meta?.posterUrl, contentDescription = movie.name,
                                            modifier = Modifier.fillMaxSize())
                                    } else if (movie.streamIcon.isNotBlank()) {
                                        AsyncImage(model = movie.streamIcon, contentDescription = movie.name,
                                            modifier = Modifier.fillMaxSize())
                                    } else {
                                        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF31566A), Color(0xFF101E2B), Color(0xFF050D16)))))
                                    }
                                    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xEE061521))))
                                        .padding(horizontal = 8.dp, vertical = 9.dp)) {
                                        Text(movie.name, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 2)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        Column(Modifier.weight(1.35f).fillMaxHeight().shadow(18.dp, RoundedCornerShape(20.dp), ambientColor = Color(0x5500D4FF))
            .clip(RoundedCornerShape(20.dp))
            .background(Brush.verticalGradient(listOf(Color(0xB83C7892), Color(0xA9143045), Color(0xD9081B2B))))
            .border(BorderStroke(1.dp, Brush.verticalGradient(listOf(Color(0xAAFFFFFF), Color(0x5548D8F4)))), RoundedCornerShape(20.dp))
            .padding(14.dp)) {
            val movie = selected
            if (movie == null || account == null) {
                Text("Selecciona um filme para abrir o player.", color = Muted, fontSize = 17.sp)
            } else {
                Box(Modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(14.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFF31566A), Color(0xFF071521))))) {
                    if (!current?.backdropUrl.isNullOrBlank()) {
                        AsyncImage(model = current?.backdropUrl, contentDescription = movie.name,
                            modifier = Modifier.fillMaxSize())
                    } else if (!current?.posterUrl.isNullOrBlank()) {
                        AsyncImage(model = current?.posterUrl, contentDescription = movie.name,
                            modifier = Modifier.fillMaxSize())
                    }
                    Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(Color(0xCC061521), Color(0x22061521)))))
                    Column(Modifier.align(Alignment.BottomStart).padding(14.dp)) {
                        Text(current?.title ?: movie.name, color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold, maxLines = 2)
                        val year = current?.releaseYear.orEmpty()
                        val rating = current?.voteAverage ?: 0.0
                        Text(listOfNotNull(year.takeIf { it.isNotBlank() }, if (rating > 0) "TMDB ★ ${"%.1f".format(rating)}" else null).joinToString("   "),
                            color = Cyan, fontSize = 13.sp)
                    }
                }
                if (!current?.overview.isNullOrBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(current!!.overview, color = Color(0xFFD8E5ED), fontSize = 13.sp, maxLines = 3)
                }
                Spacer(Modifier.height(8.dp))
                VodPlayer(account!!, movie)
            }
        }
    }
}
@Composable
// Full-screen VOD uses the same Media3 instance and track-selection controls as the inline preview.
private fun VodPlayer(
    account: com.rflex.iptv.data.XtreamAccount,
    movie: com.rflex.iptv.data.VodStream,
    fullScreen: Boolean = false,
    onBack: () -> Unit = {}
) {
    if (fullScreen) {
        com.rflex.iptv.ui.player.RflexVodEdgeToEdgePlayer(account, movie, onBack)
        return
    }
    val context = LocalContext.current
    val url = remember(account, movie) { com.rflex.iptv.data.XtreamClient.buildVodUrl(account, movie) }
    val player = remember(url, fullScreen) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(url))
            prepare()
            playWhenReady = fullScreen
        }
    }
    var playing by remember(url) { mutableStateOf(false) }
    var duration by remember(url) { mutableStateOf(0L) }
    var position by remember(url) { mutableStateOf(0L) }
    var activeMenu by remember(url) { mutableStateOf("") }
    var availableTracks by remember(url) { mutableStateOf<Tracks?>(null) }
    var resizeMode by remember(url) { mutableIntStateOf(AspectRatioFrameLayout.RESIZE_MODE_FIT) }

    DisposableEffect(player) {
        val listener = object : androidx.media3.common.Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying }
            override fun onTracksChanged(tracks: Tracks) { availableTracks = tracks }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener); player.release() }
    }

    LaunchedEffect(player) {
        while (true) {
            duration = player.duration.coerceAtLeast(0L)
            position = player.currentPosition.coerceAtLeast(0L)
            playing = player.isPlaying
            delay(400)
        }
    }

    Column(
        modifier = if (fullScreen) Modifier.fillMaxSize().background(Color.Black) else Modifier,
        verticalArrangement = Arrangement.spacedBy(if (fullScreen) 0.dp else 8.dp)
    ) {
        AndroidView(
            modifier = if (fullScreen) {
                Modifier.fillMaxWidth().weight(1f).background(Color.Black)
            } else {
                Modifier.fillMaxWidth().height(270.dp).background(Color.Black, RoundedCornerShape(12.dp))
            },
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    this.resizeMode = if (fullScreen) AspectRatioFrameLayout.RESIZE_MODE_ZOOM else resizeMode
                    keepScreenOn = fullScreen
                    this.player = player
                }
            },
            update = { view ->
                view.player = player
                view.resizeMode = if (fullScreen) AspectRatioFrameLayout.RESIZE_MODE_ZOOM else resizeMode
                view.keepScreenOn = fullScreen
            },
            onRelease = { view ->
                view.player = null
                view.keepScreenOn = false
            }
        )
        Column(
            Modifier.fillMaxWidth()
                .background(if (fullScreen) Color(0xF2050B14) else Color.Transparent)
                .padding(horizontal = if (fullScreen) 22.dp else 0.dp, vertical = if (fullScreen) 10.dp else 0.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                PlayerMenuButton(if (playing) "PAUSA" else "REPRODUZIR") {
                    if (player.isPlaying) player.pause() else player.play()
                }
                PlayerMenuButton("−10s") { player.seekTo((player.currentPosition - 10000L).coerceAtLeast(0L)) }
                PlayerMenuButton("+10s") {
                    player.seekTo((player.currentPosition + 10000L).coerceAtMost(player.duration.coerceAtLeast(0L)))
                }
                PlayerMenuButton("ÁUDIO") { activeMenu = "audio" }
                PlayerMenuButton("LEGENDAS") { activeMenu = "legendas" }
                PlayerMenuButton("IMAGEM") { activeMenu = "imagem" }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("%02d:%02d".format(position / 60000, (position / 1000) % 60), color = Color.White, fontSize = 12.sp)
                Slider(
                    value = if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f,
                    onValueChange = { if (duration > 0) player.seekTo((it * duration).toLong()) },
                    modifier = Modifier.weight(1f)
                )
                Text("%02d:%02d".format(duration / 60000, (duration / 1000) % 60), color = Muted, fontSize = 12.sp)
            }
        }
    }

    if (activeMenu.isNotBlank()) {
        AlertDialog(
            onDismissRequest = { activeMenu = "" },
            containerColor = Color(0xF0102638),
            title = {
                Text(
                    when (activeMenu) {
                        "audio" -> "Áudio"
                        "legendas" -> "Legendas"
                        else -> "Formato de imagem"
                    },
                    color = Color.White
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    when (activeMenu) {
                        "audio", "legendas" -> {
                            val trackType = if (activeMenu == "audio") C.TRACK_TYPE_AUDIO else C.TRACK_TYPE_TEXT
                            if (activeMenu == "legendas") {
                                TextButton(onClick = {
                                    player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                                        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build()
                                    activeMenu = ""
                                }) { Text("Desligadas", color = Cyan) }
                            }
                            val groups = availableTracks?.groups.orEmpty()
                            var found = false
                            groups.forEach { group ->
                                if (group.type == trackType) {
                                    for (trackIndex in 0 until group.length) {
                                        if (group.isTrackSupported(trackIndex)) {
                                            found = true
                                            val format = group.getTrackFormat(trackIndex)
                                            val language = format.language?.takeIf { it.isNotBlank() } ?: "Idioma desconhecido"
                                            val description = format.label?.takeIf { it.isNotBlank() }
                                                ?: if (activeMenu == "audio") "Faixa de áudio" else "Legendas"
                                            TextButton(onClick = {
                                                player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                                                    .setTrackTypeDisabled(trackType, false)
                                                    .clearOverridesOfType(trackType)
                                                    .addOverride(TrackSelectionOverride(group.mediaTrackGroup, listOf(trackIndex)))
                                                    .build()
                                                activeMenu = ""
                                            }) { Text("$language • $description", color = Color.White) }
                                        }
                                    }
                                }
                            }
                            if (!found) Text("O stream não disponibilizou faixas alternativas.", color = Muted)
                        }
                        "imagem" -> listOf(
                            "Ajustar" to AspectRatioFrameLayout.RESIZE_MODE_FIT,
                            "Preencher" to AspectRatioFrameLayout.RESIZE_MODE_FILL,
                            "Zoom" to AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                        ).forEach { (label, mode) ->
                            TextButton(onClick = { resizeMode = mode; activeMenu = "" }) { Text(label, color = Color.White) }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { activeMenu = "" }) { Text("FECHAR", color = Cyan) } }
        )
    }
}

@Composable
private fun PlayerMenuButton(label: String, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Surface(onClick = onClick, modifier = Modifier.onFocusChanged { focused = it.isFocused },
        color = if (focused) Blue else Color(0xCC152B49), shape = RoundedCornerShape(12.dp),
        border = BorderStroke(if (focused) 2.dp else 1.dp, if (focused) Cyan else Color(0x6679C8E5))) {
        Text(label, Modifier.padding(horizontal = 10.dp, vertical = 9.dp), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun TvLivePlayer(
    account: com.rflex.iptv.data.XtreamAccount,
    channel: com.rflex.iptv.data.LiveChannel,
    modifier: Modifier = Modifier.fillMaxSize()
) {
    val context = LocalContext.current
    val url = remember(account, channel.streamId) {
        com.rflex.iptv.data.XtreamClient.buildLiveUrl(account, channel)
    }
    val player = remember(url) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(url))
            prepare()
            playWhenReady = true
        }
    }
    var playbackError by remember(url) { mutableStateOf(false) }
    DisposableEffect(player) {
        val listener = object : androidx.media3.common.Player.Listener {
            override fun onPlayerError(error: androidx.media3.common.PlaybackException) { playbackError = true }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener); player.release() }
    }
    Box(modifier.background(Color.Black)) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { viewContext ->
                PlayerView(viewContext).apply {
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    keepScreenOn = true
                    this.player = player
                }
            },
            update = { view ->
                view.player = player
                view.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
            },
            onRelease = { view ->
                view.player = null
                view.keepScreenOn = false
            }
        )
        if (playbackError) {
            Text(
                "Não foi possível reproduzir este canal.",
                Modifier.align(Alignment.BottomCenter).padding(24.dp)
                    .background(Color(0xCC050B14), RoundedCornerShape(10.dp)).padding(12.dp),
                color = Color(0xFFFFC5A8)
            )
        }
    }
}

@Composable
private fun TvScreen(onOpenChannel: (com.rflex.iptv.data.LiveChannel) -> Unit) {
    val context = LocalContext.current
    var channels by remember { mutableStateOf<List<com.rflex.iptv.data.LiveChannel>>(emptyList()) }
    var account by remember { mutableStateOf<com.rflex.iptv.data.XtreamAccount?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        try {
            val master = MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
            val prefs = EncryptedSharedPreferences.create(context, "rflex_secure", master,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM)
            val saved = com.rflex.iptv.data.XtreamAccount(
                prefs.getString("server", "") ?: "", prefs.getString("username", "") ?: "",
                prefs.getString("password", "") ?: "", prefs.getString("list_name", "Lista") ?: "Lista")
            account = saved
            if (saved.server.isBlank()) error = "Adiciona primeiro uma lista Xtream."
            else channels = withContext(Dispatchers.IO) { com.rflex.iptv.data.XtreamClient.getLiveChannels(saved) }
            if (channels.isEmpty() && error.isBlank()) error = "A lista não devolveu canais de televisão."
        } catch (e: Exception) { error = e.message ?: "Não foi possível carregar os canais." }
        loading = false
    }
    when {
        loading -> Text("A carregar canais Xtream…", color = Muted)
        error.isNotBlank() -> Text(error, color = Color(0xFFFFC5A8), fontSize = 15.sp)
        account != null -> com.rflex.iptv.ui.screens.RflexLiveTvHubScreen(
            account = account!!,
            channels = channels,
            onOpenFullScreenPlayer = { streamId ->
                channels.firstOrNull { it.streamId == streamId }?.let { onOpenChannel(it) }
            }
        )
    }
}

private fun normalizeChannelKey(value: String): String {
    val base = java.text.Normalizer.normalize(value, java.text.Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")
        .lowercase()
        .replace(Regex("\\b(sd|hd|fhd|uhd|4k|hevc|h265|h264|4k hdr)\\b"), " ")
        .replace(Regex("[^a-z0-9]+"), "_")
        .trim('_')
    return base
}

private fun piconAliases(channelName: String): List<String> {
    val key = normalizeChannelKey(channelName)
    val aliases = linkedMapOf<String, List<String>>(
        "sport_tv_1" to listOf("sporttv1", "sport_tv1", "sporttv_1"),
        "sport_tv_2" to listOf("sporttv2", "sport_tv2"),
        "sport_tv_3" to listOf("sporttv3", "sport_tv3"),
        "sport_tv_4" to listOf("sporttv4", "sport_tv4"),
        "sport_tv_5" to listOf("sporttv5", "sport_tv5"),
        "sport_tv_6" to listOf("sporttv6", "sport_tv6"),
        "rtp_1" to listOf("rtp1", "rtp"),
        "rtp_2" to listOf("rtp2"),
        "rtp_3" to listOf("rtp3"),
        "rtp_memoria" to listOf("rtpmemoria"),
        "sic" to listOf("sic_hd"),
        "tvi" to listOf("tvi_hd"),
        "cnn_portugal" to listOf("cnnportugal", "cnn_pt"),
        "cnn" to listOf("cnn_international"),
        "cmtv" to listOf("cm_tv"),
        "canal_11" to listOf("canal11"),
        "eleven_1" to listOf("eleven1", "eleven_sports_1"),
        "eleven_2" to listOf("eleven2", "eleven_sports_2"),
        "eleven_3" to listOf("eleven3", "eleven_sports_3"),
        "eleven_4" to listOf("eleven4", "eleven_sports_4"),
        "eleven_5" to listOf("eleven5", "eleven_sports_5"),
        "eleven_6" to listOf("eleven6", "eleven_sports_6"),
        "tv_cine_action" to listOf("tvcineaction", "tvcine_action"),
        "tv_cine_edition" to listOf("tvcineedition", "tvcine_edition"),
        "tv_cine_emotion" to listOf("tvcineemotion", "tvcine_emotion"),
        "tv_cine_top" to listOf("tvcinetop", "tvcine_top"),
        "discovery_channel" to listOf("discovery"),
        "national_geographic" to listOf("natgeo", "nat_geo"),
        "nat_geo_wild" to listOf("natgeowild", "nat_geo_wild")
    )
    val result = linkedSetOf(key)
    aliases[key]?.let { result.addAll(it) }
    aliases.forEach { (canonical, variants) -> if (key in variants) { result.add(canonical); result.addAll(variants) } }
    return result.toList()
}

@Composable
private fun TvChannelLogo(name: String, providerLogoUrl: String = "", large: Boolean = false) {
    val context = LocalContext.current
    val size = if (large) 92.dp else 54.dp
    val localPicon = remember(name) {
        piconAliases(name).firstNotNullOfOrNull { key ->
            val resourceName = "picon_" + key
            context.resources.getIdentifier(resourceName, "drawable", context.packageName).takeIf { it != 0 }
        }
    }
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        when {
            localPicon != null -> androidx.compose.foundation.Image(
                painter = painterResource(localPicon),
                contentDescription = "Logótipo Rflex $name",
                modifier = Modifier.fillMaxSize(),
                contentScale = androidx.compose.ui.layout.ContentScale.Fit
            )
            providerLogoUrl.isNotBlank() -> AsyncImage(
                model = providerLogoUrl,
                contentDescription = "Logótipo $name",
                modifier = Modifier.fillMaxSize(),
                contentScale = androidx.compose.ui.layout.ContentScale.Fit
            )
            else -> Text(name.split(Regex("\\s+")).take(2).mapNotNull { it.firstOrNull()?.toString() }.joinToString("").uppercase(),
                color = Cyan, fontSize = if (large) 27.sp else 17.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun SearchScreen(onSelectItem: (com.rflex.iptv.ui.screens.RflexSearchEntry) -> Unit) {
    val context = LocalContext.current
    var entries by remember { mutableStateOf<List<com.rflex.iptv.ui.screens.RflexSearchEntry>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        try {
            val master = MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
            val prefs = EncryptedSharedPreferences.create(context, "rflex_secure", master,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM)
            val account = com.rflex.iptv.data.XtreamAccount(
                prefs.getString("server", "") ?: "", prefs.getString("username", "") ?: "",
                prefs.getString("password", "") ?: "", prefs.getString("list_name", "Lista") ?: "Lista")
            if (account.server.isNotBlank()) {
                val data = withContext(Dispatchers.IO) {
                    val movies = runCatching { com.rflex.iptv.data.XtreamClient.getVodStreams(account) }.getOrDefault(emptyList())
                    val series = runCatching { com.rflex.iptv.data.XtreamClient.getSeries(account) }.getOrDefault(emptyList())
                    val channels = runCatching { com.rflex.iptv.data.XtreamClient.getLiveChannels(account) }.getOrDefault(emptyList())
                    movies.map { com.rflex.iptv.ui.screens.RflexSearchEntry(it.name, it.streamIcon, "Filmes", it.streamId) } +
                    series.map { com.rflex.iptv.ui.screens.RflexSearchEntry(it.name, it.cover, "Séries", it.seriesId) } +
                    channels.map { com.rflex.iptv.ui.screens.RflexSearchEntry(it.name, it.streamIcon, "Canais TV", it.streamId) }
                }
                entries = data
            }
        } catch (_: Exception) { }
        loading = false
    }
    if (loading) Text("A carregar catálogo para pesquisa…", color = Muted)
    else com.rflex.iptv.ui.screens.RflexSearchScreen(entries, onSelectItem)
}

@Composable
private fun SettingsScreen(onLogout: () -> Unit) {
    val context = LocalContext.current
    var profile by remember { mutableStateOf("Minha Lista") }
    var server by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        val master = MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
        runCatching {
            val prefs = EncryptedSharedPreferences.create(context, "rflex_secure", master,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM)
            profile = prefs.getString("list_name", "Minha Lista") ?: "Minha Lista"
            server = prefs.getString("server", "") ?: ""
        }
    }
    com.rflex.iptv.ui.screens.RflexSettingsScreen(profile, server, onLogout)
}

@Composable
private fun AddListScreen(onSuccess: () -> Unit = {}) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var listName by remember { mutableStateOf("Minha Lista Rflex") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var server by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var success by remember { mutableStateOf(false) }
    val nameFocus = remember { FocusRequester() }
    val userFocus = remember { FocusRequester() }
    val passwordFocus = remember { FocusRequester() }
    val serverFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { nameFocus.requestFocus() }
    val epgUrl = remember(server, username, password) {
        val base = server.trim().trimEnd('/')
        if (base.isBlank() || username.isBlank() || password.isBlank()) ""
        else "$base/xmltv.php?username=${Uri.encode(username)}&password=${Uri.encode(password)}"
    }
    Column(Modifier.fillMaxSize().verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(0.dp)) {
        Text("Adicionar Lista IPTV", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
        Text("Introduza os dados da sua conta Xtream Codes", color = Muted, fontSize = 16.sp)
        Spacer(Modifier.height(18.dp))
        GlassPanel(Modifier.width(620.dp).padding(1.dp)) {
            Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("XTREAM CODES", color = Cyan, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            InputField("Nome da Lista", listName, { listName = it }, "Minha Lista Rflex", nameFocus, userFocus)
            InputField("Utilizador (Username)", username, { username = it }, "Introduza o utilizador…", userFocus, passwordFocus)
            InputField("Palavra-passe (Password)", password, { password = it }, "Palavra-passe Xtream", passwordFocus, serverFocus)
            InputField("URL do Servidor", server, { server = it }, "http://servidor:porta", serverFocus, null)
            Text("URL EPG XMLTV — gerado automaticamente", color = Muted, fontSize = 14.sp)
            Text(epgUrl.ifBlank { "Preenche servidor, utilizador e palavra-passe para gerar o URL EPG." },
                Modifier.fillMaxWidth().background(Color(0x99203342), RoundedCornerShape(8.dp))
                    .border(1.dp, Color(0x775B8294), RoundedCornerShape(8.dp)).padding(12.dp),
                color = if (epgUrl.isBlank()) Muted else Color.White, fontSize = 13.sp)
            Text("O endereço usa o endpoint XMLTV padrão do Xtream Codes.", color = Muted, fontSize = 12.sp)
            Surface(onClick = {
                if (!busy) {
                    busy = true
                    message = "A validar ligação Xtream…"
                    val account = com.rflex.iptv.data.XtreamAccount(server, username, password, listName)
                    scope.launch {
                        val result = withContext(Dispatchers.IO) { com.rflex.iptv.data.XtreamClient.validate(account) }
                        if (result.success) {
                            try {
                                val masterKey = MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
                                val prefs = EncryptedSharedPreferences.create(context, "rflex_secure",
                                    masterKey, EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM)
                                prefs.edit().putString("server", server.trim().trimEnd('/'))
                                    .putString("username", username).putString("password", password)
                                    .putString("list_name", listName).putBoolean("has_list", true).apply()
                                context.getSharedPreferences("rflex", 0).edit().putBoolean("has_list", true).apply()
                                success = true
                                message = "Ligação validada e lista guardada. Estado: ${result.status}."
                                RflexToastManager.show("Lista Xtream ligada com sucesso", RflexToastType.INFO)
                                onSuccess()
                            } catch (e: Exception) {
                                message = "Ligação validada, mas não foi possível guardar a lista: ${e.message}"
                            }
                        } else { message = result.message; RflexToastManager.show(result.message, RflexToastType.ERROR) }
                        busy = false
                    }
                }
            }, enabled = !busy, color = Blue.copy(alpha = 0.9f), shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, Cyan)) {
                Text(if (busy) "A validar…" else "✓  Entrar e Carregar Conteúdo",
                    Modifier.padding(horizontal = 22.dp, vertical = 12.dp), color = Color.White, fontWeight = FontWeight.Bold)
            }
            if (message.isNotBlank()) Text(message, color = if (success) Cyan else Color(0xFFFFC5A8), fontSize = 14.sp)
            }
        }
    }
}
@Composable
private fun InputField(label: String, value: String, onValueChange: (String) -> Unit, hint: String, focus: FocusRequester = FocusRequester(), next: FocusRequester? = null) {
    var isFocused by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    LaunchedEffect(isFocused) { if (!isFocused) { editing = false; keyboard?.hide() } }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, color = if (isFocused) Color.White else Muted, fontSize = 14.sp,
            fontWeight = if (isFocused) FontWeight.SemiBold else FontWeight.Normal)
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            readOnly = !editing,
            keyboardOptions = KeyboardOptions(imeAction = if (next == null) ImeAction.Done else ImeAction.Next),
            keyboardActions = KeyboardActions(onNext = { next?.requestFocus() }, onDone = { }),
            textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 16.sp),
            modifier = Modifier.fillMaxWidth()
                .focusRequester(focus)
                .focusProperties { if (next != null) this.next = next }
                .onFocusChanged { isFocused = it.isFocused }
                .background(if (isFocused) Color(0xDD24516A) else Color(0x99243F52), RoundedCornerShape(8.dp))
                .border(
                    BorderStroke(
                        if (isFocused) 2.dp else 1.dp,
                        if (isFocused) Brush.verticalGradient(listOf(Color.White, Color(0xFF00D4FF), Color(0xFF1687B8)))
                        else Brush.verticalGradient(listOf(Color(0x99FFFFFF), Color(0x7740CBE8)))
                    ),
                    RoundedCornerShape(8.dp)
                )
                .padding(12.dp)
                .clickable { editing = true; focus.requestFocus(); keyboard?.show() },
            decorationBox = { inner ->
                if (value.isEmpty()) Text(hint, color = Color(0xFF91A6B4), fontSize = 16.sp)
                inner()
            }
        )
    }
}

@Composable
private fun InputMock(label: String, hint: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, color = Muted, fontSize = 14.sp)
        Text(hint, Modifier.fillMaxWidth().background(Panel2, RoundedCornerShape(8.dp)).border(1.dp, Color(0x775B8294), RoundedCornerShape(8.dp)).padding(12.dp), color = Color(0xFFD4E0E7), fontSize = 16.sp)
    }
}
