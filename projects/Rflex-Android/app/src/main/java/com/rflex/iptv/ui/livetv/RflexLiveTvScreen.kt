package com.rflex.iptv.ui.livetv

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
import androidx.compose.material.icons.rounded.*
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
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.rflex.iptv.ui.home.RflexMainTab
import com.rflex.iptv.ui.theme.RflexBrandLogo
import com.rflex.iptv.ui.theme.RflexDeepNavy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(UnstableApi::class)
@Composable
fun RflexLiveTvScreen(
    account: XtreamAccount,
    onOpenFullscreenChannel: (List<LiveChannel>, LiveChannel) -> Unit,
    onSelectTab: (RflexMainTab) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var allChannels by remember { mutableStateOf<List<LiveChannel>>(emptyList()) }
    var selectedCategory by remember { mutableStateOf("Todos") }
    var isDrawerOpen by remember { mutableStateOf(false) }
    var focusedChannel by remember { mutableStateOf<LiveChannel?>(null) }
    var epgList by remember { mutableStateOf<List<EpgProgramme>>(emptyList()) }

    val firstChannelFocus = remember { FocusRequester() }
    val drawerFocus = remember { FocusRequester() }

    val previewPlayer = remember {
        ExoPlayer.Builder(context).build().apply { playWhenReady = true }
    }

    LaunchedEffect(account) {
        val loaded = withContext(Dispatchers.IO) {
            runCatching { XtreamClient.getLiveChannels(account) }.getOrDefault(emptyList())
        }
        allChannels = loaded
        if (focusedChannel == null && loaded.isNotEmpty()) {
            focusedChannel = loaded.first()
        }
    }

    val categories = remember(allChannels) {
        listOf("Todos") + allChannels.map { it.categoryId }.filter { it.isNotBlank() }.distinct()
    }

    val filteredChannels = remember(allChannels, selectedCategory) {
        if (selectedCategory == "Todos") allChannels
        else allChannels.filter { it.categoryId == selectedCategory }
    }

    LaunchedEffect(filteredChannels) {
        if (filteredChannels.isNotEmpty() && !isDrawerOpen) {
            if (focusedChannel == null || filteredChannels.none { it.streamId == focusedChannel?.streamId }) {
                focusedChannel = filteredChannels.first()
            }
            runCatching { firstChannelFocus.requestFocus() }
        }
    }

    LaunchedEffect(isDrawerOpen) {
        if (isDrawerOpen) {
            runCatching { drawerFocus.requestFocus() }
        } else {
            runCatching { firstChannelFocus.requestFocus() }
        }
    }

    LaunchedEffect(focusedChannel?.streamId) {
        val ch = focusedChannel ?: return@LaunchedEffect
        val url = XtreamClient.buildLiveUrl(account, ch)
        previewPlayer.setMediaItem(MediaItem.fromUri(url))
        previewPlayer.prepare()
        previewPlayer.play()

        epgList = withContext(Dispatchers.IO) {
            runCatching { XtreamClient.getShortEpg(account, ch.streamId) }.getOrDefault(emptyList())
        }
    }

    DisposableEffect(lifecycleOwner, previewPlayer) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> previewPlayer.pause()
                Lifecycle.Event.ON_RESUME -> previewPlayer.play()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            previewPlayer.release()
        }
    }

    BackHandler(enabled = isDrawerOpen) {
        isDrawerOpen = false
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(RflexDeepNavy)
            .padding(horizontal = 48.dp, vertical = 22.dp)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            LiveTvTopHeader(
                onSelectTab = onSelectTab,
                onOpenSearch = onOpenSearch,
                onOpenSettings = onOpenSettings
            )

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    Text(
                        text = "CANAIS • ${selectedCategory.uppercase()} • ${filteredChannels.size} CANAIS",
                        color = Color(0xFF94A3B8),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(bottom = 10.dp)
                    )

                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        itemsIndexed(filteredChannels, key = { _, ch -> ch.streamId }) { index, channel ->
                            val isFirst = index == 0
                            LiveChannelItemCard(
                                index = index + 1,
                                channel = channel,
                                isSelected = focusedChannel?.streamId == channel.streamId,
                                focusModifier = if (isFirst) Modifier.focusRequester(firstChannelFocus) else Modifier,
                                onFocused = { focusedChannel = channel },
                                onClick = {
                                    previewPlayer.pause()
                                    onOpenFullscreenChannel(filteredChannels, channel)
                                },
                                onOpenDrawer = { isDrawerOpen = true }
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier.weight(1.1f).fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    LivePreviewWindow(player = previewPlayer, channel = focusedChannel)
                    LiveEpgCard(channel = focusedChannel, epgList = epgList)
                }
            }
        }

        AnimatedVisibility(
            visible = isDrawerOpen,
            enter = slideInHorizontally { -it } + fadeIn(),
            exit = slideOutHorizontally { -it } + fadeOut(),
            modifier = Modifier.align(Alignment.CenterStart)
        ) {
            LiveCategoryDrawer(
                categories = categories,
                selectedCategory = selectedCategory,
                drawerFocus = drawerFocus,
                onSelectCategory = { cat ->
                    selectedCategory = cat
                    isDrawerOpen = false
                },
                onClose = { isDrawerOpen = false }
            )
        }
    }
}
@Composable
private fun LiveTvTopHeader(
    onSelectTab: (RflexMainTab) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit
) {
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
            RflexMainTab.entries.forEach { tab ->
                var focused by remember { mutableStateOf(false) }
                val isSelected = tab == RflexMainTab.TV

                Surface(
                    onClick = { if (!isSelected) onSelectTab(tab) },
                    color = when {
                        focused -> Color(0xFF00B4FF)
                        isSelected -> Color(0xFF0077FF)
                        else -> Color.Transparent
                    },
                    shape = CircleShape,
                    modifier = Modifier
                        .height(38.dp)
                        .onFocusChanged { focused = it.isFocused }
                        .focusable()
                        .border(
                            width = if (focused) 1.5.dp else 0.dp,
                            color = if (focused) Color(0xFF80E5FF) else Color.Transparent,
                            shape = CircleShape
                        )
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 18.dp)
                    ) {
                        Text(
                            text = tab.label,
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = if (isSelected || focused) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            LiveCircleNavButton(Icons.Rounded.Search, onOpenSearch)
            LiveCircleNavButton(Icons.Rounded.Person, onOpenSettings)
        }
    }
}

