package com.example.data

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.projection.MediaProjection
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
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
import org.webrtc.RtpSender
import org.webrtc.RtpTransceiver
import org.webrtc.ScreenCapturerAndroid
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoSource
import org.webrtc.VideoTrack

data class RtcCallState(
    val role: String = "",
    val connectionState: String = "new",
    val iceGatheringState: String = "new",
    val offerSent: Boolean = false,
    val answerSent: Boolean = false,
    val answerReceived: Boolean = false,
    val localCandidatesCount: Int = 0,
    val remoteCandidatesCount: Int = 0,
    val iceConnected: Boolean = false,
    val isFrontCamera: Boolean = true,
    val videoActive: Boolean = false,
    val isScreenSharing: Boolean = false,
    val iceRestartAttempts: Int = 0,
    val localVideoTrack: VideoTrack? = null,
    val remoteVideoTrack: VideoTrack? = null,
    val networkStats: CallNetworkStats = CallNetworkStats(),
    val filterState: CameraFilterState = CameraFilterState(),
    val lastError: String? = null
)

/**
 * Decoupled 1-to-1 and group-capable WebRTC PeerConnection & Firestore Signaling controller.
 *
 * Uses free public STUN servers only (zero-budget policy) with automatic ICE restart on drops,
 * dynamic voice-to-video upgrade, and Android MediaProjection screen sharing.
 * Supports optional short-lived TURN injection via [extraIceServers] without hardcoding secrets.
 */
