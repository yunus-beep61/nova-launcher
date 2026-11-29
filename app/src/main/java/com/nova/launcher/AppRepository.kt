package com.nova.launcher

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class TvAppInfo(
    val label: String,
    val packageName: String,
    val icon: ImageBitmap?,
    val isTvApp: Boolean
)

class AppRepository(private val context: Context) {

    suspend fun loadInstalledApps(): List<TvAppInfo> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val selfPackage = context.packageName
        val appMap = LinkedHashMap<String, TvAppInfo>()

        val leanbackIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)
        }
        val tvResolveList = pm.queryIntentActivities(leanbackIntent, 0)
        for (info in tvResolveList) {
            val pkg = info.activityInfo.packageName
            if (pkg == selfPackage || appMap.containsKey(pkg)) continue
            appMap[pkg] = TvAppInfo(
                label = info.loadLabel(pm).toString(),
                packageName = pkg,
                icon = loadHighResIcon(pm, pkg),
                isTvApp = true
            )
        }

        val normalIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val normalResolveList = pm.queryIntentActivities(normalIntent, 0)
        for (info in normalResolveList) {
            val pkg = info.activityInfo.packageName
            if (pkg == selfPackage || appMap.containsKey(pkg)) continue
            appMap[pkg] = TvAppInfo(
                label = info.loadLabel(pm).toString(),
                packageName = pkg,
                icon = loadHighResIcon(pm, pkg),
                isTvApp = false
            )
        }

        appMap.values.sortedBy { it.label.lowercase() }
    }

    fun launchApp(packageName: String): Boolean {
        val pm = context.packageManager
        val launchIntent = pm.getLeanbackLaunchIntentForPackage(packageName)
            ?: pm.getLaunchIntentForPackage(packageName)
            ?: return false

        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(launchIntent)
        return true
    }

    private fun loadHighResIcon(pm: PackageManager, packageName: String): ImageBitmap? {
        return try {
            val drawable = pm.getApplicationIcon(packageName)
            drawableToBitmap(drawable, 192).asImageBitmap()
        } catch (_: Exception) {
            null
        }
    }

    private fun drawableToBitmap(drawable: Drawable, sizePx: Int): Bitmap {
        if (drawable is BitmapDrawable && drawable.bitmap != null) {
            return Bitmap.createScaledBitmap(drawable.bitmap, sizePx, sizePx, true)
        }

        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        if (drawable is AdaptiveIconDrawable) {
            drawable.setBounds(0, 0, sizePx, sizePx)
            drawable.draw(canvas)
        } else {
            drawable.setBounds(0, 0, sizePx, sizePx)
            drawable.draw(canvas)
        }
        return bitmap
    }
}
