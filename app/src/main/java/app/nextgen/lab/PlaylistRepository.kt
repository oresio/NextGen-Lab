package app.nextgen.lab

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class XtreamSource(
    val id: String,
    val name: String,
    val serverUrl: String,
    val username: String,
    val password: String,
    val epgUrl: String = ""
)

data class XtreamCategory(val id: String, val name: String, val type: String)

data class MediaEntry(
    val id: String,
    val title: String,
    val url: String,
    val group: String,
    val kind: String,
    val logo: String = "",
    val epgId: String = "",
    val plot: String = "",
    val categoryId: String = "",
    val year: String = "",
    val rating: String = ""
)

data class XtreamSeriesInfo(val name: String, val plot: String, val cover: String, val seasons: List<XtreamSeason>)
data class XtreamSeason(val id: String, val name: String, val episodes: List<XtreamEpisode>)
data class XtreamEpisode(val id: String, val title: String, val url: String, val season: String, val episodeNumber: String, val plot: String, val cover: String)

object PlaylistRepository {
    private const val PREFS = "nextgen_xtream_secure"
    private const val LEGACY_PREFS = "nextgen_xtream"
    private const val KEY = "sources"

    private fun securePrefs(context: Context) = EncryptedSharedPreferences.create(
        context, PREFS, MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    private fun migrateLegacy(context: Context) {
        val legacy = context.getSharedPreferences(LEGACY_PREFS, Context.MODE_PRIVATE)
        val old = legacy.getString(KEY, null) ?: return
        val migrated = runCatching { securePrefs(context).edit().putString(KEY, old).commit() }.getOrDefault(false)
        if (migrated) legacy.edit().remove(KEY).apply()
    }

    fun saved(context: Context): List<XtreamSource> {
        migrateLegacy(context)
        val array = JSONArray(securePrefs(context).getString(KEY, "[]"))
        return (0 until array.length()).mapNotNull { i -> runCatching {
            val o = array.getJSONObject(i)
            XtreamSource(o.getString("id"), o.getString("name"), o.getString("serverUrl"), o.getString("username"), o.getString("password"), o.optString("epgUrl"))
        }.getOrNull() }
    }

    fun save(context: Context, source: XtreamSource) {
        val all = saved(context).filterNot { it.id == source.id } + source
        val array = JSONArray()
        all.forEach { s -> array.put(JSONObject().put("id", s.id).put("name", s.name).put("serverUrl", s.serverUrl).put("username", s.username).put("password", s.password).put("epgUrl", s.epgUrl)) }
        securePrefs(context).edit().putString(KEY, array.toString()).apply()
    }

    fun remove(context: Context, id: String) {
        val array = JSONArray()
        saved(context).filterNot { it.id == id }.forEach { s -> array.put(JSONObject().put("id", s.id).put("name", s.name).put("serverUrl", s.serverUrl).put("username", s.username).put("password", s.password).put("epgUrl", s.epgUrl)) }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, array.toString()).apply()
    }

    suspend fun testConnection(source: XtreamSource): JSONObject = withContext(Dispatchers.IO) {
        val account = JSONObject(read(apiUrl(source)))
        val info = account.optJSONObject("user_info") ?: throw IllegalStateException("Resposta Xtream inválida")
        if (info.optInt("auth", 0) != 1) throw IllegalStateException("Credenciais Xtream recusadas")
        account
    }

    suspend fun loadCatalog(source: XtreamSource): List<MediaEntry> = withContext(Dispatchers.IO) {
        testConnection(source)
        val liveCategories = categoryMap(readJsonArray(apiUrl(source, "get_live_categories")))
        val vodCategories = categoryMap(readJsonArray(apiUrl(source, "get_vod_categories")))
        val seriesCategories = categoryMap(readJsonArray(apiUrl(source, "get_series_categories")))
        val result = mutableListOf<MediaEntry>()
        appendStreams(result, readJsonArray(apiUrl(source, "get_live_streams")), source, "TV", "live", "ts", liveCategories)
        appendStreams(result, readJsonArray(apiUrl(source, "get_vod_streams")), source, "Filme", "movie", "mp4", vodCategories)
        val series = readJsonArray(apiUrl(source, "get_series"))
        for (i in 0 until series.length()) {
            val o = series.optJSONObject(i) ?: continue
            val id = o.optString("series_id")
            if (id.isBlank()) continue
            val catId = o.optString("category_id")
            result.add(MediaEntry(id, o.optString("name", "Sem nome"), apiUrl(source, "get_series_info", "series_id" to id),
                seriesCategories[catId] ?: "Séries", "Série", o.optString("cover"), plot = o.optString("plot"),
                categoryId = catId, year = o.optString("releaseDate"), rating = o.optString("rating")))
        }
        result
    }

