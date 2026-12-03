package com.nova.launcher

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class PrayerSchedule(
    val district: String,
    val dateKey: String,
    val imsak: String,
    val gunes: String,
    val ogle: String,
    val ikindi: String,
    val aksam: String,
    val yatsi: String
)

data class NextPrayerStatus(
    val currentLabel: String,
    val nextName: String,
    val nextTime: String,
    val countdownText: String
)

object PrayerTimesService {

    // Gebze, Kocaeli — Diyanet İşleri Başkanlığı (Method 13) vakitleri
    private const val GEBZE_LAT = 40.8028
    private const val GEBZE_LON = 29.4307

    suspend fun getGebzePrayerTimes(context: Context): PrayerSchedule? = withContext(Dispatchers.IO) {
        val prefs = context.getSharedPreferences("nova_prayer_cache", Context.MODE_PRIVATE)
        val todayKey = SimpleDateFormat("dd-MM-yyyy", Locale.US).format(Date())

        val cachedDate = prefs.getString("date_key", null)
        if (cachedDate == todayKey) {
            val imsak = prefs.getString("imsak", null)
            val gunes = prefs.getString("gunes", null)
            val ogle = prefs.getString("ogle", null)
            val ikindi = prefs.getString("ikindi", null)
            val aksam = prefs.getString("aksam", null)
            val yatsi = prefs.getString("yatsi", null)
            if (imsak != null && gunes != null && ogle != null && ikindi != null && aksam != null && yatsi != null) {
                return@withContext PrayerSchedule("Gebze", todayKey, imsak, gunes, ogle, ikindi, aksam, yatsi)
            }
        }

        try {
            val url = "https://api.aladhan.com/v1/timings/$todayKey?latitude=$GEBZE_LAT&longitude=$GEBZE_LON&method=13"
            val raw = httpGet(url) ?: return@withContext loadFallbackCache(prefs)
            val root = JSONObject(raw)
            val timings = root.optJSONObject("data")?.optJSONObject("timings")
                ?: return@withContext loadFallbackCache(prefs)

            val imsak = cleanTime(timings.optString("Fajr", "06:34"))
            val gunes = cleanTime(timings.optString("Sunrise", "08:04"))
            val ogle = cleanTime(timings.optString("Dhuhr", "13:02"))
            val ikindi = cleanTime(timings.optString("Asr", "15:31"))
            val aksam = cleanTime(timings.optString("Maghrib", "17:48"))
            val yatsi = cleanTime(timings.optString("Isha", "19:13"))

            prefs.edit()
                .putString("date_key", todayKey)
                .putString("imsak", imsak)
                .putString("gunes", gunes)
                .putString("ogle", ogle)
                .putString("ikindi", ikindi)
                .putString("aksam", aksam)
                .putString("yatsi", yatsi)
                .apply()

            PrayerSchedule("Gebze", todayKey, imsak, gunes, ogle, ikindi, aksam, yatsi)
        } catch (_: Exception) {
            loadFallbackCache(prefs)
        }
    }

    private fun loadFallbackCache(prefs: android.content.SharedPreferences): PrayerSchedule? {
        val dateKey = prefs.getString("date_key", "") ?: ""
        val imsak = prefs.getString("imsak", null) ?: return null
        val gunes = prefs.getString("gunes", null) ?: return null
        val ogle = prefs.getString("ogle", null) ?: return null
        val ikindi = prefs.getString("ikindi", null) ?: return null
        val aksam = prefs.getString("aksam", null) ?: return null
        val yatsi = prefs.getString("yatsi", null) ?: return null
        return PrayerSchedule("Gebze", dateKey, imsak, gunes, ogle, ikindi, aksam, yatsi)
    }

    private fun cleanTime(raw: String): String =
        raw.substringBefore(" ").trim().take(5)

    fun computeNextPrayer(schedule: PrayerSchedule, now: Calendar = Calendar.getInstance()): NextPrayerStatus {
        val entries = listOf(
            "İmsak" to schedule.imsak,
            "Güneş" to schedule.gunes,
            "Öğle" to schedule.ogle,
            "İkindi" to schedule.ikindi,
            "Akşam" to schedule.aksam,
            "Yatsı" to schedule.yatsi
        )

        val nowSec = now.get(Calendar.HOUR_OF_DAY) * 3600 +
            now.get(Calendar.MINUTE) * 60 +
            now.get(Calendar.SECOND)

        var activeName = "Yatsı"
        for ((name, timeStr) in entries) {
            val targetSec = parseSeconds(timeStr)
            if (nowSec < targetSec) {
                val diff = targetSec - nowSec
                return NextPrayerStatus(
                    currentLabel = activeName,
                    nextName = name,
                    nextTime = timeStr,
                    countdownText = formatDuration(diff)
                )
            }
            activeName = name
        }

        val tomorrowImsakSec = parseSeconds(schedule.imsak) + 24 * 3600
        val diff = tomorrowImsakSec - nowSec
        return NextPrayerStatus(
            currentLabel = "Yatsı",
            nextName = "İmsak",
            nextTime = schedule.imsak,
            countdownText = formatDuration(diff)
        )
    }

    private fun parseSeconds(hhmm: String): Int {
        val parts = hhmm.split(":")
        val h = parts.getOrNull(0)?.toIntOrNull() ?: 0
        val m = parts.getOrNull(1)?.toIntOrNull() ?: 0
        return h * 3600 + m * 60
    }

    private fun formatDuration(totalSeconds: Int): String {
        val safe = totalSeconds.coerceAtLeast(0)
        val h = safe / 3600
        val m = (safe % 3600) / 60
        val s = safe % 60
        return if (h > 0) {
            String.format(Locale.US, "%d sa %02d dk", h, m)
        } else {
            String.format(Locale.US, "%02d dk %02d sn", m, s)
        }
    }

    private fun httpGet(urlString: String): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                connectTimeout = 6000
                readTimeout = 6000
                setRequestProperty("User-Agent", "NovaLauncherTurkiye/6.2")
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
}
