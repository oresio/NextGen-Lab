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
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .callTimeout(25, TimeUnit.SECONDS)
        .build()
    private val cache = ConcurrentHashMap<String, EnrichedMediaMetadata>()

    @Volatile
    var lastError: String? = null
        private set

    fun clearCache() {
        cache.clear()
        lastError = null
    }

    suspend fun fetchMetadata(rawTitle: String, isSeries: Boolean = false): EnrichedMediaMetadata? =
        withContext(Dispatchers.IO) {
            lastError = null
            val cleanTitle = cleanIptvTitle(rawTitle)
            if (cleanTitle.isBlank()) {
                lastError = "Título vazio após limpeza."
                return@withContext null
            }
            if (tmdbApiKey.isBlank()) {
                lastError = "TMDB_API_KEY não foi fornecida à compilação."
                return@withContext null
            }
            val mediaType = if (isSeries) "tv" else "movie"
            val cacheKey = "$mediaType:${cleanTitle.lowercase(Locale.ROOT)}"
            cache[cacheKey]?.let { return@withContext it }

            try {
                val searchTerms = listOf(cleanTitle, rawTitle.trim()).distinct().filter { it.isNotBlank() }
                var hit: JSONObject? = null
                var searchFailure: String? = null
                for (language in listOf("pt-PT", "en-US")) {
                    for (term in searchTerms) {
                        val query = URLEncoder.encode(term, "UTF-8")
                        val url = "https://api.themoviedb.org/3/search/$mediaType?api_key=$tmdbApiKey&language=$language&include_adult=false&query=$query"
                        val payload = getJson(url)
                        val results = payload.optJSONArray("results")
                        if (results != null && results.length() > 0) {
                            val candidates = (0 until results.length()).mapNotNull { results.optJSONObject(it) }
                            hit = candidates.maxByOrNull { candidate ->
                                candidateMatchScore(candidate, cleanTitle, rawTitle, isSeries)
                            }?.takeIf { candidate ->
                                candidateMatchScore(candidate, cleanTitle, rawTitle, isSeries) >= 35
                            }
                            if (hit != null) break
                        }
                    }
                    if (hit != null) break
                }
                val searchHit = hit ?: run {
                    lastError = searchFailure ?: "TMDB não encontrou correspondência para: $cleanTitle"
                    return@withContext null
                }
                val id = searchHit.optInt("id", 0)
                if (id <= 0) {
                    lastError = "TMDB devolveu um resultado sem ID."
                    return@withContext null
                }

                val detailsUrl = "https://api.themoviedb.org/3/$mediaType/$id?api_key=$tmdbApiKey&language=pt-PT&append_to_response=images,external_ids&include_image_language=pt,en,null"
                val details = getJson(detailsUrl)
                val images = details.optJSONObject("images")
                val logos = images?.optJSONArray("logos")
                val logoPath = logos?.let { array ->
                    (0 until array.length()).mapNotNull { array.optJSONObject(it) }
                        .sortedBy { logo ->
                            when (logo.optString("iso_639_1", "")) {
                                "pt" -> 0
                                "en" -> 1
                                else -> 2
                            }
                        }
                        .firstOrNull()
                        ?.optString("file_path")
                        ?.takeIf { it.isNotBlank() && it != "null" }
                }

                val externalIds = details.optJSONObject("external_ids")
                val imdbId = (if (isSeries) externalIds?.optString("imdb_id") else details.optString("imdb_id"))
                    ?.takeIf { it.startsWith("tt") }
                var imdb: String? = null
                var rotten: String? = null
                if (!imdbId.isNullOrBlank() && omdbApiKey.isNotBlank()) {
                    runCatching {
                        val omdb = getJson("https://www.omdbapi.com/?apikey=$omdbApiKey&i=$imdbId")
                        if (omdb.optString("Response") != "False") {
                            imdb = omdb.optString("imdbRating").takeIf { it.isNotBlank() && it != "N/A" }
                            val ratings = omdb.optJSONArray("Ratings")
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
                }

                val titleField = if (isSeries) "name" else "title"
                val dateField = if (isSeries) "first_air_date" else "release_date"
                val vote = details.optDouble("vote_average", searchHit.optDouble("vote_average", 0.0))
                val poster = details.optString("poster_path", searchHit.optString("poster_path", ""))
                val backdrop = details.optString("backdrop_path", searchHit.optString("backdrop_path", ""))
                val date = details.optString(dateField, searchHit.optString(dateField, ""))
                val overview = details.optString("overview").takeIf { it.isNotBlank() }
                    ?: searchHit.optString("overview", "")
                val result = EnrichedMediaMetadata(
                    tmdbId = id,
                    title = details.optString(titleField).takeIf { it.isNotBlank() }
                        ?: searchHit.optString(titleField, cleanTitle),
                    overview = overview,
                    year = date.take(4),
                    posterUrl = imageUrl(poster, "w500"),
                    backdropUrl = imageUrl(backdrop, "original"),
                    clearLogoUrl = logoPath?.let { "https://image.tmdb.org/t/p/w500$it" },
                    tmdbScore = if (vote > 0.0) String.format(Locale.US, "%.1f", vote) else "--",
                    imdbScore = imdb,
                    rottenTomatoes = rotten
                )
                cache[cacheKey] = result
                result
            } catch (error: Exception) {
                lastError = error.message?.take(240) ?: error.javaClass.simpleName
                null
            }
        }

    private fun candidateMatchScore(
        candidate: JSONObject,
        cleanTitle: String,
        rawTitle: String,
        isSeries: Boolean
    ): Int {
        val titleField = if (isSeries) "name" else "title"
        val originalField = if (isSeries) "original_name" else "original_title"
        val candidateTitles = listOf(
            candidate.optString(titleField),
            candidate.optString(originalField)
        ).filter { it.isNotBlank() && it != "null" }
        val wanted = normalizeTitle(cleanTitle)
        val wantedRaw = normalizeTitle(rawTitle)
        val candidateKeys = candidateTitles.map(::normalizeTitle)
        var score = 0
        if (candidateKeys.any { it == wanted || it == wantedRaw }) score += 100
        else if (candidateKeys.any { it.contains(wanted) || wanted.contains(it) }) score += 65
        else {
            val wantedWords = wanted.split(' ').filter { it.length > 1 }.toSet()
            val candidateWords = candidateKeys.flatMap { it.split(' ') }.toSet()
            val overlap = if (wantedWords.isEmpty()) 0.0 else
                wantedWords.intersect(candidateWords).size.toDouble() / wantedWords.size
            score += (overlap * 60).toInt()
        }

        val yearMatch = Regex("\\b(19|20)\\d{2}\\b").find(rawTitle)?.value
        if (yearMatch != null) {
            val dateField = if (isSeries) "first_air_date" else "release_date"
            if (candidate.optString(dateField).startsWith(yearMatch)) score += 25
            else score -= 15
        }
        return score
    }

    private fun normalizeTitle(value: String): String = value
        .lowercase(Locale.ROOT)
        .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()

    private fun imageUrl(path: String?, size: String): String? =
        path?.takeIf { it.isNotBlank() && it != "null" }?.let { "https://image.tmdb.org/t/p/$size$it" }

    private fun getJson(url: String): JSONObject {
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("User-Agent", "RflexTV/0.01.04")
            .build()
        client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IllegalStateException("TMDB/OMDb HTTP ${response.code}: ${body.take(180)}")
            }
            return JSONObject(body)
        }
    }

    private fun cleanIptvTitle(raw: String): String = raw
        .replace(Regex("""\[[^]]*]"""), " ")
        .replace(Regex("""\((19|20)\d{2}\)"""), " ")
        .replace(Regex("""\b(4K|UHD|FHD|HD|SD|PT|BR|LEG|DUB|H265|H264|HEVC)\b""", RegexOption.IGNORE_CASE), " ")
        .replace(Regex("""[._|]+"""), " ")
        .replace(Regex("""\s+"""), " ")
        .trim()
}