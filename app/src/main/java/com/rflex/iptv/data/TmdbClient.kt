package com.rflex.iptv.data

import com.rflex.iptv.BuildConfig
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class TmdbMovie(
    val id: Int,
    val title: String,
    val overview: String,
    val releaseYear: String,
    val voteAverage: Double,
    val posterUrl: String,
    val backdropUrl: String
)

object TmdbClient {
    private const val IMAGE = "https://image.tmdb.org/t/p/"
    private val http = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .callTimeout(15, TimeUnit.SECONDS)
        .build()
    private val cache = LinkedHashMap<String, TmdbMovie?>()

    fun findMovie(title: String): TmdbMovie? {
        val key = title.trim().lowercase()
        synchronized(cache) { if (cache.containsKey(key)) return cache[key] }
        val apiKey = BuildConfig.TMDB_API_KEY
        if (apiKey.isBlank() || key.isBlank()) return null
        val result = sequenceOf("pt-PT", "pt-BR", "en-US").mapNotNull { language ->
            val query = URLEncoder.encode(title, "UTF-8")
            val url = "https://api.themoviedb.org/3/search/movie?api_key=$apiKey&language=$language&include_adult=false&query=$query"
            val request = Request.Builder().url(url).header("Accept", "application/json").build()
            try {
                http.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@use null
                    val array = JSONObject(response.body?.string().orEmpty()).optJSONArray("results") ?: return@use null
                    if (array.length() == 0) return@use null
                    val item = array.optJSONObject(0) ?: return@use null
                    val date = item.optString("release_date", "")
                    TmdbMovie(
                        id = item.optInt("id"),
                        title = item.optString("title", title),
                        overview = item.optString("overview", ""),
                        releaseYear = date.take(4),
                        voteAverage = item.optDouble("vote_average", 0.0),
                        posterUrl = item.optString("poster_path", "").takeIf { it.isNotBlank() }?.let { IMAGE + "w500" + it }.orEmpty(),
                        backdropUrl = item.optString("backdrop_path", "").takeIf { it.isNotBlank() }?.let { IMAGE + "w1280" + it }.orEmpty()
                    )
                }
            } catch (_: Exception) { null }
        }.firstOrNull { it != null }
        synchronized(cache) {
            if (cache.size > 300) cache.clear()
            cache[key] = result
        }
        return result
    }
}
