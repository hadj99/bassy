package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

val StudioShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(20.dp)
)

@Composable
fun StudioRoomDspTheme(
    content: @Composable () -> Unit
) {
    // Reading AppTheme.current here makes the whole tree recompose on switch.
    val theme = AppTheme.current
    val p = AppTheme.palette

    val scheme = if (theme.isLight) {
        lightColorScheme(
            primary = androidx.compose.ui.graphics.Color(p.accent),
            onPrimary = androidx.compose.ui.graphics.Color(0xFFFFFFFF),
            primaryContainer = androidx.compose.ui.graphics.Color(p.accentDim),
            onPrimaryContainer = androidx.compose.ui.graphics.Color(p.accent),
            secondary = androidx.compose.ui.graphics.Color(p.accent2),
            onSecondary = androidx.compose.ui.graphics.Color(0xFFFFFFFF),
            secondaryContainer = androidx.compose.ui.graphics.Color(p.accent2Dim),
            onSecondaryContainer = androidx.compose.ui.graphics.Color(p.accent2),
            tertiary = androidx.compose.ui.graphics.Color(p.emerald),
            error = androidx.compose.ui.graphics.Color(p.coral),
            background = androidx.compose.ui.graphics.Color(p.bg),
            onBackground = androidx.compose.ui.graphics.Color(p.text1),
            surface = androidx.compose.ui.graphics.Color(p.surface),
            onSurface = androidx.compose.ui.graphics.Color(p.text1),
            surfaceVariant = androidx.compose.ui.graphics.Color(p.module),
            onSurfaceVariant = androidx.compose.ui.graphics.Color(p.text2),
            surfaceContainerHigh = androidx.compose.ui.graphics.Color(p.elevated),
            outline = androidx.compose.ui.graphics.Color(p.border),
            outlineVariant = androidx.compose.ui.graphics.Color(p.border)
        )
    } else {
        darkColorScheme(
            primary = androidx.compose.ui.graphics.Color(p.accent),
            onPrimary = androidx.compose.ui.graphics.Color(p.bg),
            primaryContainer = androidx.compose.ui.graphics.Color(p.accentDim),
            onPrimaryContainer = androidx.compose.ui.graphics.Color(p.accent),
            secondary = androidx.compose.ui.graphics.Color(p.accent2),
            onSecondary = androidx.compose.ui.graphics.Color(p.bg),
            secondaryContainer = androidx.compose.ui.graphics.Color(p.accent2Dim),
            onSecondaryContainer = androidx.compose.ui.graphics.Color(p.accent2),
            tertiary = androidx.compose.ui.graphics.Color(p.emerald),
            error = androidx.compose.ui.graphics.Color(p.coral),
            background = androidx.compose.ui.graphics.Color(p.bg),
            onBackground = androidx.compose.ui.graphics.Color(p.text1),
            surface = androidx.compose.ui.graphics.Color(p.surface),
            onSurface = androidx.compose.ui.graphics.Color(p.text1),
            surfaceVariant = androidx.compose.ui.graphics.Color(p.module),
            onSurfaceVariant = androidx.compose.ui.graphics.Color(p.text2),
            surfaceContainerHigh = androidx.compose.ui.graphics.Color(p.elevated),
            outline = androidx.compose.ui.graphics.Color(p.border),
            outlineVariant = androidx.compose.ui.graphics.Color(p.border)
        )
    }

    MaterialTheme(
        colorScheme = scheme,
        typography = StudioTypography,
        shapes = StudioShapes,
        content = content
    )
}
