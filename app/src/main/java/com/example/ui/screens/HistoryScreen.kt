package com.example.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallMade
import androidx.compose.material.icons.automirrored.rounded.CallMissed
import androidx.compose.material.icons.automirrored.rounded.CallReceived
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.CallDirection
import com.example.data.CallHistoryEntry
import com.example.data.CallMediaType
import com.example.data.UiState
import com.example.data.formatSixDigit
import com.example.ui.components.SquircleMedium
import com.example.ui.components.SquircleSmall
import com.example.ui.components.lightweightLiquidGlass
import com.example.ui.theme.AccentRed
import com.example.ui.theme.LocalBitChordConfig
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun HistoryScreen(
    historyState: UiState<List<CallHistoryEntry>>,
    bottomInsetPadding: PaddingValues,
    onCallBack: (peerNumber: String, isVideo: Boolean) -> Unit,
    onDeleteEntry: (historyId: String) -> Unit
) {
    val config = LocalBitChordConfig.current

    Box(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxSize()
        ) {
            Text(
                text = stringResource(R.string.tab_history),
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 12.dp)
            )

            when (historyState) {
                is UiState.Loading -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = config.iosGreen)
                    }
                }
                is UiState.Error -> {
                    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        Text(
                            text = historyState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = AccentRed,
                            textAlign = TextAlign.Center
                        )
                    }
                }
                is UiState.Success -> {
                    val items = historyState.data
                    if (items.isEmpty()) {
                        EmptyBitChordState(
                            icon = Icons.Rounded.History,
                            title = stringResource(R.string.empty_history_title),
                            subtitle = stringResource(R.string.empty_history_subtitle)
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(
                                start = 16.dp,
                                end = 16.dp,
                                top = 4.dp,
                                bottom = bottomInsetPadding.calculateBottomPadding() + 16.dp
                            ),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(items, key = { it.id }) { entry ->
                                val direction = CallDirection.fromWire(entry.direction)
                                val mediaType = CallMediaType.fromWire(entry.callType)
                                val isMissed = direction == CallDirection.MISSED
                                val timeText = entry.createdAt?.toDate()?.let {
                                    SimpleDateFormat("dd MMM, HH:mm", Locale.forLanguageTag("id-ID")).format(it)
                                } ?: "Baru saja"

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .lightweightLiquidGlass(shape = SquircleMedium)
                                        .padding(horizontal = 14.dp, vertical = 12.dp)
                                        .testTag("history_item_${entry.id}"),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(42.dp)
                                            .clip(SquircleSmall)
                                            .background(
                                                if (isMissed) AccentRed.copy(alpha = 0.16f)
                                                else config.iosGreen.copy(alpha = 0.14f)
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = when (direction) {
                                                CallDirection.OUTGOING -> Icons.AutoMirrored.Rounded.CallMade
                                                CallDirection.INCOMING -> Icons.AutoMirrored.Rounded.CallReceived
                                                CallDirection.MISSED -> Icons.AutoMirrored.Rounded.CallMissed
                                            },
                                            contentDescription = entry.direction,
                                            tint = if (isMissed) AccentRed else config.iosGreen,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }

                                    Spacer(Modifier.width(12.dp))

                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = entry.peerName,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.W600,
                                            color = if (isMissed) AccentRed else MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = "${formatSixDigit(entry.peerNumber)} • ${
                                                if (mediaType == CallMediaType.VIDEO) "Video" else "Suara"
                                            } • ${formatDurationShort(entry.durationSeconds)} • $timeText",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    IconButton(
                                        onClick = { onCallBack(entry.peerNumber, mediaType == CallMediaType.VIDEO) }
                                    ) {
                                        Icon(
                                            imageVector = if (mediaType == CallMediaType.VIDEO) {
                                                Icons.Rounded.Videocam
                                            } else {
                                                Icons.Rounded.Call
                                            },
                                            contentDescription = "Telepon ulang",
                                            tint = config.iosGreen
                                        )
                                    }

                                    IconButton(onClick = { onDeleteEntry(entry.id) }) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = "Hapus riwayat",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun EmptyBitChordState(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .lightweightLiquidGlass(shape = SquircleMedium)
                .padding(24.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(44.dp)
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

fun formatDurationShort(seconds: Long): String {
    if (seconds <= 0L) return "0 dtk"
    val mins = seconds / 60L
    val secs = seconds % 60L
    return if (mins > 0L) "${mins}m ${secs}d" else "${secs} dtk"
}