class WebRtcCallController(
    context: Context,
    private val repository: CallifyRepository,
    private val currentUserId: String,
    private val extraIceServers: List<PeerConnection.IceServer> = emptyList()
) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val previousAudioMode = try { audioManager.mode } catch (_: Exception) { AudioManager.MODE_NORMAL }
    private var audioFocusRequest: AudioFocusRequest? = null

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val eglBase: EglBase = EglBase.create()

    private val _state = MutableStateFlow(RtcCallState())
    val state: StateFlow<RtcCallState> = _state.asStateFlow()

    private var peerConnectionFactory: PeerConnectionFactory? = null
    private var peerConnection: PeerConnection? = null
    private var localAudioSource: AudioSource? = null
    private var localAudioTrack: AudioTrack? = null
    private var localVideoSource: VideoSource? = null
    private var localVideoTrack: VideoTrack? = null
    private var localVideoSender: RtpSender? = null
    private var videoCapturer: CameraVideoCapturer? = null
    private var surfaceTextureHelper: SurfaceTextureHelper? = null

    private var screenCapturer: ScreenCapturerAndroid? = null
    private var screenTextureHelper: SurfaceTextureHelper? = null
    private var screenVideoSource: VideoSource? = null
    private var screenVideoTrack: VideoTrack? = null

    private var activeCallId: String? = null
    private var activeCallRecord: CallRecord? = null
    private var isCallerRole: Boolean = false
    private var isLocalDescriptionSet: Boolean = false
    private var isRemoteDescriptionSet: Boolean = false
    private var lastAppliedOfferSdp: String = ""
    private var lastAppliedAnswerSdp: String = ""
    private var lastSentOfferSdp: String = ""
    private var lastSentAnswerSdp: String = ""
    private var started: Boolean = false
    private var disposed: Boolean = false
    private var pendingRemoteAnswer: SessionDescription? = null
    private var desiredSpeakerOn: Boolean = false
    private var iceRestartJob: Job? = null
    private var iceRestartAttempts: Int = 0
    private var isOffline: Boolean = false

    private val pendingRemoteCandidates = mutableListOf<IceCandidate>()
    private val seenCandidateDocIds = mutableSetOf<String>()
    private var candidateObserveJob: Job? = null

    private val filterProcessor = WebRtcVideoFilterProcessor()
    private var statsMonitorJob: Job? = null
    private var lastAppliedMaxBitrateBps: Int = -1
    private var lastAppliedMaxFps: Int = -1
    private var lastActiveTransport: String = ""
    private var connectivityManager: ConnectivityManager? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    init {
        registerNetworkHandoffCallback()
    }

    companion object {
        private const val TAG = "CallifyWebRTC"
        private const val MAX_ICE_RESTARTS = 2

        val FREE_STUN_SERVERS: List<PeerConnection.IceServer> = listOf(
            PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun2.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun3.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun4.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun.cloudflare.com:3478").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun.ekiga.net:3478").createIceServer()
        )
    }

    fun diagnosticSummary(): String {
        val s = _state.value
        val statusLabel = when (s.connectionState.lowercase()) {
            "connected" -> "Connected"
            "reconnecting" -> "Reconnecting…"
            "connecting" -> "Connecting…"
            "failed" -> "Connection failed"
            else -> "Ringing…"
        }
        val modeLabel = if (s.videoActive) "Video call" else "Voice call"
        return buildString {
            appendLine("Status: $statusLabel")
            appendLine("Type: $modeLabel")
            if (s.iceConnected && s.networkStats.quality != CallNetworkQuality.UNKNOWN) {
                appendLine("Network: ${s.networkStats.quality.label} (${s.networkStats.rttMs} ms, loss ${s.networkStats.packetLossPct}%)")
            }
            if (!s.lastError.isNullOrBlank()) append("Note: ${s.lastError}")
        }.trim()
    }

    private fun ensureFactory(): PeerConnectionFactory {
        peerConnectionFactory?.let { return it }
        val initOptions = PeerConnectionFactory.InitializationOptions.builder(appContext)
            .setEnableInternalTracer(false)
            .createInitializationOptions()
        PeerConnectionFactory.initialize(initOptions)

        val encoderFactory = DefaultVideoEncoderFactory(eglBase.eglBaseContext, true, true)
        val decoderFactory = DefaultVideoDecoderFactory(eglBase.eglBaseContext)
        val factory = PeerConnectionFactory.builder()
            .setVideoEncoderFactory(encoderFactory)
            .setVideoDecoderFactory(decoderFactory)
            .createPeerConnectionFactory()
        peerConnectionFactory = factory
        return factory
    }

    private fun requestCallAudioFocus() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
                    .setAudioAttributes(attrs)
                    .setWillPauseWhenDucked(false)
                    .build()
                audioFocusRequest = req
                audioManager.requestAudioFocus(req)
            } else {
                @Suppress("DEPRECATION")
                audioManager.requestAudioFocus(
                    null,
                    AudioManager.STREAM_VOICE_CALL,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "Call AudioFocus request failed: ${e.message}")
        }
    }

    private fun abandonCallAudioFocus() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                audioFocusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
                audioFocusRequest = null
            } else {
                @Suppress("DEPRECATION")
                audioManager.abandonAudioFocus(null)
            }
        } catch (_: Exception) {}
    }

    private fun configureAudioForCall(speakerOn: Boolean) {
        desiredSpeakerOn = speakerOn
        try {
            audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
            applySpeakerRouting(speakerOn)
        } catch (e: Exception) {
            Log.w(TAG, "Audio routing setup failed: ${e.message}")
        }
    }

    private fun applySpeakerRouting(on: Boolean) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val devices = audioManager.availableCommunicationDevices
                val target = if (on) {
                    devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
                } else {
                    devices.firstOrNull {
                        it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                            it.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                            it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                            it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                            it.type == AudioDeviceInfo.TYPE_USB_HEADSET
                    } ?: devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE }
                }
                if (target != null) {
                    val ok = audioManager.setCommunicationDevice(target)
                    if (!ok) {
                        Log.w(TAG, "setCommunicationDevice returned false for type=${target.type}")
                    }
                } else if (!on) {
                    audioManager.clearCommunicationDevice()
                }
            } else {
                @Suppress("DEPRECATION")
                audioManager.isSpeakerphoneOn = on
            }
        } catch (e: Exception) {
            Log.w(TAG, "Speaker routing exception: ${e.message}")
        }
    }

    private fun buildPeerConnection(
        call: CallRecord,
        isCaller: Boolean,
        isVideo: Boolean,
        enableAudio: Boolean = true,
        enableCamera: Boolean = isVideo
    ): PeerConnection? {
        val factory = ensureFactory()
        val iceServers = FREE_STUN_SERVERS + extraIceServers
        val rtcConfig = PeerConnection.RTCConfiguration(iceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
            iceTransportsType = PeerConnection.IceTransportsType.ALL
            bundlePolicy = PeerConnection.BundlePolicy.MAXBUNDLE
            rtcpMuxPolicy = PeerConnection.RtcpMuxPolicy.REQUIRE
        }

        val pc = factory.createPeerConnection(rtcConfig, object : PeerConnection.Observer {
            override fun onIceCandidate(candidate: IceCandidate) {
                scope.launch {
                    if (disposed) return@launch
                    val cid = activeCallId ?: return@launch
                    val participants = activeCallRecord?.participantUids ?: call.participantUids
                    _state.value = _state.value.copy(localCandidatesCount = _state.value.localCandidatesCount + 1)
                    repository.addIceCandidate(
                        callId = cid,
                        isCaller = isCaller,
                        participantUids = participants,
                        sdpMid = candidate.sdpMid ?: "0",
                        sdpMLineIndex = candidate.sdpMLineIndex,
                        candidate = candidate.sdp
                    ).onFailure { err ->
                        Log.w(TAG, "Failed to write ICE candidate: ${err.message}")
                    }
                }
            }

            override fun onIceGatheringChange(newState: PeerConnection.IceGatheringState?) {
                val mapped = when (newState) {
                    PeerConnection.IceGatheringState.NEW -> "new"
                    PeerConnection.IceGatheringState.GATHERING -> "gathering"
                    PeerConnection.IceGatheringState.COMPLETE -> "complete"
                    null -> return
                }
                scope.launch {
                    if (disposed) return@launch
                    _state.value = _state.value.copy(iceGatheringState = mapped)
                }
            }

            override fun onIceConnectionChange(newState: PeerConnection.IceConnectionState) {
                scope.launch {
                    if (disposed) return@launch
                    handleConnectionStateChange(
                        when (newState) {
                            PeerConnection.IceConnectionState.NEW -> "new"
                            PeerConnection.IceConnectionState.CHECKING -> "connecting"
                            PeerConnection.IceConnectionState.CONNECTED,
                            PeerConnection.IceConnectionState.COMPLETED -> "connected"
                            PeerConnection.IceConnectionState.DISCONNECTED -> "reconnecting"
                            PeerConnection.IceConnectionState.FAILED -> "failed"
                            PeerConnection.IceConnectionState.CLOSED -> "closed"
                        }
                    )
                }
            }

            override fun onConnectionChange(newState: PeerConnection.PeerConnectionState) {
                scope.launch {
                    if (disposed) return@launch
                    handleConnectionStateChange(
                        when (newState) {
                            PeerConnection.PeerConnectionState.NEW -> "new"
                            PeerConnection.PeerConnectionState.CONNECTING -> "connecting"
                            PeerConnection.PeerConnectionState.CONNECTED -> "connected"
                            PeerConnection.PeerConnectionState.DISCONNECTED -> "reconnecting"
                            PeerConnection.PeerConnectionState.FAILED -> "failed"
                            PeerConnection.PeerConnectionState.CLOSED -> "closed"
                        }
                    )
                }
            }

            override fun onTrack(transceiver: RtpTransceiver?) {
                val track = transceiver?.receiver?.track() ?: return
                scope.launch {
                    if (disposed) return@launch
                    if (track is VideoTrack) {
                        _state.value = _state.value.copy(remoteVideoTrack = track)
                    } else if (track is AudioTrack) {
                        track.setEnabled(true)
                    }
                }
            }

            override fun onAddTrack(receiver: RtpReceiver?, mediaStreams: Array<out MediaStream>?) {
                val track = receiver?.track() ?: return
                scope.launch {
                    if (disposed) return@launch
                    if (track is VideoTrack) {
                        _state.value = _state.value.copy(remoteVideoTrack = track)
                    } else if (track is AudioTrack) {
                        track.setEnabled(true)
                    }
                }
            }

            override fun onSignalingChange(p0: PeerConnection.SignalingState?) {}
            override fun onIceConnectionReceivingChange(p0: Boolean) {}
            override fun onIceCandidatesRemoved(p0: Array<out IceCandidate>?) {}
            override fun onAddStream(p0: MediaStream?) {}
            override fun onRemoveStream(p0: MediaStream?) {}
            override fun onDataChannel(p0: DataChannel?) {}
            override fun onRenegotiationNeeded() {}
        }) ?: return null

        requestCallAudioFocus()
        configureAudioForCall(speakerOn = isVideo)

        // Local Audio Track (only when microphone permission is granted)
        if (enableAudio) {
            try {
                val audioConstraints = MediaConstraints().apply {
                    mandatory.add(MediaConstraints.KeyValuePair("googEchoCancellation", "true"))
                    mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression", "true"))
                    mandatory.add(MediaConstraints.KeyValuePair("googAutoGainControl", "true"))
                }
                val aSource = factory.createAudioSource(audioConstraints)
                val aTrack = factory.createAudioTrack("callify_audio_0", aSource)
                aTrack.setEnabled(true)
                localAudioSource = aSource
                localAudioTrack = aTrack
                pc.addTrack(aTrack, listOf("callify_stream"))
            } catch (e: Exception) {
                Log.w(TAG, "Audio track initialization failed", e)
                _state.value = _state.value.copy(lastError = "Microphone unavailable")
            }
        } else {
            _state.value = _state.value.copy(lastError = "Microphone permission needed")
        }

        // Optional Local Video Track (only when video call AND camera permission granted)
        if (isVideo && enableCamera) {
            attachLocalCameraTrack(pc, factory)
        } else if (isVideo && !enableCamera) {
            _state.value = _state.value.copy(videoActive = false)
        }

        peerConnection = pc
        return pc
    }

    private fun attachLocalCameraTrack(pc: PeerConnection, factory: PeerConnectionFactory): Boolean {
        return try {
            val capturer = videoCapturer ?: createCameraCapturer() ?: run {
                _state.value = _state.value.copy(videoActive = false, lastError = "No camera found")
                return false
            }
            if (localVideoTrack == null) {
                val texHelper = SurfaceTextureHelper.create("CallifyCaptureThread", eglBase.eglBaseContext)
                val vSource = factory.createVideoSource(capturer.isScreencast)
                try {
                    filterProcessor.filterState = _state.value.filterState
                    vSource.setVideoProcessor(filterProcessor)
                } catch (e: Exception) {
                    Log.w(TAG, "Live filter processor attachment skipped", e)
                }
                capturer.initialize(texHelper, appContext, vSource.capturerObserver)
                capturer.startCapture(640, 480, 24)
                val vTrack = factory.createVideoTrack("callify_video_0", vSource)
                vTrack.setEnabled(true)

                videoCapturer = capturer
                surfaceTextureHelper = texHelper
                localVideoSource = vSource
                localVideoTrack = vTrack
                localVideoSender = pc.addTrack(vTrack, listOf("callify_stream"))
            } else {
                localVideoTrack?.setEnabled(true)
                localVideoSender?.setTrack(localVideoTrack, false)
            }
            _state.value = _state.value.copy(
                localVideoTrack = localVideoTrack,
                videoActive = true,
                isScreenSharing = false,
                isFrontCamera = true
            )
            true
        } catch (e: Exception) {
            Log.w(TAG, "Camera initialization failed", e)
            _state.value = _state.value.copy(videoActive = false, lastError = "Camera unavailable")
            false
        }
    }

    private fun handleConnectionStateChange(mapped: String) {
        // Do not flip to failed/reconnecting before remote SDP is processed
        if (!isRemoteDescriptionSet && (mapped == "reconnecting" || mapped == "failed")) {
            return
        }
        val prev = _state.value
        val isConnected = mapped == "connected"
        if (isConnected) {
            iceRestartJob?.cancel()
            iceRestartAttempts = 0
        }
        val errorNote = when {
            isConnected -> null
            mapped == "failed" -> "Connection failed"
            else -> prev.lastError
        }
        _state.value = prev.copy(
            connectionState = mapped,
            iceConnected = isConnected,
            iceRestartAttempts = iceRestartAttempts,
            lastError = errorNote
        )
        if (isConnected) {
            applySpeakerRouting(desiredSpeakerOn)
            startStatsMonitor()
        } else if (mapped == "disconnected" || mapped == "failed" || mapped == "closed") {
            stopStatsMonitor()
        }
        if ((mapped == "reconnecting" || mapped == "failed") && !isOffline) {
            scheduleIceRestart(immediate = mapped == "failed")
        }
        val cid = activeCallId ?: return
        if (prev.connectionState != mapped) {
            scope.launch {
                repository.updateCallConnectionState(cid, mapped)
            }
        }
    }

    private fun scheduleIceRestart(immediate: Boolean) {
        if (disposed || !started || !isRemoteDescriptionSet || isOffline) return
        if (iceRestartAttempts >= MAX_ICE_RESTARTS) return
        if (iceRestartJob?.isActive == true) return
        iceRestartJob = scope.launch {
            delay(if (immediate) 900L else 3_500L)
            if (disposed || _state.value.iceConnected || isOffline) return@launch
            val pc = peerConnection ?: return@launch
            iceRestartAttempts += 1
            _state.value = _state.value.copy(
                connectionState = "reconnecting",
                iceRestartAttempts = iceRestartAttempts
            )
            Log.d(TAG, "Attempting automatic ICE restart #$iceRestartAttempts")
            try {
                pc.restartIce()
                if (isCallerRole) {
                    renegotiateOffer(iceRestart = true)
                }
            } catch (e: Exception) {
                Log.w(TAG, "ICE restart failed: ${e.message}")
            }
        }
    }

    fun manualReconnect() {
        if (disposed || !started || isOffline) return
        iceRestartAttempts = 0
        iceRestartJob?.cancel()
        val pc = peerConnection ?: return
        _state.value = _state.value.copy(connectionState = "reconnecting", lastError = null)
        try {
            pc.restartIce()
            if (isCallerRole) {
                renegotiateOffer(iceRestart = true)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Manual reconnect error: ${e.message}")
        }
    }

    private fun createCameraCapturer(): CameraVideoCapturer? {
        val enumerator = Camera2Enumerator(appContext)
        val deviceNames = enumerator.deviceNames
        val front = deviceNames.firstOrNull { enumerator.isFrontFacing(it) }
        val back = deviceNames.firstOrNull { enumerator.isBackFacing(it) }
        val chosen = front ?: back ?: return null
        return enumerator.createCapturer(chosen, object : CameraVideoCapturer.CameraEventsHandler {
            override fun onCameraError(errorDescription: String?) {
                Log.w(TAG, "Camera capturer error: $errorDescription")
                scope.launch {
                    if (disposed) return@launch
                    delay(800)
                    resumeCameraIfActive()
                }
            }
            override fun onCameraDisconnected() {
                Log.w(TAG, "Camera disconnected by OS")
            }
            override fun onCameraFreezed(errorDescription: String?) {
                Log.w(TAG, "Camera freezed: $errorDescription")
            }
            override fun onCameraOpening(cameraName: String?) {
                Log.d(TAG, "Camera opening: $cameraName")
            }
            override fun onFirstFrameAvailable() {
                Log.d(TAG, "Camera first frame available")
            }
            override fun onCameraClosed() {
                Log.d(TAG, "Camera closed")
            }
        })
    }

    fun resumeCameraIfActive() {
        if (disposed || !started) return
        val s = _state.value
        if (s.videoActive && !s.isScreenSharing) {
            val capturer = videoCapturer
            if (capturer != null) {
                try {
                    capturer.startCapture(640, 480, 24)
                } catch (e: Exception) {
                    Log.w(TAG, "Re-attaching camera track on resume: ${e.message}")
                    val pc = peerConnection
                    val factory = peerConnectionFactory
                    if (pc != null && factory != null) {
                        attachLocalCameraTrack(pc, factory)
                    }
                }
            } else {
                val pc = peerConnection
                val factory = peerConnectionFactory
                if (pc != null && factory != null) {
                    attachLocalCameraTrack(pc, factory)
                }
            }
        }
    }

    fun startAsCaller(
        call: CallRecord,
        isVideo: Boolean,
        enableAudio: Boolean = true,
        enableCamera: Boolean = isVideo
    ) {
        if (started || disposed) return
        started = true
        isCallerRole = true
        activeCallId = call.id
        activeCallRecord = call
        _state.value = _state.value.copy(role = "caller", connectionState = "connecting", lastError = null)

        val pc = buildPeerConnection(
            call = call,
            isCaller = true,
            isVideo = isVideo,
            enableAudio = enableAudio,
            enableCamera = enableCamera
        ) ?: run {
            _state.value = _state.value.copy(connectionState = "failed", lastError = "Connection failed")
            return
        }

        observeRemoteCandidates(call.id, fromCaller = false)
        createAndSendOffer(pc, call.id, offerVideo = isVideo, iceRestart = false)
    }

    private fun createAndSendOffer(
        pc: PeerConnection,
        callId: String,
        offerVideo: Boolean,
        iceRestart: Boolean
    ) {
        val sdpConstraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", if (offerVideo) "true" else "false"))
            if (iceRestart) {
                mandatory.add(MediaConstraints.KeyValuePair("IceRestart", "true"))
            }
        }

        pc.createOffer(object : SimpleSdpObserver() {
            override fun onCreateSuccess(desc: SessionDescription) {
                pc.setLocalDescription(object : SimpleSdpObserver() {
                    override fun onSetSuccess() {
                        scope.launch {
                            if (disposed) return@launch
                            isLocalDescriptionSet = true
                            lastSentOfferSdp = desc.description
                            repository.saveOfferSdp(callId, desc.description)
                                .onSuccess {
                                    _state.value = _state.value.copy(offerSent = true)
                                }
                                .onFailure { err ->
                                    Log.w(TAG, "Failed to save SDP offer: ${err.message}")
                                    _state.value = _state.value.copy(
                                        connectionState = "failed",
                                        lastError = "Connection failed"
                                    )
                                }
                            pendingRemoteAnswer?.let { answer ->
                                pendingRemoteAnswer = null
                                applyRemoteAnswer(pc, answer)
                            }
                        }
                    }

                    override fun onSetFailure(error: String?) {
                        scope.launch {
                            if (disposed) return@launch
                            Log.w(TAG, "setLocalDescription offer failed: $error")
                            _state.value = _state.value.copy(connectionState = "failed", lastError = "Connection failed")
                        }
                    }
                }, desc)
            }

            override fun onCreateFailure(error: String?) {
                scope.launch {
                    if (disposed) return@launch
                    Log.w(TAG, "createOffer failed: $error")
                    _state.value = _state.value.copy(connectionState = "failed", lastError = "Connection failed")
                }
            }
        }, sdpConstraints)
    }

    private fun renegotiateOffer(iceRestart: Boolean) {
        val pc = peerConnection ?: return
        val cid = activeCallId ?: return
        val hasVideo = localVideoTrack != null || screenVideoTrack != null || _state.value.remoteVideoTrack != null
        if (isCallerRole) {
            createAndSendOffer(pc, cid, offerVideo = hasVideo, iceRestart = iceRestart)
        } else {
            // Receiver initiating renegotiation (e.g., upgrading voice -> video) sends updated answer/offer
            val sdpConstraints = MediaConstraints().apply {
                mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", if (hasVideo) "true" else "false"))
            }
            pc.createOffer(object : SimpleSdpObserver() {
                override fun onCreateSuccess(desc: SessionDescription) {
                    pc.setLocalDescription(object : SimpleSdpObserver() {
                        override fun onSetSuccess() {
                            scope.launch {
                                if (disposed) return@launch
                                isLocalDescriptionSet = true
                                lastSentOfferSdp = desc.description
                                // Only caller can write offerSdp per Firestore rules; log gracefully for non-caller
                                Log.d(TAG, "Local renegotiation offer ready on receiver side")
                            }
                        }
                    }, desc)
                }
            }, sdpConstraints)
        }
    }

    fun onRemoteCallUpdated(call: CallRecord) {
        activeCallRecord = call
        if (disposed || !started) return
        val pc = peerConnection ?: return

        if (isCallerRole) {
            if (call.answerSdp.isBlank() || call.answerSdp == lastAppliedAnswerSdp) return
            val remoteAnswer = SessionDescription(SessionDescription.Type.ANSWER, call.answerSdp)
            _state.value = _state.value.copy(answerReceived = true)

            if (!isLocalDescriptionSet) {
                pendingRemoteAnswer = remoteAnswer
                return
            }
            applyRemoteAnswer(pc, remoteAnswer)
        } else {
            // Handle caller renegotiation offer (e.g. ICE restart or voice -> video upgrade)
            if (call.offerSdp.isBlank() || call.offerSdp == lastAppliedOfferSdp || call.offerSdp == lastSentOfferSdp) return
            val offerVideo = call.offerSdp.contains("m=video")
            applyRemoteOfferAndAnswer(pc, call.id, call.offerSdp, offerVideo)
        }
    }

    private fun applyRemoteAnswer(pc: PeerConnection, remoteAnswer: SessionDescription) {
        if (disposed || remoteAnswer.description == lastAppliedAnswerSdp) return
        lastAppliedAnswerSdp = remoteAnswer.description
        pc.setRemoteDescription(object : SimpleSdpObserver() {
            override fun onSetSuccess() {
                scope.launch {
                    if (disposed) return@launch
                    isRemoteDescriptionSet = true
                    _state.value = _state.value.copy(answerReceived = true, connectionState = "connecting")
                    flushPendingCandidates(pc)
                }
            }

            override fun onSetFailure(error: String?) {
                scope.launch {
                    if (disposed) return@launch
                    lastAppliedAnswerSdp = ""
                    Log.w(TAG, "Failed to apply remote SDP Answer: $error")
                }
            }
        }, remoteAnswer)
    }

    fun acceptAsReceiver(
        call: CallRecord,
        isVideo: Boolean,
        enableAudio: Boolean = true,
        enableCamera: Boolean = isVideo
    ) {
        if (started || disposed) return
        if (call.offerSdp.isBlank()) {
            _state.value = _state.value.copy(lastError = null)
            return
        }
        started = true
        isCallerRole = false
        activeCallId = call.id
        activeCallRecord = call
        _state.value = _state.value.copy(role = "receiver", connectionState = "connecting", lastError = null)

        val pc = buildPeerConnection(
            call = call,
            isCaller = false,
            isVideo = isVideo,
            enableAudio = enableAudio,
            enableCamera = enableCamera
        ) ?: run {
            _state.value = _state.value.copy(connectionState = "failed", lastError = "Connection failed")
            return
        }

        observeRemoteCandidates(call.id, fromCaller = true)
        applyRemoteOfferAndAnswer(pc, call.id, call.offerSdp, isVideo)
    }

    private fun applyRemoteOfferAndAnswer(
        pc: PeerConnection,
        callId: String,
        offerSdp: String,
        offerVideo: Boolean
    ) {
        lastAppliedOfferSdp = offerSdp
        val remoteOffer = SessionDescription(SessionDescription.Type.OFFER, offerSdp)
        pc.setRemoteDescription(object : SimpleSdpObserver() {
            override fun onSetSuccess() {
                scope.launch {
                    if (disposed) return@launch
                    isRemoteDescriptionSet = true
                    flushPendingCandidates(pc)

                    val sdpConstraints = MediaConstraints().apply {
                        mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
                        mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", if (offerVideo) "true" else "false"))
                    }
                    pc.createAnswer(object : SimpleSdpObserver() {
                        override fun onCreateSuccess(answerDesc: SessionDescription) {
                            pc.setLocalDescription(object : SimpleSdpObserver() {
                                override fun onSetSuccess() {
                                    scope.launch {
                                        if (disposed) return@launch
                                        isLocalDescriptionSet = true
                                        lastSentAnswerSdp = answerDesc.description
                                        repository.saveAnswerSdp(callId, answerDesc.description)
                                            .onSuccess {
                                                _state.value = _state.value.copy(answerSent = true)
                                            }
                                            .onFailure { err ->
                                                Log.w(TAG, "Failed to save SDP answer: ${err.message}")
                                                _state.value = _state.value.copy(
                                                    connectionState = "failed",
                                                    lastError = "Connection failed"
                                                )
                                            }
                                    }
                                }

                                override fun onSetFailure(error: String?) {
                                    scope.launch {
                                        if (disposed) return@launch
                                        Log.w(TAG, "setLocalDescription answer failed: $error")
                                        _state.value = _state.value.copy(connectionState = "failed", lastError = "Connection failed")
                                    }
                                }
                            }, answerDesc)
                        }

                        override fun onCreateFailure(error: String?) {
                            scope.launch {
                                if (disposed) return@launch
                                Log.w(TAG, "createAnswer failed: $error")
                                _state.value = _state.value.copy(connectionState = "failed", lastError = "Connection failed")
                            }
                        }
                    }, sdpConstraints)
                }
            }

            override fun onSetFailure(error: String?) {
                scope.launch {
                    if (disposed) return@launch
                    lastAppliedOfferSdp = ""
                    Log.w(TAG, "Failed to apply remote offer: $error")
                    _state.value = _state.value.copy(connectionState = "failed", lastError = "Connection failed")
                }
            }
        }, remoteOffer)
    }

    private fun observeRemoteCandidates(callId: String, fromCaller: Boolean) {
        candidateObserveJob?.cancel()
        candidateObserveJob = scope.launch {
            repository.observeIceCandidates(callId, fromCaller, currentUserId)
                .catch { e ->
                    if (e is CancellationException) throw e
                    Log.w(TAG, "ICE candidate stream error: ${e.message}")
                }
                .collect { records ->
                    val pc = peerConnection ?: return@collect
                    var added = 0
                    records.forEach { rec ->
                        if (rec.candidate.isBlank()) return@forEach
                        if (rec.id.isNotBlank() && !seenCandidateDocIds.add(rec.id)) return@forEach
                        val ice = IceCandidate(rec.sdpMid, rec.sdpMLineIndex, rec.candidate)
                        added++
                        if (isRemoteDescriptionSet) {
                            try { pc.addIceCandidate(ice) } catch (_: Exception) {}
                        } else {
                            pendingRemoteCandidates.add(ice)
                        }
                    }
                    if (added > 0) {
                        _state.value = _state.value.copy(
                            remoteCandidatesCount = _state.value.remoteCandidatesCount + added
                        )
                    }
                }
        }
    }

    private fun flushPendingCandidates(pc: PeerConnection) {
        val copy = pendingRemoteCandidates.toList()
        pendingRemoteCandidates.clear()
        copy.forEach { ice ->
            try { pc.addIceCandidate(ice) } catch (_: Exception) {}
        }
    }

    fun setMicMuted(muted: Boolean) {
        localAudioTrack?.setEnabled(!muted)
        try { audioManager.isMicrophoneMute = muted } catch (_: Exception) {}
    }

    fun setSpeakerOn(on: Boolean) {
        desiredSpeakerOn = on
        applySpeakerRouting(on)
    }

    fun setCameraEnabled(enabled: Boolean) {
        if (enabled && localVideoTrack == null) {
            val pc = peerConnection
            val factory = peerConnectionFactory
            if (pc != null && factory != null) {
                if (attachLocalCameraTrack(pc, factory)) {
                    renegotiateOffer(iceRestart = false)
                }
            }
            return
        }
        localVideoTrack?.setEnabled(enabled)
        _state.value = _state.value.copy(videoActive = enabled && localVideoTrack != null)
    }

    fun upgradeToVideo(enableCamera: Boolean = true) {
        val pc = peerConnection ?: return
        val factory = peerConnectionFactory ?: ensureFactory()
        if (enableCamera) {
            stopScreenShare()
            val ok = attachLocalCameraTrack(pc, factory)
            if (ok) {
                renegotiateOffer(iceRestart = false)
                setSpeakerOn(true)
            }
        } else {
            localVideoTrack?.setEnabled(false)
            _state.value = _state.value.copy(videoActive = false)
        }
    }

    fun startScreenShare(projectionPermissionData: Intent): Boolean {
        val pc = peerConnection ?: return false
        val factory = peerConnectionFactory ?: ensureFactory()
        return try {
            stopScreenShare()
            val capturer = ScreenCapturerAndroid(
                projectionPermissionData,
                object : MediaProjection.Callback() {
                    override fun onStop() {
                        scope.launch {
                            stopScreenShare()
                        }
                    }
                }
            )
            val helper = SurfaceTextureHelper.create("CallifyScreenThread", eglBase.eglBaseContext)
            val vSource = factory.createVideoSource(true)
            capturer.initialize(helper, appContext, vSource.capturerObserver)
            capturer.startCapture(720, 1280, 15)
            val vTrack = factory.createVideoTrack("callify_screen_0", vSource)
            vTrack.setEnabled(true)

            screenCapturer = capturer
            screenTextureHelper = helper
            screenVideoSource = vSource
            screenVideoTrack = vTrack

            if (localVideoSender != null) {
                localVideoSender?.setTrack(vTrack, false)
            } else {
                localVideoSender = pc.addTrack(vTrack, listOf("callify_stream"))
                renegotiateOffer(iceRestart = false)
            }

            _state.value = _state.value.copy(
                localVideoTrack = vTrack,
                isScreenSharing = true,
                videoActive = true,
                lastError = null
            )
            true
        } catch (e: Exception) {
            Log.w(TAG, "Screen share start failed: ${e.message}", e)
            stopScreenShare()
            false
        }
    }

    fun stopScreenShare() {
        val hadScreen = screenCapturer != null || screenVideoTrack != null
        try { screenCapturer?.stopCapture() } catch (_: Exception) {}
        try { screenCapturer?.dispose() } catch (_: Exception) {}
        screenCapturer = null
        try { screenTextureHelper?.dispose() } catch (_: Exception) {}
        screenTextureHelper = null
        try { screenVideoTrack?.dispose() } catch (_: Exception) {}
        screenVideoTrack = null
        try { screenVideoSource?.dispose() } catch (_: Exception) {}
        screenVideoSource = null

        if (hadScreen) {
            val camTrack = localVideoTrack
            if (camTrack != null && _state.value.videoActive) {
                try { localVideoSender?.setTrack(camTrack, false) } catch (_: Exception) {}
            } else {
                try { localVideoSender?.setTrack(null, false) } catch (_: Exception) {}
            }
            _state.value = _state.value.copy(
                localVideoTrack = if (camTrack != null && camTrack.enabled()) camTrack else null,
                isScreenSharing = false
            )
        }
    }

    fun switchCamera() {
        val capturer = videoCapturer ?: return
        try {
            capturer.switchCamera(object : CameraVideoCapturer.CameraSwitchHandler {
                override fun onCameraSwitchDone(isFront: Boolean) {
                    scope.launch {
                        if (disposed) return@launch
                        _state.value = _state.value.copy(isFrontCamera = isFront, lastError = null)
                    }
                }

                override fun onCameraSwitchError(errorDescription: String?) {
                    scope.launch {
                        if (disposed) return@launch
                        Log.w(TAG, "Camera switch error: $errorDescription")
                    }
                }
            })
        } catch (e: Exception) {
            Log.w(TAG, "Camera switch exception", e)
        }
    }

    fun setNetworkOffline(offline: Boolean) {
        isOffline = offline
        if (disposed || !started) return
        val cid = activeCallId ?: return
        if (offline) {
            iceRestartJob?.cancel()
            _state.value = _state.value.copy(connectionState = "disconnected", iceConnected = false)
            scope.launch {
                repository.updateCallConnectionState(cid, "disconnected")
            }
        } else if (!_state.value.iceConnected && _state.value.connectionState == "disconnected") {
            _state.value = _state.value.copy(connectionState = "reconnecting")
            scope.launch {
                repository.updateCallConnectionState(cid, "reconnecting")
            }
            scheduleIceRestart(immediate = true)
        }
    }

    fun setFilterState(filterState: CameraFilterState) {
        val clamped = filterState.copy(brightness = filterState.brightness.coerceIn(-0.35f, 0.35f))
        filterProcessor.filterState = clamped
        _state.value = _state.value.copy(filterState = clamped)
    }

    private fun currentTransportType(cm: ConnectivityManager): String {
        return try {
            val active = cm.activeNetwork ?: return "none"
            val caps = cm.getNetworkCapabilities(active) ?: return "unknown"
            when {
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "wifi"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "cellular"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "ethernet"
                else -> "other"
            }
        } catch (_: Exception) {
            "unknown"
        }
    }

    private fun registerNetworkHandoffCallback() {
        try {
            val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
            connectivityManager = cm
            lastActiveTransport = currentTransportType(cm)
            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    val nextTransport = currentTransportType(cm)
                    val prevTransport = lastActiveTransport
                    lastActiveTransport = nextTransport
                    if (prevTransport.isNotBlank() && prevTransport != "none" && nextTransport != prevTransport) {
                        scope.launch {
                            if (disposed || !started || isOffline || !isRemoteDescriptionSet) return@launch
                            Log.d(TAG, "Network handoff detected ($prevTransport -> $nextTransport); restarting ICE")
                            iceRestartAttempts = 0
                            scheduleIceRestart(immediate = true)
                        }
                    }
                }
            }
            cm.registerDefaultNetworkCallback(callback)
            networkCallback = callback
        } catch (e: Exception) {
            Log.w(TAG, "Network handoff callback unavailable", e)
        }
    }

    private fun unregisterNetworkHandoffCallback() {
        try {
            networkCallback?.let { cb ->
                connectivityManager?.unregisterNetworkCallback(cb)
            }
        } catch (_: Exception) {}
        networkCallback = null
        connectivityManager = null
    }

    private fun startStatsMonitor() {
        if (statsMonitorJob?.isActive == true) return
        statsMonitorJob = scope.launch {
            while (!disposed && _state.value.iceConnected && !isOffline) {
                val pc = peerConnection ?: break
                try {
                    pc.getStats { report ->
                        if (disposed) return@getStats
                        var rttMs = 0
                        var packetsSent = 0L
                        var packetsLost = 0L
                        for (stats in report.statsMap.values) {
                            when (stats.type) {
                                "candidate-pair" -> {
                                    val pairState = stats.members["state"] as? String
                                    val nominated = stats.members["nominated"] as? Boolean == true
                                    if (pairState == "succeeded" || nominated) {
                                        val rttSec = (stats.members["currentRoundTripTime"] as? Number)?.toDouble()
                                        if (rttSec != null && rttSec > 0.0) {
                                            rttMs = (rttSec * 1000.0).toInt()
                                        }
                                    }
                                }
                                "outbound-rtp" -> {
                                    val kind = (stats.members["kind"] ?: stats.members["mediaType"]) as? String
                                    if (kind == "video" || kind == null) {
                                        packetsSent += (stats.members["packetsSent"] as? Number)?.toLong() ?: 0L
                                    }
                                }
                                "remote-inbound-rtp" -> {
                                    val kind = (stats.members["kind"] ?: stats.members["mediaType"]) as? String
                                    if (kind == "video" || kind == null) {
                                        packetsLost += (stats.members["packetsLost"] as? Number)?.toLong() ?: 0L
                                    }
                                }
                            }
                        }
                        val total = packetsSent + packetsLost.coerceAtLeast(0L)
                        val lossPct = if (total > 0L) ((packetsLost.coerceAtLeast(0L) * 100L) / total).toInt() else 0
                        val advice = AdaptiveCallQualityAdvisor.evaluate(rttMs, lossPct)
                        scope.launch {
                            if (disposed) return@launch
                            _state.value = _state.value.copy(networkStats = advice)
                            applyAdaptiveVideoLimits(advice.targetMaxBitrateBps, advice.targetMaxFps)
                        }
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "getStats failed: ${e.message}")
                }
                delay(3_000L)
            }
        }
    }

    private fun stopStatsMonitor() {
        statsMonitorJob?.cancel()
        statsMonitorJob = null
    }

    private fun applyAdaptiveVideoLimits(maxBitrateBps: Int, maxFps: Int) {
        if (maxBitrateBps == lastAppliedMaxBitrateBps && maxFps == lastAppliedMaxFps) return
        val sender = localVideoSender ?: return
        try {
            val params = sender.parameters ?: return
            val encoding = params.encodings.firstOrNull() ?: return
            encoding.maxBitrateBps = maxBitrateBps
            encoding.maxFramerate = maxFps
            if (sender.setParameters(params)) {
                lastAppliedMaxBitrateBps = maxBitrateBps
                lastAppliedMaxFps = maxFps
            }
        } catch (e: Exception) {
            Log.w(TAG, "Adaptive video parameters skipped: ${e.message}")
        }
    }

    fun release() {
        if (disposed) return
        disposed = true
        stopStatsMonitor()
        unregisterNetworkHandoffCallback()
        iceRestartJob?.cancel()
        candidateObserveJob?.cancel()
        pendingRemoteCandidates.clear()
        pendingRemoteAnswer = null
        seenCandidateDocIds.clear()

        stopScreenShare()

        // Dispose PeerConnection BEFORE local tracks/sources to prevent native libwebrtc crashes.
        try { peerConnection?.close() } catch (_: Exception) {}
        try { peerConnection?.dispose() } catch (_: Exception) {}
        peerConnection = null
        localVideoSender = null

        try { videoCapturer?.stopCapture() } catch (_: Exception) {}
        try { videoCapturer?.dispose() } catch (_: Exception) {}
        videoCapturer = null

        try { surfaceTextureHelper?.dispose() } catch (_: Exception) {}
        surfaceTextureHelper = null

        try { localVideoTrack?.dispose() } catch (_: Exception) {}
        localVideoTrack = null
        try { localVideoSource?.dispose() } catch (_: Exception) {}
        localVideoSource = null

        try { localAudioTrack?.dispose() } catch (_: Exception) {}
        localAudioTrack = null
        try { localAudioSource?.dispose() } catch (_: Exception) {}
        localAudioSource = null

        try { peerConnectionFactory?.dispose() } catch (_: Exception) {}
        peerConnectionFactory = null

        try { eglBase.release() } catch (_: Exception) {}

        try {
            audioManager.isMicrophoneMute = false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                audioManager.clearCommunicationDevice()
            } else {
                @Suppress("DEPRECATION")
                audioManager.isSpeakerphoneOn = false
            }
            audioManager.mode = previousAudioMode
        } catch (_: Exception) {}
        abandonCallAudioFocus()

        scope.cancel()
    }

    private open class SimpleSdpObserver : SdpObserver {
        override fun onCreateSuccess(desc: SessionDescription) {}
        override fun onSetSuccess() {}
        override fun onCreateFailure(error: String?) {}
        override fun onSetFailure(error: String?) {}
    }
}
