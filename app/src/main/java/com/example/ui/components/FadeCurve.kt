package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalBitChordConfig
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect

private const val FADE_CURVE_STOPS = 16
private val BLUR_MAX = 24.dp
private val FADE_RUN = 16.dp

/**
 * Perlin Smootherstep: 6t^5 - 15t^4 + 10t^3
 * First and second derivatives equal 0 at t=0 and t=1, eliminating visible gradient banding.
 */
fun smootherStep(t: Float): Float {
    val x = t.coerceIn(0f, 1f)
    return x * x * x * (x * (x * 6f - 15f) + 10f)
}

@Composable
fun rememberSmootherStepGradient(
    baseColor: Color,
    startAlpha: Float,
    endAlpha: Float,
    topToBottom: Boolean = true
): Brush {
    return remember(baseColor, startAlpha, endAlpha, topToBottom) {
        val stops = Array(FADE_CURVE_STOPS + 1) { index ->
            val t = index.toFloat() / FADE_CURVE_STOPS.toFloat()
            val eased = smootherStep(t)
            val alpha = startAlpha + (endAlpha - startAlpha) * eased
            t to baseColor.copy(alpha = alpha.coerceIn(0f, 1f))
        }
        if (topToBottom) {
            Brush.verticalGradient(colorStops = stops)
        } else {
            val reversed = Array(FADE_CURVE_STOPS + 1) { index ->
                val t = index.toFloat() / FADE_CURVE_STOPS.toFloat()
                val eased = smootherStep(1f - t)
                val alpha = startAlpha + (endAlpha - startAlpha) * eased
                t to baseColor.copy(alpha = alpha.coerceIn(0f, 1f))
            }
            Brush.verticalGradient(colorStops = reversed)
        }
    }
}

/**
 * BitChord-style progressive top blur (Haze) with a smooth alpha mask.
 * Falls back to a simple scrim when blur is disabled/unavailable.
 */
@Composable
fun TopFadeBlur(
    hazeState: HazeState?,
    height: Dp,
    modifier: Modifier = Modifier
) {
    val config = LocalBitChordConfig.current
    val bg = MaterialTheme.colorScheme.background
    // BitChord-style: stronger at top, then long smooth tail.
    val scrimBrush = rememberSmootherStepGradient(
        baseColor = bg,
        startAlpha = 0.96f,
        endAlpha = 0f,
        topToBottom = true
    )

    val canBlur = config.dynamicBlur && hazeState != null
    if (canBlur && hazeState != null) {
        val tint = bg.copy(alpha = 0.18f)
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(height + FADE_RUN)
                .hazeEffect(
                    state = hazeState,
                    style = HazeStyle(
                        backgroundColor = bg,
                        tint = HazeTint(tint),
                        blurRadius = BLUR_MAX,
                        noiseFactor = 0.02f
                    )
                )
        ) {
            // Soft tonal scrim on top of blur so status/title area stays readable.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(height + FADE_RUN)
                    .background(scrimBrush)
            )
        }
    } else {
        TopFadeScrim(modifier = modifier, height = height)
    }
}

@Composable
fun TopFadeScrim(
    modifier: Modifier = Modifier,
    height: Dp = 96.dp
) {
    val bg = MaterialTheme.colorScheme.background
    val brush = rememberSmootherStepGradient(
        baseColor = bg,
        startAlpha = 0.72f,
        endAlpha = 0f,
        topToBottom = true
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .background(brush)
    )
}

@Composable
fun BottomFadeScrim(
    hasMiniCallBar: Boolean,
    modifier: Modifier = Modifier
) {
    val scrimHeight = if (hasMiniCallBar) 254.dp else 180.dp
    val bg = MaterialTheme.colorScheme.background
    val brush = rememberSmootherStepGradient(
        baseColor = bg,
        startAlpha = 0.96f,
        endAlpha = 0f,
        topToBottom = false
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(scrimHeight)
            .background(brush)
    )
}
