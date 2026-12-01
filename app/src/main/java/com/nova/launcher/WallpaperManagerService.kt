package com.nova.launcher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

data class WallpaperScene(
    val id: String,
    val title: String,
    val url: String
)

object WallpaperManagerService {

    val scenes = listOf(
        WallpaperScene(
            id = "none",
            title = "Tema Gradyanı (Resimsiz)",
            url = ""
        ),
        WallpaperScene(
            id = "aurora_peaks",
            title = "4K Kuzey Işıkları ve Dağlar",
            url = "https://images.unsplash.com/photo-1531366936337-7c912a4589a7?auto=format&fit=crop&w=3840&q=85"
        ),
        WallpaperScene(
            id = "cyber_horizon",
            title = "4K Gece Ufku ve Neon Şehir",
            url = "https://images.unsplash.com/photo-1518709268805-4e9042af9f23?auto=format&fit=crop&w=3840&q=85"
        ),
        WallpaperScene(
            id = "deep_nebula",
            title = "4K Derin Uzay ve Nebula",
            url = "https://images.unsplash.com/photo-1462331940025-496dfbfc7564?auto=format&fit=crop&w=3840&q=85"
        ),
        WallpaperScene(
            id = "alpine_lake",
            title = "4K Sakin Göl ve Alp Zirvesi",
            url = "https://images.unsplash.com/photo-1506744038136-46273834b3fb?auto=format&fit=crop&w=3840&q=85"
        ),
        WallpaperScene(
            id = "studio_abstract",
            title = "4K Stüdyo Dalga Dokusu",
            url = "https://images.unsplash.com/photo-1618005182384-a83a8bd57fbe?auto=format&fit=crop&w=3840&q=85"
        )
    )

    suspend fun loadSceneBitmap(context: Context, index: Int): Bitmap? = withContext(Dispatchers.IO) {
        val scene = scenes.getOrNull(index) ?: return@withContext null
        if (scene.id == "none" || scene.url.isBlank()) return@withContext null

        val cacheDir = File(context.cacheDir, "nova_4k_wallpapers").apply { mkdirs() }
        val targetFile = File(cacheDir, "${scene.id}.jpg")

        if (!targetFile.exists() || targetFile.length() < 10_000L) {
            downloadToFile(scene.url, targetFile)
        }

        if (targetFile.exists() && targetFile.length() > 0L) {
            decodeScaledBitmap(targetFile.absolutePath, 2560, 1440)
        } else {
            null
        }
    }

    private fun downloadToFile(urlString: String, outFile: File): Boolean {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                connectTimeout = 9000
                readTimeout = 15000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "NovaLauncherTV/5.5")
            }
            if (conn.responseCode == HttpURLConnection.HTTP_OK) {
                conn.inputStream.use { input ->
                    FileOutputStream(outFile).use { output ->
                        input.copyTo(output)
                    }
                }
                true
            } else {
                false
            }
        } catch (_: Exception) {
            outFile.delete()
            false
        } finally {
            conn?.disconnect()
        }
    }

    private fun decodeScaledBitmap(path: String, reqWidth: Int, reqHeight: Int): Bitmap? {
        return try {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, opts)
            var inSample = 1
            if (opts.outHeight > reqHeight || opts.outWidth > reqWidth) {
                val halfH = opts.outHeight / 2
                val halfW = opts.outWidth / 2
                while ((halfH / inSample) >= reqHeight && (halfW / inSample) >= reqWidth) {
                    inSample *= 2
                }
            }
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = inSample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeFile(path, decodeOpts)
        } catch (_: Exception) {
            null
        }
    }
}
