package com.nextv.weatherclock

import android.content.Context
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Home-only, non-interactive weather/clock content intended to replace the
 * dedicated Home weather/clock slot. It deliberately exposes no clickable/focusable modifier.
 *
 * Required app permission: android.permission.INTERNET.
 * Approximate location is resolved from the public IP; no device location API
 * or location permission is used.
 */
@Composable
fun WeatherClockSlot() {
    val context = LocalContext.current
    val modifier = Modifier
    val textColor = Color.White
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    var weather by remember { mutableStateOf<WeatherReading?>(null) }

    LaunchedEffect(Unit) {
        while (isActive) {
            now = System.currentTimeMillis()
            delay(1_000)
        }
    }

    LaunchedEffect(context.applicationContext) {
        val app = context.applicationContext
        val prefs = app.getSharedPreferences("weather_clock_cache", Context.MODE_PRIVATE)
        val cachedAt = prefs.getLong("weather_cached_at", 0L)
        val cachedLat = prefs.getString("weather_lat", null)?.toDoubleOrNull()
        val cachedLon = prefs.getString("weather_lon", null)?.toDoubleOrNull()
        val cachedTemp = prefs.getString("weather_temp", null)?.toDoubleOrNull()
        val cachedCode = prefs.getInt("weather_code", -1)
        if (cachedLat != null && cachedLon != null && cachedTemp != null && cachedCode >= 0) {
            weather = WeatherReading(cachedTemp, cachedCode)
        }

        var lat = cachedLat
        var lon = cachedLon
        var lastGeoAt = cachedAt
        while (isActive) {
            try {
                if (lat == null || lon == null || System.currentTimeMillis() - lastGeoAt >= GEO_REFRESH_MS) {
                    val location = withTimeoutOrNull(12_000) { withContext(Dispatchers.IO) { resolveIpLocation() } }
                    if (location != null) {
                        lat = location.first
                        lon = location.second
                        lastGeoAt = System.currentTimeMillis()
                        prefs.edit().putString("weather_lat", lat.toString())
                            .putString("weather_lon", lon.toString())
                            .putLong("weather_cached_at", lastGeoAt).apply()
                    }
                }
                if (lat != null && lon != null) {
                    val fresh = withTimeoutOrNull(12_000) {
                        withContext(Dispatchers.IO) { fetchWeather(lat!!, lon!!) }
                    }
                    if (fresh != null) {
                        weather = fresh
                        prefs.edit().putString("weather_temp", fresh.temperatureC.toString())
                            .putInt("weather_code", fresh.code).apply()
                    }
                }
            } catch (_: Exception) {
                // Keep the last valid cached reading; the UI hides if none exists.
            }
            delay(WEATHER_REFRESH_MS)
        }
    }

    val reading = weather
    if (reading != null) {
        WeatherClockDisplay(
            temperature = String.format(Locale.getDefault(), "%.0f°", reading.temperatureC),
            weatherCode = reading.code,
            time = java.text.SimpleDateFormat("HH:mm", Locale.getDefault()).format(java.util.Date(now)),
            modifier = modifier,
            textColor = textColor
        )
    }
}
 
/**
 * Pure presentation layer. This is the only visual output used by WeatherClockSlot
 * and can be previewed independently from IP lookup and network refresh.
 */
@Composable
fun WeatherClockDisplay(
    temperature: String,
    weatherCode: Int,
    time: String,
    modifier: Modifier = Modifier,
    textColor: Color = Color.White
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Text(temperature, color = textColor, fontSize = 15.sp, maxLines = 1)
        WeatherOutlineIcon(code = weatherCode, tint = textColor)
        Text(time, color = textColor, fontSize = 15.sp, maxLines = 1)
    }
}

private data class WeatherReading(val temperatureC: Double, val code: Int)

private const val WEATHER_REFRESH_MS = 30 * 60 * 1000L
private const val GEO_REFRESH_MS = 24 * 60 * 60 * 1000L

private fun resolveIpLocation(): Pair<Double, Double>? {
    val json = httpJson("https://ipapi.co/json/")
    val lat = json.optDouble("latitude", Double.NaN)
    val lon = json.optDouble("longitude", Double.NaN)
    return if (lat.isFinite() && lon.isFinite()) lat to lon else null
}

private fun fetchWeather(latitude: Double, longitude: Double): WeatherReading? {
    val url = "https://api.open-meteo.com/v1/forecast?latitude=$latitude&longitude=$longitude&current=temperature_2m,weather_code"
    val current = httpJson(url).optJSONObject("current") ?: return null
    val temp = current.optDouble("temperature_2m", Double.NaN)
    val code = current.optInt("weather_code", -1)
    return if (temp.isFinite() && code >= 0) WeatherReading(temp, code) else null
}

private fun httpJson(address: String): JSONObject {
    val connection = (URL(address).openConnection() as HttpURLConnection).apply {
        connectTimeout = 8_000
        readTimeout = 8_000
        requestMethod = "GET"
        setRequestProperty("Accept", "application/json")
        setRequestProperty("User-Agent", "NexTV-WeatherClock/1.0")
    }
    return try {
        JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
    } finally {
        connection.disconnect()
    }
}

/** Minimal white outline weather glyph, drawn locally without an icon library. */
@Composable
private fun WeatherOutlineIcon(code: Int, tint: Color) {
    Canvas(Modifier.size(width = 23.dp, height = 20.dp).padding(1.dp)) {
        val w = size.width
        val h = size.height
        val sw = 1.5.dp.toPx()
        val cloud = Path().apply {
            moveTo(w * .18f, h * .72f)
            cubicTo(w * .04f, h * .72f, w * .04f, h * .48f, w * .20f, h * .44f)
            cubicTo(w * .22f, h * .19f, w * .52f, h * .12f, w * .65f, h * .34f)
            cubicTo(w * .88f, h * .29f, w * .98f, h * .48f, w * .88f, h * .64f)
            lineTo(w * .18f, h * .72f)
        }
        drawPath(cloud, tint, style = Stroke(sw, cap = StrokeCap.Round))
        when (code) {
            0, 1 -> {
                drawLine(tint, Offset(w * .78f, h * .10f), Offset(w * .91f, h * .02f), sw)
                drawLine(tint, Offset(w * .91f, h * .10f), Offset(w * .98f, h * .22f), sw)
            }
            in 51..67, in 80..82, in 61..65 -> {
                drawLine(tint, Offset(w * .35f, h * .82f), Offset(w * .30f, h * .98f), sw)
                drawLine(tint, Offset(w * .66f, h * .82f), Offset(w * .61f, h * .98f), sw)
            }
            in 71..77, 85, 86 -> {
                drawLine(tint, Offset(w * .35f, h * .82f), Offset(w * .35f, h * .96f), sw)
                drawLine(tint, Offset(w * .62f, h * .82f), Offset(w * .62f, h * .96f), sw)
            }
            95, 96, 99 -> {
                val bolt = Path().apply {
                    moveTo(w * .57f, h * .72f)
                    lineTo(w * .43f, h * .91f)
                    lineTo(w * .55f, h * .91f)
                    lineTo(w * .48f, h)
                }
                drawPath(bolt, tint, style = Stroke(sw, cap = StrokeCap.Round))
            }
        }
    }
}
