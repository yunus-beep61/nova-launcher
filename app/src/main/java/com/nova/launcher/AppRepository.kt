package com.nova.launcher

import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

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

class AppRepository(private val context: Context) {

    private val prefs = context.getSharedPreferences("nova_launcher_prefs", Context.MODE_PRIVATE)

    private val featuredKeywords = listOf(
        "youtube", "netflix", "amazon.avod", "primevideo", "disney",
        "spotify", "exxen", "bein", "tod", "tivibu", "blutv",
        "gain", "tabii", "trt", "kodi", "stremio", "vlc", "iptv", "plex"
    )

    fun getPinnedPackages(): Set<String> =
        prefs.getStringSet("pinned_packages", emptySet())?.toSet() ?: emptySet()

    fun getHiddenPackages(): Set<String> =
        prefs.getStringSet("hidden_packages", emptySet())?.toSet() ?: emptySet()

    fun isKidsModeEnabled(): Boolean = prefs.getBoolean("kids_mode", false)
    fun setKidsModeEnabled(enabled: Boolean) { prefs.edit().putBoolean("kids_mode", enabled).apply() }

    fun isAutoThemeEnabled(): Boolean = prefs.getBoolean("auto_theme", false)
    fun setAutoThemeEnabled(enabled: Boolean) { prefs.edit().putBoolean("auto_theme", enabled).apply() }

    fun isAdaptiveAmbientEnabled(): Boolean = prefs.getBoolean("adaptive_ambient", true)
    fun setAdaptiveAmbientEnabled(enabled: Boolean) { prefs.edit().putBoolean("adaptive_ambient", enabled).apply() }

    fun getSavedThemeIndex(): Int = prefs.getInt("theme_preset_index", 0)
    fun setSavedThemeIndex(index: Int) { prefs.edit().putInt("theme_preset_index", index).apply() }

    fun getSavedWallpaperIndex(): Int = prefs.getInt("wallpaper_scene_index", 1)
    fun setSavedWallpaperIndex(index: Int) { prefs.edit().putInt("wallpaper_scene_index", index).apply() }

    // 0: Küçük (8 sütun / 54dp), 1: Orta (7 sütun / 64dp), 2: Büyük (6 sütun / 74dp)
    fun getIconSizePreset(): Int = prefs.getInt("icon_size_preset", 1).coerceIn(0, 2)
    fun setIconSizePreset(preset: Int) { prefs.edit().putInt("icon_size_preset", preset.coerceIn(0, 2)).apply() }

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
        val current = getPinnedPackages().toMutableSet()
        val nowPinned = if (current.contains(packageName)) {
            current.remove(packageName)
            false
        } else {
            current.add(packageName)
            true
        }
        prefs.edit().putStringSet("pinned_packages", current).apply()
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
        root.put("version", "6.5.0-Premium")
        root.put("kidsMode", isKidsModeEnabled())
        root.put("autoTheme", isAutoThemeEnabled())
        root.put("adaptiveAmbient", isAdaptiveAmbientEnabled())
        root.put("themeIndex", getSavedThemeIndex())
        root.put("wallpaperIndex", getSavedWallpaperIndex())
        root.put("iconSizePreset", getIconSizePreset())
        root.put("pinned", JSONArray(getPinnedPackages().toList()))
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
            editor.putBoolean("kids_mode", root.optBoolean("kidsMode", false))
            editor.putBoolean("autoTheme", root.optBoolean("autoTheme", false))
            editor.putBoolean("adaptiveAmbient", root.optBoolean("adaptiveAmbient", true))
            editor.putInt("theme_preset_index", root.optInt("themeIndex", 0))
            editor.putInt("wallpaper_scene_index", root.optInt("wallpaperIndex", 1))
            editor.putInt("icon_size_preset", root.optInt("iconSizePreset", 1).coerceIn(0, 2))

            val pinnedArr = root.optJSONArray("pinned") ?: JSONArray()
            val pinnedSet = mutableSetOf<String>()
            for (i in 0 until pinnedArr.length()) pinnedSet.add(pinnedArr.getString(i))
            editor.putStringSet("pinned_packages", pinnedSet)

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
        val pinned = getPinnedPackages()
        val hidden = getHiddenPackages()
        val kidsMode = isKidsModeEnabled()
        val appMap = LinkedHashMap<String, TvAppInfo>()

        fun addFromIntent(intent: Intent, isTv: Boolean) {
            for (info in pm.queryIntentActivities(intent, 0)) {
                val pkg = info.activityInfo.packageName
                if (pkg != self && !appMap.containsKey(pkg)) {
                    val isHide = pkg in hidden
                    if (!includeHidden && isHide) continue
                    val isPin = pkg in pinned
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
                .thenBy { it.label.lowercase() }
        )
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
