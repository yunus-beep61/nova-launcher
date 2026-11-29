package com.nova.launcher

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.ui.graphics.vector.ImageVector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.roundToInt

data class WeatherInfo(val city: String, val temperatureC: Int, val description: String, val icon: ImageVector)

object WeatherService {
    suspend fun fetchCurrentWeather(): WeatherInfo? = withContext(Dispatchers.IO) {
        try {
            val geoJson = JSONObject(httpGet("https://ipwho.is/") ?: return@withContext null)
            if (!geoJson.optBoolean("success", false)) return@withContext null
            val city = geoJson.optString("city", "Türkiye").ifBlank { "Türkiye" }
            val lat = geoJson.optDouble("latitude", 40.7654)
            val lon = geoJson.optDouble("longitude", 29.9408)
            val weatherJson = JSONObject(httpGet("https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m,weather_code&timezone=auto") ?: return@withContext null)
            val current = weatherJson.optJSONObject("current") ?: return@withContext null
            val temp = current.optDouble("temperature_2m", 0.0).roundToInt()
            val (desc, icon) = mapWeatherCode(current.optInt("weather_code", 0))
            WeatherInfo(city, temp, desc, icon)
        } catch (_: Exception) { null }
    }

    private fun httpGet(urlString: String): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlString).openConnection() as HttpURLConnection).apply { connectTimeout = 5000; readTimeout = 5000 }
            if (conn.responseCode == HttpURLConnection.HTTP_OK) conn.inputStream.bufferedReader().use { it.readText() } else null
        } catch (_: Exception) { null } finally { conn?.disconnect() }
    }

    private fun mapWeatherCode(code: Int): Pair<String, ImageVector> = when (code) {
        0 -> "Açık" to Icons.Rounded.WbSunny
        1, 2 -> "Az Bulutlu" to Icons.Rounded.WbSunny
        3, 45, 48 -> "Bulutlu" to Icons.Rounded.Cloud
        51, 53, 55, 61, 63, 65, 80, 81, 82 -> "Yağmurlu" to Icons.Rounded.WaterDrop
        71, 73, 75, 77, 85, 86 -> "Karlı" to Icons.Rounded.AcUnit
        95, 96, 99 -> "Fırtına" to Icons.Rounded.Thunderstorm
        else -> "Parçalı Bulutlu" to Icons.Rounded.Cloud
    }
}
