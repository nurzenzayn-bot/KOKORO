package com.example.ui.components

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import com.example.ui.theme.GlassHairline
import com.example.ui.theme.GlassHairlineLight
import com.example.ui.theme.LocalBitChordConfig
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect

/**
 * BitChord Liquid Glass modifiers.
 * Calibration (per design ref): SURFACE_OPACITY=0.40, BLUR_RADIUS=16dp (8dp when lens active; lens not available in Haze),
 * hairline 0.5dp, content color pure black/white.
 * Supports real-time Haze backdrop blur on API 31+ when dynamicBlur is enabled,
 * and falls back cleanly to solid surface + 0.5.dp hairline border when reduced blur is active.
 */
fun Modifier.liquidGlass(
    hazeState: HazeState?,
    shape: Shape,
    surfaceOpacity: Float = 0.40f,
    blurRadiusDp: Float = 16f
): Modifier = composed {
    val config = LocalBitChordConfig.current
    val hairline = if (config.isDark) GlassHairline else GlassHairlineLight
    val useDynamic = config.dynamicBlur && hazeState != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    if (useDynamic && hazeState != null) {
        // BitChord calibration: blur radius is the main softness control when lens refraction is unavailable.
        val effectiveBlur = if (config.dynamicBlur) blurRadiusDp else 24f
        val tintColor = config.glassTintColor.copy(alpha = surfaceOpacity)
        this
            .clip(shape)
            .hazeEffect(
                state = hazeState,
                style = HazeStyle(
                    backgroundColor = config.glassTintColor,
                    tint = HazeTint(tintColor),
                    blurRadius = effectiveBlur.dp,
                    noiseFactor = 0.03f
                )
            )
            .border(width = 0.5.dp, brush = rimBrush(config.isDark), shape = shape)
    } else {
        // Fallback for reduceDynamicBlur / API < 31: solid surface + 0.5.dp hairline (per spec).
        this
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.96f), shape)
            .border(width = 0.5.dp, color = hairline, shape = shape)
    }
}

/**
 * Lightweight Liquid Glass for cards/panels over static backgrounds without live backdrop capture.
 */
fun Modifier.lightweightLiquidGlass(
    shape: Shape,
    alpha: Float = 0.78f
): Modifier = composed {
    val config = LocalBitChordConfig.current
    val base = if (config.isDark) {
        MaterialTheme.colorScheme.surface.copy(alpha = if (config.dynamicBlur) alpha else 0.96f)
    } else {
        MaterialTheme.colorScheme.surface.copy(alpha = if (config.dynamicBlur) 0.88f else 0.98f)
    }

    this
        .clip(shape)
        .background(base, shape)
        .drawBehind {
            if (config.dynamicBlur) {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = if (config.isDark) 0.05f else 0.35f),
                            Color.Transparent
                        )
                    )
                )
            }
        }
        .border(width = 0.5.dp, brush = rimBrush(config.isDark), shape = shape)
}

/**
 * Directional highlight rim for buttons that preserve their own fill color.
 */
fun Modifier.liquidGlassRim(shape: Shape): Modifier = composed {
    val config = LocalBitChordConfig.current
    this.border(width = 0.6.dp, brush = rimBrush(config.isDark), shape = shape)
}

@Composable
private fun rimBrush(isDark: Boolean): Brush {
    return if (isDark) {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.24f),
                Color.White.copy(alpha = 0.06f),
                Color.White.copy(alpha = 0.12f)
            )
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.85f),
                Color.Black.copy(alpha = 0.08f),
                Color.Black.copy(alpha = 0.12f)
            )
        )
    }
}
