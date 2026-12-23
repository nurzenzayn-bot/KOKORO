package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.BuildConfig
import com.example.R
import com.example.data.GitHubUpdateChecker
import com.example.data.UpdateCheckState
import com.example.data.UserProfile
import com.example.data.formatSixDigit
import com.example.ui.components.IosSwitch
import com.example.ui.components.ContinuousCornerShape
import com.example.ui.components.SquircleMedium
import com.example.ui.components.SquircleSmall
import com.example.ui.components.lightweightLiquidGlass
import com.example.ui.theme.AccentRed
import com.example.ui.theme.LocalBitChordConfig

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    profile: UserProfile?,
    repoSlug: String,
    updateState: UpdateCheckState,
    onDismiss: () -> Unit,
    onChangeNumber: () -> Unit,
    onThemeModeChange: (String) -> Unit,
    onDynamicBlurChange: (Boolean) -> Unit,
    onCheckUpdate: (String) -> Unit,
    onDownloadUpdate: (String) -> Unit,
    onSignOut: () -> Unit
) {
    val config = LocalBitChordConfig.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val currentTheme = profile?.themeMode ?: "system"
    val currentBlur = profile?.dynamicBlur ?: true
    var repoDraft by remember(repoSlug) { mutableStateOf(repoSlug) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = ContinuousCornerShape(
            topStart = androidx.compose.foundation.shape.CornerSize(28.dp),
            topEnd = androidx.compose.foundation.shape.CornerSize(28.dp),
            bottomEnd = androidx.compose.foundation.shape.CornerSize(0.dp),
            bottomStart = androidx.compose.foundation.shape.CornerSize(0.dp)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = stringResource(R.string.settings_title),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            // Account & 6-Digit Card
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .lightweightLiquidGlass(shape = SquircleMedium)
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!profile?.photoUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = profile?.photoUrl,
                        contentDescription = "Foto Profil",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(48.dp).clip(CircleShape)
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(config.iosGreen.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = profile?.displayName?.take(1)?.uppercase() ?: "K",
                            style = MaterialTheme.typography.titleLarge,
                            color = config.iosGreen
                        )
                    }
                }

                Spacer(Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = profile?.displayName ?: "Pengguna KOKORO",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.W700
                    )
                    Text(
                        text = "Nomor 6-Digit: ${formatSixDigit(profile?.sixDigitId.orEmpty())}",
                        style = MaterialTheme.typography.labelMedium,
                        color = config.iosGreen
                    )
                }

                Button(
                    onClick = onChangeNumber,
                    shape = RoundedCornerShape(percent = 50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    ),
                    modifier = Modifier.height(48.dp).testTag("settings_change_number_button")
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = "Ganti Nomor", modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Ganti", fontWeight = FontWeight.W600)
                }
            }

            // Theme Mode Selector
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .lightweightLiquidGlass(shape = SquircleMedium)
                    .padding(14.dp)
            ) {
                Text(
                    text = stringResource(R.string.settings_theme_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.W600
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        "system" to "Sistem",
                        "dark" to "AMOLED",
                        "light" to "Terang"
                    ).forEach { (mode, label) ->
                        val selected = currentTheme == mode
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clip(RoundedCornerShape(percent = 50))
                                .background(
                                    if (selected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.surfaceVariant
                                )
                                .clickable { onThemeModeChange(mode) }
                                .testTag("theme_mode_$mode"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.W700,
                                color = if (selected) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            // Liquid Glass Performance Toggle using exact BitChord IosSwitch
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .lightweightLiquidGlass(shape = SquircleMedium)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.settings_glass_blur),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.W600
                    )
                    Text(
                        text = "Nonaktifkan untuk mode hemat baterai & performa ringan",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(12.dp))
                IosSwitch(
                    checked = currentBlur,
                    onCheckedChange = onDynamicBlurChange,
                    modifier = Modifier.testTag("settings_dynamic_blur_switch")
                )
            }

            // Android 14+ Full-Screen Intent permission reminder
            val context = androidx.compose.ui.platform.LocalContext.current
            val canFullScreen = remember(context) {
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    val nm = context.getSystemService(android.app.NotificationManager::class.java)
                    nm?.canUseFullScreenIntent() != false
                } else true
            }
            if (!canFullScreen && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .lightweightLiquidGlass(shape = SquircleMedium)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Izin Layar Penuh Panggilan Masuk",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.W600,
                        color = AccentRed
                    )
                    Text(
                        text = "Aktifkan izin Full-Screen Intent agar panggilan masuk dapat muncul otomatis saat layar terkunci.",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = {
                            val intent = android.content.Intent(
                                android.provider.Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT
                            ).apply {
                                data = android.net.Uri.parse("package:${context.packageName}")
                                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            runCatching { context.startActivity(intent) }
                        },
                        shape = RoundedCornerShape(percent = 50),
                        modifier = Modifier.fillMaxWidth().height(46.dp)
                    ) {
                        Text("Buka Pengaturan Izin", fontWeight = FontWeight.W600)
                    }
                }
            }

            // Optional TURN Relay Server Configuration (for strict NAT / CGNAT networks)
            var savedTurn by remember(context) { mutableStateOf(com.example.call.TurnConfig.load(context)) }
            var turnUrl by remember { mutableStateOf(savedTurn.url) }
            var turnUser by remember { mutableStateOf(savedTurn.username) }
            var turnPass by remember { mutableStateOf(savedTurn.credential) }
            var turnStatus by remember { mutableStateOf<String?>(null) }
            var turnIsError by remember { mutableStateOf(false) }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .lightweightLiquidGlass(shape = SquircleMedium)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Server TURN (Opsional)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.W600
                    )
                    Text(
                        text = if (savedTurn.isConfigured) "Aktif" else "STUN Saja",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (savedTurn.isConfigured) config.iosGreen else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = "Isi jika panggilan sering gagal tersambung di jaringan seluler atau Wi-Fi kantor/kampus.",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = turnUrl,
                    onValueChange = { turnUrl = it },
                    label = { Text("TURN URL") },
                    placeholder = { Text("turn:host:3478") },
                    singleLine = true,
                    shape = SquircleSmall,
                    modifier = Modifier.fillMaxWidth().testTag("settings_turn_url_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = turnUser,
                        onValueChange = { turnUser = it },
                        label = { Text("Username") },
                        singleLine = true,
                        shape = SquircleSmall,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = turnPass,
                        onValueChange = { turnPass = it },
                        label = { Text("Password") },
                        singleLine = true,
                        shape = SquircleSmall,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (!turnStatus.isNullOrBlank()) {
                    Text(
                        text = turnStatus.orEmpty(),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (turnIsError) AccentRed else config.iosGreen
                    )
                }
                Button(
                    onClick = {
                        val res = com.example.call.TurnConfig.save(
                            context,
                            com.example.call.TurnConfig(turnUrl, turnUser, turnPass)
                        )
                        if (res.isSuccess) {
                            savedTurn = res.getOrDefault(com.example.call.TurnConfig())
                            turnIsError = false
                            turnStatus = if (savedTurn.isConfigured) "Konfigurasi TURN disimpan." else "TURN dinonaktifkan (kembali ke STUN)."
                        } else {
                            turnIsError = true
                            turnStatus = res.exceptionOrNull()?.localizedMessage ?: "URL TURN tidak valid."
                        }
                    },
                    shape = RoundedCornerShape(percent = 50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    ),
                    modifier = Modifier.fillMaxWidth().height(46.dp).testTag("settings_save_turn_button")
                ) {
                    Text("Simpan Konfigurasi TURN", fontWeight = FontWeight.W600)
                }
            }

            // Blocked Numbers Card (local anti-spam protection)
            var blockedList by remember(context) {
                mutableStateOf(com.example.data.BlockedNumbersStore.ensureLoaded(context).sorted())
            }
            var blockInput by remember { mutableStateOf("") }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .lightweightLiquidGlass(shape = SquircleMedium)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Nomor Diblokir",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.W600
                    )
                    Text(
                        text = "${blockedList.size} nomor",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (blockedList.isNotEmpty()) AccentRed else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = blockInput,
                        onValueChange = { raw -> blockInput = raw.filter { it.isDigit() }.take(6) },
                        placeholder = { Text("6 digit nomor") },
                        singleLine = true,
                        shape = SquircleSmall,
                        modifier = Modifier.weight(1f).testTag("settings_block_number_input")
                    )
                    Button(
                        onClick = {
                            if (com.example.data.BlockedNumbersStore.block(context, blockInput)) {
                                blockedList = com.example.data.BlockedNumbersStore.ensureLoaded(context).sorted()
                                blockInput = ""
                            }
                        },
                        enabled = blockInput.length == 6,
                        shape = RoundedCornerShape(percent = 50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AccentRed.copy(alpha = 0.16f),
                            contentColor = AccentRed
                        ),
                        modifier = Modifier.height(48.dp).testTag("settings_block_number_button")
                    ) {
                        Text("Blokir", fontWeight = FontWeight.W700)
                    }
                }
                if (blockedList.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        blockedList.forEach { num ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(SquircleSmall)
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = formatSixDigit(num),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.W600,
                                    modifier = Modifier.weight(1f)
                                )
                                androidx.compose.material3.TextButton(
                                    onClick = {
                                        com.example.data.BlockedNumbersStore.unblock(context, num)
                                        blockedList = com.example.data.BlockedNumbersStore.ensureLoaded(context).sorted()
                                    }
                                ) {
                                    Text("Buka", color = config.iosGreen, fontWeight = FontWeight.W700)
                                }
                            }
                        }
                    }
                }
            }

            // GitHub Releases In-App Update Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .lightweightLiquidGlass(shape = SquircleMedium)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.update_section_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.W600
                    )
                    Text(
                        text = "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                        style = MaterialTheme.typography.labelMedium,
                        color = config.iosGreen
                    )
                }

                OutlinedTextField(
                    value = repoDraft,
                    onValueChange = { repoDraft = it },
                    label = { Text("Repositori GitHub") },
                    placeholder = { Text(stringResource(R.string.update_repo_hint)) },
                    singleLine = true,
                    shape = SquircleSmall,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_github_repo_input")
                )

                val statusText = when (updateState) {
                    is UpdateCheckState.Idle ->
                        if (repoDraft.isBlank()) "Isi owner/repo GitHub atau build via GitHub Actions."
                        else "Siap memeriksa rilis terbaru dari $repoDraft."
                    is UpdateCheckState.Checking -> "Memeriksa rilis terbaru di GitHub…"
                    is UpdateCheckState.UpToDate -> "Sudah menggunakan versi terbaru (v${updateState.currentVersion})."
                    is UpdateCheckState.UpdateAvailable ->
                        "Tersedia versi ${updateState.release.tagName} (${GitHubUpdateChecker.formatFileSize(updateState.release.assetSizeBytes)})!"
                    is UpdateCheckState.NeedsRepoSetup ->
                        "Masukkan repositori GitHub (contoh: nama/kokoro) untuk mengecek rilis."
                    is UpdateCheckState.Error -> updateState.message
                }
                val statusColor = when (updateState) {
                    is UpdateCheckState.UpdateAvailable -> config.iosGreen
                    is UpdateCheckState.Error -> AccentRed
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelMedium,
                    color = statusColor
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { onCheckUpdate(repoDraft) },
                        enabled = updateState !is UpdateCheckState.Checking,
                        shape = RoundedCornerShape(percent = 50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("settings_check_update_button")
                    ) {
                        if (updateState is UpdateCheckState.Checking) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = stringResource(R.string.update_check_button),
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.update_check_button), fontWeight = FontWeight.W600)
                        }
                    }

                    if (updateState is UpdateCheckState.UpdateAvailable) {
                        Button(
                            onClick = { onDownloadUpdate(updateState.release.downloadUrl) },
                            shape = RoundedCornerShape(percent = 50),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = config.iosGreen,
                                contentColor = MaterialTheme.colorScheme.onSecondary
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("settings_download_update_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = stringResource(R.string.update_download_button),
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Unduh APK", fontWeight = FontWeight.W700)
                        }
                    }
                }
            }

            // Sign Out
            Button(
                onClick = onSignOut,
                shape = RoundedCornerShape(percent = 50),
                colors = ButtonDefaults.buttonColors(
                    containerColor = AccentRed.copy(alpha = 0.14f),
                    contentColor = AccentRed
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("settings_sign_out_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Logout,
                    contentDescription = stringResource(R.string.settings_sign_out),
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.settings_sign_out),
                    fontWeight = FontWeight.W700
                )
            }
        }
    }
}
