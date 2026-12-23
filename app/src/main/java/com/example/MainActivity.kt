package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.outlined.Contacts
import androidx.compose.material.icons.outlined.Dialpad
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.call.CallCoordinatorViewModel
import com.example.call.CallForegroundService
import com.example.call.CallUiPhase
import com.example.data.GitHubUpdateChecker
import com.example.data.HexaRepository
import com.example.data.NumberRegistryEntry
import com.example.data.UiState
import com.example.data.UpdateCheckState
import com.example.data.UserProfile
import com.example.data.attemptAutoSignIn
import com.example.data.authStateFlow
import com.example.data.buildConversationId
import com.example.data.signOutUser
import com.example.ui.components.BottomFadeScrim
import com.example.ui.components.FloatingGlassNavContainer
import com.example.ui.components.GlassNavItem
import com.example.ui.components.TopFadeScrim
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CallOverlaySheet
import com.example.ui.screens.ClaimNumberScreen
import com.example.ui.screens.ContactsScreen
import com.example.ui.screens.DialerScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.MessagesScreen
import com.example.ui.screens.SettingsSheet
import com.example.ui.screens.UpdateAvailableDialog
import com.example.ui.screens.formatTimer
import com.example.ui.theme.HexaCallTheme
import com.example.ui.viewmodel.MainViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    private val pendingIncomingAction = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        consumeIncomingIntent(intent)
        setContent {
            val action by pendingIncomingAction
            HexaCallAppRoot(
                incomingNotificationAction = action,
                onConsumeIncomingAction = { pendingIncomingAction.value = null }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeIncomingIntent(intent)
    }

    private fun consumeIncomingIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(CallForegroundService.EXTRA_INCOMING_CALL, false) == true) {
            val action = intent.getStringExtra(CallForegroundService.EXTRA_INCOMING_ACTION)
                ?: CallForegroundService.INCOMING_ACTION_SHOW
            pendingIncomingAction.value = action
            intent.removeExtra(CallForegroundService.EXTRA_INCOMING_CALL)
            intent.removeExtra(CallForegroundService.EXTRA_INCOMING_ACTION)
        }
    }
}

@Composable
fun HexaCallAppRoot(
    incomingNotificationAction: String? = null,
    onConsumeIncomingAction: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val currentUser by Firebase.auth.authStateFlow()
        .collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)

    LaunchedEffect(Unit) {
        delay(350)
        if (Firebase.auth.currentUser == null) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = {},
                onUnauthenticated = {},
                scope = scope
            )
        }
    }

    val user = currentUser
    if (user == null) {
        HexaCallTheme(themeMode = "system", dynamicBlur = true) {
            AuthScreen(onAuthSuccess = {})
        }
    } else {
        key(user.uid) {
            AuthenticatedHexaCallApp(
                currentUserId = user.uid,
                firebaseUser = user,
                onSignOut = {
                    signOutUser(credentialManager, scope)
                },
                incomingNotificationAction = incomingNotificationAction,
                onConsumeIncomingAction = onConsumeIncomingAction
            )
        }
    }
}

