package com.nova.launcher

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.Collections

data class TvAppInfo(
    val label: String,
    val packageName: String,
    val icon: Drawable?,
    val isTvApp: Boolean,
    val isFeatured: Boolean = false,
    val isPinned: Boolean = false,
    val isHidden: Boolean = false,
    val group: String = "Genel",
    val lastUsedAt: Long = 0L
)

data class RunningAppEntry(
    val label: String,
    val packageName: String,
    val icon: Drawable?,
    val importanceLabel: String,
    val lastUsedAt: Long
)

class AppRepository(private val context: Context) {

    private val prefs = context.getSharedPreferences("nova_launcher_prefs", Context.MODE_PRIVATE)

    private val featuredKeywords = listOf(
        "youtube", "netflix", "amazon.avod", "primevideo", "disney",
        "spotify", "exxen", "bein", "tod", "tivibu", "blutv",
        "gain", "tabii", "trt", "kodi", "stremio", "vlc", "iptv", "plex"
    )

    fun getSelectedLocation(): CityLocation =
        CityLocation.byId(prefs.getString("selected_location_id", CityLocation.DEFAULT.id))

    fun setSelectedLocation(location: CityLocation) {
        prefs.edit().putString("selected_location_id", location.id).apply()
    }

    fun getPinnedOrder(): List<String> {
        val raw = prefs.getString("pinned_order_csv", null)
        if (raw != null) {
            return raw.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        }
        return prefs.getStringSet("pinned_packages", emptySet())?.toList().orEmpty()
    }

    private fun savePinnedOrder(list: List<String>) {
        prefs.edit()
            .putString("pinned_order_csv", list.joinToString(","))
            .putStringSet("pinned_packages", list.toSet())
            .apply()
    }

    fun getPinnedPackages(): Set<String> = getPinnedOrder().toSet()

    fun movePinnedApp(packageName: String, delta: Int): Boolean {
        val list = getPinnedOrder().toMutableList()
        val idx = list.indexOf(packageName)
        if (idx == -1) return false
        val target = (idx + delta).coerceIn(0, list.lastIndex)
        if (target == idx) return false
        Collections.swap(list, idx, target)
        savePinnedOrder(list)
        return true
    }

    fun getHiddenPackages(): Set<String> =
        prefs.getStringSet("hidden_packages", emptySet())?.toSet() ?: emptySet()

    fun isKidsModeEnabled(): Boolean = prefs.getBoolean("kids_mode", false)
    fun setKidsModeEnabled(enabled: Boolean) { prefs.edit().putBoolean("kids_mode", enabled).apply() }

    fun isAutoThemeEnabled(): Boolean = prefs.getBoolean("auto_theme", false)
    fun setAutoThemeEnabled(enabled: Boolean) { prefs.edit().putBoolean("auto_theme", enabled).apply() }

    fun isAdaptiveAmbientEnabled(): Boolean = prefs.getBoolean("adaptive_ambient", true)
    fun setAdaptiveAmbientEnabled(enabled: Boolean) { prefs.edit().putBoolean("adaptive_ambient", enabled).apply() }

    fun isWallpaperSlideshowEnabled(): Boolean = prefs.getBoolean("wallpaper_slideshow", false)
    fun setWallpaperSlideshowEnabled(enabled: Boolean) { prefs.edit().putBoolean("wallpaper_slideshow", enabled).apply() }

    fun isEveningDimEnabled(): Boolean = prefs.getBoolean("evening_dim", true)
    fun setEveningDimEnabled(enabled: Boolean) { prefs.edit().putBoolean("evening_dim", enabled).apply() }

    fun isPrayerAlertEnabled(): Boolean = prefs.getBoolean("prayer_alert", true)
    fun setPrayerAlertEnabled(enabled: Boolean) { prefs.edit().putBoolean("prayer_alert", enabled).apply() }

    fun getSavedThemeIndex(): Int = prefs.getInt("theme_preset_index", 0)
    fun setSavedThemeIndex(index: Int) { prefs.edit().putInt("theme_preset_index", index).apply() }

    fun getSavedWallpaperIndex(): Int = prefs.getInt("wallpaper_scene_index", 1)
    fun setSavedWallpaperIndex(index: Int) { prefs.edit().putInt("wallpaper_scene_index", index).apply() }

    fun getIconSizePreset(): Int = prefs.getInt("icon_size_preset", 1).coerceIn(0, 2)
    fun setIconSizePreset(preset: Int) { prefs.edit().putInt("icon_size_preset", preset.coerceIn(0, 2)).apply() }

    fun getClockStylePreset(): Int = prefs.getInt("clock_style_preset", 0).coerceIn(0, 2)
    fun setClockStylePreset(preset: Int) { prefs.edit().putInt("clock_style_preset", preset.coerceIn(0, 2)).apply() }

    fun getWeatherStylePreset(): Int = prefs.getInt("weather_style_preset", 0).coerceIn(0, 2)
    fun setWeatherStylePreset(preset: Int) { prefs.edit().putInt("weather_style_preset", preset.coerceIn(0, 2)).apply() }

