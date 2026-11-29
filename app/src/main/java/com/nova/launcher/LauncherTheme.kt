package com.nova.launcher

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

enum class ThemeMode { AUTO, DAY, NIGHT }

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

fun getNovaColors(isNight: Boolean, wp: WallpaperPreset) = if (isNight) {
    NovaColors(
        isDark = true,
        backgroundBrush = wp.brush,
        accentGlowColor = wp.orbColor,
        primaryText = Color(0xFFF8FAFC),
        secondaryText = Color(0xFF94A3B8),
        cardSurface = Color(0xFF14222E),
        cardFocusedSurface = Color(0xFF1B3142),
        cardBorder = Color(0xFF283C4D),
        cardFocusedBorder = Color(0xFF2DD4BF),
        accentColor = Color(0xFF2DD4BF),
        clockTrackColor = Color(0xFF1E3A4C),
        clockProgressColor = Color(0xFF2DD4BF)
    )
} else {
    NovaColors(
        isDark = false,
        backgroundBrush = wp.brush,
        accentGlowColor = wp.orbColor,
        primaryText = Color(0xFF0F172A),
        secondaryText = Color(0xFF475569),
        cardSurface = Color(0xFFFFFFFF),
        cardFocusedSurface = Color(0xFFF0F9FF),
        cardBorder = Color(0xFFCBD5E1),
        cardFocusedBorder = Color(0xFF0284C7),
        accentColor = Color(0xFF0284C7),
        clockTrackColor = Color(0xFFCBD5E1),
        clockProgressColor = Color(0xFF0284C7)
    )
}
