package com.rflex.iptv.data

import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class XtreamAccount(
    val server: String,
    val username: String,
    val password: String,
    val listName: String
)

data class VodStream(
    val streamId: Int,
    val name: String,
    val streamIcon: String,
    val categoryId: String,
    val containerExtension: String
)

data class SeriesStream(val seriesId: Int, val name: String, val cover: String, val categoryId: String)\n\ndata class LiveChannel(
    val streamId: Int,
    val name: String,
    val streamIcon: String,
    val categoryId: String,
    val streamType: String
)

data class XtreamLoginResult(
    val success: Boolean,
    val message: String,
    val status: String = "",
    val expiry: String = ""
)

object XtreamClient {
    private val http = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .callTimeout(25, TimeUnit.SECONDS)
        .build()

    fun getVodStreams(account: XtreamAccount): List<VodStream> {
        val base = account.server.trim().trimEnd('/')
        val url = "$base/player_api.php?username=${java.net.URLEncoder.encode(account.username, "UTF-8")}&password=${java.net.URLEncoder.encode(account.password, "UTF-8")}&action=get_vod_streams"
        val request = Request.Builder().url(url).header("User-Agent", "Rflex IPTV/0.01.00").build()
        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IllegalStateException("HTTP ${response.code}")
            val array = org.json.JSONArray(response.body?.string().orEmpty())
            return (0 until array.length()).mapNotNull { i ->
                val item = array.optJSONObject(i) ?: return@mapNotNull null
                val id = item.optInt("stream_id", -1)
                if (id < 0) return@mapNotNull null
                VodStream(id, item.optString("name", "Sem título"),
                    item.optString("stream_icon", ""), item.optString("category_id", ""),
                    item.optString("container_extension", "mp4").ifBlank { "mp4" })
            }
        }
    }

    fun getLiveChannels(account: XtreamAccount): List<LiveChannel> {
        val base = account.server.trim().trimEnd('/')
        val url = "$base/player_api.php?username=${java.net.URLEncoder.encode(account.username, "UTF-8")}&password=${java.net.URLEncoder.encode(account.password, "UTF-8")}&action=get_live_streams"
        val request = Request.Builder().url(url).header("User-Agent", "Rflex IPTV/0.01.00").build()
        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IllegalStateException("HTTP ${response.code}")
            val array = org.json.JSONArray(response.body?.string().orEmpty())
            return (0 until array.length()).mapNotNull { i ->
                val item = array.optJSONObject(i) ?: return@mapNotNull null
                val id = item.optInt("stream_id", -1)
                if (id < 0) return@mapNotNull null
                LiveChannel(
                    id,
                    item.optString("name", "Canal sem nome"),
                    item.optString("stream_icon", ""),
                    item.optString("category_id", ""),
                    item.optString("stream_type", "live")
                )
            }
        }
    }

    fun buildVodUrl(account: XtreamAccount, stream: VodStream): String {
        val base = account.server.trim().trimEnd('/')
        return "$base/movie/${java.net.URLEncoder.encode(account.username, "UTF-8")}/${java.net.URLEncoder.encode(account.password, "UTF-8")}/${stream.streamId}.${stream.containerExtension}"
    }

    fun buildLiveUrl(account: XtreamAccount, channel: LiveChannel): String {
        val base = account.server.trim().trimEnd('/')
        val user = java.net.URLEncoder.encode(account.username, "UTF-8")
        val pass = java.net.URLEncoder.encode(account.password, "UTF-8")
        val ext = if (channel.streamType.equals("m3u8", true)) "m3u8" else "ts"
        return "$base/live/$user/$pass/${channel.streamId}.$ext"
    }

    fun getSeries(account: XtreamAccount): List<SeriesStream> {
        val base = account.server.trim().trimEnd('/')
        val user = java.net.URLEncoder.encode(account.username, "UTF-8")
        val pass = java.net.URLEncoder.encode(account.password, "UTF-8")
        val url = "$base/player_api.php?username=$user&password=$pass&action=get_series"
        val request = Request.Builder().url(url).header("User-Agent", "Rflex IPTV/0.01.03").build()
        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IllegalStateException("HTTP ${response.code}")
            val array = org.json.JSONArray(response.body?.string().orEmpty())
            return (0 until array.length()).mapNotNull { i ->
                val item = array.optJSONObject(i) ?: return@mapNotNull null
                val id = item.optInt("series_id", -1)
                if (id < 0) return@mapNotNull null
                SeriesStream(id, item.optString("name", "Série sem título"),
                    item.optString("cover", ""), item.optString("category_id", ""))
            }
        }
    }

    fun validate(account: XtreamAccount): XtreamLoginResult {
        val base = account.server.trim().trimEnd('/')
        if (!base.startsWith("http://") && !base.startsWith("https://"))
            return XtreamLoginResult(false, "O servidor tem de começar por http:// ou https://.")
        if (account.username.isBlank() || account.password.isBlank())
            return XtreamLoginResult(false, "Preenche o utilizador e a palavra-passe.")
        val url = "$base/player_api.php?username=${java.net.URLEncoder.encode(account.username, "UTF-8")}&password=${java.net.URLEncoder.encode(account.password, "UTF-8")}"
        return try {
            val request = Request.Builder().url(url).header("User-Agent", "Rflex IPTV/0.01.00").build()
            http.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return XtreamLoginResult(false, "Servidor respondeu com HTTP ${response.code}.")
                val body = response.body?.string().orEmpty()
                val json = JSONObject(body)
                val info = json.optJSONObject("user_info")
                    ?: return XtreamLoginResult(false, "Resposta inválida do servidor Xtream.")
                val auth = info.optInt("auth", 0) == 1
                if (!auth) return XtreamLoginResult(false, "Credenciais recusadas pelo servidor.")
                val status = info.optString("status", "Active")
                val exp = info.optString("exp_date", "")
                XtreamLoginResult(true, "Ligação Xtream validada.", status, exp)
            }
        } catch (e: Exception) {
            XtreamLoginResult(false, "Não foi possível ligar ao servidor: ${e.message ?: "erro de rede"}.")
        }
    }
}