    fun getAppGroup(packageName: String): String =
        prefs.getString("group_$packageName", "Medya") ?: "Medya"

    fun setAppGroup(packageName: String, group: String) {
        prefs.edit().putString("group_$packageName", group).apply()
    }

    fun getLastUsed(packageName: String): Long =
        prefs.getLong("last_used_$packageName", 0L)

    fun recordLaunch(packageName: String) {
        prefs.edit().putLong("last_used_$packageName", System.currentTimeMillis()).apply()
    }

    fun togglePin(packageName: String): Boolean {
        val current = getPinnedOrder().toMutableList()
        val nowPinned = if (current.contains(packageName)) {
            current.remove(packageName)
            false
        } else {
            current.add(packageName)
            true
        }
        savePinnedOrder(current)
        return nowPinned
    }

    fun toggleHidden(packageName: String): Boolean {
        val current = getHiddenPackages().toMutableSet()
        val nowHidden = if (current.contains(packageName)) {
            current.remove(packageName)
            false
        } else {
            current.add(packageName)
            true
        }
        prefs.edit().putStringSet("hidden_packages", current).apply()
        return nowHidden
    }

    fun clearHiddenPackages() {
        prefs.edit().remove("hidden_packages").apply()
    }

    fun exportBackupJson(): String {
        val root = JSONObject()
        root.put("version", "6.8.0-Pro")
        root.put("locationId", getSelectedLocation().id)
        root.put("kidsMode", isKidsModeEnabled())
        root.put("autoTheme", isAutoThemeEnabled())
        root.put("adaptiveAmbient", isAdaptiveAmbientEnabled())
        root.put("wallpaperSlideshow", isWallpaperSlideshowEnabled())
        root.put("eveningDim", isEveningDimEnabled())
        root.put("prayerAlert", isPrayerAlertEnabled())
        root.put("themeIndex", getSavedThemeIndex())
        root.put("wallpaperIndex", getSavedWallpaperIndex())
        root.put("iconSizePreset", getIconSizePreset())
        root.put("clockStylePreset", getClockStylePreset())
        root.put("weatherStylePreset", getWeatherStylePreset())
        root.put("pinned", JSONArray(getPinnedOrder()))
        root.put("hidden", JSONArray(getHiddenPackages().toList()))
        val groupsObj = JSONObject()
        for ((k, v) in prefs.all) {
            if (k.startsWith("group_") && v is String) {
                groupsObj.put(k.removePrefix("group_"), v)
            }
        }
        root.put("groups", groupsObj)
        return root.toString(2)
    }

    fun importBackupJson(raw: String): Boolean {
        return try {
            val root = JSONObject(raw)
            val editor = prefs.edit()
            editor.putString("selected_location_id", root.optString("locationId", CityLocation.DEFAULT.id))
            editor.putBoolean("kids_mode", root.optBoolean("kidsMode", false))
            editor.putBoolean("auto_theme", root.optBoolean("autoTheme", false))
            editor.putBoolean("adaptive_ambient", root.optBoolean("adaptiveAmbient", true))
            editor.putBoolean("wallpaper_slideshow", root.optBoolean("wallpaperSlideshow", false))
            editor.putBoolean("evening_dim", root.optBoolean("eveningDim", true))
            editor.putBoolean("prayer_alert", root.optBoolean("prayerAlert", true))
            editor.putInt("theme_preset_index", root.optInt("themeIndex", 0))
            editor.putInt("wallpaper_scene_index", root.optInt("wallpaperIndex", 1))
            editor.putInt("icon_size_preset", root.optInt("iconSizePreset", 1).coerceIn(0, 2))
            editor.putInt("clock_style_preset", root.optInt("clockStylePreset", 0).coerceIn(0, 2))
            editor.putInt("weather_style_preset", root.optInt("weatherStylePreset", 0).coerceIn(0, 2))

            val pinnedArr = root.optJSONArray("pinned") ?: JSONArray()
            val pinnedList = mutableListOf<String>()
            for (i in 0 until pinnedArr.length()) pinnedList.add(pinnedArr.getString(i))
            editor.putString("pinned_order_csv", pinnedList.joinToString(","))
            editor.putStringSet("pinned_packages", pinnedList.toSet())

            val hiddenArr = root.optJSONArray("hidden") ?: JSONArray()
            val hiddenSet = mutableSetOf<String>()
            for (i in 0 until hiddenArr.length()) hiddenSet.add(hiddenArr.getString(i))
            editor.putStringSet("hidden_packages", hiddenSet)

            val groupsObj = root.optJSONObject("groups")
            if (groupsObj != null) {
                val keys = groupsObj.keys()
                while (keys.hasNext()) {
                    val pkg = keys.next()
                    editor.putString("group_$pkg", groupsObj.getString(pkg))
                }
            }
            editor.apply()
            true
        } catch (_: Exception) {
            false
        }
    }