    suspend fun loadSeriesDetails(source: XtreamSource, seriesId: String): XtreamSeriesInfo = withContext(Dispatchers.IO) {
        val json = JSONObject(read(apiUrl(source, "get_series_info", "series_id" to seriesId)))
        val info = json.optJSONObject("info") ?: JSONObject()
        val episodes = json.optJSONObject("episodes") ?: JSONObject()
        val seasons = mutableListOf<XtreamSeason>()
        val keys = episodes.keys()
        while (keys.hasNext()) {
            val seasonKey = keys.next()
            val array = episodes.optJSONArray(seasonKey) ?: continue
            val seasonEpisodes = mutableListOf<XtreamEpisode>()
            for (i in 0 until array.length()) {
                val e = array.optJSONObject(i) ?: continue
                val id = e.optString("id")
                val ext = e.optString("container_extension", "mp4")
                val streamUrl = streamPath(source, "series", id, ext)
                seasonEpisodes.add(XtreamEpisode(id, e.optString("title", "Episódio"), streamUrl, seasonKey, e.optString("episode_num"), e.optString("info").let { runCatching { JSONObject(it).optString("plot") }.getOrDefault("") }, e.optJSONObject("info")?.optString("movie_image").orEmpty()))
            }
            val seasonName = json.optJSONArray("seasons")?.let { a -> (0 until a.length()).map { a.optJSONObject(it) }.firstOrNull { it?.optString("season_number") == seasonKey }?.optString("name") } ?: "Temporada $seasonKey"
            seasons.add(XtreamSeason(seasonKey, seasonName, seasonEpisodes.sortedBy { it.episodeNumber.toIntOrNull() ?: 0 }))
        }
        XtreamSeriesInfo(info.optString("name"), info.optString("plot"), info.optString("cover"), seasons.sortedBy { it.id.toIntOrNull() ?: 0 })
    }

    private fun appendStreams(target: MutableList<MediaEntry>, array: JSONArray, source: XtreamSource, kind: String, folder: String, defaultExt: String, categories: Map<String, String>) {
        for (i in 0 until array.length()) {
            val o = array.optJSONObject(i) ?: continue
            val id = o.optString("stream_id")
            if (id.isBlank()) continue
            val catId = o.optString("category_id")
            val ext = o.optString("container_extension").ifBlank { defaultExt }
            target.add(MediaEntry(id, o.optString("name", "Sem nome"), streamPath(source, folder, id, ext),
                categories[catId] ?: "Sem categoria", kind, o.optString("stream_icon"), o.optString("epg_channel_id"),
                o.optString("plot"), catId, o.optString("releaseDate"), o.optString("rating")))
        }
    }

    private fun categoryMap(array: JSONArray): Map<String, String> = buildMap {
        for (i in 0 until array.length()) { val o = array.optJSONObject(i) ?: continue; put(o.optString("category_id"), o.optString("category_name", "Sem categoria")) }
    }

    private fun readJsonArray(address: String) = JSONArray(read(address))

    private fun apiUrl(source: XtreamSource, action: String? = null, vararg params: Pair<String, String>): String {
        val query = mutableListOf("username=${enc(source.username)}", "password=${enc(source.password)}")
        if (!action.isNullOrBlank()) query.add("action=${enc(action)}")
        params.forEach { query.add("${enc(it.first)}=${enc(it.second)}") }
        return source.serverUrl.trimEnd('/') + "/player_api.php?" + query.joinToString("&")
    }

    private fun streamPath(source: XtreamSource, folder: String, id: String, extension: String): String =
        source.serverUrl.trimEnd('/') + "/$folder/${enc(source.username)}/${enc(source.password)}/$id.$extension"

    private fun enc(value: String) = URLEncoder.encode(value, "UTF-8")

    private fun read(address: String): String {
        val c = URL(address).openConnection() as HttpURLConnection
        c.connectTimeout = 15000
        c.readTimeout = 45000
        c.setRequestProperty("User-Agent", "NextGenLab/1.0")
        return try {
            val status = c.responseCode
            if (status !in 200..299) throw IllegalStateException("Erro Xtream HTTP $status")
            c.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally { c.disconnect() }
    }
}
