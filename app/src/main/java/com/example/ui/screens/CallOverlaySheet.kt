package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FlipCameraAndroid
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.example.call.ActiveCallUiState
import com.example.call.CallUiPhase
import com.example.data.ChatMessage
import com.example.data.formatSixDigit
import com.example.ui.components.SquircleMedium
import com.example.ui.components.SquircleSmall
import com.example.ui.components.lightweightLiquidGlass
import com.example.ui.components.liquidGlassRim
import com.example.ui.components.PlayerSheetMotion
import com.example.ui.theme.AccentRed
import com.example.ui.theme.LocalBitChordConfig
import org.webrtc.EglBase
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoTrack

/**
 * Full-screen Call Overlay using BitChord PlayerSheetMotion critically damped spring (stiffness = 195f).
 */
@Composable
fun CallOverlaySheet(
    callState: ActiveCallUiState,
    currentUserId: String,
    inCallMessages: List<ChatMessage>,
    eglBase: EglBase?,
    localVideoTrack: VideoTrack?,
    remoteVideoTrack: VideoTrack?,
    onAccept: () -> Unit,
    onDeclineOrEnd: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onToggleVideo: () -> Unit,
    onFlipCamera: () -> Unit,
    onMinimize: () -> Unit,
    onSendQuickMessage: (String) -> Unit
) {
    val visible = callState.phase != CallUiPhase.IDLE && !callState.isMinimized
    var showQuickChat by remember(callState.callId) { mutableStateOf(false) }
    var quickDraft by remember(callState.callId) { mutableStateOf("") }
    val view = androidx.compose.ui.platform.LocalView.current

    DisposableEffect(visible, callState.phase) {
        val shouldKeepOn = visible && callState.phase != CallUiPhase.IDLE
        val previous = view.keepScreenOn
        if (shouldKeepOn) {
            view.keepScreenOn = true
        }
        onDispose {
            view.keepScreenOn = previous
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(animationSpec = tween(220)) + slideInVertically(
            animationSpec = PlayerSheetMotion.slideSpec(),
            initialOffsetY = { it / 2 }
        ),
        exit = fadeOut(animationSpec = tween(180)) + slideOutVertically(
            animationSpec = PlayerSheetMotion.slideSpec(),
            targetOffsetY = { it }
        )
    ) {
        BackHandler {
            if (callState.phase == CallUiPhase.CONNECTED ||
                callState.phase == CallUiPhase.OUTGOING_RINGING ||
                callState.phase == CallUiPhase.CONNECTING
            ) {
                onMinimize()
            }
        }

        val config = LocalBitChordConfig.current
        val pulse = rememberInfiniteTransition(label = "CallAvatarPulse")
        val avatarScale by pulse.animateFloat(
            initialValue = 0.96f,
            targetValue = 1.08f,
            animationSpec = infiniteRepeatable(
                animation = tween(1400),
                repeatMode = RepeatMode.Reverse
            ),
            label = "AvatarPulseScale"
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF0A0D0B),
                            Color(0xFF000000),
                            Color(0xFF0D0D0F)
                        )
                    )
                )
        ) {
            // Remote Full-Bleed WebRTC Video
            if (eglBase != null && remoteVideoTrack != null) {
                WebRtcVideoRenderer(
                    eglBase = eglBase,
                    videoTrack = remoteVideoTrack,
                    isMirror = false,
                    isOverlay = false,
                    modifier = Modifier.fillMaxSize()
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Top Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (callState.phase != CallUiPhase.INCOMING_RINGING) {
                        IconButton(
                            onClick = onMinimize,
                            modifier = Modifier.testTag("call_minimize_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = stringResource(R.string.call_minimize),
                                tint = Color.White,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    } else {
                        Spacer(Modifier.size(48.dp))
                    }

                    Spacer(Modifier.weight(1f))

                    Text(
                        text = if (callState.isVideoCall) "Video Call Terenkripsi" else "Telepon Gratis WebRTC",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.75f)
                    )

                    Spacer(Modifier.weight(1f))

                    if (callState.isLocalVideoEnabled) {
                        IconButton(
                            onClick = onFlipCamera,
                            modifier = Modifier.testTag("call_flip_camera_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FlipCameraAndroid,
                                contentDescription = stringResource(R.string.call_flip_camera),
                                tint = Color.White
                            )
                        }
                    } else {
                        Spacer(Modifier.size(48.dp))
                    }
                }

                Spacer(Modifier.height(24.dp))

                // Peer Identity & Status
                if (remoteVideoTrack == null) {
                    Box(
                        modifier = Modifier
                            .size(120.dp)
                            .scale(if (callState.phase != CallUiPhase.CONNECTED) avatarScale else 1f)
                            .clip(CircleShape)
                            .background(config.iosGreen.copy(alpha = 0.18f))
                            .liquidGlassRim(CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = callState.peerName.take(1).uppercase(),
                            fontSize = 44.sp,
                            fontWeight = FontWeight.W800,
                            color = config.iosGreen
                        )
                    }
                    Spacer(Modifier.height(20.dp))
                }

                Text(
                    text = callState.peerName.ifBlank { formatSixDigit(callState.peerNumber) },
                    style = MaterialTheme.typography.headlineLarge,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "ID: ${formatSixDigit(callState.peerNumber)}",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White.copy(alpha = 0.72f)
                )
                Spacer(Modifier.height(8.dp))

                val statusLabel = when (callState.phase) {
                    CallUiPhase.OUTGOING_RINGING -> stringResource(R.string.call_status_ringing_out)
                    CallUiPhase.INCOMING_RINGING -> stringResource(R.string.call_status_ringing_in)
                    CallUiPhase.CONNECTING -> stringResource(R.string.call_status_connecting)
                    CallUiPhase.CONNECTED -> formatTimer(callState.durationSeconds)
                    CallUiPhase.IDLE -> ""
                }

                Text(
                    text = statusLabel,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (callState.phase == CallUiPhase.CONNECTED) config.iosGreen else Color.White.copy(alpha = 0.85f),
                    fontWeight = FontWeight.W700
                )

                if (callState.phase == CallUiPhase.CONNECTED) {
                    val (badgeColor, badgeText) = when (callState.connectionQuality) {
                        com.example.call.CallConnectionQuality.GOOD -> config.iosGreen to "Koneksi stabil"
                        com.example.call.CallConnectionQuality.CONNECTING -> Color(0xFFFFD60A) to "Menghubungkan media…"
                        com.example.call.CallConnectionQuality.RECONNECTING -> AccentRed to "Menyambung ulang…"
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(percent = 50))
                            .background(badgeColor.copy(alpha = 0.22f))
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(badgeColor)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.92f)
                        )
                    }
                }

                Spacer(Modifier.weight(1f))

                // Local Video PiP
                if (eglBase != null && callState.isLocalVideoEnabled && localVideoTrack != null) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.End)
                            .padding(bottom = 16.dp)
                            .size(width = 112.dp, height = 156.dp)
                            .clip(SquircleMedium)
                            .liquidGlassRim(SquircleMedium)
                    ) {
                        WebRtcVideoRenderer(
                            eglBase = eglBase,
                            videoTrack = localVideoTrack,
                            isMirror = true,
                            isOverlay = true,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }

                // Bottom Controls
                if (callState.phase == CallUiPhase.INCOMING_RINGING) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 24.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(CircleShape)
                                    .background(AccentRed)
                                    .clickable(onClick = onDeclineOrEnd)
                                    .testTag("incoming_decline_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CallEnd,
                                    contentDescription = stringResource(R.string.call_decline),
                                    tint = Color.White,
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = stringResource(R.string.call_decline),
                                color = Color.White,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }

                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(CircleShape)
                                    .background(config.iosGreen)
                                    .clickable(onClick = onAccept)
                                    .testTag("incoming_accept_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Call,
                                    contentDescription = stringResource(R.string.call_accept),
                                    tint = Color.Black,
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = stringResource(R.string.call_accept),
                                color = Color.White,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(SquircleMedium)
                            .background(Color(0xCC141416))
                            .liquidGlassRim(SquircleMedium)
                            .padding(horizontal = 16.dp, vertical = 18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            CallControlTile(
                                icon = if (callState.isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                                label = stringResource(R.string.call_mute),
                                active = callState.isMuted,
                                onClick = onToggleMute,
                                testTag = "call_mute_button"
                            )
                            CallControlTile(
                                icon = Icons.AutoMirrored.Rounded.VolumeUp,
                                label = stringResource(R.string.call_speaker),
                                active = callState.isSpeakerOn,
                                onClick = onToggleSpeaker,
                                testTag = "call_speaker_button"
                            )
                            CallControlTile(
                                icon = if (callState.isLocalVideoEnabled) Icons.Rounded.Videocam else Icons.Rounded.VideocamOff,
                                label = stringResource(R.string.call_video),
                                active = callState.isLocalVideoEnabled,
                                onClick = onToggleVideo,
                                testTag = "call_video_button"
                            )
                            CallControlTile(
                                icon = Icons.AutoMirrored.Rounded.Chat,
                                label = stringResource(R.string.call_quick_chat),
                                active = showQuickChat,
                                onClick = { showQuickChat = !showQuickChat },
                                testTag = "call_quick_chat_button"
                            )
                        }

                        AnimatedVisibility(visible = showQuickChat) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 14.dp)
                                    .clip(SquircleMedium)
                                    .background(Color.Black.copy(alpha = 0.55f))
                                    .padding(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = stringResource(R.string.call_quick_chat),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.White,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(onClick = { showQuickChat = false }) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Tutup pesan cepat",
                                            tint = Color.White
                                        )
                                    }
                                }
                                LazyColumn(
                                    modifier = Modifier.fillMaxWidth().height(110.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    items(inCallMessages.takeLast(12), key = { it.id }) { msg ->
                                        val isMine = msg.senderUid == currentUserId
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start
                                        ) {
                                            Text(
                                                text = msg.text,
                                                color = if (isMine) Color.Black else Color.White,
                                                style = MaterialTheme.typography.bodyMedium,
                                                modifier = Modifier
                                                    .clip(SquircleSmall)
                                                    .background(
                                                        if (isMine) config.iosGreen
                                                        else Color.White.copy(alpha = 0.16f)
                                                    )
                                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                                            )
                                        }
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedTextField(
                                        value = quickDraft,
                                        onValueChange = { quickDraft = it.take(500) },
                                        placeholder = { Text("Kirim pesan saat telepon…", color = Color.White.copy(alpha = 0.6f)) },
                                        singleLine = true,
                                        shape = RoundedCornerShape(percent = 50),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedTextColor = Color.White,
                                            unfocusedTextColor = Color.White
                                        ),
                                        modifier = Modifier.weight(1f).testTag("call_quick_chat_input")
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    IconButton(
                                        onClick = {
                                            val text = quickDraft.trim()
                                            if (text.isNotEmpty()) {
                                                onSendQuickMessage(text)
                                                quickDraft = ""
                                            }
                                        },
                                        enabled = quickDraft.isNotBlank(),
                                        modifier = Modifier.testTag("call_quick_chat_send")
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.Send,
                                            contentDescription = "Kirim",
                                            tint = config.iosGreen
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(18.dp))

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                                .clip(RoundedCornerShape(percent = 50))
                                .background(AccentRed)
                                .clickable(onClick = onDeclineOrEnd)
                                .testTag("call_end_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.CallEnd,
                                    contentDescription = stringResource(R.string.call_end),
                                    tint = Color.White,
                                    modifier = Modifier.size(24.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.call_end),
                                    color = Color.White,
                                    fontWeight = FontWeight.W700,
                                    fontSize = 16.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CallControlTile(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(if (active) Color.White else Color.White.copy(alpha = 0.16f))
                .clickable(onClick = onClick)
                .testTag(testTag),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (active) Color.Black else Color.White,
                modifier = Modifier.size(24.dp)
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            color = Color.White.copy(alpha = 0.85f),
            style = MaterialTheme.typography.labelSmall
        )
    }
}

@Composable
private fun WebRtcVideoRenderer(
    eglBase: EglBase,
    videoTrack: VideoTrack,
    isMirror: Boolean,
    isOverlay: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val renderer = remember(eglBase, isMirror, isOverlay) {
        SurfaceViewRenderer(context).apply {
            init(eglBase.eglBaseContext, null)
            setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
            setEnableHardwareScaler(true)
            setMirror(isMirror)
            if (isOverlay) {
                setZOrderMediaOverlay(true)
            }
        }
    }

    DisposableEffect(videoTrack) {
        videoTrack.addSink(renderer)
        onDispose {
            try {
                videoTrack.removeSink(renderer)
            } catch (_: Exception) {}
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            try {
                renderer.release()
            } catch (_: Exception) {}
        }
    }

    AndroidView(
        factory = { renderer },
        modifier = modifier
    )
}

fun formatTimer(seconds: Long): String {
    val safe = seconds.coerceAtLeast(0L)
    val hours = safe / 3600L
    val mins = (safe % 3600L) / 60L
    val secs = safe % 60L
    return if (hours > 0L) {
        String.format(java.util.Locale.ROOT, "%d:%02d:%02d", hours, mins, secs)
    } else {
        String.format(java.util.Locale.ROOT, "%02d:%02d", mins, secs)
    }
}
