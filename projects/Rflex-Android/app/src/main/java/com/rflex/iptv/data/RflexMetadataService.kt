package com.rflex.iptv.data

import com.rflex.iptv.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class EnrichedMediaMetadata(
    val tmdbId: Int,
    val title: String,
    val overview: String,
    val year: String,
    val posterUrl: String?,
    val backdropUrl: String?,
    val clearLogoUrl: String?,
    val tmdbScore: String,
    val imdbScore: String?,
    val rottenTomatoes: String?
)

class RflexMetadataService(
    private val tmdbApiKey: String = BuildConfig.TMDB_API_KEY,
    private val omdbApiKey: String = BuildConfig.OMDB_API_KEY
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .callTimeout(18, TimeUnit.SECONDS)
        .build()
    private val cache = ConcurrentHashMap<String, EnrichedMediaMetadata>()

    suspend fun fetchMetadata(rawTitle: String, isSeries: Boolean = false): EnrichedMediaMetadata? =
        withContext(Dispatchers.IO) {
            val cleanTitle = cleanIptvTitle(rawTitle)
            if (cleanTitle.isBlank() || tmdbApiKey.isBlank()) return@withContext null
            val mediaType = if (isSeries) "tv" else "movie"
            val cacheKey = "$mediaType:${cleanTitle.lowercase(Locale.ROOT)}"
            cache[cacheKey]?.let { return@withContext it }
            try {
                val query = URLEncoder.encode(cleanTitle, "UTF-8")
                val searchUrl = "https://api.themoviedb.org/3/search/$mediaType?api_key=$tmdbApiKey&language=pt-PT&include_adult=false&query=$query"
                val search = JSONObject(get(searchUrl) ?: return@withContext null)
                val results = search.optJSONArray("results") ?: return@withContext null
                if (results.length() == 0) return@withContext null
                val hit = results.optJSONObject(0) ?: return@withContext null
                val id = hit.optInt("id", 0)
                if (id <= 0) return@withContext null
                val titleField = if (isSeries) "name" else "title"
                val dateField = if (isSeries) "first_air_date" else "release_date"
                val detailsUrl = "https://api.themoviedb.org/3/$mediaType/$id?api_key=$tmdbApiKey&language=pt-PT&append_to_response=images,external_ids&include_image_language=pt,null,en"
                val details = JSONObject(get(detailsUrl) ?: return@withContext null)
                val images = details.optJSONObject("images")
                val logos = images?.optJSONArray("logos")
                val logoPath = logos?.let { array ->
                    (0 until array.length()).mapNotNull { array.optJSONObject(it) }
                        .sortedBy { logo ->
                            val lang = logo.optString("iso_639_1", "")
                            when (lang) { "pt" -> 0; "en" -> 1; "" -> 2; else -> 3 }
                        }.firstOrNull()?.optString("file_path")?.takeIf { it.isNotBlank() }
                }
                val externalIds = details.optJSONObject("external_ids")
                val imdbId = (if (isSeries) externalIds?.optString("imdb_id") else details.optString("imdb_id"))
                    ?.takeIf { it.startsWith("tt") }
                var imdb: String? = null
                var rotten: String? = null
                if (!imdbId.isNullOrBlank() && omdbApiKey.isNotBlank()) {
                    val omdbUrl = "https://www.omdbapi.com/?apikey=$omdbApiKey&i=$imdbId"
                    val omdb = get(omdbUrl)?.let { JSONObject(it) }
                    if (omdb?.optString("Response") != "False") {
                        imdb = omdb?.optString("imdbRating")?.takeIf { !it.isNullOrBlank() && it != "N/A" }
                        val ratings = omdb?.optJSONArray("Ratings")
                        if (ratings != null) {
                            for (i in 0 until ratings.length()) {
                                val rating = ratings.optJSONObject(i) ?: continue
                                if (rating.optString("Source") == "Rotten Tomatoes") {
                                    rotten = rating.optString("Value").takeIf { it.isNotBlank() && it != "N/A" }
                                    break
                                }
                            }
                        }
                    }
                }
                val vote = details.optDouble("vote_average", hit.optDouble("vote_average", 0.0))
                val poster = details.optString("poster_path", hit.optString("poster_path", ""))
                val backdrop = details.optString("backdrop_path", hit.optString("backdrop_path", ""))
                val date = details.optString(dateField, hit.optString(dateField, ""))
                val result = EnrichedMediaMetadata(
                    tmdbId = id,
                    title = details.optString(titleField, hit.optString(titleField, cleanTitle)),
                    overview = details.optString("overview", hit.optString("overview", "")),
                    year = date.take(4),
                    posterUrl = poster.takeIf { it.isNotBlank() && it != "null" }?.let { "https://image.tmdb.org/t/p/w500$it" },
                    backdropUrl = backdrop.takeIf { it.isNotBlank() && it != "null" }?.let { "https://image.tmdb.org/t/p/original$it" },
                    clearLogoUrl = logoPath?.let { "https://image.tmdb.org/t/p/w500$it" },
                    tmdbScore = if (vote > 0.0) String.format(Locale.US, "%.1f", vote) else "--",
                    imdbScore = imdb,
                    rottenTomatoes = rotten
                )
                cache[cacheKey] = result
                result
            } catch (_: Exception) {
                null
            }
        }

    private fun cleanIptvTitle(raw: String): String = raw
        .replace(Regex("""\\[[^]]*]"""), " ")
        .replace(Regex("""\\((19|20)\\d{2}\\)"""), " ")
        .replace(Regex("""\\b(4K|UHD|FHD|HD|SD|PT|BR|LEG|DUB|H265|H264|HEVC)\\b""", RegexOption.IGNORE_CASE), " ")
        .replace(Regex("""[._|]+"""), " ")
        .replace(Regex("""\\s+"""), " ")
        .trim()

    private fun get(url: String): String? {
        val request = Request.Builder().url(url).header("Accept", "application/json")
            .header("User-Agent", "RflexTV/0.01.03").build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            return response.body?.string()
        }
    }
}