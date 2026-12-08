package com.example.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** All selectable app themes. */
enum class StudioTheme(val displayName: String, val isLight: Boolean) {
    OBSIDIAN_AMBER("Obsidian Amber", false),
    NEON_CYAN("Neon Cyan", false),
    EMERALD_NIGHT("Emerald Night", false),
    SUNSET_DRIVE("Sunset Drive", false),
    VIOLET_HAZE("Violet Haze", false),
    STUDIO_LIGHT("Studio Light", true)
}

/** Full color set backing every top-level color val in Color.kt. */
data class ThemePalette(
    val bg: Long,
    val surface: Long,
    val module: Long,
    val elevated: Long,
    val border: Long,
    val accent: Long,
    val accentDim: Long,
    val accent2: Long,
    val accent2Dim: Long,
    val emerald: Long,
    val coral: Long,
    val text1: Long,
    val text2: Long,
    val text3: Long
)

private val DarkBase = ThemePalette(
    bg = 0xFF0B0D10, surface = 0xFF13171D, module = 0xFF1A2029,
    elevated = 0xFF222935, border = 0xFF2A3342,
    accent = 0xFFF5A623, accentDim = 0xFF4A3310,
    accent2 = 0xFF38BDF8, accent2Dim = 0xFF103447,
    emerald = 0xFF34D399, coral = 0xFFFB7185,
    text1 = 0xFFF1F5F9, text2 = 0xFF94A3B8, text3 = 0xFF64748B
)

private fun dark(
    accent: Long, accentDim: Long, accent2: Long, accent2Dim: Long,
    bg: Long, surface: Long, module: Long, elevated: Long, border: Long,
    emerald: Long = DarkBase.emerald, coral: Long = DarkBase.coral
) = ThemePalette(
    bg = bg, surface = surface, module = module, elevated = elevated, border = border,
    accent = accent, accentDim = accentDim, accent2 = accent2, accent2Dim = accent2Dim,
    emerald = emerald, coral = coral,
    text1 = DarkBase.text1, text2 = DarkBase.text2, text3 = DarkBase.text3
)

private val Palettes: Map<StudioTheme, ThemePalette> = mapOf(
    StudioTheme.OBSIDIAN_AMBER to DarkBase,
    StudioTheme.NEON_CYAN to dark(
        accent = 0xFF22D3EE, accentDim = 0xFF0E3A4A,
        accent2 = 0xFFA78BFA, accent2Dim = 0xFF2B2350,
        bg = 0xFF05070B, surface = 0xFF0C1118, module = 0xFF121A24,
        elevated = 0xFF1A2532, border = 0xFF243447,
        emerald = 0xFF34D399
    ),
    StudioTheme.EMERALD_NIGHT to dark(
        accent = 0xFF34D399, accentDim = 0xFF0F3D2E,
        accent2 = 0xFFFBBF24, accent2Dim = 0xFF453308,
        bg = 0xFF060F0B, surface = 0xFF0C1712, module = 0xFF112019,
        elevated = 0xFF172B22, border = 0xFF214034
    ),
    StudioTheme.SUNSET_DRIVE to dark(
        accent = 0xFFFB923C, accentDim = 0xFF4A2510,
        accent2 = 0xFFF43F5E, accent2Dim = 0xFF4C1220,
        bg = 0xFF100908, surface = 0xFF19100E, module = 0xFF221613,
        elevated = 0xFF2C1D19, border = 0xFF43291F
    ),
    StudioTheme.VIOLET_HAZE to dark(
        accent = 0xFFA78BFA, accentDim = 0xFF2E2350,
        accent2 = 0xFFF472B6, accent2Dim = 0xFF4C1B3A,
        bg = 0xFF0B0912, surface = 0xFF12101C, module = 0xFF191626,
        elevated = 0xFF221E33, border = 0xFF332C4D
    ),
    StudioTheme.STUDIO_LIGHT to ThemePalette(
        bg = 0xFFF4F5F7, surface = 0xFFFFFFFF, module = 0xFFECEEF2,
        elevated = 0xFFE2E5EA, border = 0xFFD0D5DD,
        accent = 0xFFB45309, accentDim = 0xFFFDE9C8,
        accent2 = 0xFF0369A1, accent2Dim = 0xFFD7EBF7,
        emerald = 0xFF059669, coral = 0xFFE11D48,
        text1 = 0xFF0F172A, text2 = 0xFF475569, text3 = 0xFF94A3B8
    )
)

/**
 * State-backed theme holder. Color.kt's top-level vals are getters into this
 * object, so switching [current] recomposes every screen that read a color.
 */
object AppTheme {
    var current: StudioTheme by mutableStateOf(StudioTheme.OBSIDIAN_AMBER)

    val palette: ThemePalette
        get() = Palettes[current] ?: DarkBase
}
