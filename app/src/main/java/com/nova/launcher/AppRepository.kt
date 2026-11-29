package com.nova.launcher

import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class TvAppInfo(
    val label: String,
    val packageName: String,
    val icon: Drawable?,
    val isTvApp: Boolean,
    val isFeatured: Boolean = false
)

class AppRepository(private val context: Context) {
    private val featuredKeywords = listOf(
        "youtube", "netflix", "amazon.avod", "primevideo", "disney",
        "spotify", "kodi", "stremio", "vlc", "iptv", "tivimate",
        "exxen", "blutv", "gain", "tod", "bein", "tabii", "plex"
    )

    suspend fun loadInstalledApps(): List<TvAppInfo> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val self = context.packageName
        val appMap = LinkedHashMap<String, TvAppInfo>()

        val leanbackIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)
        for (info in pm.queryIntentActivities(leanbackIntent, 0)) {
            val pkg = info.activityInfo.packageName
            if (pkg != self && !appMap.containsKey(pkg)) {
                val icon = try { pm.getApplicationIcon(pkg) } catch (_: Exception) { null }
                appMap[pkg] = TvAppInfo(
                    label = info.loadLabel(pm).toString(),
                    packageName = pkg,
                    icon = icon,
                    isTvApp = true,
                    isFeatured = isFeatured(pkg)
                )
            }
        }

        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        for (info in pm.queryIntentActivities(launcherIntent, 0)) {
            val pkg = info.activityInfo.packageName
            if (pkg != self && !appMap.containsKey(pkg)) {
                val icon = try { pm.getApplicationIcon(pkg) } catch (_: Exception) { null }
                appMap[pkg] = TvAppInfo(
                    label = info.loadLabel(pm).toString(),
                    packageName = pkg,
                    icon = icon,
                    isTvApp = false,
                    isFeatured = isFeatured(pkg)
                )
            }
        }

        appMap.values.sortedBy { it.label.lowercase() }
    }

    private fun isFeatured(pkg: String) = featuredKeywords.any { pkg.lowercase().contains(it) }

    fun launchApp(packageName: String): Boolean {
        val pm = context.packageManager
        val intent = pm.getLeanbackLaunchIntentForPackage(packageName)
            ?: pm.getLaunchIntentForPackage(packageName)
            ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        return true
    }
}
