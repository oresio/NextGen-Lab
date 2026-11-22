package app.nextgen.lab

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class TmdbMetadata(
    val id: Int,
    val mediaType: String,
    val title: String,
    val overview: String,
    val posterUrl: String,
    val backdropUrl: String,
    val clearLogoUrl: String,
    val rating: String,
    val year: String,
    val trailerKey: String
)

object TmdbRepository {
    private const val BASE = "https://nextgen-lab.oresio.workers.dev/tmdb/3"
    private const val IMAGE = "https://image.tmdb.org/t/p/"

    suspend fun find(title: String, kind: String): TmdbMetadata? = withContext(Dispatchers.IO) {
        if (title.isBlank()) return@withContext null
        val mediaType = if (kind == "Série") "tv" else "movie"
        val search = request("/search/$mediaType?query=${encode(title)}&include_adult=false&language=pt-PT")
        val results = search.optJSONArray("results") ?: return@withContext null
        if (results.length() == 0) return@withContext null
        val item = results.optJSONObject(0) ?: return@withContext null
        val id = item.optInt("id")
        if (id <= 0) return@withContext null
        val details = request("/$mediaType/$id?language=pt-PT&append_to_response=images,videos&include_image_language=pt,null,en")
        val images = details.optJSONObject("images")
        val logos = images?.optJSONArray("logos")
        var logoPath = ""
        if (logos != null) {
            val preferred = (0 until logos.length()).mapNotNull { logos.optJSONObject(it) }
                .sortedBy { logo -> when (logo.optString("iso_639_1")) { "pt" -> 0; "en" -> 1; else -> 2 } }
            logoPath = preferred.firstOrNull()?.optString("file_path").orEmpty()
        }
        val videos = details.optJSONObject("videos")?.optJSONArray("results")
        var trailer = ""
        if (videos != null) {
            for (i in 0 until videos.length()) {
                val video = videos.optJSONObject(i) ?: continue
                if (video.optString("site") == "YouTube" && video.optString("type") == "Trailer" && video.optBoolean("official", true)) {
                    trailer = video.optString("key")
                    if (trailer.isNotBlank()) break
                }
            }
        }
        val name = details.optString(if (mediaType == "tv") "name" else "title", title)
        val date = details.optString(if (mediaType == "tv") "first_air_date" else "release_date")
        TmdbMetadata(
            id, mediaType, name, details.optString("overview"),
            imageUrl(details.optString("poster_path"), "w500"),
            imageUrl(details.optString("backdrop_path"), "w1280"),
            imageUrl(logoPath, "w500"),
            details.optDouble("vote_average", 0.0).takeIf { it > 0 }?.let { "%.1f".format(java.util.Locale.US, it) }.orEmpty(),
            date.take(4), trailer
        )
    }

    private fun imageUrl(path: String, size: String) = if (path.isBlank()) "" else IMAGE + size + path
    private fun encode(value: String) = URLEncoder.encode(value, "UTF-8")

    private fun request(path: String): JSONObject {
        val connection = URL(BASE + path).openConnection() as HttpURLConnection
        connection.connectTimeout = 12000
        connection.readTimeout = 20000
        connection.setRequestProperty("Accept", "application/json")
        connection.setRequestProperty("User-Agent", "NextGenLab/0.0.5")
        return try {
            val status = connection.responseCode
            if (status !in 200..299) throw IllegalStateException("TMDB HTTP $status")
            JSONObject(connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() })
        } finally {
            connection.disconnect()
        }
    }
}
