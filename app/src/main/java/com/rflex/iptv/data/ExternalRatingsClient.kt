package com.rflex.iptv.data

import android.content.Context
import com.rflex.iptv.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class ExternalRatings(
    val imdb: String? = null,
    val rottenTomatoes: String? = null,
    val metacritic: String? = null
)

object ExternalRatingsClient {
    private const val CACHE_NAME = "rflex_external_ratings"
    private const val CACHE_TTL_MS = 7L * 24L * 60L * 60L * 1000L
    private val http = OkHttpClient.Builder()
        .callTimeout(12, TimeUnit.SECONDS)
        .build()

    /**
     * Resolves the IMDb ID through TMDB and then asks OMDb for the external ratings.
     * mediaType must be "movie" or "tv". Results (including empty results) are cached
     * locally for seven days to conserve the free OMDb daily quota.
     */
    suspend fun get(context: Context, mediaType: String, tmdbId: Int): ExternalRatings? =
        withContext(Dispatchers.IO) {
            if (tmdbId <= 0 || BuildConfig.TMDB_API_KEY.isBlank() || BuildConfig.OMDB_API_KEY.isBlank()) {
                return@withContext null
            }
            val safeType = if (mediaType.equals("tv", ignoreCase = true)) "tv" else "movie"
            val cache = context.applicationContext.getSharedPreferences(CACHE_NAME, Context.MODE_PRIVATE)
            val cacheKey = "${safeType}_${tmdbId}"
            val cachedAt = cache.getLong("${cacheKey}_at", 0L)
            if (System.currentTimeMillis() - cachedAt in 1..CACHE_TTL_MS) {
                val cached = cache.getString(cacheKey, null)
                if (cached != null) return@withContext parseRatings(JSONObject(cached))
            }

            try {
                val detailsUrl = if (safeType == "tv") {
                    "https://api.themoviedb.org/3/tv/$tmdbId/external_ids?api_key=${BuildConfig.TMDB_API_KEY}"
                } else {
                    "https://api.themoviedb.org/3/movie/$tmdbId?api_key=${BuildConfig.TMDB_API_KEY}"
                }
                val details = getJson(detailsUrl) ?: return@withContext null
                val imdbId = details.optString("imdb_id").takeIf { it.startsWith("tt") }
                    ?: return@withContext null

                val omdbUrl = "https://www.omdbapi.com/?i=$imdbId&apikey=${BuildConfig.OMDB_API_KEY}"
                val omdb = getJson(omdbUrl) ?: return@withContext null
                if (!omdb.optString("Response").equals("True", ignoreCase = true)) {
                    return@withContext null
                }
                cache.edit()
                    .putString(cacheKey, omdb.toString())
                    .putLong("${cacheKey}_at", System.currentTimeMillis())
                    .apply()
                parseRatings(omdb)
            } catch (_: Exception) {
                null
            }
        }

    private fun getJson(url: String): JSONObject? {
        val request = Request.Builder().url(url).get().build()
        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val body = response.body?.string() ?: return null
            return JSONObject(body)
        }
    }

    private fun parseRatings(json: JSONObject): ExternalRatings {
        val ratings = json.optJSONArray("Ratings")
        var rotten: String? = null
        var metacritic: String? = null
        if (ratings != null) {
            for (index in 0 until ratings.length()) {
                val item = ratings.optJSONObject(index) ?: continue
                when (item.optString("Source")) {
                    "Rotten Tomatoes" -> rotten = item.optString("Value").takeIf { it.isNotBlank() && it != "N/A" }
                    "Metacritic" -> metacritic = item.optString("Value").takeIf { it.isNotBlank() && it != "N/A" }
                }
            }
        }
        return ExternalRatings(
            imdb = json.optString("imdbRating").takeIf { it.isNotBlank() && it != "N/A" },
            rottenTomatoes = rotten,
            metacritic = metacritic
        )
    }
}
