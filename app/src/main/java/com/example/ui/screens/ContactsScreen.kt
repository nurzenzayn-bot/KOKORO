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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ContactEntry
import com.example.data.UiState
import com.example.data.formatSixDigit
import com.example.ui.components.SquircleMedium
import com.example.ui.components.SquircleSmall
import com.example.ui.components.lightweightLiquidGlass
import com.example.ui.theme.AccentRed
import com.example.ui.theme.LocalBitChordConfig

@Composable
fun ContactsScreen(
    contactsState: UiState<List<ContactEntry>>,
    bottomInsetPadding: PaddingValues,
    onCallContact: (number: String, isVideo: Boolean) -> Unit,
    onMessageContact: (number: String) -> Unit,
    onSaveContact: (number: String, nickname: String, favorite: Boolean) -> Unit,
    onToggleFavorite: (number: String, favorite: Boolean) -> Unit,
    onDeleteContact: (number: String) -> Unit
) {
    val config = LocalBitChordConfig.current
    var showAddDialog by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    val hasAnyContacts = (contactsState as? UiState.Success)?.data?.isNotEmpty() == true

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
                    text = stringResource(R.string.tab_contacts),
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f)
                )

                Button(
                    onClick = { showAddDialog = true },
                    shape = RoundedCornerShape(percent = 50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("add_contact_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Tambah Kontak",
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Tambah", fontWeight = FontWeight.W700)
                }
            }

            if (hasAnyContacts) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it.take(50) },
                    placeholder = { Text("Cari nama atau 6 digit…") },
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
                        .testTag("contacts_search_input")
                )
            }

            when (contactsState) {
                is UiState.Loading -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = config.iosGreen)
                    }
                }
                is UiState.Error -> {
                    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        Text(
                            text = contactsState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = AccentRed,
                            textAlign = TextAlign.Center
                        )
                    }
                }
                is UiState.Success -> {
                    val allContacts = contactsState.data
                    val contacts = filterContacts(allContacts, searchQuery)
                    if (contacts.isEmpty()) {
                        EmptyBitChordState(
                            icon = Icons.Rounded.Contacts,
                            title = if (allContacts.isNotEmpty() && searchQuery.isNotBlank()) {
                                "Kontak Tidak Ditemukan"
                            } else {
                                stringResource(R.string.empty_contacts_title)
                            },
                            subtitle = if (allContacts.isNotEmpty() && searchQuery.isNotBlank()) {
                                "Coba kata kunci nama atau nomor 6 digit lain."
                            } else {
                                stringResource(R.string.empty_contacts_subtitle)
                            }
                        )
                    } else {
                        val favorites = if (searchQuery.isBlank()) contacts.filter { it.favorite } else emptyList()
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(
                                start = 16.dp,
                                end = 16.dp,
                                top = 6.dp,
                                bottom = bottomInsetPadding.calculateBottomPadding() + 16.dp
                            ),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (favorites.isNotEmpty()) {
                                item(key = "favorites_strip") {
                                    Column {
                                        Text(
                                            text = "Favorit",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)
                                        )
                                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                            items(favorites, key = { "fav_${it.contactNumber}" }) { fav ->
                                                Column(
                                                    modifier = Modifier
                                                        .width(120.dp)
                                                        .lightweightLiquidGlass(shape = SquircleMedium)
                                                        .padding(12.dp),
                                                    horizontalAlignment = Alignment.CenterHorizontally
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(44.dp)
                                                            .clip(SquircleSmall)
                                                            .background(config.iosGreen.copy(alpha = 0.2f)),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Text(
                                                            text = fav.nickname.take(1).uppercase(),
                                                            style = MaterialTheme.typography.titleLarge,
                                                            color = config.iosGreen
                                                        )
                                                    }
                                                    Spacer(Modifier.height(6.dp))
                                                    Text(
                                                        text = fav.nickname,
                                                        style = MaterialTheme.typography.labelMedium,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        text = formatSixDigit(fav.contactNumber),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                    IconButton(
                                                        onClick = { onCallContact(fav.contactNumber, false) }
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Call,
                                                            contentDescription = "Telepon ${fav.nickname}",
                                                            tint = config.iosGreen
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        Spacer(Modifier.height(10.dp))
                                    }
                                }
                            }

                            items(contacts, key = { it.contactNumber }) { contact ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .lightweightLiquidGlass(shape = SquircleMedium)
                                        .padding(horizontal = 14.dp, vertical = 10.dp)
                                        .testTag("contact_item_${contact.contactNumber}"),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(SquircleSmall)
                                            .background(MaterialTheme.colorScheme.surfaceVariant),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = contact.nickname.take(1).uppercase(),
                                            style = MaterialTheme.typography.titleLarge,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }

                                    Spacer(Modifier.width(12.dp))

                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = contact.nickname,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.W600,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = formatSixDigit(contact.contactNumber),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }

                                    IconButton(onClick = { onCallContact(contact.contactNumber, false) }) {
                                        Icon(
                                            imageVector = Icons.Rounded.Call,
                                            contentDescription = "Telepon Suara",
                                            tint = config.iosGreen
                                        )
                                    }

                                    IconButton(onClick = { onCallContact(contact.contactNumber, true) }) {
                                        Icon(
                                            imageVector = Icons.Rounded.Videocam,
                                            contentDescription = "Video Call",
                                            tint = MaterialTheme.colorScheme.onSurface
                                        )
                                    }

                                    var menuExpanded by remember(contact.contactNumber) { mutableStateOf(false) }
                                    Box {
                                        IconButton(onClick = { menuExpanded = true }) {
                                            Icon(
                                                imageVector = Icons.Rounded.MoreVert,
                                                contentDescription = "Menu lainnya",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        DropdownMenu(
                                            expanded = menuExpanded,
                                            onDismissRequest = { menuExpanded = false }
                                        ) {
                                            DropdownMenuItem(
                                                text = { Text("Kirim Pesan") },
                                                leadingIcon = {
                                                    Icon(Icons.AutoMirrored.Rounded.Chat, contentDescription = null)
                                                },
                                                onClick = {
                                                    menuExpanded = false
                                                    onMessageContact(contact.contactNumber)
                                                }
                                            )
                                            DropdownMenuItem(
                                                text = { Text(if (contact.favorite) "Hapus dari Favorit" else "Tambah ke Favorit") },
                                                leadingIcon = {
                                                    Icon(
                                                        imageVector = if (contact.favorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                                        contentDescription = null,
                                                        tint = if (contact.favorite) config.iosGreen else MaterialTheme.colorScheme.onSurface
                                                    )
                                                },
                                                onClick = {
                                                    menuExpanded = false
                                                    onToggleFavorite(contact.contactNumber, !contact.favorite)
                                                }
                                            )
                                            val contactContext = androidx.compose.ui.platform.LocalContext.current
                                            val isBlocked = remember(contact.contactNumber, menuExpanded) {
                                                com.example.data.BlockedNumbersStore.isBlocked(contactContext, contact.contactNumber)
                                            }
                                            DropdownMenuItem(
                                                text = { Text(if (isBlocked) "Buka Blokir" else "Blokir Nomor") },
                                                leadingIcon = {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Block,
                                                        contentDescription = null,
                                                        tint = if (isBlocked) config.iosGreen else MaterialTheme.colorScheme.onSurface
                                                    )
                                                },
                                                onClick = {
                                                    menuExpanded = false
                                                    if (isBlocked) {
                                                        com.example.data.BlockedNumbersStore.unblock(contactContext, contact.contactNumber)
                                                    } else {
                                                        com.example.data.BlockedNumbersStore.block(contactContext, contact.contactNumber)
                                                    }
                                                }
                                            )
                                            DropdownMenuItem(
                                                text = { Text("Hapus Kontak", color = AccentRed) },
                                                leadingIcon = {
                                                    Icon(
                                                        imageVector = Icons.Rounded.DeleteOutline,
                                                        contentDescription = null,
                                                        tint = AccentRed
                                                    )
                                                },
                                                onClick = {
                                                    menuExpanded = false
                                                    onDeleteContact(contact.contactNumber)
                                                }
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

    if (showAddDialog) {
        AddContactDialog(
            onDismiss = { showAddDialog = false },
            onSave = { num, nick ->
                onSaveContact(num, nick, false)
                showAddDialog = false
            }
        )
    }
}

@Composable
private fun AddContactDialog(
    onDismiss: () -> Unit,
    onSave: (number: String, nickname: String) -> Unit
) {
    var number by remember { mutableStateOf("") }
    var nickname by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = SquircleMedium,
        title = {
            Text(
                text = "Tambah Kontak 6-Digit",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = number,
                    onValueChange = { raw -> number = raw.filter { it.isDigit() }.take(6) },
                    label = { Text("Nomor 6 Digit") },
                    placeholder = { Text("Contoh: 482910") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth().testTag("add_contact_number_input")
                )
                OutlinedTextField(
                    value = nickname,
                    onValueChange = { nickname = it.take(50) },
                    label = { Text("Nama Panggilan") },
                    placeholder = { Text("Contoh: Budi") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("add_contact_name_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(number, nickname) },
                enabled = number.length == 6 && nickname.isNotBlank(),
                shape = RoundedCornerShape(percent = 50),
                modifier = Modifier.testTag("confirm_save_contact_button")
            ) {
                Text("Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}

fun filterContacts(
    contacts: List<ContactEntry>,
    query: String
): List<ContactEntry> {
    val clean = query.trim().lowercase()
    if (clean.isEmpty()) return contacts
    val digitsOnly = clean.filter { it.isDigit() }
    return contacts.filter { contact ->
        contact.nickname.lowercase().contains(clean) ||
            (digitsOnly.isNotEmpty() && contact.contactNumber.contains(digitsOnly))
    }
}