@Composable
fun AuthenticatedHexaCallApp(
    currentUserId: String,
    firebaseUser: FirebaseUser,
    onSignOut: () -> Unit,
    incomingNotificationAction: String? = null,
    onConsumeIncomingAction: () -> Unit = {}
) {
    val context = LocalContext.current
    val mainViewModel: MainViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val dbId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(dbId)
                MainViewModel(HexaRepository(db), currentUserId, firebaseUser, GitHubUpdateChecker(app))
            }
        }
    )

    val callViewModel: CallCoordinatorViewModel = viewModel(
        key = "call_$currentUserId",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val dbId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(dbId)
                CallCoordinatorViewModel(app, HexaRepository(db), currentUserId)
            }
        }
    )

    val profileState by mainViewModel.userProfile.collectAsStateWithLifecycle()
    val contactsState by mainViewModel.contacts.collectAsStateWithLifecycle()
    val historyState by mainViewModel.callHistory.collectAsStateWithLifecycle()
    val conversationsState by mainViewModel.conversations.collectAsStateWithLifecycle()
    val activeMessagesState by mainViewModel.activeMessages.collectAsStateWithLifecycle()
    val claimState by mainViewModel.claimState.collectAsStateWithLifecycle()
    val dialerState by mainViewModel.dialerState.collectAsStateWithLifecycle()
    val toastMsg by mainViewModel.toastMessage.collectAsStateWithLifecycle()
    val repoSlug by mainViewModel.repoSlug.collectAsStateWithLifecycle()
    val updateState by mainViewModel.updateState.collectAsStateWithLifecycle()
    val showUpdateDialog by mainViewModel.showUpdateDialog.collectAsStateWithLifecycle()

    val callState by callViewModel.callState.collectAsStateWithLifecycle()
    val eglBase by callViewModel.eglBaseFlow.collectAsStateWithLifecycle()
    val localVideoTrack by callViewModel.localVideoTrack.collectAsStateWithLifecycle()
    val remoteVideoTrack by callViewModel.remoteVideoTrack.collectAsStateWithLifecycle()
    val inCallMessages by mainViewModel.inCallMessages.collectAsStateWithLifecycle()

    LaunchedEffect(callState.peerUid, callState.phase) {
        if (callState.phase != CallUiPhase.IDLE) {
            mainViewModel.setInCallPeerUid(callState.peerUid)
        } else {
            mainViewModel.setInCallPeerUid(null)
        }
    }

    val profile: UserProfile? = (profileState as? UiState.Success)?.data
    val themeMode = profile?.themeMode ?: "system"
    val dynamicBlur = profile?.dynamicBlur ?: true

    LaunchedEffect(profile) {
        callViewModel.updateCurrentProfile(profile)
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(toastMsg, callState.errorMessage) {
        val msg = toastMsg ?: callState.errorMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            mainViewModel.clearToast()
            callViewModel.clearCallError()
        }
    }

    // Runtime permission handling for VoIP audio, video, and notifications
    var pendingAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    val permissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val audioGranted = results[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (audioGranted) {
            pendingAction?.invoke()
        } else {
            mainViewModel.showToast(context.getString(R.string.call_permission_rationale))
        }
        pendingAction = null
    }

    fun launchWithCallPermissions(isVideo: Boolean, action: () -> Unit) {
        val needed = buildList {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                add(Manifest.permission.RECORD_AUDIO)
            }
            if (isVideo && ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                add(Manifest.permission.CAMERA)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        if (needed.isEmpty()) {
            action()
        } else {
            pendingAction = action
            permissionsLauncher.launch(needed.toTypedArray())
        }
    }

    // Handle incoming call notification actions safely without auto-answering on body/full-screen tap.
    LaunchedEffect(incomingNotificationAction, callState.phase) {
        when (incomingNotificationAction) {
            CallForegroundService.INCOMING_ACTION_ACCEPT -> {
                if (callState.phase == CallUiPhase.INCOMING_RINGING) {
                    onConsumeIncomingAction()
                    launchWithCallPermissions(callState.isVideoCall) {
                        callViewModel.acceptIncomingCall()
                    }
                }
            }
            CallForegroundService.INCOMING_ACTION_SHOW -> {
                callViewModel.setMinimized(false)
                onConsumeIncomingAction()
            }
        }
    }

    var isEditingNumber by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var selectedTab by remember { mutableIntStateOf(0) }
    var activeChatPeer by remember { mutableStateOf<NumberRegistryEntry?>(null) }

    HexaCallTheme(themeMode = themeMode, dynamicBlur = dynamicBlur) {
        when (val state = profileState) {
            is UiState.Loading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            }
            is UiState.Error -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .safeDrawingPadding()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = "Gagal memuat profil",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = state.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(20.dp))
                        Button(onClick = mainViewModel::retryLoadProfile) {
                            Text("Coba Lagi")
                        }
                    }
                }
            }
            is UiState.Success -> {
                val activeProfile = profile
                if (activeProfile == null || activeProfile.sixDigitId.isBlank() || isEditingNumber) {
                    if (isEditingNumber) {
                        BackHandler { isEditingNumber = false }
                    }
                    ClaimNumberScreen(
                        state = claimState,
                        currentSixDigitId = activeProfile?.sixDigitId.orEmpty(),
                        canCancel = activeProfile?.sixDigitId?.isNotBlank() == true,
                        onDigitClick = mainViewModel::onClaimDigitAppend,
                        onBackspace = mainViewModel::onClaimBackspace,
                        onRandomSuggest = mainViewModel::suggestRandomClaimNumber,
                        onSubmit = {
                            mainViewModel.submitClaimNumber(activeProfile?.sixDigitId.orEmpty()) {
                                isEditingNumber = false
                            }
                        },
                        onCancel = { isEditingNumber = false }
                    )
                } else {
                    val hazeState = remember { HazeState() }
                    val hasMiniCall = callState.phase != CallUiPhase.IDLE && callState.isMinimized
                    val showFloatingNav = activeChatPeer == null

                    val bottomClearance = if (hasMiniCall) 168.dp else 108.dp
                    val bottomPadding = PaddingValues(bottom = bottomClearance)

                    val totalMissedCount = (historyState as? UiState.Success)?.data
                        ?.count { com.example.data.CallDirection.fromWire(it.direction) == com.example.data.CallDirection.MISSED } ?: 0
                    var seenMissedCount by remember { mutableIntStateOf(totalMissedCount) }
                    LaunchedEffect(selectedTab, totalMissedCount) {
                        if (selectedTab == 1 || totalMissedCount < seenMissedCount) {
                            seenMissedCount = totalMissedCount
                        }
                    }
                    val missedBadgeCount = (totalMissedCount - seenMissedCount).coerceAtLeast(0)

                    val navItems = listOf(
                        GlassNavItem("dialer", stringResource(R.string.tab_dialer), Icons.Rounded.Dialpad, Icons.Outlined.Dialpad),
                        GlassNavItem("history", stringResource(R.string.tab_history), Icons.Rounded.History, Icons.Outlined.History, badgeCount = missedBadgeCount),
                        GlassNavItem("contacts", stringResource(R.string.tab_contacts), Icons.Rounded.Contacts, Icons.Outlined.Contacts),
                        GlassNavItem("messages", stringResource(R.string.tab_messages), Icons.AutoMirrored.Rounded.Chat, Icons.AutoMirrored.Outlined.Chat)
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background)
                    ) {
                        // Main Tab Content (Haze Source)
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .hazeSource(state = hazeState)
                        ) {
                            when (selectedTab) {
                                0 -> DialerScreen(
                                    myProfile = activeProfile,
                                    dialerState = dialerState,
                                    bottomInsetPadding = bottomPadding,
                                    onDigitClick = mainViewModel::onDialerDigitAppend,
                                    onBackspace = mainViewModel::onDialerBackspace,
                                    onClearAll = mainViewModel::clearDialer,
                                    onStartAudioCall = { target ->
                                        launchWithCallPermissions(isVideo = false) {
                                            callViewModel.startOutgoingCall(activeProfile, target, isVideo = false)
                                        }
                                    },
                                    onStartVideoCall = { target ->
                                        launchWithCallPermissions(isVideo = true) {
                                            callViewModel.startOutgoingCall(activeProfile, target, isVideo = true)
                                        }
                                    },
                                    onStartChat = { target ->
                                        activeChatPeer = target
                                        mainViewModel.openConversation(buildConversationId(currentUserId, target.ownerUid))
                                        selectedTab = 3
                                    },
                                    onQuickSaveContact = { target ->
                                        mainViewModel.saveContact(target.sixDigitId, target.displayName, false)
                                    },
                                    onOpenSettings = { showSettingsSheet = true },
                                    onCopiedMyNumber = {
                                        mainViewModel.showToast(context.getString(R.string.dialer_number_copied))
                                    }
                                )
                                1 -> HistoryScreen(
                                    historyState = historyState,
                                    bottomInsetPadding = bottomPadding,
                                    onCallBack = { number, isVideo ->
                                        mainViewModel.lookupAndExecute(number) { target ->
                                            launchWithCallPermissions(isVideo) {
                                                callViewModel.startOutgoingCall(activeProfile, target, isVideo)
                                            }
                                        }
                                    },
                                    onDeleteEntry = mainViewModel::deleteCallHistory,
                                    onClearAll = mainViewModel::clearAllCallHistory
                                )
                                2 -> ContactsScreen(
                                    contactsState = contactsState,
                                    bottomInsetPadding = bottomPadding,
                                    onCallContact = { number, isVideo ->
                                        mainViewModel.lookupAndExecute(number) { target ->
                                            launchWithCallPermissions(isVideo) {
                                                callViewModel.startOutgoingCall(activeProfile, target, isVideo)
                                            }
                                        }
                                    },
                                    onMessageContact = { number ->
                                        mainViewModel.startChatWithSixDigit(number) { target ->
                                            activeChatPeer = target
                                            mainViewModel.openConversation(buildConversationId(currentUserId, target.ownerUid))
                                            selectedTab = 3
                                        }
                                    },
                                    onSaveContact = { num, nick, fav ->
                                        mainViewModel.saveContact(num, nick, fav)
                                    },
                                    onToggleFavorite = mainViewModel::toggleFavorite,
                                    onDeleteContact = mainViewModel::deleteContact
                                )
                                3 -> MessagesScreen(
                                    currentUserId = currentUserId,
                                    conversationsState = conversationsState,
                                    activePeer = activeChatPeer,
                                    messagesState = activeMessagesState,
                                    bottomInsetPadding = bottomPadding,
                                    onOpenThread = { thread ->
                                        val isA = thread.participantAUid == currentUserId
                                        val peerUid = if (isA) thread.participantBUid else thread.participantAUid
                                        val peerNum = if (isA) thread.participantBNumber else thread.participantANumber
                                        val peerName = if (isA) thread.participantBName else thread.participantAName
                                        activeChatPeer = NumberRegistryEntry(
                                            sixDigitId = peerNum,
                                            ownerUid = peerUid,
                                            displayName = peerName
                                        )
                                        mainViewModel.openConversation(thread.id)
                                    },
                                    onStartChatByNumber = { number ->
                                        mainViewModel.startChatWithSixDigit(number) { target ->
                                            activeChatPeer = target
                                            mainViewModel.openConversation(buildConversationId(currentUserId, target.ownerUid))
                                        }
                                    },
                                    onCloseThread = {
                                        activeChatPeer = null
                                        mainViewModel.openConversation(null)
                                    },
                                    onSendMessage = { peer, text ->
                                        mainViewModel.sendMessageTo(peer, text)
                                    },
                                    onCallPeer = { peer, isVideo ->
                                        launchWithCallPermissions(isVideo) {
                                            callViewModel.startOutgoingCall(activeProfile, peer, isVideo)
                                        }
                                    },
                                    onMessageCopied = {
                                        mainViewModel.showToast("Pesan disalin ke papan klip")
                                    }
                                )
                            }
                        }

                        // BitChord-style top/bottom smootherstep scrims (no blur over content headers)
                        if (showFloatingNav) {
                            TopFadeScrim(
                                modifier = Modifier.align(Alignment.TopCenter),
                                height = 56.dp
                            )
                            BottomFadeScrim(
                                hasMiniCallBar = hasMiniCall,
                                modifier = Modifier.align(Alignment.BottomCenter)
                            )

                            FloatingGlassNavContainer(
                                items = navItems,
                                selectedIndex = selectedTab,
                                onSelect = { selectedTab = it },
                                hazeState = hazeState,
                                miniCallTitle = if (hasMiniCall) callState.peerName else null,
                                miniCallSubtitle = if (hasMiniCall) {
                                    if (callState.phase == CallUiPhase.CONNECTED) {
                                        formatTimer(callState.durationSeconds)
                                    } else {
                                        "Menghubungkan…"
                                    }
                                } else null,
                                miniCallMuted = callState.isMuted,
                                onExpandCall = { callViewModel.setMinimized(false) },
                                onToggleMuteMini = callViewModel::toggleMute,
                                onEndCallMini = callViewModel::declineOrEndCall,
                                modifier = Modifier.align(Alignment.BottomCenter)
                            )
                        }

                        // Snackbar Toast Feedback
                        SnackbarHost(
                            hostState = snackbarHostState,
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .safeDrawingPadding()
                                .padding(top = 12.dp, start = 16.dp, end = 16.dp)
                        ) { data ->
                            Snackbar(
                                snackbarData = data,
                                shape = RoundedCornerShape(percent = 50),
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        // Full-screen Call Overlay Sheet (Critically damped)
                        CallOverlaySheet(
                            callState = callState,
                            currentUserId = currentUserId,
                            inCallMessages = inCallMessages,
                            eglBase = eglBase,
                            localVideoTrack = localVideoTrack,
                            remoteVideoTrack = remoteVideoTrack,
                            onAccept = {
                                launchWithCallPermissions(callState.isVideoCall) {
                                    callViewModel.acceptIncomingCall()
                                }
                            },
                            onDeclineOrEnd = callViewModel::declineOrEndCall,
                            onToggleMute = callViewModel::toggleMute,
                            onToggleSpeaker = callViewModel::toggleSpeaker,
                            onToggleVideo = {
                                launchWithCallPermissions(isVideo = true) {
                                    callViewModel.toggleLocalVideo()
                                }
                            },
                            onFlipCamera = callViewModel::flipCamera,
                            onMinimize = { callViewModel.setMinimized(true) },
                            onSendQuickMessage = { text ->
                                if (callState.peerUid.isNotBlank() && callState.peerNumber.length == 6) {
                                    mainViewModel.sendMessageTo(
                                        peerEntry = NumberRegistryEntry(
                                            sixDigitId = callState.peerNumber,
                                            ownerUid = callState.peerUid,
                                            displayName = callState.peerName.ifBlank { callState.peerNumber }
                                        ),
                                        text = text,
                                        selectConversation = false
                                    )
                                }
                            }
                        )

                        if (showSettingsSheet) {
                            SettingsSheet(
                                profile = activeProfile,
                                repoSlug = repoSlug,
                                updateState = updateState,
                                onDismiss = { showSettingsSheet = false },
                                onChangeNumber = {
                                    showSettingsSheet = false
                                    mainViewModel.resetClaimState()
                                    isEditingNumber = true
                                },
                                onThemeModeChange = { mode ->
                                    mainViewModel.updatePreferences(mode, dynamicBlur)
                                },
                                onDynamicBlurChange = { blur ->
                                    mainViewModel.updatePreferences(themeMode, blur)
                                },
                                onCheckUpdate = { rawRepo ->
                                    mainViewModel.saveAndCheckRepoUpdate(rawRepo)
                                },
                                onDownloadUpdate = { url ->
                                    mainViewModel.downloadUpdateUrl(url)
                                },
                                onSignOut = {
                                    showSettingsSheet = false
                                    onSignOut()
                                }
                            )
                        }

                        val availableUpdate = updateState as? UpdateCheckState.UpdateAvailable
                        if (showUpdateDialog && availableUpdate != null) {
                            UpdateAvailableDialog(
                                release = availableUpdate.release,
                                currentVersion = availableUpdate.currentVersion,
                                onDownloadClick = {
                                    mainViewModel.dismissUpdateDialog()
                                    mainViewModel.downloadUpdateUrl(availableUpdate.release.downloadUrl)
                                },
                                onDismiss = mainViewModel::dismissUpdateDialog
                            )
                        }
                    }
                }
            }
        }
    }
}
