package app.nextgen.lab

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

enum class SourceType { M3U, XTREAM }

data class PlaylistSource(
    val id: String,
    val name: String,
    val type: SourceType,
    val address: String,
    val username: String = "",
    val password: String = "",
    val epgUrl: String = ""
)

data class MediaEntry(
    val id: String,
    val title: String,
    val url: String,
    val group: String,
    val kind: String,
    val logo: String = "",
    val epgId: String = "",
    val plot: String = ""
)

object PlaylistRepository {
    private const val PREFS = "nextgen_sources"
    private const val KEY = "sources"

    fun saved(context: Context): List<PlaylistSource> {
        val array = JSONArray(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "[]"))
        return (0 until array.length()).mapNotNull { i ->
            runCatching {
                val o = array.getJSONObject(i)
                PlaylistSource(o.getString("id"), o.getString("name"),
                    SourceType.valueOf(o.getString("type")), o.getString("address"),
                    o.optString("username"), o.optString("password"), o.optString("epgUrl"))
            }.getOrNull()
        }
    }

    fun save(context: Context, source: PlaylistSource) {
        val all = saved(context).filterNot { it.id == source.id } + source
        val array = JSONArray()
        all.forEach { s ->
            array.put(JSONObject().put("id", s.id).put("name", s.name)
                .put("type", s.type.name).put("address", s.address)
                .put("username", s.username).put("password", s.password).put("epgUrl", s.epgUrl))
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, array.toString()).apply()
    }

    fun remove(context: Context, id: String) {
        val array = JSONArray()
        saved(context).filterNot { it.id == id }.forEach { s ->
            array.put(JSONObject().put("id", s.id).put("name", s.name)
                .put("type", s.type.name).put("address", s.address)
                .put("username", s.username).put("password", s.password).put("epgUrl", s.epgUrl))
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, array.toString()).apply()
    }

    suspend fun load(source: PlaylistSource): List<MediaEntry> = withContext(Dispatchers.IO) {
        when (source.type) {
            SourceType.M3U -> parseM3u(read(source.address))
            SourceType.XTREAM -> loadXtream(source)
        }
    }

    private fun read(address: String): String {
        val c = URL(address).openConnection() as HttpURLConnection
        c.connectTimeout = 15000
        c.readTimeout = 30000
        c.setRequestProperty("User-Agent", "NextGenLab")
        return try {
            val status = c.responseCode
            if (status !in 200..299) throw IllegalStateException("Erro HTTP " + status)
            c.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally { c.disconnect() }
    }

    fun parseM3u(text: String): List<MediaEntry> {
        val result = mutableListOf<MediaEntry>()
        var title = ""
        var group = "Sem categoria"
        var logo = ""
        var epg = ""
        text.lineSequence().forEach { raw ->
            val line = raw.trim()
            if (line.startsWith("#EXTINF", true)) {
                title = line.substringAfterLast(',').trim().ifBlank { "Sem nome" }
                group = attribute(line, "group-title").ifBlank { "Sem categoria" }
                logo = attribute(line, "tvg-logo")
                epg = attribute(line, "tvg-id")
            } else if (line.isNotEmpty() && !line.startsWith("#")) {
                val kind = when {
                    group.contains("movie", true) || group.contains("filme", true) -> "Filme"
                    group.contains("series", true) || group.contains("série", true) -> "Série"
                    else -> "TV"
                }
                result.add(MediaEntry(line.hashCode().toString(), title.ifBlank { line.substringAfterLast('/') },
                    line, group, kind, logo, epg))
                title = ""; logo = ""; epg = ""
            }
        }
        return result
    }

    private fun attribute(line: String, key: String): String {
        val regex = Regex("(?:^|\\\\s)" + Regex.escape(key) + "\\\\s*=\\\\s*[\"']([^\"']*)[\"']", RegexOption.IGNORE_CASE)
        return regex.find(line)?.groupValues?.getOrNull(1).orEmpty()
    }

    private fun loadXtream(source: PlaylistSource): List<MediaEntry> {
        val base = source.address.trimEnd('/')
        val user = URLEncoder.encode(source.username, "UTF-8")
        val pass = URLEncoder.encode(source.password, "UTF-8")
        val api = base + "/player_api.php?username=" + user + "&password=" + pass
        val account = JSONObject(read(api))
        if (account.optJSONObject("user_info")?.optString("auth") == "0")
            throw IllegalStateException("Credenciais Xtream recusadas")
        val result = mutableListOf<MediaEntry>()

        fun streams(action: String, kind: String, folder: String, defaultExt: String) {
            val array = JSONArray(read(api + "&action=" + action))
            for (i in 0 until array.length()) {
                val o = array.optJSONObject(i) ?: continue
                val id = o.optString("stream_id")
                val ext = o.optString("container_extension", defaultExt)
                val name = o.optString("name").ifBlank { "Sem nome" }
                val category = o.optString("category_name").ifBlank { "Sem categoria" }
                val path = if (kind == "TV") "live" else folder
                val streamUrl = base + "/" + path + "/" + user + "/" + pass + "/" + id + "." + ext
                result.add(MediaEntry(id, name, streamUrl, category, kind,
                    o.optString("stream_icon"), o.optString("epg_channel_id"), o.optString("plot")))
            }
        }
        streams("get_live_streams", "TV", "live", "ts")
        streams("get_vod_streams", "Filme", "movie", "mp4")

        val series = JSONArray(read(api + "&action=get_series"))
        for (i in 0 until series.length()) {
            val o = series.optJSONObject(i) ?: continue
            val id = o.optString("series_id")
            val infoUrl = api + "&action=get_series_info&series_id=" + id
            result.add(MediaEntry(id, o.optString("name"), infoUrl,
                o.optString("category_name").ifBlank { "Séries" }, "Série",
                o.optString("cover"), plot = o.optString("plot")))
        }
        return result
    }
}
