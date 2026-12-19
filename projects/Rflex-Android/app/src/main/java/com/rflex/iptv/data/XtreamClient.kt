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