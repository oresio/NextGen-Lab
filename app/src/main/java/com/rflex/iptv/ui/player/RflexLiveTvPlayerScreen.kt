package com.rflex.iptv.ui.player

import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.rflex.iptv.data.EpgProgramme
import com.rflex.iptv.data.LiveChannel
import com.rflex.iptv.data.XtreamAccount
import com.rflex.iptv.data.XtreamClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(UnstableApi::class)
@Composable
fun RflexLiveTvPlayerScreen(
    account: XtreamAccount,
    channels: List<LiveChannel>,
    initialChannel: LiveChannel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var activeChannel by remember(initialChannel) { mutableStateOf(initialChannel) }
    var currentEpg by remember { mutableStateOf<EpgProgramme?>(null) }
    var showBottomBar by remember { mutableStateOf(false) }
    var showChannelDrawer by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(true) }

    val pauseFocusRequester = remember { FocusRequester() }
    val drawerFocusRequester = remember { FocusRequester() }

    val player = remember {
        ExoPlayer.Builder(context).build().apply { playWhenReady = true }
    }

    LaunchedEffect(activeChannel.streamId) {
        val url = XtreamClient.buildLiveUrl(account, activeChannel)
        player.setMediaItem(MediaItem.fromUri(url))
        player.prepare()
        player.play()
        isPlaying = true

        currentEpg = withContext(Dispatchers.IO) {
            runCatching { XtreamClient.getShortEpg(account, activeChannel.streamId).firstOrNull() }.getOrNull()
        }
    }

    LaunchedEffect(showBottomBar) {
        if (showBottomBar) {
            runCatching { pauseFocusRequester.requestFocus() }
            delay(5000L)
            showBottomBar = false
        }
    }

    LaunchedEffect(showChannelDrawer) {
        if (showChannelDrawer) {
            showBottomBar = false
            runCatching { drawerFocusRequester.requestFocus() }
        }
    }

    DisposableEffect(lifecycleOwner, player) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> player.pause()
                Lifecycle.Event.ON_RESUME -> if (isPlaying) player.play()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            player.release()
        }
    }

    BackHandler {
        when {
            showChannelDrawer -> showChannelDrawer = false
            showBottomBar -> showBottomBar = false
            else -> onBack()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.DirectionCenter, Key.Enter -> {
                        if (!showChannelDrawer && !showBottomBar) {
                            showBottomBar = true
                            true
                        } else false
                    }
                    Key.DirectionDown -> {
                        if (!showChannelDrawer) {
                            showBottomBar = !showBottomBar
                            true
                        } else false
                    }
                    Key.DirectionLeft -> {
                        if (!showChannelDrawer) {
                            showBottomBar = false
                            showChannelDrawer = true
                            true
                        } else false
                    }
                    Key.DirectionRight -> {
                        if (showChannelDrawer) {
                            showChannelDrawer = false
                            true
                        } else false
                    }
                    else -> false
                }
            }
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    keepScreenOn = true
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    this.player = player
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        AnimatedVisibility(
            visible = showBottomBar && !showChannelDrawer,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()
        ) {
            LiveTvMinimalBottomBar(
                channel = activeChannel,
                epg = currentEpg,
                isPlaying = isPlaying,
                pauseFocusRequester = pauseFocusRequester,
                onTogglePlayPause = {
                    if (player.isPlaying) {
                        player.pause()
                        isPlaying = false
                    } else {
                        player.play()
                        isPlaying = true
                    }
                }
            )
        }

        AnimatedVisibility(
            visible = showChannelDrawer,
            enter = slideInHorizontally { -it } + fadeIn(),
            exit = slideOutHorizontally { -it } + fadeOut(),
            modifier = Modifier.align(Alignment.CenterStart)
        ) {
            LiveTvGradientChannelDrawer(
                account = account,
                channels = channels,
                activeChannelId = activeChannel.streamId,
                drawerFocusRequester = drawerFocusRequester,
                onSelectChannel = { selected ->
                    activeChannel = selected
                    showChannelDrawer = false
                }
            )
        }
    }
}
@Composable
private fun LiveTvMinimalBottomBar(
    channel: LiveChannel,
    epg: EpgProgramme?,
    isPlaying: Boolean,
    pauseFocusRequester: FocusRequester,
    onTogglePlayPause: () -> Unit
) {
    var btnFocused by remember { mutableStateOf(false) }

    val progress = remember(epg) {
        val start = epg?.startTimestamp ?: return@remember 0f
        val end = epg.endTimestamp
        if (end <= start) return@remember 0f
        val now = System.currentTimeMillis() / 1000L
        ((now - start).toFloat() / (end - start).toFloat()).coerceIn(0f, 1f)
    }

    val timeWindow = remember(epg) {
        val start = epg?.startTimestamp ?: return@remember ""
        val end = epg.endTimestamp
        if (end <= start) return@remember ""
        val fmt = SimpleDateFormat("HH:mm", Locale.getDefault())
        "${fmt.format(Date(start * 1000L))} - ${fmt.format(Date(end * 1000L))}"
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    0.0f to Color.Transparent,
                    0.35f to Color(0xB3050B14),
                    1.0f to Color(0xF2050B14)
                )
            )
            .padding(horizontal = 42.dp, vertical = 24.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AsyncImage(
                model = channel.streamIcon,
                contentDescription = channel.name,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0x660E1B2E))
                    .padding(8.dp)
            )

            Spacer(Modifier.width(20.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = channel.name,
                        color = Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.width(10.dp))
                    Surface(color = Color(0x3300E5FF), shape = RoundedCornerShape(6.dp)) {
                        Text(
                            text = "● AO VIVO",
                            color = Color(0xFF00E5FF),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }

                Spacer(Modifier.height(4.dp))

                Text(
                    text = epg?.title ?: "Emissão em direto",
                    color = Color(0xFFE2E8F0),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (timeWindow.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .width(260.dp)
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(Color(0x33FFFFFF))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(progress)
                                    .fillMaxHeight()
                                    .background(Color(0xFF00E5FF))
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Text(text = timeWindow, color = Color(0xFF94A3B8), fontSize = 12.sp)
                    }
                }

                Spacer(Modifier.height(12.dp))

                Surface(
                    onClick = onTogglePlayPause,
                    shape = CircleShape,
                    color = if (btnFocused) Color(0xFF00B4FF) else Color(0xFF0077FF),
                    modifier = Modifier
                        .size(42.dp)
                        .focusRequester(pauseFocusRequester)
                        .onFocusChanged { btnFocused = it.isFocused }
                        .focusable()
                        .border(
                            width = if (btnFocused) 2.dp else 0.dp,
                            color = if (btnFocused) Color(0xFF80E5FF) else Color.Transparent,
                            shape = CircleShape
                        )
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }
    }
}
@Composable
private fun LiveTvGradientChannelDrawer(
    account: XtreamAccount,
    channels: List<LiveChannel>,
    activeChannelId: Int,
    drawerFocusRequester: FocusRequester,
    onSelectChannel: (LiveChannel) -> Unit
) {
    val epgCache = remember { mutableStateMapOf<Int, String>() }
    val activeIndex = remember(channels, activeChannelId) {
        channels.indexOfFirst { it.streamId == activeChannelId }.coerceAtLeast(0)
    }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = activeIndex)

    Box(
        modifier = Modifier
            .width(440.dp)
            .fillMaxHeight()
            .background(
                Brush.horizontalGradient(
                    0.0f to Color(0xD9050B14),
                    0.65f to Color(0x80050B14),
                    1.0f to Color.Transparent
                )
            )
            .padding(start = 32.dp, end = 56.dp, top = 28.dp, bottom = 28.dp)
    ) {
        Column {
            Text(
                text = "▎ CANAIS AO VIVO",
                color = Color(0xFF00E5FF),
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 14.dp)
            )

            LazyColumn(
                state = listState,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(channels, key = { _, ch -> ch.streamId }) { index, channel ->
                    var focused by remember { mutableStateOf(false) }
                    val isCurrent = channel.streamId == activeChannelId

                    LaunchedEffect(channel.streamId) {
                        if (!epgCache.containsKey(channel.streamId)) {
                            val title = withContext(Dispatchers.IO) {
                                runCatching {
                                    XtreamClient.getShortEpg(account, channel.streamId).firstOrNull()?.title
                                }.getOrNull()
                            }
                            epgCache[channel.streamId] = title ?: "Emissão em direto"
                        }
                    }

                    val itemModifier = if (index == activeIndex) {
                        Modifier.focusRequester(drawerFocusRequester)
                    } else {
                        Modifier
                    }

                    Surface(
                        onClick = { onSelectChannel(channel) },
                        color = when {
                            focused -> Color(0x590077FF)
                            isCurrent -> Color(0x330E1B2E)
                            else -> Color.Transparent
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = itemModifier
                            .fillMaxWidth()
                            .onFocusChanged { focused = it.isFocused }
                            .focusable()
                            .border(
                                width = if (focused) 1.5.dp else 0.dp,
                                color = if (focused) Color(0xFF00E5FF) else Color.Transparent,
                                shape = RoundedCornerShape(12.dp)
                            )
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AsyncImage(
                                model = channel.streamIcon,
                                contentDescription = channel.name,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0x4D0E1B2E))
                                    .padding(4.dp)
                            )

                            Spacer(Modifier.width(12.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${String.format(Locale.getDefault(), "%02d", index + 1)} • ${channel.name}",
                                    color = Color.White,
                                    fontSize = 15.sp,
                                    fontWeight = if (focused || isCurrent) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = epgCache[channel.streamId] ?: "A carregar EPG...",
                                    color = if (focused) Color(0xFF80E5FF) else Color(0xFFCBD5E1),
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
