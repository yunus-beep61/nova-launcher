package com.nova.launcher

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

enum class WallpaperStyle(val id: String, val title: String) {
    NOVA_STUDIO_DARK("nova_studio_dark", "Nova Stüdyo (Varsayılan)"),
    MIDNIGHT_AURORA("midnight_aurora", "Gece Mavisi"),
    EMERALD_DUSK("emerald_dusk", "Zümrüt Akşam"),
    DEEP_OBSIDIAN("deep_obsidian", "Derin Gece"),
    SKY_BREEZE("sky_breeze", "Açık Gökyüzü"),
    MORNING_MIST("morning_mist", "Sabah Ferahlığı")
}

@Immutable
data class WallpaperPreset(
    val style: WallpaperStyle,
    val isNightSuitable: Boolean,
    val brush: Brush,
    val orbColor: Color,
    val previewSwatchA: Color,
    val previewSwatchB: Color
)

object WallpaperCatalog {
    val allPresets = listOf(
        // Görseldeki birebir derin petrol-lacivert ve turkuaz ışık tonu
        WallpaperPreset(
            style = WallpaperStyle.NOVA_STUDIO_DARK,
            isNightSuitable = true,
            brush = Brush.linearGradient(
                colors = listOf(
                    Color(0xFF0A1D29),
                    Color(0xFF0D1722),
                    Color(0xFF080D14)
                ),
                start = Offset(0f, 0f),
                end = Offset(1920f, 1080f)
            ),
            orbColor = Color(0xFF14B8A6).copy(alpha = 0.22f),
            previewSwatchA = Color(0xFF14B8A6),
            previewSwatchB = Color(0xFF0A1D29)
        ),
        WallpaperPreset(
            style = WallpaperStyle.MIDNIGHT_AURORA,
            isNightSuitable = true,
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFF172554), Color(0xFF0B1120), Color(0xFF05080F))
            ),
            orbColor = Color(0xFF38BDF8).copy(alpha = 0.18f),
            previewSwatchA = Color(0xFF38BDF8),
            previewSwatchB = Color(0xFF0F172A)
        ),
        WallpaperPreset(
            style = WallpaperStyle.EMERALD_DUSK,
            isNightSuitable = true,
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFF064E3B), Color(0xFF0B192C), Color(0xFF060A12))
            ),
            orbColor = Color(0xFF34D399).copy(alpha = 0.16f),
            previewSwatchA = Color(0xFF10B981),
            previewSwatchB = Color(0xFF064E3B)
        ),
        WallpaperPreset(
            style = WallpaperStyle.DEEP_OBSIDIAN,
            isNightSuitable = true,
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFF18181B), Color(0xFF0F172A), Color(0xFF09090B))
            ),
            orbColor = Color(0xFF818CF8).copy(alpha = 0.15f),
            previewSwatchA = Color(0xFF6366F1),
            previewSwatchB = Color(0xFF18181B)
        ),
        WallpaperPreset(
            style = WallpaperStyle.SKY_BREEZE,
            isNightSuitable = false,
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFFDBEAFE), Color(0xFFF0F9FF), Color(0xFFE2E8F0))
            ),
            orbColor = Color(0xFF0284C7).copy(alpha = 0.12f),
            previewSwatchA = Color(0xFF38BDF8),
            previewSwatchB = Color(0xFFE0F2FE)
        ),
        WallpaperPreset(
            style = WallpaperStyle.MORNING_MIST,
            isNightSuitable = false,
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFFCCFBF1), Color(0xFFF8FAFC), Color(0xFFE0E7FF))
            ),
            orbColor = Color(0xFF0D9488).copy(alpha = 0.11f),
            previewSwatchA = Color(0xFF14B8A6),
            previewSwatchB = Color(0xFFCCFBF1)
        )
    )

    fun presetFor(style: WallpaperStyle) =
        allPresets.firstOrNull { it.style == style } ?: allPresets.first()
}

class WallpaperPreferences(context: Context) {
    private val prefs = context.getSharedPreferences("nova_launcher_prefs", Context.MODE_PRIVATE)
    fun loadDayWallpaper() = WallpaperStyle.entries.firstOrNull {
        it.id == prefs.getString("day_wallpaper", WallpaperStyle.SKY_BREEZE.id)
    } ?: WallpaperStyle.SKY_BREEZE

    fun saveDayWallpaper(s: WallpaperStyle) = prefs.edit().putString("day_wallpaper", s.id).apply()

    fun loadNightWallpaper() = WallpaperStyle.entries.firstOrNull {
        it.id == prefs.getString("night_wallpaper", WallpaperStyle.NOVA_STUDIO_DARK.id)
    } ?: WallpaperStyle.NOVA_STUDIO_DARK

    fun saveNightWallpaper(s: WallpaperStyle) = prefs.edit().putString("night_wallpaper", s.id).apply()
}
