package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.AccentRed
import com.example.ui.theme.LocalBitChordConfig
import dev.chrisbanes.haze.HazeState
import kotlin.math.abs
import kotlin.math.roundToInt

data class GlassNavItem(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val badgeCount: Int = 0
)

private val NAV_BAR_GUTTER = 19.dp
private val NAV_BAR_LIFT = 6.dp
private val PILL_INSET = 4.dp
private val TAB_ICON_SIZE = 28.dp
private val TAB_VERTICAL_PADDING = 6.5.dp
private val TAB_ICON_LABEL_GAP = 1.dp
private val TAB_BAR_HEIGHT = 62.dp
private val MINI_PLAYER_ARTWORK = 30.4.dp
private val MINI_PLAYER_ARTWORK_RADIUS = 5.7.dp
private const val STRETCH = 0.16f
private const val SQUASH = 0.5f

@Composable
fun FloatingGlassNavContainer(
    items: List<GlassNavItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    hazeState: HazeState?,
    miniCallTitle: String?,
    miniCallSubtitle: String?,
    miniCallMuted: Boolean,
    onExpandCall: () -> Unit,
    onToggleMuteMini: () -> Unit,
    onEndCallMini: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = NAV_BAR_GUTTER)
            .padding(bottom = NAV_BAR_LIFT),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AnimatedVisibility(
            visible = miniCallTitle != null,
            enter = fadeIn() + slideInVertically { it / 2 },
            exit = fadeOut() + slideOutVertically { it / 2 }
        ) {
            if (miniCallTitle != null) {
                MiniCallBar(
                    title = miniCallTitle,
                    subtitle = miniCallSubtitle.orEmpty(),
                    isMuted = miniCallMuted,
                    hazeState = hazeState,
                    onExpand = onExpandCall,
                    onToggleMute = onToggleMuteMini,
                    onEndCall = onEndCallMini,
                    modifier = Modifier
                        .widthIn(max = 560.dp)
                        .padding(bottom = 8.dp)
                )
            }
        }

        GlassNavBar(
            items = items,
            selectedIndex = selectedIndex,
            onSelect = onSelect,
            hazeState = hazeState,
            modifier = Modifier.widthIn(max = 560.dp)
        )
    }
}

@Composable
fun MiniCallBar(
    title: String,
    subtitle: String,
    isMuted: Boolean,
    hazeState: HazeState?,
    onExpand: () -> Unit,
    onToggleMute: () -> Unit,
    onEndCall: () -> Unit,
    modifier: Modifier = Modifier
) {
    val config = LocalBitChordConfig.current
    val shape = RoundedCornerShape(percent = 50)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(50.dp)
            .liquidGlass(hazeState = hazeState, shape = shape, surfaceOpacity = 0.5f)
            .clickable(onClick = onExpand)
            .padding(start = 16.dp, end = 6.dp)
            .testTag("mini_call_bar"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(MINI_PLAYER_ARTWORK)
                .clip(ContinuousCornerShape(MINI_PLAYER_ARTWORK_RADIUS))
                .background(config.iosGreen.copy(alpha = 0.22f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.PhoneInTalk,
                contentDescription = "Panggilan Aktif",
                tint = config.iosGreen,
                modifier = Modifier.size(18.dp)
            )
        }

        Spacer(Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = config.glassContentColor,
                fontSize = 13.sp,
                fontWeight = FontWeight.W700,
                letterSpacing = 0.15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                color = config.iosGreen,
                fontSize = 12.sp,
                letterSpacing = 0.35.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        // Apple-matched ~44.dp center spacing between quick controls
        IconButton(
            onClick = onToggleMute,
            modifier = Modifier.testTag("mini_call_mute_button")
        ) {
            Icon(
                imageVector = if (isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                contentDescription = if (isMuted) "Aktifkan Mikrofon" else "Bisukan Mikrofon",
                tint = if (isMuted) AccentRed else config.glassContentColor,
                modifier = Modifier.size(20.dp)
            )
        }

        IconButton(
            onClick = onEndCall,
            modifier = Modifier.testTag("mini_call_end_button")
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(AccentRed),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.CallEnd,
                    contentDescription = "Akhiri Panggilan",
                    tint = Color.White,
                    modifier = Modifier.size(17.dp)
                )
            }
        }
    }
}

@Composable
fun GlassNavBar(
    items: List<GlassNavItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    hazeState: HazeState?,
    modifier: Modifier = Modifier
) {
    val config = LocalBitChordConfig.current
    val haptics = LocalHapticFeedback.current
    val capsuleShape = RoundedCornerShape(percent = 50)

    val animatedIndex by animateFloatAsState(
        targetValue = selectedIndex.toFloat(),
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 320f),
        label = "GlassNavPillIndex"
    )

    val distance = abs(animatedIndex - selectedIndex)
    val stretchFactor = 1f + (distance.coerceAtMost(1f) * STRETCH)
    val squashFactor = 1f - (distance.coerceAtMost(1f) * STRETCH * SQUASH)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(TAB_BAR_HEIGHT)
            .liquidGlass(hazeState = hazeState, shape = capsuleShape, surfaceOpacity = 0.40f)
            .padding(PILL_INSET)
    ) {
        val count = items.size.coerceAtLeast(1)
        val tabWidth = maxWidth / count
        val density = LocalDensity.current
        val tabWidthPx = with(density) { tabWidth.toPx() }

        // Floating selection pill
        Box(
            modifier = Modifier
                .offset { IntOffset((animatedIndex * tabWidthPx).roundToInt(), 0) }
                .width(tabWidth)
                .fillMaxHeight()
                .graphicsLayer {
                    scaleX = stretchFactor
                    scaleY = squashFactor
                }
                .clip(capsuleShape)
                .background(config.glassIndicatorColor)
        )

        Row(
            modifier = Modifier.fillMaxWidth().fillMaxHeight(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEachIndexed { index, item ->
                val isSelected = index == selectedIndex
                val interactionSource = remember { MutableInteractionSource() }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(capsuleShape)
                        .clickable(
                            interactionSource = interactionSource,
                            indication = null
                        ) {
                            if (!isSelected) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelect(index)
                            }
                        }
                        .testTag("nav_tab_${item.route}"),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(vertical = TAB_VERTICAL_PADDING)
                    ) {
                        Box {
                            Icon(
                                imageVector = if (isSelected) item.selectedIcon else item.unselectedIcon,
                                contentDescription = item.label,
                                tint = if (isSelected) {
                                    config.glassContentColor
                                } else {
                                    config.glassContentColor.copy(alpha = 0.56f)
                                },
                                modifier = Modifier.size(TAB_ICON_SIZE)
                            )
                            if (item.badgeCount > 0) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .offset(x = 5.dp, y = (-2).dp)
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .background(AccentRed),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (item.badgeCount > 9) "9+" else item.badgeCount.toString(),
                                        color = Color.White,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(TAB_ICON_LABEL_GAP))
                        Text(
                            text = item.label,
                            color = if (isSelected) {
                                config.glassContentColor
                            } else {
                                config.glassContentColor.copy(alpha = 0.62f)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (isSelected) FontWeight.W700 else FontWeight.W500,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
