package com.example.data

import android.content.Context
import android.content.Intent
import com.example.util.CallForegroundService
import com.example.util.CallifyRingtonePlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class ActiveCallSessionState(
    val activeCallId: String? = null,
    val peerName: String = "",
    val peerPhotoUrl: String = "",
    val isCaller: Boolean = false,
    val isVideo: Boolean = false,
    val isGroup: Boolean = false,
    val receiverAccepted: Boolean = false,
    val isMinimized: Boolean = false,
    val isMuted: Boolean = false,
    val isSpeakerOn: Boolean = false,
    val isCameraOn: Boolean = false,
    val isScreenSharing: Boolean = false,
    val isOffline: Boolean = false,
    val callStatus: String = "ringing",
    val durationSeconds: Long = 0L,
    val connectedAtMs: Long = 0L,
    val filterState: CameraFilterState = CameraFilterState(),
    val networkStats: CallNetworkStats = CallNetworkStats(),
    val rtcState: RtcCallState = RtcCallState()
)

/**
 * Process-scoped holder for the active WebRTC call session.
 *
 * Decouples PeerConnection, audio routing, foreground notification, ringback tone, and call timer
 * from Compose lifecycle so pressing Home, switching apps, locking the screen, or minimizing the
 * call overlay never tears down an ongoing voice/video call.
 */
object ActiveCallSessionManager {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(ActiveCallSessionState())
    val state: StateFlow<ActiveCallSessionState> = _state.asStateFlow()

    @Volatile
    private var activeController: WebRtcCallController? = null
    private var ringbackPlayer: CallifyRingtonePlayer? = null
    private var rtcObserveJob: Job? = null
    private var durationTickJob: Job? = null
    private var serviceStartedForCallId: String? = null
    private var lastContext: Context? = null

    val controller: WebRtcCallController?
        get() = activeController

    fun ensureSession(
        context: Context,
        call: CallRecord,
        currentUserId: String,
        repository: CallifyRepository,
        peerName: String,
        peerPhotoUrl: String,
        isCaller: Boolean,
        isVideo: Boolean,
        isGroup: Boolean,
        autoAccept: Boolean
    ): WebRtcCallController {
        val appCtx = context.applicationContext
        lastContext = appCtx

        val existing = activeController
        if (existing != null && _state.value.activeCallId == call.id) {
            _state.value = _state.value.copy(
                peerName = peerName.ifBlank { _state.value.peerName },
                peerPhotoUrl = peerPhotoUrl.ifBlank { _state.value.peerPhotoUrl },
                callStatus = call.status,
                isGroup = isGroup,
                isVideo = _state.value.isVideo || isVideo,
                receiverAccepted = _state.value.receiverAccepted || (!isCaller && call.status == "active") || autoAccept
            )
            syncRingbackTone(appCtx)
            return existing
        }

        // Release any previous stale call cleanly
        releaseInternal(appCtx)

        val ctrl = WebRtcCallController(
            context = appCtx,
            repository = repository,
            currentUserId = currentUserId
        )
        activeController = ctrl
        ringbackPlayer = CallifyRingtonePlayer(appCtx)

        _state.value = ActiveCallSessionState(
            activeCallId = call.id,
            peerName = peerName,
            peerPhotoUrl = peerPhotoUrl,
            isCaller = isCaller,
            isVideo = isVideo,
            isGroup = isGroup,
            receiverAccepted = (!isCaller && call.status == "active") || autoAccept,
            isMinimized = false,
            isMuted = false,
            isSpeakerOn = isVideo,
            isCameraOn = isVideo,
            callStatus = call.status,
            durationSeconds = call.durationSeconds,
            rtcState = ctrl.state.value
        )

        rtcObserveJob = scope.launch {
            ctrl.state.collect { rtc ->
                val prev = _state.value
                val justConnected = !prev.rtcState.iceConnected && rtc.iceConnected
                val connectedMs = if (justConnected && prev.connectedAtMs == 0L) {
                    System.currentTimeMillis()
                } else {
                    prev.connectedAtMs
                }
                _state.value = prev.copy(
                    rtcState = rtc,
                    isScreenSharing = rtc.isScreenSharing,
                    isCameraOn = if (rtc.videoActive) true else prev.isCameraOn,
                    connectedAtMs = connectedMs,
                    filterState = rtc.filterState,
                    networkStats = rtc.networkStats
                )
                syncRingbackTone(appCtx)
                if (justConnected) {
                    startDurationTicker()
                    updateForegroundService(appCtx, force = true)
                } else if (!rtc.iceConnected && prev.rtcState.iceConnected) {
                    stopDurationTicker()
                    updateForegroundService(appCtx, force = true)
                }
            }
        }

        syncRingbackTone(appCtx)
        return ctrl
    }

