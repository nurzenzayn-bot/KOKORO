package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.ui.theme.DarkOnSurfaceVariant
import com.example.ui.theme.LocalBitChordConfig
import kotlin.math.roundToInt

/**
 * BitChord exact IosSwitch:
 * Track 64.dp x 28.dp, Thumb 40.dp x 24.dp, ThumbPadding = 2.dp,
 * 48.dp touch target enforced via minimumInteractiveComponentSize().
 */
@Composable
fun IosSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val config = LocalBitChordConfig.current
    val haptics = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val inactiveTrackColor = if (config.isDark) {
        DarkOnSurfaceVariant.copy(alpha = 0.36f)
    } else {
        DarkOnSurfaceVariant.copy(alpha = 0.22f)
    }
    val trackColor by animateColorAsState(
        targetValue = if (checked) config.iosGreen else inactiveTrackColor,
        label = "IosSwitchTrack"
    )

    val thumbFraction by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 700f),
        label = "IosSwitchThumbPos"
    )

    val pressScaleX by animateFloatAsState(
        targetValue = if (isPressed) 1.18f else 1f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 900f),
        label = "IosSwitchPressStretch"
    )

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(width = 64.dp, height = 28.dp)
            .clip(RoundedCornerShape(percent = 50))
            .background(trackColor.copy(alpha = if (enabled) trackColor.alpha else 0.45f))
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Switch
            ) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onCheckedChange(!checked)
            }
            .padding(2.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        val travelPx = with(androidx.compose.ui.platform.LocalDensity.current) {
            (64.dp - 4.dp - 40.dp).toPx()
        }
        Box(
            modifier = Modifier
                .offset { IntOffset((travelPx * thumbFraction).roundToInt(), 0) }
                .graphicsLayer {
                    scaleX = pressScaleX
                    transformOrigin = if (checked) TransformOrigin(1f, 0.5f) else TransformOrigin(0f, 0.5f)
                }
                .width(40.dp)
                .height(24.dp)
                .shadow(elevation = 2.dp, shape = RoundedCornerShape(percent = 50))
                .clip(RoundedCornerShape(percent = 50))
                .background(Color.White)
        )
    }
}
