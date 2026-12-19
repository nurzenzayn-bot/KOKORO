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
import org.webrtc.VideoTrack
import java.util.UUID

enum class CallUiPhase {
    IDLE,
    OUTGOING_RINGING,
    INCOMING_RINGING,
    CONNECTING,
    CONNECTED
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
    private var callSetupJob: Job? = null
    private var timerJob: Job? = null
    private var incomingWatchJob: Job? = null

    private val processedCandidateIds = mutableSetOf<String>()
    private var historyRecordedForCallId: String? = null
    private var currentProfileSnapshot: UserProfile? = null

    init {
        observeIncomingCalls()
    }

    fun updateCurrentProfile(profile: UserProfile?) {
        currentProfileSnapshot = profile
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
                    val activeId = _callState.value.callId
                    if (_callState.value.phase == CallUiPhase.IDLE) {
                        val incoming = sessions.firstOrNull { session ->
                            session.calleeUid == currentUserId && session.status == "ringing"
                        }
                        if (incoming != null && incoming.id != activeId) {
                            onIncomingCallDetected(incoming)
                        }
                    }
                }
        }
    }

    private fun onIncomingCallDetected(session: CallSession) {
        val isVideo = CallMediaType.fromWire(session.callType) == CallMediaType.VIDEO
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
            isMinimized = false
        )
        // Ring + notify even if the app is backgrounded.
        ringtonePlayer.startIncomingRingtone()
        safeStartIncomingForegroundService(
            title = session.callerName.ifBlank { session.callerNumber },
            status = if (isVideo) "Panggilan video masuk…" else "Panggilan suara masuk…"
        )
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
            isMinimized = false
        )

        safeStartForegroundService(target.displayName, "Memanggil ${target.sixDigitId}…")

        callSetupJob?.cancel()
        callSetupJob = viewModelScope.launch {
            try {
                webRtcManager.startPeerConnection(
                    enableVideo = isVideo,
                    speakerOn = isVideo
                ) { candidate ->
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

    fun acceptIncomingCall() {
        val state = _callState.value
        if (state.phase != CallUiPhase.INCOMING_RINGING || state.callId.isBlank()) return

        ringtonePlayer.stopRingtone()
        _callState.update { it.copy(phase = CallUiPhase.CONNECTING, isMinimized = false) }
        safeStartForegroundService(state.peerName, "Menghubungkan…")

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
                webRtcManager.startPeerConnection(
                    enableVideo = state.isVideoCall,
                    speakerOn = state.isSpeakerOn
                ) { candidate ->
                    viewModelScope.launch {
                        repository.sendIceCandidate(
                            callId = state.callId,
                            participantUids = participantUids,
                            sdpMid = candidate.sdpMid ?: "0",
                            sdpMLineIndex = candidate.sdpMLineIndex,
                            candidate = candidate.sdp
                        )
                    }
                }
                val answerSdp = webRtcManager.createAnswer(session.sdpOffer)
                val ansRes = repository.answerCallSession(state.callId, answerSdp)
                if (ansRes.isSuccess) {
                    observeRemoteIceCandidates(state.callId)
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
        webRtcManager.enableLocalVideo(next)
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
                            if (current.isOutgoing && !answer.isNullOrBlank()) {
                                webRtcManager.setRemoteAnswer(answer)
                                onCallConnected()
                            }
                        }
                        "ended", "rejected", "missed" -> {
                            recordCallHistoryIfNeeded(current, session.status)
                            cleanupAndReset(
                                if (session.status == "rejected") "Panggilan ditolak" else null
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
        _callState.update { it.copy(phase = CallUiPhase.CONNECTED) }
        safeStartForegroundService(_callState.value.peerName, "Panggilan terhubung")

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

    private fun safeStartForegroundService(title: String, status: String) {
        try {
            CallForegroundService.start(context, title, status)
        } catch (e: Exception) {
            Log.w(TAG, "Unable to start foreground service: ${e.message}")
        }
    }

    private fun safeStartIncomingForegroundService(title: String, status: String) {
        try {
            CallForegroundService.startIncoming(context, title, status)
        } catch (e: Exception) {
            Log.w(TAG, "Unable to start incoming call notification: ${e.message}")
        }
    }

    private fun cleanupAndReset(error: String?) {
        ringtonePlayer.stopRingtone()
        callSetupJob?.cancel()
        activeCallJob?.cancel()
        iceObserverJob?.cancel()
        timerJob?.cancel()
        processedCandidateIds.clear()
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
        cleanupAndReset(null)
        webRtcManager.release()
    }

    private companion object {
        const val TAG = "CallCoordinatorVM"
    }
}
