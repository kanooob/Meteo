package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val MeteoColorScheme = darkColorScheme(
    primary = MeteoPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF1F4E84),
    onPrimaryContainer = Color.White,
    secondary = RainAccent,
    onSecondary = Color(0xFF0A1B2E),
    background = MeteoSurfaceDark,
    onBackground = TextPrimaryWhite,
    surface = Color(0xFF1A2233),
    onSurface = TextPrimaryWhite,
    surfaceVariant = Color(0xFF243047),
    onSurfaceVariant = TextSecondaryWhite,
    outline = GlassWhiteBorder,
    error = Color(0xFFFF8A80),
    onError = Color(0xFF2B0000)
)

private val MeteoShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun MeteoTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = MeteoColorScheme,
        typography = MeteoTypography,
        shapes = MeteoShapes,
        content = content
    )
}
