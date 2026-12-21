package com.rflex.iptv

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.disk.DiskCache
import coil.memory.MemoryCache

private object TvLogoImages {
    @Volatile private var loader: ImageLoader? = null

    fun imageLoader(context: android.content.Context): ImageLoader =
        loader ?: synchronized(this) {
            loader ?: ImageLoader.Builder(context.applicationContext)
                .memoryCache { MemoryCache.Builder(context).maxSizePercent(0.08).build() }
                .diskCache { DiskCache.Builder().directory(context.cacheDir.resolve("tv-channel-logos")).maxSizeBytes(80L * 1024L * 1024L).build() }
                .crossfade(false)
                .build()
                .also { loader = it }
        }

    private val knownPortugal = mapOf(
        "sport tv 1" to "sport-tv-1-pt.png",
        "sport tv 2" to "sport-tv-2-pt.png",
        "sport tv 3" to "sport-tv-3-pt.png",
        "sport tv 4" to "sport-tv-4-pt.png",
        "sport tv 5" to "sport-tv-5-pt.png",
        "sport tv 6" to "sport-tv-6-pt.png",
        "rtp 1" to "rtp-1-hd-pt.png",
        "rtp 2" to "rtp-2-hd-pt.png",
        "sic" to "sic-hd-pt.png",
        "tvi" to "tvi-hd-pt.png",
        "cnn portugal" to "cnn-portugal-pt.png",
        "eleven 1" to "eleven-sports-1-pt.png",
        "eleven sports 1" to "eleven-sports-1-pt.png",
        "eleven 2" to "eleven-sports-2-pt.png",
        "eleven sports 2" to "eleven-sports-2-pt.png",
        "eleven 3" to "eleven-sports-3-pt.png",
        "eleven sports 3" to "eleven-sports-3-pt.png",
        "a bola tv" to "a-bola-tv-pt.png",
        "canal 11" to "canal11-pt.png"
    )

    fun url(channelName: String): String? {
        val normalized = channelName.lowercase()
            .replace(Regex("\\b(hd|fhd|uhd|4k|sd|hevc)\\b"), " ")
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()
            .replace(Regex("\\s+"), " ")
        val file = knownPortugal[normalized] ?: return null
        return "https://raw.githubusercontent.com/tv-logo/tv-logos/main/countries/portugal/$file"
    }
}

@Composable
internal fun TvChannelLogo(channelName: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val loader = remember(context) { TvLogoImages.imageLoader(context) }
    val imageUrl = remember(channelName) { TvLogoImages.url(channelName) }
    Box(
        modifier = modifier.size(width = 72.dp, height = 42.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(Color(0x55203342)),
        contentAlignment = Alignment.Center
    ) {
        if (imageUrl != null) {
            AsyncImage(
                model = imageUrl,
                imageLoader = loader,
                contentDescription = "Logótipo de $channelName",
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(width = 66.dp, height = 38.dp)
            )
        } else {
            Text(channelName.take(3).uppercase(), color = Color(0xFFB8CAD5), fontSize = 12.sp)
        }
    }
}