    fun startForegroundServiceIfActive(context: Context, hasMicOrCameraPerm: Boolean) {
        val appCtx = context.applicationContext
        val s = _state.value
        val cid = s.activeCallId ?: return
        if (!hasMicOrCameraPerm) return
        if (!(s.isCaller || s.receiverAccepted)) return
        if (serviceStartedForCallId != cid) {
            serviceStartedForCallId = cid
            updateForegroundService(appCtx, force = true)
        }
    }

    private fun updateForegroundService(context: Context, force: Boolean = false) {
        val s = _state.value
        val cid = s.activeCallId ?: return
        if (!force && serviceStartedForCallId != cid) return
        val statusLabel = when {
            s.rtcState.iceConnected -> if (s.isVideo) "Video call connected" else "Voice call connected"
            s.isCaller && s.callStatus == "ringing" -> "Ringing…"
            else -> if (s.isVideo) "Video call" else "Voice call"
        }
        CallForegroundService.start(
            context = context,
            callId = cid,
            callerName = s.peerName.ifBlank { "Callify Call" },
            isVideo = s.isVideo || s.isScreenSharing,
            statusLabel = statusLabel,
            connectedAtMs = s.connectedAtMs,
            isScreenShare = s.isScreenSharing
        )
    }

    fun startCallerSignaling(call: CallRecord, enableAudio: Boolean, enableCamera: Boolean) {
        activeController?.let { ctrl ->
            ctrl.startAsCaller(
                call = call,
                isVideo = _state.value.isVideo,
                enableAudio = enableAudio,
                enableCamera = enableCamera
            )
            ctrl.setSpeakerOn(_state.value.isSpeakerOn)
        }
    }

    fun markReceiverAccepted() {
        _state.value = _state.value.copy(receiverAccepted = true)
        lastContext?.let { syncRingbackTone(it) }
    }

    fun acceptAsReceiver(call: CallRecord, enableAudio: Boolean, enableCamera: Boolean) {
        _state.value = _state.value.copy(receiverAccepted = true)
        activeController?.let { ctrl ->
            ctrl.acceptAsReceiver(
                call = call,
                isVideo = _state.value.isVideo,
                enableAudio = enableAudio,
                enableCamera = enableCamera
            )
            ctrl.setSpeakerOn(_state.value.isSpeakerOn)
        }
    }

    fun onRemoteCallUpdated(call: CallRecord) {
        if (_state.value.activeCallId != call.id) return
        _state.value = _state.value.copy(callStatus = call.status)
        activeController?.onRemoteCallUpdated(call)
        lastContext?.let { syncRingbackTone(it) }
    }

    fun setNetworkOffline(offline: Boolean) {
        _state.value = _state.value.copy(isOffline = offline)
        activeController?.setNetworkOffline(offline)
        if (offline) {
            stopDurationTicker()
        } else if (_state.value.rtcState.iceConnected) {
            startDurationTicker()
        }
    }

    fun toggleMute() {
        val next = !_state.value.isMuted
        _state.value = _state.value.copy(isMuted = next)
        activeController?.setMicMuted(next)
    }

    fun toggleSpeaker() {
        val next = !_state.value.isSpeakerOn
        _state.value = _state.value.copy(isSpeakerOn = next)
        activeController?.setSpeakerOn(next)
        lastContext?.let { syncRingbackTone(it) }
    }

    fun toggleOrUpgradeVideo(hasCameraPerm: Boolean) {
        if (!hasCameraPerm) return
        val s = _state.value
        if (!s.isVideo) {
            _state.value = s.copy(isVideo = true, isCameraOn = true, isSpeakerOn = true)
            activeController?.upgradeToVideo(enableCamera = true)
            lastContext?.let { updateForegroundService(it, force = true) }
        } else {
            val nextCam = !s.isCameraOn
            _state.value = s.copy(isCameraOn = nextCam)
            activeController?.setCameraEnabled(nextCam)
        }
    }