@Composable
private fun LiveCircleNavButton(icon: ImageVector, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        onClick = onClick,
        color = if (focused) Color(0xFF00A8FF) else Color(0x800E1B2E),
        shape = CircleShape,
        modifier = Modifier
            .size(44.dp)
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .border(1.5.dp, if (focused) Color(0xFF80E5FF) else Color(0x4D38BDF8), CircleShape)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
        }
    }
}
@Composable
private fun LiveChannelItemCard(
    index: Int,
    channel: LiveChannel,
    isSelected: Boolean,
    focusModifier: Modifier,
    onFocused: () -> Unit,
    onClick: () -> Unit,
    onOpenDrawer: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }

    Surface(
        onClick = onClick,
        color = if (focused || isSelected) Color(0xCC0E1B2E) else Color(0x660E1B2E),
        shape = RoundedCornerShape(14.dp),
        modifier = focusModifier
            .fillMaxWidth()
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocused()
            }
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionLeft) {
                    onOpenDrawer()
                    true
                } else false
            }
            .focusable()
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) Color(0xFF00E5FF) else Color(0x26FFFFFF),
                shape = RoundedCornerShape(14.dp)
            )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = String.format(Locale.getDefault(), "%02d", index),
                color = if (focused) Color(0xFF00E5FF) else Color(0xFF94A3B8),
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.width(30.dp)
            )

            AsyncImage(
                model = channel.streamIcon,
                contentDescription = channel.name,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0x66050B14))
                    .padding(4.dp)
            )

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = channel.name,
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (focused || isSelected) "● AO VIVO • Prima OK para ecrã inteiro" else "Transmissão em direto",
                    color = if (focused) Color(0xFF80E5FF) else Color(0xFF94A3B8),
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
@Composable
private fun LiveCategoryDrawer(
    categories: List<String>,
    selectedCategory: String,
    drawerFocus: FocusRequester,
    onSelectCategory: (String) -> Unit,
    onClose: () -> Unit
) {
    val selectedIdx = remember(categories, selectedCategory) {
        categories.indexOf(selectedCategory).coerceAtLeast(0)
    }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = selectedIdx)

    Box(
        modifier = Modifier
            .width(300.dp)
            .fillMaxHeight()
            .background(
                Brush.horizontalGradient(
                    0.0f to Color(0xF5050B14),
                    0.85f to Color(0xE6081626),
                    1.0f to Color.Transparent
                )
            )
            .padding(start = 16.dp, end = 32.dp, top = 76.dp, bottom = 20.dp)
    ) {
        Column {
            Text(
                text = "▎ CATEGORIAS",
                color = Color(0xFF00E5FF),
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 12.dp)
            )

            LazyColumn(
                state = listState,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(categories) { index, category ->
                    var focused by remember { mutableStateOf(false) }
                    val isCurrent = category == selectedCategory
                    val mod = if (index == selectedIdx) {
                        Modifier.focusRequester(drawerFocus)
                    } else {
                        Modifier
                    }

                    Surface(
                        onClick = { onSelectCategory(category) },
                        color = when {
                            focused -> Color(0xFF0077FF)
                            isCurrent -> Color(0x660E1B2E)
                            else -> Color(0x330E1B2E)
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = mod
                            .fillMaxWidth()
                            .onFocusChanged { focused = it.isFocused }
                            .onPreviewKeyEvent { event ->
                                if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionRight) {
                                    onClose()
                                    true
                                } else false
                            }
                            .focusable()
                            .border(
                                width = if (focused || isCurrent) 1.5.dp else 1.dp,
                                color = if (focused) Color(0xFF00E5FF) else Color(0x26FFFFFF),
                                shape = RoundedCornerShape(12.dp)
                            )
                    ) {
                        Text(
                            text = category,
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = if (focused || isCurrent) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                        )
                    }
                }
            }
        }
    }
}
@OptIn(UnstableApi::class)
@Composable
private fun LivePreviewWindow(player: ExoPlayer, channel: LiveChannel?) {
    Box(Modifier.fillMaxWidth().height(240.dp).clip(RoundedCornerShape(18.dp)).background(Color.Black)
        .border(1.dp, Color(0x4D38BDF8), RoundedCornerShape(18.dp))) {
        AndroidView(factory = { ctx -> PlayerView(ctx).apply {
            useController = false; resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT; this.player = player
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        } }, modifier = Modifier.fillMaxSize())
        if (channel != null) Surface(color = Color(0xB3050B14), shape = CircleShape, modifier = Modifier.padding(12.dp).align(Alignment.TopStart)) {
            Text("● AO VIVO • ${channel.name}", color = Color(0xFF00E5FF), fontSize = 11.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
        }
    }
}
@Composable
private fun LiveEpgCard(channel: LiveChannel?, epgList: List<EpgProgramme>) {
    val now = epgList.firstOrNull(); val next = epgList.getOrNull(1)
    val progress = remember(now) {
        val start = now?.startTimestamp ?: return@remember 0f; val end = now.endTimestamp
        if (end <= start) return@remember 0f
        ((System.currentTimeMillis() / 1000L - start).toFloat() / (end - start).toFloat()).coerceIn(0f, 1f)
    }
    val timeSpan = remember(now) {
        val start = now?.startTimestamp ?: return@remember ""; val end = now.endTimestamp
        if (end <= start) return@remember ""
        val fmt = SimpleDateFormat("HH:mm", Locale.getDefault())
        "${fmt.format(Date(start * 1000L))} - ${fmt.format(Date(end * 1000L))}"
    }
    Column(Modifier.fillMaxSize().clip(RoundedCornerShape(18.dp)).background(Color(0x800E1B2E))
        .border(1.dp, Color(0x4D38BDF8), RoundedCornerShape(18.dp)).padding(20.dp),
        verticalArrangement = Arrangement.SpaceBetween) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!channel?.streamIcon.isNullOrBlank()) {
                    AsyncImage(channel?.streamIcon, channel?.name, contentScale = ContentScale.Fit,
                        modifier = Modifier.size(44.dp).clip(RoundedCornerShape(8.dp)))
                    Spacer(Modifier.width(12.dp))
                }
                Column {
                    Text(channel?.name ?: "Selecione um canal", color = Color(0xFF80E5FF), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Text(now?.title ?: "Informação de programação indisponível", color = Color.White, fontSize = 18.sp,
                        fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            if (timeSpan.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(timeSpan, color = Color(0xFF94A3B8), fontSize = 12.sp); Spacer(Modifier.width(12.dp))
                    Box(Modifier.weight(1f).height(5.dp).clip(CircleShape).background(Color(0x33FFFFFF))) {
                        Box(Modifier.fillMaxWidth(progress).fillMaxHeight().background(Color(0xFF00E5FF)))
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(now?.description?.takeIf { it.isNotBlank() } ?: "Sem descrição disponível para este programa.",
                color = Color(0xFFCBD5E1), fontSize = 13.sp, lineHeight = 18.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        if (next != null) {
            Column { HorizontalDivider(color = Color(0x26FFFFFF)); Spacer(Modifier.height(8.dp))
                Text("SEGUINTE • ${next.title}", color = Color(0xFF94A3B8), fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }
}
