package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private val BlastDarkColorScheme = darkColorScheme(
    primary = BlastEmeraldBright,
    onPrimary = Color(0xFF002116),
    primaryContainer = BlastEmeraldContainerDark,
    onPrimaryContainer = Color(0xFF9AF5D4),
    secondary = BlastTeal,
    onSecondary = Color(0xFF0F1F2E),
    secondaryContainer = Color(0xFF1F2F3C),
    onSecondaryContainer = Color(0xFFD6E6F5),
    tertiary = Color(0xFFD69DC7),
    onTertiary = Color(0xFF33142C),
    tertiaryContainer = Color(0xFF3B2235),
    onTertiaryContainer = Color(0xFFF7D8EE),
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceMuted,
    surfaceContainerLow = DarkSurface,
    surfaceContainer = DarkSurfaceVariant,
    surfaceContainerHigh = DarkSurfaceHigh,
    outline = DarkOutline,
    error = ErrorRed,
    onError = Color.White
)

private val BlastLightColorScheme = lightColorScheme(
    primary = BlastEmerald,
    onPrimary = Color.White,
    primaryContainer = BlastEmeraldContainerLight,
    onPrimaryContainer = Color(0xFF002116),
    secondary = Color(0xFF426282),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDBE7F3),
    onSecondaryContainer = Color(0xFF132638),
    tertiary = BlastPlum,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFF5DCEB),
    onTertiaryContainer = Color(0xFF2D1226),
    background = LightBackground,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceMuted,
    surfaceContainerLow = LightBackground,
    surfaceContainer = LightSurface,
    surfaceContainerHigh = LightSurfaceVariant,
    outline = LightOutline,
    error = ErrorRed,
    onError = Color.White
)

val BlastShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(26.dp)
)

@Composable
fun BlastBrowserTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> BlastDarkColorScheme
        else -> BlastLightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = BlastTypography,
        shapes = BlastShapes,
        content = content
    )
}
