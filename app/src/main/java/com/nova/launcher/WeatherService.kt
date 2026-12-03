package com.nova.launcher

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.roundToInt

data class WeatherInfo(
    val city: String,
    val temperatureC: Int,
    val feelsLikeC: Int,
    val humidityPct: Int,
    val windKmh: Int,
    val description: String,
    val codeLabel: String
)

object WeatherService {
    suspend fun fetchCurrentWeather(): WeatherInfo? = withContext(Dispatchers.IO) {
        try {
            val city = "Gebze"
            val lat = 40.8028
            val lon = 29.4307

            val weatherUrl = "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m,apparent_temperature,relative_humidity_2m,wind_speed_10m,weather_code&timezone=Europe%2FIstanbul"
            val weatherRaw = httpGet(weatherUrl) ?: return@withContext null
            val weatherJson = JSONObject(weatherRaw)
            val current = weatherJson.optJSONObject("current") ?: return@withContext null

            val temp = current.optDouble("temperature_2m", 0.0).roundToInt()
            val feels = current.optDouble("apparent_temperature", temp.toDouble()).roundToInt()
            val humidity = current.optInt("relative_humidity_2m", 65)
            val wind = current.optDouble("wind_speed_10m", 10.0).roundToInt()
            val (desc, tag) = mapWeatherCode(current.optInt("weather_code", 0))
            WeatherInfo(city, temp, feels, humidity, wind, desc, tag)
        } catch (_: Exception) {
            null
        }
    }

    private fun httpGet(urlString: String): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 5000
            }
            if (conn.responseCode == HttpURLConnection.HTTP_OK) {
                conn.inputStream.bufferedReader().use { it.readText() }
            } else {
                null
            }
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    private fun mapWeatherCode(code: Int): Pair<String, String> = when (code) {
        0 -> "Açık" to "AÇIK"
        1, 2 -> "Az Bulutlu" to "AZ BULUT"
        3, 45, 48 -> "Bulutlu" to "BULUTLU"
        51, 53, 55, 61, 63, 65, 80, 81, 82 -> "Yağmurlu" to "YAĞMUR"
        71, 73, 75, 77, 85, 86 -> "Karlı" to "KAR"
        95, 96, 99 -> "Fırtına" to "FIRTINA"
        else -> "Parçalı Bulutlu" to "PARÇALI"
    }
}
