package com.example.call

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.Camera2Enumerator
import org.webrtc.CameraVideoCapturer
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import org.webrtc.audio.JavaAudioDeviceModule
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class WebRtcManager(context: Context) {

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var audioFocusRequest: AudioFocusRequest? = null

    private val initMutex = Mutex()
    @Volatile
    private var _eglBase: EglBase? = null
    @Volatile
    private var peerConnectionFactory: PeerConnectionFactory? = null

    private val _eglBaseFlow = MutableStateFlow<EglBase?>(null)
    val eglBaseFlow: StateFlow<EglBase?> = _eglBaseFlow.asStateFlow()

    private var peerConnection: PeerConnection? = null
    private var localAudioSource: AudioSource? = null
    private var localAudioTrack: AudioTrack? = null
    private var localVideoSource: VideoSource? = null
    private var localVideoTrack: VideoTrack? = null
    private var videoCapturer: CameraVideoCapturer? = null
    private var surfaceTextureHelper: SurfaceTextureHelper? = null

    private val _localVideoTrackFlow = MutableStateFlow<VideoTrack?>(null)
    val localVideoTrackFlow: StateFlow<VideoTrack?> = _localVideoTrackFlow.asStateFlow()

    private val _remoteVideoTrackFlow = MutableStateFlow<VideoTrack?>(null)
    val remoteVideoTrackFlow: StateFlow<VideoTrack?> = _remoteVideoTrackFlow.asStateFlow()

    private val _iceConnectionState = MutableStateFlow(PeerConnection.IceConnectionState.NEW)
    val iceConnectionState: StateFlow<PeerConnection.IceConnectionState> = _iceConnectionState.asStateFlow()

    private var onLocalIceCandidate: ((IceCandidate) -> Unit)? = null
    private val iceLock = Any()
    private val pendingRemoteCandidates = mutableListOf<IceCandidate>()
    private var hasRemoteDescription = false

    private suspend fun ensureInitialized(): Pair<EglBase, PeerConnectionFactory> {
        val currentEgl = _eglBase
        val currentFactory = peerConnectionFactory
        if (currentEgl != null && currentFactory != null) {
            return currentEgl to currentFactory
        }
        return initMutex.withLock {
            val lockedEgl = _eglBase
            val lockedFactory = peerConnectionFactory
            if (lockedEgl != null && lockedFactory != null) {
                return@withLock lockedEgl to lockedFactory
            }
            withContext(Dispatchers.Default) {
                PeerConnectionFactory.initialize(
                    PeerConnectionFactory.InitializationOptions.builder(appContext)
                        .setEnableInternalTracer(false)
                        .createInitializationOptions()
                )

                val egl = EglBase.create()
                val useHwAec = JavaAudioDeviceModule.isBuiltInAcousticEchoCancelerSupported()
                val useHwNs = JavaAudioDeviceModule.isBuiltInNoiseSuppressorSupported()

                val audioDeviceModule = JavaAudioDeviceModule.builder(appContext)
                    .setUseHardwareAcousticEchoCanceler(useHwAec)
                    .setUseHardwareNoiseSuppressor(useHwNs)
                    .createAudioDeviceModule()

                val encoderFactory = DefaultVideoEncoderFactory(egl.eglBaseContext, true, true)
                val decoderFactory = DefaultVideoDecoderFactory(egl.eglBaseContext)

                val factory = PeerConnectionFactory.builder()
                    .setAudioDeviceModule(audioDeviceModule)
                    .setVideoEncoderFactory(encoderFactory)
                    .setVideoDecoderFactory(decoderFactory)
                    .createPeerConnectionFactory()

                audioDeviceModule.release()

                _eglBase = egl
                peerConnectionFactory = factory
                _eglBaseFlow.value = egl
                egl to factory
            }
        }
    }

    suspend fun startPeerConnection(
        enableVideo: Boolean,
        speakerOn: Boolean,
        onIceCandidateGenerated: (IceCandidate) -> Unit
    ) {
        val (egl, factory) = ensureInitialized()
        withContext(Dispatchers.Default) {
            closePeerConnection()
            onLocalIceCandidate = onIceCandidateGenerated
            synchronized(iceLock) {
                hasRemoteDescription = false
                pendingRemoteCandidates.clear()
            }
            _iceConnectionState.value = PeerConnection.IceConnectionState.NEW

            configureAudio(speakerOn)

            val iceServers = listOf(
                PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
                PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer(),
                PeerConnection.IceServer.builder("stun:stun2.l.google.com:19302").createIceServer()
            )

            val rtcConfig = PeerConnection.RTCConfiguration(iceServers).apply {
                sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
                continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
            }

            val pc = factory.createPeerConnection(
                rtcConfig,
                object : PeerConnection.Observer {
                    override fun onSignalingChange(newState: PeerConnection.SignalingState?) {}
                    override fun onIceConnectionChange(newState: PeerConnection.IceConnectionState?) {
                        newState?.let { _iceConnectionState.value = it }
                    }
                    override fun onIceConnectionReceivingChange(receiving: Boolean) {}
                    override fun onIceGatheringChange(newState: PeerConnection.IceGatheringState?) {}
                    override fun onIceCandidate(candidate: IceCandidate?) {
                        candidate?.let { onLocalIceCandidate?.invoke(it) }
                    }
                    override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) {}
                    override fun onAddStream(stream: MediaStream?) {
                        stream?.videoTracks?.firstOrNull()?.let { _remoteVideoTrackFlow.value = it }
                    }
                    override fun onRemoveStream(stream: MediaStream?) {}
                    override fun onDataChannel(dataChannel: DataChannel?) {}
                    override fun onRenegotiationNeeded() {}
                    override fun onAddTrack(receiver: RtpReceiver?, mediaStreams: Array<out MediaStream>?) {
                        val track = receiver?.track()
                        if (track is VideoTrack) {
                            _remoteVideoTrackFlow.value = track
                        }
                    }
                }
            ) ?: throw IllegalStateException("Gagal menginisialisasi PeerConnection WebRTC")

            peerConnection = pc

            val audioConstraints = MediaConstraints().apply {
                mandatory.add(MediaConstraints.KeyValuePair("googEchoCancellation", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("googAutoGainControl", "true"))
            }
            val audioSource = factory.createAudioSource(audioConstraints)
            val audioTrack = factory.createAudioTrack("kokoro_audio", audioSource)
            audioTrack.setEnabled(true)
            localAudioSource = audioSource
            localAudioTrack = audioTrack
            pc.addTrack(audioTrack, listOf("kokoro_stream"))

            if (enableVideo) {
                attachLocalVideo(pc, egl, factory)
            }
        }
    }

    private fun attachLocalVideo(
        pc: PeerConnection,
        egl: EglBase,
        factory: PeerConnectionFactory
    ) {
        try {
            val enumerator = Camera2Enumerator(appContext)
            val frontCamera = enumerator.deviceNames.firstOrNull { enumerator.isFrontFacing(it) }
                ?: enumerator.deviceNames.firstOrNull()
                ?: return

            val capturer = enumerator.createCapturer(frontCamera, null) ?: return
            val textureHelper = SurfaceTextureHelper.create("KokoroCapture", egl.eglBaseContext)
            val videoSource = factory.createVideoSource(capturer.isScreencast)
            capturer.initialize(textureHelper, appContext, videoSource.capturerObserver)
            capturer.startCapture(720, 1280, 30)

            val videoTrack = factory.createVideoTrack("kokoro_video", videoSource)
            videoTrack.setEnabled(true)
            pc.addTrack(videoTrack, listOf("kokoro_stream"))

            videoCapturer = capturer
            surfaceTextureHelper = textureHelper
            localVideoSource = videoSource
            localVideoTrack = videoTrack
            _localVideoTrackFlow.value = videoTrack
        } catch (e: Exception) {
            Log.w(TAG, "Video capturer unavailable: ${e.message}")
        }
    }

    fun enableLocalVideo(enabled: Boolean): Boolean {
        val pc = peerConnection ?: return false
        val egl = _eglBase ?: return false
        val factory = peerConnectionFactory ?: return false
        if (enabled && localVideoTrack == null) {
            // Mid-call addTrack requires SDP renegotiation which is not yet supported in signaling.
            val hasRemote = synchronized(iceLock) { hasRemoteDescription }
            if (hasRemote) {
                Log.w(TAG, "Cannot attach new local video track mid-call without SDP renegotiation")
                return false
            }
            attachLocalVideo(pc, egl, factory)
            return localVideoTrack != null
        } else {
            localVideoTrack?.setEnabled(enabled)
            return localVideoTrack != null || !enabled
        }
    }

    fun flipCamera() {
        videoCapturer?.switchCamera(null)
    }

    fun setMuted(muted: Boolean) {
        localAudioTrack?.setEnabled(!muted)
    }

    fun setSpeakerphone(enabled: Boolean) {
        audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
        applySpeakerRouting(enabled)
    }

    private fun applySpeakerRouting(enabled: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val devices = audioManager.availableCommunicationDevices
            if (enabled) {
                val speaker = devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
                if (speaker != null) {
                    audioManager.setCommunicationDevice(speaker)
                }
            } else {
                val preferred = devices.firstOrNull {
                    it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                        it.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                        it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                        it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                        it.type == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE
                }
                if (preferred != null) {
                    audioManager.setCommunicationDevice(preferred)
                } else {
                    audioManager.clearCommunicationDevice()
                }
            }
        } else {
            @Suppress("DEPRECATION")
            audioManager.isSpeakerphoneOn = enabled
        }
    }

    suspend fun createOffer(): String {
        val pc = peerConnection ?: throw IllegalStateException("PeerConnection belum siap")
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "true"))
        }
        val sdp = suspendCancellableCoroutine<SessionDescription> { cont ->
            pc.createOffer(object : SdpObserver {
                override fun onCreateSuccess(desc: SessionDescription?) {
                    if (desc != null) cont.resume(desc)
                    else cont.resumeWithException(IllegalStateException("SDP Offer kosong"))
                }
                override fun onCreateFailure(error: String?) {
                    cont.resumeWithException(IllegalStateException(error ?: "Gagal membuat Offer"))
                }
                override fun onSetSuccess() {}
                override fun onSetFailure(error: String?) {}
            }, constraints)
        }
        setLocalDescriptionSuspend(pc, sdp)
        return sdp.description
    }

    suspend fun createAnswer(remoteOfferSdp: String): String {
        val pc = peerConnection ?: throw IllegalStateException("PeerConnection belum siap")
        setRemoteDescriptionSuspend(pc, SessionDescription(SessionDescription.Type.OFFER, remoteOfferSdp))
        flushPendingIceCandidates(markRemoteSet = true)

        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "true"))
        }
        val sdp = suspendCancellableCoroutine<SessionDescription> { cont ->
            pc.createAnswer(object : SdpObserver {
                override fun onCreateSuccess(desc: SessionDescription?) {
                    if (desc != null) cont.resume(desc)
                    else cont.resumeWithException(IllegalStateException("SDP Answer kosong"))
                }
                override fun onCreateFailure(error: String?) {
                    cont.resumeWithException(IllegalStateException(error ?: "Gagal membuat Answer"))
                }
                override fun onSetSuccess() {}
                override fun onSetFailure(error: String?) {}
            }, constraints)
        }
        setLocalDescriptionSuspend(pc, sdp)
        return sdp.description
    }

    suspend fun setRemoteAnswer(remoteAnswerSdp: String) {
        val pc = peerConnection ?: return
        val alreadySet = synchronized(iceLock) { hasRemoteDescription }
        if (alreadySet) return
        setRemoteDescriptionSuspend(pc, SessionDescription(SessionDescription.Type.ANSWER, remoteAnswerSdp))
        flushPendingIceCandidates(markRemoteSet = true)
    }

    fun addRemoteIceCandidate(sdpMid: String, sdpMLineIndex: Int, candidateStr: String) {
        val candidate = IceCandidate(sdpMid, sdpMLineIndex, candidateStr)
        val shouldAddNow = synchronized(iceLock) {
            if (!hasRemoteDescription) {
                pendingRemoteCandidates.add(candidate)
                false
            } else {
                true
            }
        }
        if (shouldAddNow) {
            peerConnection?.addIceCandidate(candidate)
        }
    }

    private fun flushPendingIceCandidates(markRemoteSet: Boolean = false) {
        val pc = peerConnection ?: return
        val toFlush = synchronized(iceLock) {
            if (markRemoteSet) {
                hasRemoteDescription = true
            }
            val copy = pendingRemoteCandidates.toList()
            pendingRemoteCandidates.clear()
            copy
        }
        toFlush.forEach { pc.addIceCandidate(it) }
    }

    private suspend fun setLocalDescriptionSuspend(pc: PeerConnection, desc: SessionDescription) {
        suspendCancellableCoroutine { cont ->
            pc.setLocalDescription(object : SdpObserver {
                override fun onSetSuccess() { cont.resume(Unit) }
                override fun onSetFailure(error: String?) {
                    cont.resumeWithException(IllegalStateException(error ?: "setLocalDescription gagal"))
                }
                override fun onCreateSuccess(p0: SessionDescription?) {}
                override fun onCreateFailure(p0: String?) {}
            }, desc)
        }
    }

    private suspend fun setRemoteDescriptionSuspend(pc: PeerConnection, desc: SessionDescription) {
        suspendCancellableCoroutine { cont ->
            pc.setRemoteDescription(object : SdpObserver {
                override fun onSetSuccess() { cont.resume(Unit) }
                override fun onSetFailure(error: String?) {
                    cont.resumeWithException(IllegalStateException(error ?: "setRemoteDescription gagal"))
                }
                override fun onCreateSuccess(p0: SessionDescription?) {}
                override fun onCreateFailure(p0: String?) {}
            }, desc)
        }
    }

    private fun configureAudio(speakerOn: Boolean) {
        try {
            audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
            applySpeakerRouting(speakerOn)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    .build()
                audioFocusRequest = req
                audioManager.requestAudioFocus(req)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Audio config error: ${e.message}")
        }
    }

    fun closePeerConnection() {
        onLocalIceCandidate = null
        synchronized(iceLock) {
            hasRemoteDescription = false
            pendingRemoteCandidates.clear()
        }
        _localVideoTrackFlow.value = null
        _remoteVideoTrackFlow.value = null
        _iceConnectionState.value = PeerConnection.IceConnectionState.CLOSED

        try {
            videoCapturer?.stopCapture()
        } catch (_: Exception) {}
        videoCapturer?.dispose()
        videoCapturer = null

        localVideoTrack?.dispose()
        localVideoTrack = null
        localVideoSource?.dispose()
        localVideoSource = null
        surfaceTextureHelper?.dispose()
        surfaceTextureHelper = null

        localAudioTrack?.dispose()
        localAudioTrack = null
        localAudioSource?.dispose()
        localAudioSource = null

        peerConnection?.close()
        peerConnection?.dispose()
        peerConnection = null

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                audioManager.clearCommunicationDevice()
            } else {
                @Suppress("DEPRECATION")
                audioManager.isSpeakerphoneOn = false
            }
            audioManager.mode = AudioManager.MODE_NORMAL
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                audioFocusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
                audioFocusRequest = null
            }
        } catch (_: Exception) {}
    }

    fun release() {
        closePeerConnection()
        peerConnectionFactory?.dispose()
        peerConnectionFactory = null
        _eglBase?.release()
        _eglBase = null
        _eglBaseFlow.value = null
    }

    private companion object {
        const val TAG = "WebRtcManager"
    }
}
