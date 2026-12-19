package com.rflex.iptv.playback.youtube

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Resolves a public YouTube video ID to direct media formats for the in-app trailer player.
 *
 * This class deliberately does not embed a WebView or YouTube iframe. It requests the
 * YouTube player response and returns stream metadata; playback remains the responsibility
 * of Media3. YouTube may change its player protocol and may require signature/PO-token
 * handling, so callers must surface ExtractionException rather than silently using a bad URL.
 */
class RflexYoutubeExtractor(
    private val http: OkHttpClient = defaultClient()
) {
    suspend fun extract(videoIdOrUrl: String, maxHeight: Int = 1080): TrailerStreams =
        withContext(Dispatchers.IO) {
            val videoId = parseVideoId(videoIdOrUrl)
            val watchPage = getWatchPage(videoId)
            val apiKey = Regex("\"INNERTUBE_API_KEY\"\\s*:\\s*\"([^\"]+)\"")
                .find(watchPage)?.groupValues?.get(1)
                ?: throw ExtractionException("Não foi possível obter a chave do YouTube.")

            val clientVersion = Regex("\"INNERTUBE_CLIENT_VERSION\"\\s*:\\s*\"([^\"]+)\"")
                .find(watchPage)?.groupValues?.get(1) ?: "2.20261218.01.00"

            val payload = JSONObject()
                .put("videoId", videoId)
                .put("contentCheckOk", true)
                .put("racyCheckOk", true)
                .put("context", JSONObject().put("client", JSONObject()
                    .put("clientName", "WEB")
                    .put("clientVersion", clientVersion)
                    .put("hl", "en")
                    .put("gl", "US")
                ))

            val request = Request.Builder()
                .url("https://www.youtube.com/youtubei/v1/player?key=$apiKey")
                .header("Content-Type", "application/json")
                .header("Origin", "https://www.youtube.com")
                .header("Referer", "https://www.youtube.com/")
                .post(payload.toString().toRequestBody("application/json".toMediaType()))
                .build()

            val responseText = http.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw ExtractionException("YouTube respondeu HTTP ${response.code}.")
                response.body?.string() ?: throw ExtractionException("Resposta vazia do YouTube.")
            }

            val root = JSONObject(responseText)
            val status = root.optJSONObject("playabilityStatus")
            if (status?.optString("status") != "OK") {
                val reason = status?.optString("reason").orEmpty().ifBlank { "Vídeo indisponível." }
                throw ExtractionException(reason)
            }

            val streaming = root.optJSONObject("streamingData")
                ?: throw ExtractionException("O YouTube não devolveu dados de reprodução.")

            val formats = mutableListOf<TrailerFormat>()
            addFormats(formats, streaming.optJSONArray("formats"), maxHeight, adaptive = false)
            addFormats(formats, streaming.optJSONArray("adaptiveFormats"), maxHeight, adaptive = true)

            val playable = formats.filter { it.url != null }
            if (playable.isEmpty()) {
                val ciphered = formats.any { it.requiresSignature }
                throw ExtractionException(
                    if (ciphered) "O YouTube devolveu streams cifrados; é necessário resolver a assinatura/PO token."
                    else "Não foram encontrados streams MP4 compatíveis."
                )
            }

            val video = playable.filter { it.mimeType.startsWith("video/mp4") && it.codecs.contains("avc1", true) }
                .maxByOrNull { it.height }
                ?: throw ExtractionException("Não foi encontrado vídeo H.264/MP4 compatível.")

            val audio = playable.filter { it.mimeType.startsWith("audio/mp4") && (it.codecs.contains("mp4a", true) || it.codecs.contains("aac", true)) }
                .maxByOrNull { it.bitrate }
                ?: playable.firstOrNull { it.mimeType.startsWith("audio/") }

            TrailerStreams(
                videoId = videoId,
                video = video,
                audio = audio,
                durationSeconds = root.optJSONObject("videoDetails")?.optString("lengthSeconds")?.toLongOrNull() ?: 0L
            )
        }

    private fun getWatchPage(videoId: String): String {
        val request = Request.Builder()
            .url("https://www.youtube.com/watch?v=$videoId")
            .header("User-Agent", WEB_USER_AGENT)
            .build()
        return http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw ExtractionException("Falha ao consultar a página do vídeo: HTTP ${response.code}.")
            response.body?.string() ?: throw ExtractionException("Página do vídeo vazia.")
        }
    }

    private fun addFormats(
        output: MutableList<TrailerFormat>,
        array: org.json.JSONArray?,
        maxHeight: Int,
        adaptive: Boolean
    ) {
        if (array == null) return
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            val mime = item.optString("mimeType")
            val codecs = Regex("codecs=\"([^\"]+)\"").find(mime)?.groupValues?.get(1).orEmpty()
            val height = item.optInt("height", 0)
            if (mime.isBlank()) continue
            if (mime.startsWith("video/") && height > maxHeight) continue

            val directUrl = item.optString("url").takeIf { it.startsWith("https://") }
            val cipher = item.optString("signatureCipher").ifBlank { item.optString("cipher") }
            output += TrailerFormat(
                url = directUrl,
                mimeType = mime.substringBefore(';'),
                codecs = codecs,
                height = height,
                bitrate = item.optInt("bitrate", 0),
                audioTrack = adaptive && mime.startsWith("audio/"),
                requiresSignature = directUrl == null && cipher.isNotBlank()
            )
        }
    }

    private fun parseVideoId(value: String): String {
        val trimmed = value.trim()
        val id = when {
            trimmed.matches(Regex("[A-Za-z0-9_-]{11}")) -> trimmed
            else -> Regex("(?:youtu\\.be/|youtube\\.com/(?:watch\\?v=|embed/|shorts/))([A-Za-z0-9_-]{11})")
                .find(trimmed)?.groupValues?.get(1)
        }
        return id ?: throw ExtractionException("URL ou ID de vídeo YouTube inválido.")
    }

    companion object {
        private const val WEB_USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
        private val defaultClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .callTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }
}

data class TrailerStreams(
    val videoId: String,
    val video: TrailerFormat,
    val audio: TrailerFormat?,
    val durationSeconds: Long
)

data class TrailerFormat(
    val url: String?,
    val mimeType: String,
    val codecs: String,
    val height: Int,
    val bitrate: Int,
    val audioTrack: Boolean,
    val requiresSignature: Boolean
)

class ExtractionException(message: String, cause: Throwable? = null) : IOException(message, cause)