    suspend fun loadInstalledApps(includeHidden: Boolean = false): List<TvAppInfo> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val self = context.packageName
        val pinnedOrder = getPinnedOrder()
        val pinnedSet = pinnedOrder.toSet()
        val hidden = getHiddenPackages()
        val kidsMode = isKidsModeEnabled()
        val appMap = LinkedHashMap<String, TvAppInfo>()

        fun addFromIntent(intent: Intent, isTv: Boolean) {
            for (info in pm.queryIntentActivities(intent, 0)) {
                val pkg = info.activityInfo.packageName
                if (pkg != self && !appMap.containsKey(pkg)) {
                    val isHide = pkg in hidden
                    if (!includeHidden && isHide) continue
                    val isPin = pkg in pinnedSet
                    if (kidsMode && !isPin) continue
                    val icon = try { pm.getApplicationIcon(pkg) } catch (_: Exception) { null }
                    appMap[pkg] = TvAppInfo(
                        label = info.loadLabel(pm).toString(),
                        packageName = pkg,
                        icon = icon,
                        isTvApp = isTv,
                        isFeatured = isFeatured(pkg) || isPin,
                        isPinned = isPin,
                        isHidden = isHide,
                        group = getAppGroup(pkg),
                        lastUsedAt = getLastUsed(pkg)
                    )
                }
            }
        }

        addFromIntent(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER), true)
        addFromIntent(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), false)

        appMap.values.sortedWith(
            compareByDescending<TvAppInfo> { it.isPinned }
                .thenBy { if (it.isPinned) pinnedOrder.indexOf(it.packageName).coerceAtLeast(0) else Int.MAX_VALUE }
                .thenBy { it.label.lowercase() }
        )
    }

    fun getRunningApps(): List<RunningAppEntry> {
        val pm = context.packageManager
        val self = context.packageName
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        @Suppress("DEPRECATION")
        val runningProcs = am?.runningAppProcesses.orEmpty()

        val pkgImportance = LinkedHashMap<String, String>()
        for (proc in runningProcs) {
            val impLabel = when (proc.importance) {
                ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND,
                ActivityManager.RunningAppProcessInfo.IMPORTANCE_TOP_SLEEPING -> "Ön Plan"
                ActivityManager.RunningAppProcessInfo.IMPORTANCE_VISIBLE -> "Görünür"
                ActivityManager.RunningAppProcessInfo.IMPORTANCE_SERVICE -> "Arka Plan Servisi"
                else -> "Çalışıyor"
            }
            for (pkg in proc.pkgList.orEmpty()) {
                if (pkg != self && !pkgImportance.containsKey(pkg)) {
                    pkgImportance[pkg] = impLabel
                }
            }
        }

        val results = mutableListOf<RunningAppEntry>()
        val seen = HashSet<String>()

        for ((pkg, impLabel) in pkgImportance) {
            val launchIntent = pm.getLeanbackLaunchIntentForPackage(pkg) ?: pm.getLaunchIntentForPackage(pkg)
            if (launchIntent != null) {
                val appInfo = try { pm.getApplicationInfo(pkg, 0) } catch (_: Exception) { null }
                val label = appInfo?.loadLabel(pm)?.toString() ?: pkg
                val icon = try { pm.getApplicationIcon(pkg) } catch (_: Exception) { null }
                results.add(RunningAppEntry(label, pkg, icon, impLabel, getLastUsed(pkg)))
                seen.add(pkg)
            }
        }

        val dayAgo = System.currentTimeMillis() - 24L * 3600L * 1000L
        for ((k, v) in prefs.all) {
            if (k.startsWith("last_used_") && v is Long && v >= dayAgo) {
                val pkg = k.removePrefix("last_used_")
                if (pkg != self && pkg !in seen) {
                    val launchIntent = pm.getLeanbackLaunchIntentForPackage(pkg) ?: pm.getLaunchIntentForPackage(pkg)
                    if (launchIntent != null) {
                        val appInfo = try { pm.getApplicationInfo(pkg, 0) } catch (_: Exception) { null }
                        val label = appInfo?.loadLabel(pm)?.toString() ?: pkg
                        val icon = try { pm.getApplicationIcon(pkg) } catch (_: Exception) { null }
                        results.add(RunningAppEntry(label, pkg, icon, "Son Kullanılan", v))
                        seen.add(pkg)
                    }
                }
            }
        }

        return results.sortedByDescending { it.lastUsedAt }
    }

    fun closeBackgroundApp(packageName: String): Boolean {
        return try {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            am?.killBackgroundProcesses(packageName)
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun isFeatured(pkg: String) = featuredKeywords.any { pkg.lowercase().contains(it) }

    fun launchApp(packageName: String): Boolean {
        val pm = context.packageManager
        val intent = pm.getLeanbackLaunchIntentForPackage(packageName)
            ?: pm.getLaunchIntentForPackage(packageName)
            ?: return false
        recordLaunch(packageName)
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        return true
    }
}
