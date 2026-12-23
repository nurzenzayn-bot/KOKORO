package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ChatMessage
import com.example.data.ConversationThread
import com.example.data.NumberRegistryEntry
import com.example.data.UiState
import com.example.data.formatSixDigit
import com.example.ui.components.SquircleMedium
import com.example.ui.components.SquircleSmall
import com.example.ui.components.lightweightLiquidGlass
import com.example.ui.components.ContinuousCornerShape
import com.example.ui.theme.AccentRed
import com.example.ui.theme.LocalBitChordConfig
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun MessagesScreen(
    currentUserId: String,
    conversationsState: UiState<List<ConversationThread>>,
    activePeer: NumberRegistryEntry?,
    messagesState: UiState<List<ChatMessage>>,
    bottomInsetPadding: PaddingValues,
    onOpenThread: (ConversationThread) -> Unit,
    onStartChatByNumber: (String) -> Unit,
    onCloseThread: () -> Unit,
    onSendMessage: (NumberRegistryEntry, String) -> Unit,
    onCallPeer: (NumberRegistryEntry, isVideo: Boolean) -> Unit,
    onMessageCopied: () -> Unit = {}
) {
    val config = LocalBitChordConfig.current
    var showNewChatDialog by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    val hasAnyThreads = (conversationsState as? UiState.Success)?.data?.isNotEmpty() == true

    if (activePeer != null) {
        BackHandler { onCloseThread() }
        ChatThreadView(
            currentUserId = currentUserId,
            peer = activePeer,
            messagesState = messagesState,
            onBack = onCloseThread,
            onSend = { text -> onSendMessage(activePeer, text) },
            onCall = { isVideo -> onCallPeer(activePeer, isVideo) },
            onMessageCopied = onMessageCopied
        )
        return
    }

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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 14.dp, top = 16.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.tab_messages),
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f)
                )

                Button(
                    onClick = { showNewChatDialog = true },
                    shape = RoundedCornerShape(percent = 50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("new_chat_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Pesan Baru",
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Pesan Baru", fontWeight = FontWeight.W700)
                }
            }

            if (hasAnyThreads) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it.take(50) },
                    placeholder = { Text("Cari nama, nomor, atau pesan…") },
                    singleLine = true,
                    shape = RoundedCornerShape(percent = 50),
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Hapus pencarian",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .testTag("messages_search_input")
                )
            }

            when (conversationsState) {
                is UiState.Loading -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = config.iosGreen)
                    }
                }
                is UiState.Error -> {
                    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        Text(
                            text = conversationsState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = AccentRed,
                            textAlign = TextAlign.Center
                        )
                    }
                }
                is UiState.Success -> {
                    val allThreads = conversationsState.data
                    val threads = filterConversations(allThreads, currentUserId, searchQuery)
                    if (threads.isEmpty()) {
                        EmptyBitChordState(
                            icon = Icons.AutoMirrored.Rounded.Chat,
                            title = if (allThreads.isNotEmpty() && searchQuery.isNotBlank()) {
                                "Percakapan Tidak Ditemukan"
                            } else {
                                stringResource(R.string.empty_messages_title)
                            },
                            subtitle = if (allThreads.isNotEmpty() && searchQuery.isNotBlank()) {
                                "Coba kata kunci atau nomor 6 digit lain."
                            } else {
                                stringResource(R.string.empty_messages_subtitle)
                            }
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
                            items(threads, key = { it.id }) { thread ->
                                val isUserA = thread.participantAUid == currentUserId
                                val peerName = if (isUserA) thread.participantBName else thread.participantAName
                                val peerNumber = if (isUserA) thread.participantBNumber else thread.participantANumber
                                val timeText = (thread.updatedAt ?: thread.createdAt)?.toDate()?.let {
                                    SimpleDateFormat("HH:mm", Locale.forLanguageTag("id-ID")).format(it)
                                } ?: ""

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .lightweightLiquidGlass(shape = SquircleMedium)
                                        .clickable { onOpenThread(thread) }
                                        .padding(horizontal = 14.dp, vertical = 12.dp)
                                        .testTag("conversation_item_${thread.id}"),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(46.dp)
                                            .clip(SquircleSmall)
                                            .background(config.iosGreen.copy(alpha = 0.18f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = peerName.take(1).uppercase(),
                                            style = MaterialTheme.typography.titleLarge,
                                            color = config.iosGreen
                                        )
                                    }

                                    Spacer(Modifier.width(12.dp))

                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "$peerName • ${formatSixDigit(peerNumber)}",
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.W600,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Text(
                                                text = timeText,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Spacer(Modifier.height(3.dp))
                                        Text(
                                            text = thread.lastMessageText,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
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

    if (showNewChatDialog) {
        var number by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewChatDialog = false },
            shape = SquircleMedium,
            title = { Text("Kirim Pesan ke 6-Digit") },
            text = {
                OutlinedTextField(
                    value = number,
                    onValueChange = { raw -> number = raw.filter { it.isDigit() }.take(6) },
                    label = { Text("Nomor 6 Digit Tujuan") },
                    placeholder = { Text("Contoh: 482910") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth().testTag("new_chat_number_input")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onStartChatByNumber(number)
                        showNewChatDialog = false
                    },
                    enabled = number.length == 6,
                    shape = RoundedCornerShape(percent = 50),
                    modifier = Modifier.testTag("confirm_new_chat_button")
                ) {
                    Text("Mulai")
                }
            },
            dismissButton = {
                TextButton(onClick = { showNewChatDialog = false }) {
                    Text("Batal")
                }
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatThreadView(
    currentUserId: String,
    peer: NumberRegistryEntry,
    messagesState: UiState<List<ChatMessage>>,
    onBack: () -> Unit,
    onSend: (String) -> Unit,
    onCall: (isVideo: Boolean) -> Unit,
    onMessageCopied: () -> Unit = {}
) {
    val config = LocalBitChordConfig.current
    val haptics = LocalHapticFeedback.current
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    var draft by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    val messages = (messagesState as? UiState.Success)?.data.orEmpty()
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        // Glass Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .lightweightLiquidGlass(
                    shape = ContinuousCornerShape(
                        topStart = CornerSize(0.dp),
                        topEnd = CornerSize(0.dp),
                        bottomEnd = CornerSize(24.dp),
                        bottomStart = CornerSize(24.dp)
                    )
                )
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("chat_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Kembali"
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = peer.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.W700,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "ID: ${formatSixDigit(peer.sixDigitId)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = config.iosGreen
                )
            }

            IconButton(onClick = { onCall(false) }) {
                Icon(
                    imageVector = Icons.Rounded.Call,
                    contentDescription = "Telepon Suara",
                    tint = config.iosGreen
                )
            }
            IconButton(onClick = { onCall(true) }) {
                Icon(
                    imageVector = Icons.Rounded.Videocam,
                    contentDescription = "Video Call"
                )
            }
        }

        // Messages List
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(messages, key = { it.id }) { msg ->
                val isMine = msg.senderUid == currentUserId
                val timeText = msg.createdAt?.toDate()?.let {
                    SimpleDateFormat("HH:mm", Locale.forLanguageTag("id-ID")).format(it)
                } ?: ""

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start
                ) {
                    Column(
                        modifier = Modifier
                            .widthIn(max = 290.dp)
                            .clip(SquircleMedium)
                            .background(
                                if (isMine) config.iosGreen
                                else MaterialTheme.colorScheme.surfaceVariant
                            )
                            .combinedClickable(
                                onClick = {},
                                onLongClick = {
                                    clipboard.setText(AnnotatedString(msg.text))
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onMessageCopied()
                                }
                            )
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = msg.text,
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (isMine) Color.Black else MaterialTheme.colorScheme.onSurface
                        )
                        if (timeText.isNotEmpty()) {
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = timeText,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isMine) Color.Black.copy(alpha = 0.6f)
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.align(Alignment.End)
                            )
                        }
                    }
                }
            }
        }

        // Input Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it.take(1000) },
                placeholder = { Text("Tulis pesan singkat…") },
                shape = RoundedCornerShape(percent = 50),
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("chat_message_input")
            )
            Spacer(Modifier.width(8.dp))
            IconButton(
                onClick = {
                    val trimmed = draft.trim()
                    if (trimmed.isNotEmpty()) {
                        onSend(trimmed)
                        draft = ""
                    }
                },
                enabled = draft.isNotBlank(),
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(if (draft.isNotBlank()) config.iosGreen else MaterialTheme.colorScheme.surfaceVariant)
                    .testTag("chat_send_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Send,
                    contentDescription = "Kirim Pesan",
                    tint = if (draft.isNotBlank()) Color.Black else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

fun filterConversations(
    threads: List<ConversationThread>,
    currentUserId: String,
    query: String
): List<ConversationThread> {
    val clean = query.trim().lowercase()
    if (clean.isEmpty()) return threads
    val digitsOnly = clean.filter { it.isDigit() }
    return threads.filter { thread ->
        val isA = thread.participantAUid == currentUserId
        val peerName = if (isA) thread.participantBName else thread.participantAName
        val peerNumber = if (isA) thread.participantBNumber else thread.participantANumber
        peerName.lowercase().contains(clean) ||
            thread.lastMessageText.lowercase().contains(clean) ||
            (digitsOnly.isNotEmpty() && peerNumber.contains(digitsOnly))
    }
}
