package com.example.ui.screens

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.NumberRegistryEntry
import com.example.data.UserProfile
import com.example.data.formatSixDigit
import com.example.ui.components.SquircleLarge
import com.example.ui.components.SquircleMedium
import com.example.ui.components.lightweightLiquidGlass
import com.example.ui.components.liquidGlassRim
import com.example.ui.theme.AccentRed
import com.example.ui.theme.LocalBitChordConfig
import com.example.ui.viewmodel.DialerLookupState

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DialerScreen(
    myProfile: UserProfile?,
    dialerState: DialerLookupState,
    bottomInsetPadding: PaddingValues,
    onDigitClick: (Char) -> Unit,
    onBackspace: () -> Unit,
    onClearAll: () -> Unit,
    onStartAudioCall: (NumberRegistryEntry) -> Unit,
    onStartVideoCall: (NumberRegistryEntry) -> Unit,
    onStartChat: (NumberRegistryEntry) -> Unit,
    onQuickSaveContact: (NumberRegistryEntry) -> Unit,
    onOpenSettings: () -> Unit,
    onCopiedMyNumber: () -> Unit
) {
    val config = LocalBitChordConfig.current
    val haptics = LocalHapticFeedback.current
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current

    val myNumber = myProfile?.sixDigitId.orEmpty()
    val isSelf = dialerState.foundEntry?.ownerUid == myProfile?.userId && myNumber.isNotBlank()
    val validTarget = dialerState.foundEntry?.takeIf { !isSelf }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(bottom = bottomInsetPadding.calculateBottomPadding()),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top Identity Glass Card
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .lightweightLiquidGlass(shape = SquircleLarge)
                    .clickable {
                        if (myNumber.isNotBlank()) {
                            clipboard.setText(AnnotatedString(myNumber))
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onCopiedMyNumber()
                        }
                    }
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .testTag("my_number_card"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.dialer_my_number_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = if (myNumber.length == 6) formatSixDigit(myNumber) else "— — —",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.W800,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.width(8.dp))
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = "Salin nomor",
                            tint = config.iosGreen,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                val context = androidx.compose.ui.platform.LocalContext.current
                if (myNumber.length == 6) {
                    IconButton(
                        onClick = {
                            val shareText = "Hubungi saya gratis di KOKORO (Suara, Video & Pesan) dengan ID 6-digit: ${formatSixDigit(myNumber)}"
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, shareText)
                            }
                            runCatching {
                                context.startActivity(Intent.createChooser(sendIntent, "Bagikan Nomor KOKORO"))
                            }
                        },
                        modifier = Modifier.testTag("share_my_number_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = "Bagikan nomor",
                            tint = config.iosGreen
                        )
                    }
                }

                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.testTag("open_settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = stringResource(R.string.settings_title),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            Spacer(Modifier.height(22.dp))

            // Dialed 6-Digit Display
            Text(
                text = if (dialerState.digits.isEmpty()) {
                    stringResource(R.string.dialer_placeholder)
                } else {
                    formatSixDigit(dialerState.digits)
                },
                style = if (dialerState.digits.isEmpty()) {
                    MaterialTheme.typography.titleLarge
                } else {
                    MaterialTheme.typography.displayLarge.copy(fontSize = 42.sp, letterSpacing = 4.sp)
                },
                color = if (dialerState.digits.isEmpty()) {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                } else {
                    MaterialTheme.colorScheme.onBackground
                },
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("dialer_number_display")
            )

            Spacer(Modifier.height(8.dp))

            // Live Lookup Status Pill
            Box(
                modifier = Modifier.height(36.dp),
                contentAlignment = Alignment.Center
            ) {
                when {
                    dialerState.isLoading -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Mencari nomor…",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    isSelf -> {
                        Text(
                            text = stringResource(R.string.dialer_lookup_self),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    validTarget != null -> {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(percent = 50))
                                .background(config.iosGreen.copy(alpha = 0.16f))
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.dialer_lookup_found, validTarget.displayName),
                                style = MaterialTheme.typography.labelMedium,
                                color = config.iosGreen
                            )
                            Spacer(Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(percent = 50))
                                    .clickable { onQuickSaveContact(validTarget) }
                                    .padding(horizontal = 4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PersonAdd,
                                    contentDescription = "Simpan kontak",
                                    tint = config.iosGreen,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                    dialerState.notFound -> {
                        Text(
                            text = stringResource(R.string.dialer_lookup_not_found),
                            style = MaterialTheme.typography.labelMedium,
                            color = AccentRed
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // Tactile BitChord Keypad
            val keyRows = listOf(
                listOf('1' to "", '2' to "ABC", '3' to "DEF"),
                listOf('4' to "GHI", '5' to "JKL", '6' to "MNO"),
                listOf('7' to "PQRS", '8' to "TUV", '9' to "WXYZ")
            )

            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                keyRows.forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        row.forEach { (digit, sub) ->
                            DialerKeyButton(
                                digit = digit.toString(),
                                subLabel = sub,
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onDigitClick(digit)
                                }
                            )
                        }
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 86.dp, height = 68.dp)
                            .lightweightLiquidGlass(shape = SquircleMedium)
                            .clickable(enabled = dialerState.digits.isNotEmpty()) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onClearAll()
                            }
                            .testTag("dialer_clear_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "HAPUS",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (dialerState.digits.isNotEmpty()) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                            }
                        )
                    }

                    DialerKeyButton(
                        digit = "0",
                        subLabel = "+",
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onDigitClick('0')
                        }
                    )

                    Box(
                        modifier = Modifier
                            .size(width = 86.dp, height = 68.dp)
                            .lightweightLiquidGlass(shape = SquircleMedium)
                            .combinedClickable(
                                enabled = dialerState.digits.isNotEmpty(),
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onBackspace()
                                },
                                onLongClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onClearAll()
                                }
                            )
                            .testTag("dialer_backspace_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Backspace,
                            contentDescription = "Hapus satu digit",
                            tint = if (dialerState.digits.isNotEmpty()) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                            },
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(22.dp))

            // Primary Action Capsules: Voice Call, Video Call, Quick Chat
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = { validTarget?.let(onStartAudioCall) },
                    enabled = validTarget != null,
                    shape = RoundedCornerShape(percent = 50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = config.iosGreen,
                        contentColor = Color.Black
                    ),
                    modifier = Modifier
                        .weight(1.4f)
                        .height(54.dp)
                        .liquidGlassRim(RoundedCornerShape(percent = 50))
                        .testTag("dialer_audio_call_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Call,
                        contentDescription = stringResource(R.string.dialer_call_audio),
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.dialer_call_audio),
                        fontWeight = FontWeight.W700,
                        fontSize = 14.sp
                    )
                }

                Button(
                    onClick = { validTarget?.let(onStartVideoCall) },
                    enabled = validTarget != null,
                    shape = RoundedCornerShape(percent = 50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(54.dp)
                        .testTag("dialer_video_call_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Videocam,
                        contentDescription = stringResource(R.string.dialer_call_video),
                        modifier = Modifier.size(20.dp)
                    )
                }

                Button(
                    onClick = { validTarget?.let(onStartChat) },
                    enabled = validTarget != null,
                    shape = RoundedCornerShape(percent = 50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(54.dp)
                        .testTag("dialer_chat_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Chat,
                        contentDescription = stringResource(R.string.dialer_send_message),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            AnimatedVisibility(visible = dialerState.digits.length < 6) {
                Text(
                    text = "Ketik 6 digit nomor HP tujuan untuk telepon suara, video call, atau kirim pesan gratis.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 14.dp, start = 12.dp, end = 12.dp)
                )
            }
        }
    }
}

@Composable
private fun DialerKeyButton(
    digit: String,
    subLabel: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(width = 86.dp, height = 68.dp)
            .lightweightLiquidGlass(shape = SquircleMedium)
            .clickable(onClick = onClick)
            .testTag("dialer_key_$digit"),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = digit,
                fontSize = 26.sp,
                fontWeight = FontWeight.W600,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (subLabel.isNotEmpty()) {
                Text(
                    text = subLabel,
                    fontSize = 10.sp,
                    letterSpacing = 1.2.sp,
                    fontWeight = FontWeight.W600,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
