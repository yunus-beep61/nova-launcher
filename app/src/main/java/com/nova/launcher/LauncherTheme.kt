package com.nova.launcher

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

enum class ThemeMode {
    AUTO, DAY, NIGHT
}

@Immutable
data class NovaColors(
    val isDark: Boolean,
    val backgroundBrush: Brush,
    val accentGlowColor: Color,
    val primaryText: Color,
    val secondaryText: Color,
    val cardSurface: Color,
    val cardFocusedSurface: Color,
    val cardBorder: Color,
    val cardFocusedBorder: Color,
    val accentColor: Color,
    val clockTrackColor: Color,
    val clockProgressColor: Color
)

fun getNovaColors(isNight: Boolean, wallpaper: WallpaperPreset): NovaColors {
    return if (isNight) {
        NovaColors(
            isDark = true,
            backgroundBrush = wallpaper.brush,
            accentGlowColor = wallpaper.orbColor,
            primaryText = Color(0xFFF8FAFC),
            secondaryText = Color(0xFF94A3B8),
            cardSurface = Color(0xFF1E293B).copy(alpha = 0.74f),
            cardFocusedSurface = Color(0xFF28374F),
            cardBorder = Color(0xFFFFFFFF).copy(alpha = 0.11f),
            cardFocusedBorder = Color(0xFF38BDF8),
            accentColor = Color(0xFF38BDF8),
            clockTrackColor = Color(0xFFFFFFFF).copy(alpha = 0.12f),
            clockProgressColor = Color(0xFF38BDF8)
        )
    } else {
        NovaColors(
            isDark = false,
            backgroundBrush = wallpaper.brush,
            accentGlowColor = wallpaper.orbColor,
            primaryText = Color(0xFF0F172A),
            secondaryText = Color(0xFF475569),
            cardSurface = Color(0xFFFFFFFF).copy(alpha = 0.88f),
            cardFocusedSurface = Color(0xFFFFFFFF),
            cardBorder = Color(0xFF0F172A).copy(alpha = 0.08f),
            cardFocusedBorder = Color(0xFF0284C7),
            accentColor = Color(0xFF0284C7),
            clockTrackColor = Color(0xFF0F172A).copy(alpha = 0.10f),
            clockProgressColor = Color(0xFF0284C7)
        )
    }
}
