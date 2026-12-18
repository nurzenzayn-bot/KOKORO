package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.ui.components.ContinuousCornerShape

private val BitChordDarkColorScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    secondary = IosGreenDark,
    onSecondary = Color.Black,
    tertiary = IosBlueDark,
    background = DarkBackground,
    onBackground = Color.White,
    surface = DarkSurface,
    onSurface = Color.White,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    outline = DarkOutline,
    error = AccentRed,
    onError = Color.White
)

private val BitChordLightColorScheme = lightColorScheme(
    primary = LightPrimary,
    onPrimary = LightOnPrimary,
    secondary = IosGreenLight,
    onSecondary = Color.White,
    tertiary = IosBlueLight,
    background = LightBackground,
    onBackground = Color.Black,
    surface = LightSurface,
    onSurface = Color.Black,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    outline = LightOutline,
    error = AccentRed,
    onError = Color.White
)

val BitChordShapes = Shapes(
    small = ContinuousCornerShape(12.dp),
    medium = ContinuousCornerShape(18.dp),
    large = ContinuousCornerShape(26.dp),
    extraLarge = ContinuousCornerShape(32.dp)
)

@Immutable
data class BitChordUiConfig(
    val isDark: Boolean = true,
    val dynamicBlur: Boolean = true,
    val glassContentColor: Color = Color.White,
    val glassIndicatorColor: Color = GlassIndicatorDark,
    val glassTintColor: Color = GlassTintDark,
    val iosGreen: Color = IosGreenDark,
    val iosBlue: Color = IosBlueDark
)

val LocalBitChordConfig = staticCompositionLocalOf { BitChordUiConfig() }

@Composable
fun HexaCallTheme(
    themeMode: String = "system",
    dynamicBlur: Boolean = true,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (themeMode) {
        "dark" -> true
        "light" -> false
        else -> systemDark
    }

    val colorScheme = if (useDark) BitChordDarkColorScheme else BitChordLightColorScheme
    val config = BitChordUiConfig(
        isDark = useDark,
        dynamicBlur = dynamicBlur,
        glassContentColor = if (useDark) Color.White else Color.Black,
        glassIndicatorColor = if (useDark) GlassIndicatorDark else GlassIndicatorLight,
        glassTintColor = if (useDark) GlassTintDark else GlassTintLight,
        iosGreen = if (useDark) IosGreenDark else IosGreenLight,
        iosBlue = if (useDark) IosBlueDark else IosBlueLight
    )

    CompositionLocalProvider(LocalBitChordConfig provides config) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = BitChordTypography,
            shapes = BitChordShapes,
            content = content
        )
    }
}
