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
            title = "Ay Yıldız Stüdyo Gradyanı",
            url = ""
        ),
        WallpaperScene(
            id = "istanbul_bosphorus_night",
            title = "4K İstanbul Boğazı & Köprü",
            url = "https://images.unsplash.com/photo-1524231757912-21f4fe3a7200?auto=format&fit=crop&w=3840&q=85"
        ),
        WallpaperScene(
            id = "cappadocia_balloons",
            title = "4K Kapadokya Şafağı",
            url = "https://images.unsplash.com/photo-1641128324972-af3212f0f6bd?auto=format&fit=crop&w=3840&q=85"
        ),
        WallpaperScene(
            id = "sultanahmet_mosque",
            title = "4K Sultanahmet & Ayasofya",
            url = "https://images.unsplash.com/photo-1541432901042-2d8bd64b4a9b?auto=format&fit=crop&w=3840&q=85"
        ),
        WallpaperScene(
            id = "galata_golden_horn",
            title = "4K Galata & Haliç",
            url = "https://images.unsplash.com/photo-1527838832700-5059252407fa?auto=format&fit=crop&w=3840&q=85"
        ),
        WallpaperScene(
            id = "pamukkale_travertines",
            title = "4K Pamukkale Travertenleri",
            url = "https://images.unsplash.com/photo-1589561454226-796a8aa89b05?auto=format&fit=crop&w=3840&q=85"
        ),
        WallpaperScene(
            id = "karadeniz_yayla",
            title = "4K Karadeniz Yaylaları",
            url = "https://images.unsplash.com/photo-1596394516093-501ba68a0ba6?auto=format&fit=crop&w=3840&q=85"
        )
    )

    suspend fun loadSceneBitmap(context: Context, index: Int): Bitmap? = withContext(Dispatchers.IO) {
        val scene = scenes.getOrNull(index) ?: return@withContext null
        if (scene.id == "none" || scene.url.isBlank()) return@withContext null

        val cacheDir = File(context.cacheDir, "nova_4k_turkiye").apply { mkdirs() }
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
                setRequestProperty("User-Agent", "NovaLauncherTurkiye/6.4")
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
