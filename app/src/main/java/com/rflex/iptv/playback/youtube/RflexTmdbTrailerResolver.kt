package com.rflex.iptv.playback.youtube

import com.rflex.iptv.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/** Resolves the official TMDB YouTube trailer and extracts Fire OS-friendly H.264/AAC streams. */
class RflexTmdbTrailerResolver(
    private val extractor: RflexYoutubeExtractor = RflexYoutubeExtractor(),
    private val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS).readTimeout(12, TimeUnit.SECONDS)
        .callTimeout(18, TimeUnit.SECONDS).build()
) {
    suspend fun resolve(tmdbId: Int, isSeries: Boolean): TrailerStreams? = withContext(Dispatchers.IO) {
        if (tmdbId <= 0 || BuildConfig.TMDB_API_KEY.isBlank()) return@withContext null
        val mediaType = if (isSeries) "tv" else "movie"
        val languages = listOf("pt-PT", "en-US")
        var youtubeKey: String? = null
        for (language in languages) {
            val url = "https://api.themoviedb.org/3/$mediaType/$tmdbId/videos?api_key=${BuildConfig.TMDB_API_KEY}&language=$language"
            val json = runCatching {
                val request = Request.Builder().url(url).header("Accept", "application/json").build()
                http.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) null else response.body?.string()?.let(::JSONObject)
                }
            }.getOrNull() ?: continue
            val results = json.optJSONArray("results") ?: continue
            val candidates = (0 until results.length()).mapNotNull { results.optJSONObject(it) }
                .filter { it.optString("site").equals("YouTube", true) &&
                    it.optString("type").let { type -> type.equals("Trailer", true) || type.equals("Teaser", true) } &&
                    it.optString("key").isNotBlank() }
            youtubeKey = candidates.firstOrNull { it.optBoolean("official", false) }?.optString("key")
                ?: candidates.firstOrNull()?.optString("key")
            if (!youtubeKey.isNullOrBlank()) break
        }
        val key = youtubeKey ?: return@withContext null
        runCatching { extractor.extract(key, maxHeight = 720) }.getOrNull()
    }
}
