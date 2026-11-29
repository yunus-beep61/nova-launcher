package com.nova.launcher

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class TvAppInfo(val label: String, val packageName: String, val icon: ImageBitmap?, val isTvApp: Boolean, val isFeatured: Boolean = false)

class AppRepository(private val context: Context) {
    private val featuredKeywords = listOf("youtube", "netflix", "amazon.avod", "primevideo", "disney", "spotify", "kodi", "stremio", "vlc", "iptv", "tivimate", "exxen", "blutv", "gain", "tod", "bein", "tabii", "plex")

    suspend fun loadInstalledApps(): List<TvAppInfo> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val self = context.packageName
        val appMap = LinkedHashMap<String, TvAppInfo>()
        for (info in pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER), 0)) {
            val pkg = info.activityInfo.packageName
            if (pkg != self && !appMap.containsKey(pkg)) appMap[pkg] = TvAppInfo(info.loadLabel(pm).toString(), pkg, loadIcon(pm, pkg), true, isFeatured(pkg))
        }
        for (info in pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)) {
            val pkg = info.activityInfo.packageName
            if (pkg != self && !appMap.containsKey(pkg)) appMap[pkg] = TvAppInfo(info.loadLabel(pm).toString(), pkg, loadIcon(pm, pkg), false, isFeatured(pkg))
        }
        appMap.values.sortedBy { it.label.lowercase() }
    }

    private fun isFeatured(pkg: String) = featuredKeywords.any { pkg.lowercase().contains(it) }

    fun launchApp(packageName: String): Boolean {
        val intent = context.packageManager.getLeanbackLaunchIntentForPackage(packageName) ?: context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        return true
    }

    private fun loadIcon(pm: PackageManager, pkg: String): ImageBitmap? = try { toBitmap(pm.getApplicationIcon(pkg), 128).asImageBitmap() } catch (_: Exception) { null }

    private fun toBitmap(d: Drawable, s: Int): Bitmap {
        if (d is BitmapDrawable && d.bitmap != null) return Bitmap.createScaledBitmap(d.bitmap, s, s, true)
        return Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888).also { d.setBounds(0, 0, s, s); d.draw(Canvas(it)) }
    }
}
