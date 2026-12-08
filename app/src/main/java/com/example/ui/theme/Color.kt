package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Every color is a getter into AppTheme so switching themes recomposes live.
// Values at default (Obsidian Amber) are byte-identical to the original palette.

val ObsidianBg: Color get() = Color(AppTheme.palette.bg)
val ConsoleSurface: Color get() = Color(AppTheme.palette.surface)
val ModuleSurface: Color get() = Color(AppTheme.palette.module)
val ElevatedModule: Color get() = Color(AppTheme.palette.elevated)
val HairlineBorder: Color get() = Color(AppTheme.palette.border)

val StudioAmber: Color get() = Color(AppTheme.palette.accent)
val StudioAmberDim: Color get() = Color(AppTheme.palette.accentDim)
val AcousticCyan: Color get() = Color(AppTheme.palette.accent2)
val AcousticCyanDim: Color get() = Color(AppTheme.palette.accent2Dim)
val SignalEmerald: Color get() = Color(AppTheme.palette.emerald)
val LimiterCoral: Color get() = Color(AppTheme.palette.coral)

val TextPrimary: Color get() = Color(AppTheme.palette.text1)
val TextSecondary: Color get() = Color(AppTheme.palette.text2)
val TextMuted: Color get() = Color(AppTheme.palette.text3)
