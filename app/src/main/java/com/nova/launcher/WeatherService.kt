package com.nova.launcher

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.roundToInt

enum class WeatherConditionKind {
    CLEAR,
    PARTLY_CLOUDY,
    CLOUDY,
    RAIN,
    SNOW,
    STORM
}

data class WeatherInfo(
    val city: String,
    val temperatureC: Int,
    val feelsLikeC: Int,
    val humidityPct: Int,
    val windKmh: Int,
    val description: String,
    val codeLabel: String,
    val kind: WeatherConditionKind = WeatherConditionKind.CLOUDY
)

object WeatherService {
    suspend fun fetchCurrentWeather(location: CityLocation = CityLocation.DEFAULT): WeatherInfo? = withContext(Dispatchers.IO) {
        try {
            val weatherUrl = "https://api.open-meteo.com/v1/forecast?latitude=${location.lat}&longitude=${location.lon}&current=temperature_2m,apparent_temperature,relative_humidity_2m,wind_speed_10m,weather_code&timezone=Europe%2FIstanbul"
            val weatherRaw = httpGet(weatherUrl) ?: return@withContext null
            val weatherJson = JSONObject(weatherRaw)
            val current = weatherJson.optJSONObject("current") ?: return@withContext null

            val temp = current.optDouble("temperature_2m", 0.0).roundToInt()
            val feels = current.optDouble("apparent_temperature", temp.toDouble()).roundToInt()
            val humidity = current.optInt("relative_humidity_2m", 65)
            val wind = current.optDouble("wind_speed_10m", 10.0).roundToInt()
            val code = current.optInt("weather_code", 0)
            val (desc, tag) = mapWeatherCode(code)
            val kind = mapWeatherKind(code)
            WeatherInfo(location.displayName, temp, feels, humidity, wind, desc, tag, kind)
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

    private fun mapWeatherKind(code: Int): WeatherConditionKind = when (code) {
        0 -> WeatherConditionKind.CLEAR
        1, 2 -> WeatherConditionKind.PARTLY_CLOUDY
        3, 45, 48 -> WeatherConditionKind.CLOUDY
        51, 53, 55, 61, 63, 65, 80, 81, 82 -> WeatherConditionKind.RAIN
        71, 73, 75, 77, 85, 86 -> WeatherConditionKind.SNOW
        95, 96, 99 -> WeatherConditionKind.STORM
        else -> WeatherConditionKind.PARTLY_CLOUDY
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
