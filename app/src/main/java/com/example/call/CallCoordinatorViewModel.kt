package com.example.call

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.CallDirection
import com.example.data.CallMediaType
import com.example.data.CallSession
import com.example.data.HexaRepository
import com.example.data.NumberRegistryEntry
import com.example.data.UserProfile
import com.example.data.unwrapFirestoreException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.webrtc.IceCandidate
import org.webrtc.PeerConnection
import org.webrtc.VideoTrack
import java.util.UUID

enum class CallUiPhase {
    IDLE,
    OUTGOING_RINGING,
    INCOMING_RINGING,
    CONNECTING,
    CONNECTED
}

enum class CallConnectionQuality {
    CONNECTING,
    GOOD,
    RECONNECTING
}

data class ActiveCallUiState(
    val phase: CallUiPhase = CallUiPhase.IDLE,
    val callId: String = "",
    val peerUid: String = "",
    val peerNumber: String = "",
    val peerName: String = "",
    val isOutgoing: Boolean = true,
    val isVideoCall: Boolean = false,
    val isMuted: Boolean = false,
    val isSpeakerOn: Boolean = false,
    val isLocalVideoEnabled: Boolean = false,
    val isMinimized: Boolean = false,
    val durationSeconds: Long = 0L,
    val connectionQuality: CallConnectionQuality = CallConnectionQuality.CONNECTING,
    val errorMessage: String? = null
)

