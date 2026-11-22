package app.nextgen.lab

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class EpgChannel(val id: String, val name: String, val icon: String = "")
data class EpgProgram(val channelId: String, val title: String, val description: String, val start: Long, val stop: Long)
data class EpgData(val channels: List<EpgChannel>, val programs: List<EpgProgram>) {
    fun nowNext(channelId: String, at: Long = System.currentTimeMillis()): Pair<EpgProgram?, EpgProgram?> {
        val ordered = programs.asSequence().filter { it.channelId == channelId }.sortedBy { it.start }.toList()
        return ordered.firstOrNull { at >= it.start && at < it.stop } to ordered.firstOrNull { it.start > at }
    }
}

object EpgRepository {
    suspend fun load(xmltvUrl: String): EpgData = withContext(Dispatchers.IO) {
        val connection = URL(xmltvUrl).openConnection() as HttpURLConnection
        connection.connectTimeout = 15000
        connection.readTimeout = 45000
        connection.setRequestProperty("User-Agent", "NextGenLab")
        try {
            if (connection.responseCode !in 200..299) throw IllegalStateException("Erro ao carregar EPG: HTTP ${connection.responseCode}")
            connection.inputStream.use { parse(it) }
        } finally { connection.disconnect() }
    }

    fun parse(input: java.io.InputStream): EpgData {
        val factory = XmlPullParserFactory.newInstance()
        factory.isNamespaceAware = false
        val parser = factory.newPullParser()
        parser.setInput(input, "UTF-8")
        val channels = mutableListOf<EpgChannel>()
        val programs = mutableListOf<EpgProgram>()
        var event = parser.eventType
        var channelId = ""
        var channelName = ""
        var channelIcon = ""
        var programChannel = ""
        var programStart = 0L
        var programStop = 0L
        var programTitle = ""
        var programDescription = ""
        var capture = ""
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name.lowercase(Locale.ROOT)) {
                    "channel" -> { channelId = parser.getAttributeValue(null, "id").orEmpty(); channelName = ""; channelIcon = "" }
                    "display-name" -> capture = "channel-name"
                    "icon" -> if (channelId.isNotEmpty()) channelIcon = parser.getAttributeValue(null, "src").orEmpty()
                    "programme" -> {
                        programChannel = parser.getAttributeValue(null, "channel").orEmpty()
                        programStart = parseXmltvTime(parser.getAttributeValue(null, "start").orEmpty())
                        programStop = parseXmltvTime(parser.getAttributeValue(null, "stop").orEmpty())
                        programTitle = ""; programDescription = ""
                    }
                    "title" -> capture = "programme-title"
                    "desc" -> capture = "programme-description"
                }
                XmlPullParser.TEXT -> when (capture) {
                    "channel-name" -> channelName += parser.text
                    "programme-title" -> programTitle += parser.text
                    "programme-description" -> programDescription += parser.text
                }
                XmlPullParser.END_TAG -> when (parser.name.lowercase(Locale.ROOT)) {
                    "channel" -> if (channelId.isNotBlank()) channels.add(EpgChannel(channelId, channelName.trim().ifBlank { channelId }, channelIcon))
                    "programme" -> if (programChannel.isNotBlank() && programStart > 0L && programStop > programStart && programTitle.isNotBlank()) {
                        programs.add(EpgProgram(programChannel, programTitle.trim(), programDescription.trim(), programStart, programStop))
                    }
                    "display-name", "title", "desc" -> capture = ""
                }
            }
            event = parser.next()
        }
        return EpgData(channels, programs)
    }

    private fun parseXmltvTime(value: String): Long {
        if (value.isBlank()) return 0L
        val formats = listOf("yyyyMMddHHmmss Z", "yyyyMMddHHmm Z", "yyyyMMddHHmmss")
        for (pattern in formats) {
            try {
                val formatter = SimpleDateFormat(pattern, Locale.US)
                if (!pattern.contains("Z")) formatter.timeZone = TimeZone.getTimeZone("UTC")
                formatter.isLenient = false
                return formatter.parse(value.trim())?.time ?: 0L
            } catch (_: Exception) { }
        }
        return 0L
    }
}