    fun switchCamera() {
        activeController?.switchCamera()
    }

    fun resumeCameraIfActive() {
        activeController?.resumeCameraIfActive()
    }

    fun setVideoFilter(filter: LiveCameraFilter) {
        val current = _state.value.filterState
        val next = current.copy(
            enabled = filter != LiveCameraFilter.ORIGINAL || kotlin.math.abs(current.brightness) >= 0.02f,
            filter = filter
        )
        _state.value = _state.value.copy(filterState = next)
        activeController?.setFilterState(next)
    }

    fun toggleVideoFilter(enabled: Boolean) {
        val current = _state.value.filterState
        val next = if (!enabled) {
            current.copy(enabled = false)
        } else {
            val targetFilter = if (current.filter == LiveCameraFilter.ORIGINAL) LiveCameraFilter.NATURAL_BEAUTY else current.filter
            current.copy(enabled = true, filter = targetFilter)
        }
        _state.value = _state.value.copy(filterState = next)
        activeController?.setFilterState(next)
    }

    fun setFilterBrightness(brightness: Float) {
        val current = _state.value.filterState
        val clamped = brightness.coerceIn(-0.35f, 0.35f)
        val next = current.copy(
            enabled = current.enabled || kotlin.math.abs(clamped) >= 0.02f,
            brightness = clamped
        )
        _state.value = _state.value.copy(filterState = next)
        activeController?.setFilterState(next)
    }

    fun startScreenShare(context: Context, projectionData: Intent): Boolean {
        val appCtx = context.applicationContext
        val s = _state.value
        val cid = s.activeCallId ?: return false
        // Android 14+ requires starting FGS with FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION before capturing
        CallForegroundService.start(
            context = appCtx,
            callId = cid,
            callerName = s.peerName.ifBlank { "Callify Call" },
            isVideo = true,
            statusLabel = "Sharing screen",
            connectedAtMs = s.connectedAtMs,
            isScreenShare = true
        )
        val ok = activeController?.startScreenShare(projectionData) == true
        _state.value = _state.value.copy(isScreenSharing = ok)
        if (!ok) {
            updateForegroundService(appCtx, force = true)
        }
        return ok
    }

    fun stopScreenShare(context: Context) {
        activeController?.stopScreenShare()
        _state.value = _state.value.copy(isScreenSharing = false)
        updateForegroundService(context.applicationContext, force = true)
    }

    fun reconnect() {
        activeController?.manualReconnect()
    }

    fun setMinimized(minimized: Boolean) {
        _state.value = _state.value.copy(isMinimized = minimized)
    }

    fun diagnosticSummary(): String =
        activeController?.diagnosticSummary() ?: "No active call session."

    fun releaseIfMatching(context: Context, callId: String) {
        if (_state.value.activeCallId == callId) {
            releaseInternal(context.applicationContext)
        }
    }

    fun endAndRelease(context: Context) {
        releaseInternal(context.applicationContext)
    }

    private fun releaseInternal(appCtx: Context) {
        durationTickJob?.cancel()
        durationTickJob = null
        rtcObserveJob?.cancel()
        rtcObserveJob = null
        ringbackPlayer?.stopRingbackTone()
        ringbackPlayer = null
        activeController?.release()
        activeController = null
        serviceStartedForCallId = null
        CallForegroundService.stop(appCtx)
        _state.value = ActiveCallSessionState()
    }

    private fun startDurationTicker() {
        if (durationTickJob?.isActive == true) return
        durationTickJob = scope.launch {
            while (_state.value.rtcState.iceConnected && !_state.value.isOffline) {
                delay(1000L)
                _state.value = _state.value.copy(durationSeconds = _state.value.durationSeconds + 1L)
            }
        }
    }

    private fun stopDurationTicker() {
        durationTickJob?.cancel()
        durationTickJob = null
    }

    private fun syncRingbackTone(appCtx: Context) {
        val s = _state.value
        val shouldPlay = s.activeCallId != null &&
            s.isCaller &&
            s.callStatus == "ringing" &&
            !s.rtcState.iceConnected
        val player = ringbackPlayer ?: if (shouldPlay) {
            CallifyRingtonePlayer(appCtx).also { ringbackPlayer = it }
        } else null
        if (shouldPlay) {
            player?.startRingbackTone(speaker = s.isSpeakerOn)
        } else {
            player?.stopRingbackTone()
        }
    }
}