class CallCoordinatorViewModel(
    appContext: Context,
    private val repository: HexaRepository,
    private val currentUserId: String
) : ViewModel() {

    private val context = appContext.applicationContext
    val webRtcManager = WebRtcManager(context)
    private val ringtonePlayer = CallRingtonePlayer(context)

    private val _callState = MutableStateFlow(ActiveCallUiState())
    val callState: StateFlow<ActiveCallUiState> = _callState.asStateFlow()

    val eglBaseFlow = webRtcManager.eglBaseFlow
    val localVideoTrack: StateFlow<VideoTrack?> = webRtcManager.localVideoTrackFlow
    val remoteVideoTrack: StateFlow<VideoTrack?> = webRtcManager.remoteVideoTrackFlow

    private var activeCallJob: Job? = null
    private var iceObserverJob: Job? = null
    private var iceStateJob: Job? = null
    private var callSetupJob: Job? = null
    private var timerJob: Job? = null
    private var timeoutJob: Job? = null
    private var incomingWatchJob: Job? = null
    private var notificationActionJob: Job? = null

    private val processedCandidateIds = mutableSetOf<String>()
    private val ignoredCallIds = mutableSetOf<String>()
    private val localIceLock = Any()
    private val pendingLocalCandidates = mutableListOf<IceCandidate>()
    private var callDocCreated = false

    private var historyRecordedForCallId: String? = null
    private var currentProfileSnapshot: UserProfile? = null

    init {
        observeIncomingCalls()
        observeNotificationActions()
        observeIceConnectionState()
    }

    fun updateCurrentProfile(profile: UserProfile?) {
        currentProfileSnapshot = profile
    }

    private fun observeNotificationActions() {
        notificationActionJob?.cancel()
        notificationActionJob = viewModelScope.launch {
            CallForegroundService.declineEvents.collect { actionCallId ->
                val state = _callState.value
                if (state.phase != CallUiPhase.IDLE &&
                    (actionCallId.isBlank() || actionCallId == state.callId)
                ) {
                    declineOrEndCall()
                }
            }
        }
    }

    private fun observeIceConnectionState() {
        iceStateJob?.cancel()
        iceStateJob = viewModelScope.launch {
            webRtcManager.iceConnectionState.collect { iceState ->
                val current = _callState.value
                if (current.phase == CallUiPhase.IDLE) return@collect

                when (iceState) {
                    PeerConnection.IceConnectionState.CONNECTED,
                    PeerConnection.IceConnectionState.COMPLETED -> {
                        _callState.update { it.copy(connectionQuality = CallConnectionQuality.GOOD) }
                        if (current.phase == CallUiPhase.CONNECTING || current.phase == CallUiPhase.OUTGOING_RINGING) {
                            onCallConnected()
                        }
                    }
                    PeerConnection.IceConnectionState.CHECKING -> {
                        if (current.connectionQuality != CallConnectionQuality.GOOD) {
                            _callState.update { it.copy(connectionQuality = CallConnectionQuality.CONNECTING) }
                        }
                    }
                    PeerConnection.IceConnectionState.DISCONNECTED,
                    PeerConnection.IceConnectionState.FAILED -> {
                        // Do not kill the call immediately; surface reconnecting status so
                        // WebRTC can recover when additional ICE candidates arrive.
                        Log.w(TAG, "ICE state $iceState for call ${current.callId}")
                        _callState.update { it.copy(connectionQuality = CallConnectionQuality.RECONNECTING) }
                    }
                    else -> Unit
                }
            }
        }
    }

    private fun observeIncomingCalls() {
        incomingWatchJob?.cancel()
        incomingWatchJob = viewModelScope.launch {
            repository.observeMyCallSessions(currentUserId)
                .catch { error ->
                    val root = error.unwrapFirestoreException()
                    Log.w(TAG, "Error observing incoming calls", root)
                }
                .collect { sessions ->
                    if (_callState.value.phase != CallUiPhase.IDLE) return@collect
                    val nowMs = System.currentTimeMillis()
                    val incoming = sessions.firstOrNull { session ->
                        session.calleeUid == currentUserId &&
                            session.status == "ringing" &&
                            session.id !in ignoredCallIds &&
                            isFreshIncomingCall(session, nowMs)
                    }
                    if (incoming != null) {
                        if (com.example.data.BlockedNumbersStore.isBlocked(context, incoming.callerNumber)) {
                            ignoredCallIds.add(incoming.id)
                            viewModelScope.launch {
                                repository.updateCallStatus(incoming.id, "rejected")
                            }
                        } else {
                            onIncomingCallDetected(incoming)
                        }
                    }
                }
        }
    }

    private fun isFreshIncomingCall(session: CallSession, nowMs: Long): Boolean {
        val createdAtMs = session.createdAt?.toDate()?.time ?: return true
        return (nowMs - createdAtMs) <= STALE_INCOMING_THRESHOLD_MS
    }

    private fun onIncomingCallDetected(session: CallSession) {
        val isVideo = CallMediaType.fromWire(session.callType) == CallMediaType.VIDEO
        processedCandidateIds.clear()
        historyRecordedForCallId = null
        synchronized(localIceLock) {
            pendingLocalCandidates.clear()
            callDocCreated = true
        }
        _callState.value = ActiveCallUiState(
            phase = CallUiPhase.INCOMING_RINGING,
            callId = session.id,
            peerUid = session.callerUid,
            peerNumber = session.callerNumber,
            peerName = session.callerName,
            isOutgoing = false,
            isVideoCall = isVideo,
            isSpeakerOn = isVideo,
            isLocalVideoEnabled = isVideo,
            isMinimized = false,
            connectionQuality = CallConnectionQuality.CONNECTING
        )
        // Ring + notify even if the app is backgrounded without crashing API 34+ mic FGS.
        ringtonePlayer.startIncomingRingtone()
        CallForegroundService.showIncomingNotification(
            context = context,
            callId = session.id,
            peerTitle = session.callerName.ifBlank { session.callerNumber },
            statusText = if (isVideo) "Panggilan video masuk…" else "Panggilan suara masuk…"
        )
        startRingingTimeout(session.id, isOutgoing = false)
        observeActiveCallDocument(session.id)
    }

    fun startOutgoingCall(
        myProfile: UserProfile,
        target: NumberRegistryEntry,
        isVideo: Boolean
    ) {
        if (_callState.value.phase != CallUiPhase.IDLE) return
        if (myProfile.sixDigitId.isBlank() || target.ownerUid == currentUserId) return

        val callId = "call_${UUID.randomUUID().toString().replace("-", "").take(20)}"
        val participantUids = listOf(currentUserId, target.ownerUid)
        processedCandidateIds.clear()
        historyRecordedForCallId = null
        synchronized(localIceLock) {
            pendingLocalCandidates.clear()
            callDocCreated = false
        }

        _callState.value = ActiveCallUiState(
            phase = CallUiPhase.OUTGOING_RINGING,
            callId = callId,
            peerUid = target.ownerUid,
            peerNumber = target.sixDigitId,
            peerName = target.displayName,
            isOutgoing = true,
            isVideoCall = isVideo,
            isSpeakerOn = isVideo,
            isLocalVideoEnabled = isVideo,
            isMinimized = false,
            connectionQuality = CallConnectionQuality.CONNECTING
        )

        safeStartForegroundService(target.displayName, "Memanggil ${target.sixDigitId}…", callId)

        callSetupJob?.cancel()
        callSetupJob = viewModelScope.launch {
            try {
                webRtcManager.startPeerConnection(
                    enableVideo = isVideo,
                    speakerOn = isVideo
                ) { candidate ->
                    sendOrQueueLocalCandidate(callId, participantUids, candidate)
                }
                val offerSdp = webRtcManager.createOffer()
                val res = repository.createCallSession(
                    callId = callId,
                    caller = myProfile,
                    callee = target,
                    callType = if (isVideo) CallMediaType.VIDEO else CallMediaType.AUDIO,
                    sdpOffer = offerSdp
                )
                if (res.isFailure) {
                    cleanupAndReset("Gagal memulai panggilan: ${res.exceptionOrNull()?.localizedMessage ?: "Error"}")
                    return@launch
                }
                // Flush candidates gathered before calls/{callId} existed in Firestore.
                flushPendingLocalCandidates(callId, participantUids)
                startRingingTimeout(callId, isOutgoing = true)
                observeActiveCallDocument(callId)
                observeRemoteIceCandidates(callId)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to start call", e)
                cleanupAndReset("Gagal menginisialisasi WebRTC: ${e.localizedMessage}")
            }
        }
    }

    private fun sendOrQueueLocalCandidate(
        callId: String,
        participantUids: List<String>,
        candidate: IceCandidate
    ) {
        val canSendNow = synchronized(localIceLock) {
            if (callDocCreated) {
                true
            } else {
                pendingLocalCandidates.add(candidate)
                false
            }
        }
        if (canSendNow) {
            viewModelScope.launch {
                repository.sendIceCandidate(
                    callId = callId,
                    participantUids = participantUids,
                    sdpMid = candidate.sdpMid ?: "0",
                    sdpMLineIndex = candidate.sdpMLineIndex,
                    candidate = candidate.sdp
                )
            }
        }
    }

    private fun flushPendingLocalCandidates(
        callId: String,
        participantUids: List<String>
    ) {
        val toFlush = synchronized(localIceLock) {
            callDocCreated = true
            val copy = pendingLocalCandidates.toList()
            pendingLocalCandidates.clear()
            copy
        }
        toFlush.forEach { candidate ->
            viewModelScope.launch {
                repository.sendIceCandidate(
                    callId = callId,
                    participantUids = participantUids,
                    sdpMid = candidate.sdpMid ?: "0",
                    sdpMLineIndex = candidate.sdpMLineIndex,
                    candidate = candidate.sdp
                )
            }
        }
    }

    fun acceptIncomingCall() {
        val state = _callState.value
        if (state.phase != CallUiPhase.INCOMING_RINGING || state.callId.isBlank()) return

        ringtonePlayer.stopRingtone()
        timeoutJob?.cancel()
        CallForegroundService.cancelIncomingNotification(context)
        _callState.update {
            it.copy(
                phase = CallUiPhase.CONNECTING,
                isMinimized = false,
                connectionQuality = CallConnectionQuality.CONNECTING
            )
        }
        safeStartForegroundService(state.peerName, "Menghubungkan…", state.callId)

        // Start listening for caller ICE candidates immediately so none are missed during SDP setup.
        observeRemoteIceCandidates(state.callId)

        callSetupJob?.cancel()
        callSetupJob = viewModelScope.launch {
            try {
                val session = repository.getCallSession(state.callId)
                if (session == null || session.sdpOffer.isBlank()) {
                    cleanupAndReset("Sesi panggilan tidak ditemukan")
                    return@launch
                }
                val participantUids = session.participantUids.ifEmpty {
                    listOf(state.peerUid, currentUserId)
                }
                synchronized(localIceLock) {
                    callDocCreated = true
                    pendingLocalCandidates.clear()
                }
                webRtcManager.startPeerConnection(
                    enableVideo = state.isVideoCall,
                    speakerOn = state.isSpeakerOn
                ) { candidate ->
                    sendOrQueueLocalCandidate(state.callId, participantUids, candidate)
                }
                val answerSdp = webRtcManager.createAnswer(session.sdpOffer)
                val ansRes = repository.answerCallSession(state.callId, answerSdp)
                if (ansRes.isSuccess) {
                    onCallConnected()
                } else {
                    cleanupAndReset("Gagal menjawab panggilan")
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Error accepting call", e)
                cleanupAndReset("Gagal menghubungkan panggilan")
            }
        }
    }

    fun answerIncomingCall() {
        val state = _callState.value
        if (state.phase != CallUiPhase.INCOMING_RINGING || state.callId.isBlank()) return
        acceptIncomingCall()
    }

    fun declineOrEndCall() {
        val state = _callState.value
        if (state.phase == CallUiPhase.IDLE) return

        val finalStatus = when {
            state.phase == CallUiPhase.INCOMING_RINGING -> "rejected"
            state.phase == CallUiPhase.OUTGOING_RINGING -> "missed"
            else -> "ended"
        }

        val callId = state.callId
        if (callId.isNotBlank()) {
            ignoredCallIds.add(callId)
        }
        ringtonePlayer.stopRingtone()
        recordCallHistoryIfNeeded(state, finalStatus)
        cleanupAndReset(null)

        if (callId.isNotBlank()) {
            viewModelScope.launch {
                repository.updateCallStatus(callId, finalStatus)
            }
        }
    }

    fun toggleMute() {
        val next = !_callState.value.isMuted
        webRtcManager.setMuted(next)
        _callState.update { it.copy(isMuted = next) }
    }

    fun toggleSpeaker() {
        val next = !_callState.value.isSpeakerOn
        webRtcManager.setSpeakerphone(next)
        _callState.update { it.copy(isSpeakerOn = next) }
    }

    fun toggleLocalVideo() {
        val next = !_callState.value.isLocalVideoEnabled
        val applied = webRtcManager.enableLocalVideo(next)
        if (!applied && next) {
            _callState.update {
                it.copy(errorMessage = "Video hanya bisa diaktifkan dari awal panggilan (mulai via Video Call).")
            }
            return
        }
        _callState.update { it.copy(isLocalVideoEnabled = next, isVideoCall = it.isVideoCall || next) }
    }

    fun flipCamera() {
        webRtcManager.flipCamera()
    }

    fun setMinimized(minimized: Boolean) {
        _callState.update { it.copy(isMinimized = minimized) }
    }

    fun clearCallError() {
        _callState.update { it.copy(errorMessage = null) }
    }

    private fun startRingingTimeout(callId: String, isOutgoing: Boolean) {
        timeoutJob?.cancel()
        timeoutJob = viewModelScope.launch {
            delay(RINGING_TIMEOUT_MS)
            val current = _callState.value
            if (current.callId == callId &&
                (current.phase == CallUiPhase.OUTGOING_RINGING || current.phase == CallUiPhase.INCOMING_RINGING)
            ) {
                ignoredCallIds.add(callId)
                recordCallHistoryIfNeeded(current, "missed")
                cleanupAndReset(
                    if (isOutgoing) "Tidak ada jawaban" else "Panggilan tak terjawab"
                )
                repository.updateCallStatus(callId, "missed")
            }
        }
    }

    private fun observeActiveCallDocument(callId: String) {
        activeCallJob?.cancel()
        activeCallJob = viewModelScope.launch {
            repository.observeCallSession(callId)
                .catch { error ->
                    Log.w(TAG, "Error observing active call doc", error.unwrapFirestoreException())
                }
                .collect { session ->
                    if (session == null) return@collect
                    val current = _callState.value
                    when (session.status) {
                        "connected" -> {
                            val answer = session.sdpAnswer
                            if (current.isOutgoing &&
                                current.phase == CallUiPhase.OUTGOING_RINGING &&
                                !answer.isNullOrBlank()
                            ) {
                                timeoutJob?.cancel()
                                _callState.update {
                                    it.copy(
                                        phase = CallUiPhase.CONNECTING,
                                        connectionQuality = CallConnectionQuality.CONNECTING
                                    )
                                }
                                safeStartForegroundService(current.peerName, "Menghubungkan…", callId)
                                try {
                                    webRtcManager.setRemoteAnswer(answer)
                                    onCallConnected()
                                } catch (e: Exception) {
                                    Log.e(TAG, "Failed to apply remote SDP answer", e)
                                    cleanupAndReset("Gagal memproses jawaban panggilan")
                                }
                            }
                        }
                        "ended", "rejected", "missed" -> {
                            ignoredCallIds.add(callId)
                            recordCallHistoryIfNeeded(current, session.status)
                            cleanupAndReset(
                                when (session.status) {
                                    "rejected" -> "Panggilan ditolak"
                                    "missed" -> if (current.isOutgoing) "Tidak ada jawaban" else null
                                    else -> null
                                }
                            )
                        }
                    }
                }
        }
    }

    private fun observeRemoteIceCandidates(callId: String) {
        iceObserverJob?.cancel()
        iceObserverJob = viewModelScope.launch {
            repository.observeIceCandidates(callId, currentUserId)
                .catch { error ->
                    Log.w(TAG, "Error observing ICE candidates", error.unwrapFirestoreException())
                }
                .collect { candidates ->
                    candidates.forEach { doc ->
                        if (doc.senderUid != currentUserId && processedCandidateIds.add(doc.id)) {
                            webRtcManager.addRemoteIceCandidate(
                                sdpMid = doc.sdpMid,
                                sdpMLineIndex = doc.sdpMLineIndex.toInt(),
                                candidateStr = doc.candidate
                            )
                        }
                    }
                }
        }
    }

    private fun onCallConnected() {
        if (_callState.value.phase == CallUiPhase.CONNECTED) return
        timeoutJob?.cancel()
        val current = _callState.value
        _callState.update { it.copy(phase = CallUiPhase.CONNECTED) }
        safeStartForegroundService(current.peerName, "Panggilan terhubung", current.callId)

        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (true) {
                delay(1000L)
                _callState.update { it.copy(durationSeconds = it.durationSeconds + 1L) }
            }
        }
    }

    private fun recordCallHistoryIfNeeded(state: ActiveCallUiState, status: String) {
        if (state.callId.isBlank() || historyRecordedForCallId == state.callId) return
        historyRecordedForCallId = state.callId

        val direction = when {
            state.isOutgoing -> CallDirection.OUTGOING
            status == "missed" || (status == "rejected" && state.durationSeconds == 0L) -> CallDirection.MISSED
            else -> CallDirection.INCOMING
        }
        val mediaType = if (state.isVideoCall) CallMediaType.VIDEO else CallMediaType.AUDIO

        viewModelScope.launch {
            repository.addCallHistory(
                peerNumber = state.peerNumber,
                peerUid = state.peerUid,
                peerName = state.peerName,
                direction = direction,
                callType = mediaType,
                durationSeconds = state.durationSeconds
            )
        }
    }

    private fun safeStartForegroundService(title: String, status: String, callId: String) {
        try {
            CallForegroundService.start(context, title, status, callId)
        } catch (e: Exception) {
            Log.w(TAG, "Unable to start foreground service: ${e.message}")
        }
    }

    private fun cleanupAndReset(error: String?) {
        ringtonePlayer.stopRingtone()
        callSetupJob?.cancel()
        activeCallJob?.cancel()
        iceObserverJob?.cancel()
        timerJob?.cancel()
        timeoutJob?.cancel()
        processedCandidateIds.clear()
        synchronized(localIceLock) {
            pendingLocalCandidates.clear()
            callDocCreated = false
        }
        webRtcManager.closePeerConnection()
        try {
            CallForegroundService.stop(context)
        } catch (_: Exception) {}

        _callState.value = ActiveCallUiState(
            phase = CallUiPhase.IDLE,
            errorMessage = error
        )
    }

    override fun onCleared() {
        super.onCleared()
        ringtonePlayer.stopRingtone()
        incomingWatchJob?.cancel()
        notificationActionJob?.cancel()
        iceStateJob?.cancel()
        cleanupAndReset(null)
        webRtcManager.release()
    }

    private companion object {
        const val TAG = "CallCoordinatorVM"
        const val RINGING_TIMEOUT_MS = 60_000L
        const val STALE_INCOMING_THRESHOLD_MS = 90_000L
    }
}
