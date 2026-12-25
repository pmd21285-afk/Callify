package com.example.data

import android.content.Context
import android.net.Uri
import android.util.Log
import com.example.util.LocalMediaStore
import com.example.util.OfflineMediaQueueStore
import com.example.util.PendingOfflineMedia
import com.example.util.PreparedLocalMedia
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.webrtc.DataChannel
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.RtpTransceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicReference

enum class P2pTransferPhase {
    PREPARING,
    OFFERING,
    CONNECTING,
    TRANSFERRING,
    VERIFYING,
    DELIVERED,
    FAILED_OFFLINE,
    FAILED,
    CANCELLED
}

data class P2pTransferProgress(
    val transferId: String,
    val messageId: String,
    val chatId: String,
    val isOutgoing: Boolean,
    val mediaType: String,
    val fileName: String,
    val bytesTransferred: Long,
    val totalBytes: Long,
    val percent: Int,
    val phase: P2pTransferPhase,
    val errorMessage: String? = null
)

/**
 * Zero-Cost WebRTC DataChannel P2P Media Engine.
 *
 * Transfers voice notes, compressed photos, videos, and documents directly device-to-device
 * over WebRTC DataChannels using Firestore only for lightweight ephemeral SDP/ICE signaling.
 * Zero Firebase Storage / Blaze / paid server dependencies.
 */
class WebRtcMediaTransferManager(
    context: Context,
    private val repository: CallifyRepository,
    val currentUserId: String
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _activeTransfers = MutableStateFlow<Map<String, P2pTransferProgress>>(emptyMap())
    val activeTransfers: StateFlow<Map<String, P2pTransferProgress>> = _activeTransfers.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val events: SharedFlow<String> = _events.asSharedFlow()

    private val activeJobsByMessageId = ConcurrentHashMap<String, Job>()
    private val handledIncomingTransferIds = Collections.synchronizedSet(mutableSetOf<String>())

    @Volatile
    private var factory: PeerConnectionFactory? = null

    @Volatile
    private var disposed = false

    private var incomingListenerJob: Job? = null

    companion object {
        private const val TAG = "CallifyP2pMedia"
        private const val ANSWER_TIMEOUT_MS = 22_000L
        private const val CONTROL_TIMEOUT_MS = 15_000L
        private const val STALE_OFFER_MAX_AGE_MS = 10 * 60 * 1000L
    }

    @Synchronized
    private fun ensureFactory(): PeerConnectionFactory {
        factory?.let { return it }
        val initOptions = PeerConnectionFactory.InitializationOptions.builder(appContext)
            .setEnableInternalTracer(false)
            .createInitializationOptions()
        PeerConnectionFactory.initialize(initOptions)
        val created = PeerConnectionFactory.builder().createPeerConnectionFactory()
        factory = created
        return created
    }

    private fun updateProgress(messageId: String, progress: P2pTransferProgress) {
        _activeTransfers.update { current -> current + (messageId to progress) }
    }

    fun startListeningForIncoming() {
        if (disposed || incomingListenerJob != null) return
        incomingListenerJob = scope.launch {
            repository.observeIncomingMediaTransfers(currentUserId)
                .catch { e ->
                    if (e is CancellationException) throw e
                    Log.w(TAG, "Incoming media transfer observer error: ${e.message}")
                }
                .collect { transfers ->
                    val now = System.currentTimeMillis()
                    transfers.forEach { transfer ->
                        if (transfer.id.isBlank() ||
                            transfer.status != "offering" ||
                            transfer.offerSdp.isBlank() ||
                            transfer.senderId == currentUserId
                        ) {
                            return@forEach
                        }
                        val createdMs = transfer.createdAt?.toDate()?.time ?: now
                        if (now - createdMs > STALE_OFFER_MAX_AGE_MS) {
                            return@forEach
                        }
                        if (handledIncomingTransferIds.add(transfer.id)) {
                            val job = scope.launch {
                                try {
                                    handleIncomingTransfer(transfer)
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    Log.w(TAG, "Incoming P2P transfer failed: ${e.message}")
                                }
                            }
                            activeJobsByMessageId[transfer.messageId] = job
                        }
                    }
                }
        }
    }

    /**
     * Compresses/prepares media locally, creates the Firestore chat message immediately with
     * P2P status, then streams chunks over WebRTC DataChannel to the peer(s).
     */
    fun sendMediaMessage(
        chat: Chat,
        senderName: String,
        sourceUri: Uri,
        mediaType: String,
        caption: String = "",
        originalNameHint: String? = null,
        mimeHint: String? = null,
        durationSecHint: Long = 0L,
        replyTo: Message? = null,
        onPreparedMessageCreated: (Result<String>) -> Unit = {}
    ): Job {
        val messageId = repository.newMessageId(chat.id)
        val transferId = repository.newTransferId()

        val job = scope.launch {
            updateProgress(
                messageId,
                P2pTransferProgress(
                    transferId = transferId,
                    messageId = messageId,
                    chatId = chat.id,
                    isOutgoing = true,
                    mediaType = mediaType,
                    fileName = originalNameHint ?: mediaType,
                    bytesTransferred = 0L,
                    totalBytes = 0L,
                    percent = 0,
                    phase = P2pTransferPhase.PREPARING
                )
            )

            val prepared = LocalMediaStore.prepareOutgoingMedia(
                context = appContext,
                sourceUri = sourceUri,
                chatId = chat.id,
                messageId = messageId,
                mediaType = mediaType,
                originalNameHint = originalNameHint,
                mimeHint = mimeHint,
                durationSecHint = durationSecHint
            ).getOrElse { err ->
                updateProgress(
                    messageId,
                    P2pTransferProgress(
                        transferId = transferId,
                        messageId = messageId,
                        chatId = chat.id,
                        isOutgoing = true,
                        mediaType = mediaType,
                        fileName = originalNameHint ?: mediaType,
                        bytesTransferred = 0L,
                        totalBytes = 0L,
                        percent = 0,
                        phase = P2pTransferPhase.FAILED,
                        errorMessage = err.message ?: "Could not prepare media file."
                    )
                )
                onPreparedMessageCreated(Result.failure(err))
                _events.tryEmit(err.message ?: "Could not prepare $mediaType")
                return@launch
            }

            val defaultText = when (mediaType) {
                "voice" -> {
                    val sec = prepared.durationSec.coerceAtLeast(1L)
                    "Voice message (${sec / 60}:${(sec % 60).toString().padStart(2, '0')})"
                }
                "image" -> "Photo"
                "video" -> "Video"
                else -> "Shared file: ${prepared.fileName}"
            }
            val finalText = caption.trim().ifBlank { defaultText }

            val peerUids = chat.memberUids.filter { it != currentUserId }.distinct()
            val initialStatus = if (peerUids.isEmpty()) "delivered" else "offering"

            val sendMsgRes = repository.sendMessage(
                chat = chat,
                senderName = senderName,
                text = finalText,
                messageType = mediaType,
                mediaLabel = prepared.fileName,
                mediaUrl = null,
                storagePath = prepared.relativeStoragePath,
                mediaMime = prepared.mimeType,
                mediaSizeBytes = prepared.sizeBytes,
                messageId = messageId,
                transferMode = "p2p_webrtc",
                transferStatus = initialStatus,
                transferId = transferId,
                mediaSha256 = prepared.sha256Hex,
                mediaDurationSec = prepared.durationSec.takeIf { it > 0L },
                replyTo = replyTo
            )

            if (sendMsgRes.isFailure) {
                val err = sendMsgRes.exceptionOrNull() ?: IllegalStateException("Failed to send message.")
                updateProgress(
                    messageId,
                    P2pTransferProgress(
                        transferId = transferId,
                        messageId = messageId,
                        chatId = chat.id,
                        isOutgoing = true,
                        mediaType = mediaType,
                        fileName = prepared.fileName,
                        bytesTransferred = 0L,
                        totalBytes = prepared.sizeBytes,
                        percent = 0,
                        phase = P2pTransferPhase.FAILED,
                        errorMessage = err.message
                    )
                )
                onPreparedMessageCreated(Result.failure(err))
                _events.tryEmit(err.message ?: "Failed to create message")
                return@launch
            }

            onPreparedMessageCreated(Result.success(messageId))

            if (peerUids.isEmpty()) {
                updateProgress(
                    messageId,
                    P2pTransferProgress(
                        transferId = transferId,
                        messageId = messageId,
                        chatId = chat.id,
                        isOutgoing = true,
                        mediaType = mediaType,
                        fileName = prepared.fileName,
                        bytesTransferred = prepared.sizeBytes,
                        totalBytes = prepared.sizeBytes,
                        percent = 100,
                        phase = P2pTransferPhase.DELIVERED
                    )
                )
                return@launch
            }

            runOutgoingTransfersToPeers(
                chat = chat,
                messageId = messageId,
                initialTransferId = transferId,
                mediaType = mediaType,
                prepared = prepared,
                peerUids = peerUids
            )
        }

        activeJobsByMessageId[messageId] = job
        job.invokeOnCompletion { activeJobsByMessageId.remove(messageId, job) }
        return job
    }

    /**
     * Retries an outgoing P2P transfer using the already-prepared file saved in app-private storage.
     */
    fun retryOutgoingTransfer(chat: Chat, message: Message): Job {
        activeJobsByMessageId[message.id]?.cancel()
        val job = scope.launch {
            val localFile = LocalMediaStore.resolveLocalFile(appContext, message)
            if (localFile == null || !localFile.exists() || localFile.length() <= 0L) {
                val msg = "Original local file is no longer on this device."
                _events.tryEmit(msg)
                updateProgress(
                    message.id,
                    P2pTransferProgress(
                        transferId = message.transferId,
                        messageId = message.id,
                        chatId = chat.id,
                        isOutgoing = true,
                        mediaType = message.messageType,
                        fileName = message.mediaLabel.ifBlank { message.messageType },
                        bytesTransferred = 0L,
                        totalBytes = message.mediaSizeBytes,
                        percent = 0,
                        phase = P2pTransferPhase.FAILED,
                        errorMessage = msg
                    )
                )
                return@launch
            }

            val sha = message.mediaSha256.takeIf { it.length == 64 }
                ?: LocalMediaStore.computeSha256(localFile)
            val mime = message.mediaMime.ifBlank {
                LocalMediaStore.normalizeMime("", message.messageType).ifBlank {
                    when (message.messageType) {
                        "image" -> "image/jpeg"
                        "video" -> "video/mp4"
                        "voice" -> "audio/mp4"
                        else -> "application/octet-stream"
                    }
                }
            }
            val relPath = message.storagePath.takeIf { it.startsWith("p2p/") }
                ?: LocalMediaStore.buildRelativeStoragePath(chat.id, message.id, localFile.name)

            val prepared = PreparedLocalMedia(
                file = localFile,
                relativeStoragePath = relPath,
                fileName = message.mediaLabel.ifBlank { localFile.name },
                mimeType = mime,
                sizeBytes = localFile.length(),
                sha256Hex = sha,
                durationSec = message.mediaDurationSec
            )

            val peerUids = chat.memberUids.filter { it != currentUserId }.distinct()
            if (peerUids.isEmpty()) {
                repository.updateMessageTransferStatus(chat.id, message.id, "delivered")
                return@launch
            }

            repository.updateMessageTransferStatus(chat.id, message.id, "offering")
            val newTransferId = repository.newTransferId()
            runOutgoingTransfersToPeers(
                chat = chat,
                messageId = message.id,
                initialTransferId = newTransferId,
                mediaType = message.messageType,
                prepared = prepared,
                peerUids = peerUids
            )
        }
        activeJobsByMessageId[message.id] = job
        job.invokeOnCompletion { activeJobsByMessageId.remove(message.id, job) }
        return job
    }

    fun cancelTransfer(chatId: String, messageId: String, transferId: String) {
        activeJobsByMessageId.remove(messageId)?.cancel()
        OfflineMediaQueueStore.remove(appContext, messageId)
        scope.launch(NonCancellable) {
            if (chatId.isNotBlank() && messageId.isNotBlank()) {
                repository.updateMessageTransferStatus(chatId, messageId, "cancelled")
            }
            if (transferId.isNotBlank()) {
                repository.updateMediaTransferStatus(transferId, "cancelled")
            }
            _activeTransfers.update { current ->
                val prev = current[messageId]
                if (prev == null) current
                else current + (messageId to prev.copy(phase = P2pTransferPhase.CANCELLED, errorMessage = "Cancelled"))
            }
        }
    }

    private suspend fun runOutgoingTransfersToPeers(
        chat: Chat,
        messageId: String,
        initialTransferId: String,
        mediaType: String,
        prepared: PreparedLocalMedia,
        peerUids: List<String>
    ) {
        var deliveredCount = 0
        var lastError: String? = null
        var wasCancelled = false

        for ((index, peerUid) in peerUids.withIndex()) {
            val tid = if (index == 0) initialTransferId else repository.newTransferId()
            val result = transferToSinglePeer(
                chat = chat,
                messageId = messageId,
                transferId = tid,
                receiverUid = peerUid,
                mediaType = mediaType,
                prepared = prepared
            )
            when (result) {
                SinglePeerResult.SUCCESS -> deliveredCount++
                SinglePeerResult.CANCELLED -> {
                    wasCancelled = true
                    break
                }
                SinglePeerResult.OFFLINE -> {
                    lastError = "Couldn't deliver right now. Tap Retry to send again."
                }
                SinglePeerResult.FAILED -> {
                    lastError = "Couldn't send. Check your connection and tap Retry."
                }
            }
        }

        when {
            wasCancelled -> {
                OfflineMediaQueueStore.remove(appContext, messageId)
                repository.updateMessageTransferStatus(chat.id, messageId, "cancelled")
            }
            deliveredCount > 0 -> {
                OfflineMediaQueueStore.remove(appContext, messageId)
                repository.updateMessageTransferStatus(chat.id, messageId, "delivered")
                updateProgress(
                    messageId,
                    P2pTransferProgress(
                        transferId = initialTransferId,
                        messageId = messageId,
                        chatId = chat.id,
                        isOutgoing = true,
                        mediaType = mediaType,
                        fileName = prepared.fileName,
                        bytesTransferred = prepared.sizeBytes,
                        totalBytes = prepared.sizeBytes,
                        percent = 100,
                        phase = P2pTransferPhase.DELIVERED
                    )
                )
            }
            else -> {
                // Persist in durable offline retry queue so it auto-sends once receiver is online
                OfflineMediaQueueStore.enqueue(
                    appContext,
                    PendingOfflineMedia(
                        messageId = messageId,
                        chatId = chat.id,
                        transferId = initialTransferId,
                        localFilePath = prepared.file.absolutePath,
                        relativeStoragePath = prepared.relativeStoragePath,
                        mediaType = mediaType,
                        fileName = prepared.fileName,
                        mimeType = prepared.mimeType,
                        sizeBytes = prepared.sizeBytes,
                        sha256Hex = prepared.sha256Hex,
                        durationSec = prepared.durationSec,
                        recipientUids = peerUids
                    )
                )
                repository.updateMessageTransferStatus(chat.id, messageId, "failed_offline")
                val errMsg = lastError ?: "Queued — will auto-send when recipient is online."
                updateProgress(
                    messageId,
                    P2pTransferProgress(
                        transferId = initialTransferId,
                        messageId = messageId,
                        chatId = chat.id,
                        isOutgoing = true,
                        mediaType = mediaType,
                        fileName = prepared.fileName,
                        bytesTransferred = 0L,
                        totalBytes = prepared.sizeBytes,
                        percent = 0,
                        phase = P2pTransferPhase.FAILED_OFFLINE,
                        errorMessage = errMsg
                    )
                )
                _events.tryEmit(errMsg)
            }
        }
    }

    /**
     * Automatically retries queued outgoing media messages whenever a recipient comes online
     * or network connectivity returns. Deduplicated by [activeJobsByMessageId] so no message
     * is ever transmitted twice concurrently.
     */
    fun syncPendingOutgoingMedia(onlineUserIds: Set<String>, allChats: List<Chat>) {
        if (disposed || onlineUserIds.isEmpty()) return
        val now = System.currentTimeMillis()
        val queued = OfflineMediaQueueStore.getAll(appContext)
        if (queued.isEmpty()) return

        queued.forEach { item ->
            if (activeJobsByMessageId.containsKey(item.messageId)) return@forEach
            val file = File(item.localFilePath)
            if (!file.exists() || file.length() <= 0L) {
                OfflineMediaQueueStore.remove(appContext, item.messageId)
                return@forEach
            }
            if (!OfflineMediaQueueStore.isEligibleForAutoRetry(item, onlineUserIds, now)) return@forEach
            val targetChat = allChats.firstOrNull { it.id == item.chatId } ?: return@forEach
            val onlineRecipients = item.recipientUids.filter { it in onlineUserIds }
            if (onlineRecipients.isEmpty()) return@forEach

            OfflineMediaQueueStore.markAttempt(appContext, item.messageId, now)
            val job = scope.launch {
                val prepared = PreparedLocalMedia(
                    file = file,
                    relativeStoragePath = item.relativeStoragePath,
                    fileName = item.fileName,
                    mimeType = item.mimeType,
                    sizeBytes = file.length(),
                    sha256Hex = item.sha256Hex,
                    durationSec = item.durationSec
                )
                repository.updateMessageTransferStatus(targetChat.id, item.messageId, "offering")
                runOutgoingTransfersToPeers(
                    chat = targetChat,
                    messageId = item.messageId,
                    initialTransferId = repository.newTransferId(),
                    mediaType = item.mediaType,
                    prepared = prepared,
                    peerUids = onlineRecipients
                )
            }
            activeJobsByMessageId[item.messageId] = job
            job.invokeOnCompletion { activeJobsByMessageId.remove(item.messageId, job) }
        }
    }

    private enum class SinglePeerResult { SUCCESS, OFFLINE, FAILED, CANCELLED }

    private suspend fun transferToSinglePeer(
        chat: Chat,
        messageId: String,
        transferId: String,
        receiverUid: String,
        mediaType: String,
        prepared: PreparedLocalMedia
    ): SinglePeerResult {
        val participants = listOf(currentUserId, receiverUid).distinct()
        var pc: PeerConnection? = null
        var dc: DataChannel? = null
        var transferObserverJob: Job? = null
        var candidateObserverJob: Job? = null

        val dataChannelOpen = CompletableDeferred<Boolean>()
        val receiverReady = CompletableDeferred<Boolean>()
        val verifiedAck = CompletableDeferred<Boolean>()
        val remoteFailure = CompletableDeferred<String>()
        val bufferedChanged = CompletableDeferred<Unit>()
        val currentBufferedWaiter = AtomicReference<CompletableDeferred<Unit>?>(null)

        val totalChunks = P2pChunkProtocol.totalChunksForSize(prepared.sizeBytes)

        try {
            updateProgress(
                messageId,
                P2pTransferProgress(
                    transferId = transferId,
                    messageId = messageId,
                    chatId = chat.id,
                    isOutgoing = true,
                    mediaType = mediaType,
                    fileName = prepared.fileName,
                    bytesTransferred = 0L,
                    totalBytes = prepared.sizeBytes,
                    percent = 0,
                    phase = P2pTransferPhase.OFFERING
                )
            )

            val rtcConfig = PeerConnection.RTCConfiguration(WebRtcCallController.FREE_STUN_SERVERS).apply {
                sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
                continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
                iceTransportsType = PeerConnection.IceTransportsType.ALL
            }

            val peerFactory = ensureFactory()
            val pendingLocalIce = mutableListOf<IceCandidate>()
            var transferDocCreated = false

            val createdPc = peerFactory.createPeerConnection(rtcConfig, object : PeerConnection.Observer {
                override fun onIceCandidate(candidate: IceCandidate) {
                    scope.launch {
                        if (transferDocCreated) {
                            repository.addTransferIceCandidate(
                                transferId = transferId,
                                isSender = true,
                                participantUids = participants,
                                sdpMid = candidate.sdpMid ?: "0",
                                sdpMLineIndex = candidate.sdpMLineIndex,
                                candidate = candidate.sdp
                            )
                        } else {
                            synchronized(pendingLocalIce) { pendingLocalIce.add(candidate) }
                        }
                    }
                }

                override fun onIceConnectionChange(newState: PeerConnection.IceConnectionState) {
                    if (newState == PeerConnection.IceConnectionState.FAILED) {
                        remoteFailure.complete("Connection failed.")
                        dataChannelOpen.complete(false)
                    }
                }

                override fun onConnectionChange(newState: PeerConnection.PeerConnectionState) {
                    if (newState == PeerConnection.PeerConnectionState.FAILED) {
                        remoteFailure.complete("Connection failed.")
                        dataChannelOpen.complete(false)
                    }
                }

                override fun onSignalingChange(p0: PeerConnection.SignalingState?) {}
                override fun onIceConnectionReceivingChange(p0: Boolean) {}
                override fun onIceGatheringChange(p0: PeerConnection.IceGatheringState?) {}
                override fun onIceCandidatesRemoved(p0: Array<out IceCandidate>?) {}
                override fun onAddStream(p0: MediaStream?) {}
                override fun onRemoveStream(p0: MediaStream?) {}
                override fun onDataChannel(p0: DataChannel?) {}
                override fun onRenegotiationNeeded() {}
                override fun onAddTrack(p0: RtpReceiver?, p1: Array<out MediaStream>?) {}
                override fun onTrack(p0: RtpTransceiver?) {}
            }) ?: return SinglePeerResult.FAILED
            pc = createdPc

            val init = DataChannel.Init().apply {
                ordered = true
            }
            val channel = createdPc.createDataChannel(P2pChunkProtocol.CHANNEL_LABEL, init)
                ?: return SinglePeerResult.FAILED
            dc = channel

            channel.registerObserver(object : DataChannel.Observer {
                override fun onBufferedAmountChange(previousAmount: Long) {
                    currentBufferedWaiter.get()?.complete(Unit)
                    bufferedChanged.complete(Unit)
                }

                override fun onStateChange() {
                    when (channel.state()) {
                        DataChannel.State.OPEN -> dataChannelOpen.complete(true)
                        DataChannel.State.CLOSED -> {
                            dataChannelOpen.complete(false)
                            if (!verifiedAck.isCompleted) {
                                remoteFailure.complete("Connection closed before transfer completed.")
                            }
                        }
                        else -> Unit
                    }
                }

                override fun onMessage(buffer: DataChannel.Buffer) {
                    if (buffer.binary) return
                    val bytes = ByteArray(buffer.data.remaining())
                    buffer.data.get(bytes)
                    val text = String(bytes, StandardCharsets.UTF_8)
                    when (val ctrl = P2pChunkProtocol.decodeControl(text)) {
                        is P2pChunkProtocol.ControlMessage.Ready -> receiverReady.complete(true)
                        is P2pChunkProtocol.ControlMessage.VerifiedOk -> verifiedAck.complete(ctrl.bytesReceived == prepared.sizeBytes)
                        is P2pChunkProtocol.ControlMessage.Cancel -> {
                            remoteFailure.complete("Cancelled")
                            verifiedAck.complete(false)
                        }
                        is P2pChunkProtocol.ControlMessage.Error -> {
                            remoteFailure.complete(ctrl.reason)
                            verifiedAck.complete(false)
                        }
                        else -> Unit
                    }
                }
            })

            // Create and apply local offer SDP
            val offerSdp = createOfferSuspend(createdPc) ?: return SinglePeerResult.FAILED
            if (!setLocalDescriptionSuspend(createdPc, offerSdp)) return SinglePeerResult.FAILED

            val createRes = repository.createMediaTransfer(
                transferId = transferId,
                chatId = chat.id,
                messageId = messageId,
                receiverId = receiverUid,
                memberUids = participants,
                mediaType = mediaType,
                fileName = prepared.fileName,
                mediaMime = prepared.mimeType,
                mediaSizeBytes = prepared.sizeBytes,
                mediaSha256 = prepared.sha256Hex,
                offerSdp = offerSdp.description
            )
            if (createRes.isFailure) return SinglePeerResult.FAILED

            transferDocCreated = true
            val bufferedCandidates = synchronized(pendingLocalIce) {
                pendingLocalIce.toList().also { pendingLocalIce.clear() }
            }
            bufferedCandidates.forEach { cand ->
                repository.addTransferIceCandidate(
                    transferId = transferId,
                    isSender = true,
                    participantUids = participants,
                    sdpMid = cand.sdpMid ?: "0",
                    sdpMLineIndex = cand.sdpMLineIndex,
                    candidate = cand.sdp
                )
            }

            // Observe SDP answer and remote ICE candidates
            var remoteDescSet = false
            var answerApplied = false
            val seenCalleeCandIds = Collections.synchronizedSet(mutableSetOf<String>())
            val pendingCalleeIce = Collections.synchronizedList(mutableListOf<IceCandidate>())

            transferObserverJob = scope.launch {
                repository.observeMediaTransfer(transferId)
                    .catch { e -> if (e is CancellationException) throw e }
                    .collect { tr ->
                        if (tr == null) return@collect
                        if (tr.status == "cancelled") {
                            remoteFailure.complete("Cancelled")
                            dataChannelOpen.complete(false)
                            return@collect
                        }
                        if (!answerApplied && tr.answerSdp.isNotBlank()) {
                            answerApplied = true
                            updateProgress(
                                messageId,
                                P2pTransferProgress(
                                    transferId = transferId,
                                    messageId = messageId,
                                    chatId = chat.id,
                                    isOutgoing = true,
                                    mediaType = mediaType,
                                    fileName = prepared.fileName,
                                    bytesTransferred = 0L,
                                    totalBytes = prepared.sizeBytes,
                                    percent = 0,
                                    phase = P2pTransferPhase.CONNECTING
                                )
                            )
                            val ans = SessionDescription(SessionDescription.Type.ANSWER, tr.answerSdp)
                            if (setRemoteDescriptionSuspend(createdPc, ans)) {
                                remoteDescSet = true
                                val toFlush = synchronized(pendingCalleeIce) {
                                    pendingCalleeIce.toList().also { pendingCalleeIce.clear() }
                                }
                                toFlush.forEach { try { createdPc.addIceCandidate(it) } catch (_: Exception) {} }
                            }
                        }
                    }
            }

            candidateObserverJob = scope.launch {
                repository.observeTransferIceCandidates(transferId, fromSender = false, uid = currentUserId)
                    .catch { e -> if (e is CancellationException) throw e }
                    .collect { cands ->
                        cands.forEach { rec ->
                            if (rec.candidate.isBlank()) return@forEach
                            if (rec.id.isNotBlank() && !seenCalleeCandIds.add(rec.id)) return@forEach
                            val ice = IceCandidate(rec.sdpMid, rec.sdpMLineIndex, rec.candidate)
                            if (remoteDescSet) {
                                try { createdPc.addIceCandidate(ice) } catch (_: Exception) {}
                            } else {
                                pendingCalleeIce.add(ice)
                            }
                        }
                    }
            }

            val opened = withTimeoutOrNull(ANSWER_TIMEOUT_MS) { dataChannelOpen.await() } ?: false
            if (!opened) {
                repository.updateMediaTransferStatus(transferId, "failed_offline")
                return SinglePeerResult.OFFLINE
            }

            // Send Meta control frame
            repository.updateMessageTransferStatus(chat.id, messageId, "transferring")
            repository.updateMediaTransferStatus(transferId, "transferring")
            updateProgress(
                messageId,
                P2pTransferProgress(
                    transferId = transferId,
                    messageId = messageId,
                    chatId = chat.id,
                    isOutgoing = true,
                    mediaType = mediaType,
                    fileName = prepared.fileName,
                    bytesTransferred = 0L,
                    totalBytes = prepared.sizeBytes,
                    percent = 1,
                    phase = P2pTransferPhase.TRANSFERRING
                )
            )

            val metaJson = P2pChunkProtocol.encodeControl(
                P2pChunkProtocol.ControlMessage.Meta(
                    transferId = transferId,
                    messageId = messageId,
                    chatId = chat.id,
                    mediaType = mediaType,
                    fileName = prepared.fileName,
                    mimeType = prepared.mimeType,
                    sizeBytes = prepared.sizeBytes,
                    sha256 = prepared.sha256Hex,
                    totalChunks = totalChunks
                )
            )
            if (!sendTextControl(channel, metaJson)) return SinglePeerResult.FAILED

            // Wait briefly for receiver READY (fall back if older client didn't reply)
            val isReady = withTimeoutOrNull(6_000L) { receiverReady.await() } ?: false
            if (!isReady || remoteFailure.isCompleted) {
                return if (remoteFailure.isCompleted) SinglePeerResult.FAILED else SinglePeerResult.OFFLINE
            }

            // Stream file in 16KB chunks with SCTP bufferedAmount backpressure
            FileInputStream(prepared.file).use { input ->
                val buf = ByteArray(P2pChunkProtocol.CHUNK_SIZE_BYTES)
                var chunkIndex = 0
                var sentBytes = 0L
                var lastUiBytes = 0L

                while (true) {
                    if (remoteFailure.isCompleted || channel.state() != DataChannel.State.OPEN) {
                        return SinglePeerResult.FAILED
                    }
                    val read = input.read(buf)
                    if (read <= 0) break

                    // Backpressure wait loop if buffer > 1 MB
                    while (channel.bufferedAmount() > P2pChunkProtocol.HIGH_WATERMARK_BYTES) {
                        if (channel.state() != DataChannel.State.OPEN || remoteFailure.isCompleted) {
                            return SinglePeerResult.FAILED
                        }
                        val waiter = CompletableDeferred<Unit>()
                        currentBufferedWaiter.set(waiter)
                        withTimeoutOrNull(40L) { waiter.await() }
                        currentBufferedWaiter.set(null)
                        if (channel.bufferedAmount() <= P2pChunkProtocol.LOW_WATERMARK_BYTES) break
                    }

                    val frame = P2pChunkProtocol.encodeChunkFrame(chunkIndex, buf, read)
                    val ok = channel.send(DataChannel.Buffer(frame, true))
                    if (!ok) {
                        return SinglePeerResult.FAILED
                    }
                    chunkIndex++
                    sentBytes += read

                    if (sentBytes - lastUiBytes >= 64 * 1024 || sentBytes == prepared.sizeBytes) {
                        lastUiBytes = sentBytes
                        val pct = ((sentBytes * 99L) / prepared.sizeBytes).toInt().coerceIn(1, 99)
                        updateProgress(
                            messageId,
                            P2pTransferProgress(
                                transferId = transferId,
                                messageId = messageId,
                                chatId = chat.id,
                                isOutgoing = true,
                                mediaType = mediaType,
                                fileName = prepared.fileName,
                                bytesTransferred = sentBytes,
                                totalBytes = prepared.sizeBytes,
                                percent = pct,
                                phase = P2pTransferPhase.TRANSFERRING
                            )
                        )
                    }
                }
            }

            updateProgress(
                messageId,
                P2pTransferProgress(
                    transferId = transferId,
                    messageId = messageId,
                    chatId = chat.id,
                    isOutgoing = true,
                    mediaType = mediaType,
                    fileName = prepared.fileName,
                    bytesTransferred = prepared.sizeBytes,
                    totalBytes = prepared.sizeBytes,
                    percent = 99,
                    phase = P2pTransferPhase.VERIFYING
                )
            )

            val doneJson = P2pChunkProtocol.encodeControl(P2pChunkProtocol.ControlMessage.Done(transferId))
            if (!sendTextControl(channel, doneJson)) return SinglePeerResult.FAILED

            val verified = withTimeoutOrNull(CONTROL_TIMEOUT_MS) { verifiedAck.await() } ?: false
            return if (verified) {
                repository.updateMediaTransferStatus(transferId, "completed")
                repository.cleanupMediaTransfer(transferId)
                SinglePeerResult.SUCCESS
            } else {
                repository.updateMediaTransferStatus(transferId, "failed")
                SinglePeerResult.FAILED
            }
        } catch (e: CancellationException) {
            withContext(NonCancellable) {
                try {
                    dc?.takeIf { it.state() == DataChannel.State.OPEN }?.let {
                        sendTextControl(it, P2pChunkProtocol.encodeControl(P2pChunkProtocol.ControlMessage.Cancel(transferId, "Cancelled")))
                    }
                } catch (_: Exception) {}
                repository.updateMediaTransferStatus(transferId, "cancelled")
            }
            return SinglePeerResult.CANCELLED
        } catch (e: Exception) {
            Log.w(TAG, "Outgoing transfer error: ${e.message}")
            return SinglePeerResult.FAILED
        } finally {
            withContext(NonCancellable) {
                transferObserverJob?.cancel()
                candidateObserverJob?.cancel()
                try { dc?.unregisterObserver() } catch (_: Exception) {}
                try { dc?.close() } catch (_: Exception) {}
                try { dc?.dispose() } catch (_: Exception) {}
                try { pc?.close() } catch (_: Exception) {}
                try { pc?.dispose() } catch (_: Exception) {}
            }
        }
    }

    private suspend fun handleIncomingTransfer(transfer: MediaTransfer) {
        if (!LocalMediaStore.isAllowedP2pMime(transfer.mediaMime, transfer.mediaType) ||
            !LocalMediaStore.isValidP2pSize(transfer.mediaSizeBytes, transfer.mediaType) ||
            transfer.mediaSha256.length != 64
        ) {
            repository.updateMediaTransferStatus(transfer.id, "failed")
            return
        }

        val participants = listOf(transfer.senderId, transfer.receiverId).distinct()
        var pc: PeerConnection? = null
        var dc: DataChannel? = null
        var candidateObserverJob: Job? = null
        var statusObserverJob: Job? = null

        val stagedFile = LocalMediaStore.stagingFileFor(appContext, transfer.id)
        var outStream: FileOutputStream? = null
        val digest = MessageDigest.getInstance("SHA-256")
        var bytesReceived = 0L
        var expectedChunkIndex = 0
        var lastUiBytes = 0L

        val completedSignal = CompletableDeferred<Boolean>()
        val cancelSignal = CompletableDeferred<String>()

        try {
            updateProgress(
                transfer.messageId,
                P2pTransferProgress(
                    transferId = transfer.id,
                    messageId = transfer.messageId,
                    chatId = transfer.chatId,
                    isOutgoing = false,
                    mediaType = transfer.mediaType,
                    fileName = transfer.fileName,
                    bytesTransferred = 0L,
                    totalBytes = transfer.mediaSizeBytes,
                    percent = 0,
                    phase = P2pTransferPhase.CONNECTING
                )
            )

            val rtcConfig = PeerConnection.RTCConfiguration(WebRtcCallController.FREE_STUN_SERVERS).apply {
                sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
                continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
                iceTransportsType = PeerConnection.IceTransportsType.ALL
            }

            val peerFactory = ensureFactory()
            var remoteDescSet = false

            val createdPc = peerFactory.createPeerConnection(rtcConfig, object : PeerConnection.Observer {
                override fun onIceCandidate(candidate: IceCandidate) {
                    scope.launch {
                        repository.addTransferIceCandidate(
                            transferId = transfer.id,
                            isSender = false,
                            participantUids = participants,
                            sdpMid = candidate.sdpMid ?: "0",
                            sdpMLineIndex = candidate.sdpMLineIndex,
                            candidate = candidate.sdp
                        )
                    }
                }

                override fun onDataChannel(incomingChannel: DataChannel) {
                    dc = incomingChannel
                    incomingChannel.registerObserver(object : DataChannel.Observer {
                        override fun onBufferedAmountChange(previousAmount: Long) {}

                        override fun onStateChange() {
                            if (incomingChannel.state() == DataChannel.State.CLOSED && !completedSignal.isCompleted) {
                                completedSignal.complete(false)
                            }
                        }

                        override fun onMessage(buffer: DataChannel.Buffer) {
                            if (!buffer.binary) {
                                val raw = ByteArray(buffer.data.remaining())
                                buffer.data.get(raw)
                                val text = String(raw, StandardCharsets.UTF_8)
                                when (val ctrl = P2pChunkProtocol.decodeControl(text)) {
                                    is P2pChunkProtocol.ControlMessage.Meta -> {
                                        if (ctrl.sizeBytes != transfer.mediaSizeBytes || !ctrl.sha256.equals(transfer.mediaSha256, ignoreCase = true)) {
                                            sendTextControl(incomingChannel, P2pChunkProtocol.encodeControl(P2pChunkProtocol.ControlMessage.Error(transfer.id, "Metadata mismatch")))
                                            completedSignal.complete(false)
                                            return
                                        }
                                        try {
                                            stagedFile.parentFile?.mkdirs()
                                            if (stagedFile.exists()) stagedFile.delete()
                                            outStream = FileOutputStream(stagedFile)
                                            sendTextControl(incomingChannel, P2pChunkProtocol.encodeControl(P2pChunkProtocol.ControlMessage.Ready(transfer.id)))
                                            updateProgress(
                                                transfer.messageId,
                                                P2pTransferProgress(
                                                    transferId = transfer.id,
                                                    messageId = transfer.messageId,
                                                    chatId = transfer.chatId,
                                                    isOutgoing = false,
                                                    mediaType = transfer.mediaType,
                                                    fileName = transfer.fileName,
                                                    bytesTransferred = 0L,
                                                    totalBytes = transfer.mediaSizeBytes,
                                                    percent = 1,
                                                    phase = P2pTransferPhase.TRANSFERRING
                                                )
                                            )
                                        } catch (e: Exception) {
                                            sendTextControl(incomingChannel, P2pChunkProtocol.encodeControl(P2pChunkProtocol.ControlMessage.Error(transfer.id, e.message ?: "Storage write error")))
                                            completedSignal.complete(false)
                                        }
                                    }
                                    is P2pChunkProtocol.ControlMessage.Done -> {
                                        updateProgress(
                                            transfer.messageId,
                                            P2pTransferProgress(
                                                transferId = transfer.id,
                                                messageId = transfer.messageId,
                                                chatId = transfer.chatId,
                                                isOutgoing = false,
                                                mediaType = transfer.mediaType,
                                                fileName = transfer.fileName,
                                                bytesTransferred = bytesReceived,
                                                totalBytes = transfer.mediaSizeBytes,
                                                percent = 99,
                                                phase = P2pTransferPhase.VERIFYING
                                            )
                                        )
                                        try {
                                            outStream?.flush()
                                            outStream?.close()
                                            outStream = null
                                            val actualSha = digest.digest().joinToString("") { "%02x".format(it) }
                                            if (bytesReceived == transfer.mediaSizeBytes && actualSha.equals(transfer.mediaSha256, ignoreCase = true)) {
                                                LocalMediaStore.promoteStagedFile(
                                                    context = appContext,
                                                    stagedFile = stagedFile,
                                                    chatId = transfer.chatId,
                                                    messageId = transfer.messageId,
                                                    fileName = transfer.fileName
                                                )
                                                sendTextControl(
                                                    incomingChannel,
                                                    P2pChunkProtocol.encodeControl(
                                                        P2pChunkProtocol.ControlMessage.VerifiedOk(transfer.id, bytesReceived)
                                                    )
                                                )
                                                completedSignal.complete(true)
                                            } else {
                                                stagedFile.delete()
                                                sendTextControl(
                                                    incomingChannel,
                                                    P2pChunkProtocol.encodeControl(
                                                        P2pChunkProtocol.ControlMessage.Error(transfer.id, "Integrity verification failed")
                                                    )
                                                )
                                                completedSignal.complete(false)
                                            }
                                        } catch (e: Exception) {
                                            stagedFile.delete()
                                            sendTextControl(incomingChannel, P2pChunkProtocol.encodeControl(P2pChunkProtocol.ControlMessage.Error(transfer.id, e.message ?: "Finalize error")))
                                            completedSignal.complete(false)
                                        }
                                    }
                                    is P2pChunkProtocol.ControlMessage.Cancel -> {
                                        cancelSignal.complete(ctrl.reason.ifBlank { "Sender cancelled transfer" })
                                        completedSignal.complete(false)
                                    }
                                    else -> Unit
                                }
                            } else {
                                val decoded = P2pChunkProtocol.decodeChunkFrame(buffer.data)
                                if (decoded == null || decoded.chunkIndex != expectedChunkIndex) {
                                    sendTextControl(incomingChannel, P2pChunkProtocol.encodeControl(P2pChunkProtocol.ControlMessage.Error(transfer.id, "Out-of-order chunk")))
                                    completedSignal.complete(false)
                                    return
                                }
                                if (bytesReceived + decoded.payload.size > transfer.mediaSizeBytes) {
                                    sendTextControl(incomingChannel, P2pChunkProtocol.encodeControl(P2pChunkProtocol.ControlMessage.Error(transfer.id, "Exceeded declared file size")))
                                    completedSignal.complete(false)
                                    return
                                }
                                try {
                                    outStream?.write(decoded.payload)
                                    digest.update(decoded.payload)
                                    bytesReceived += decoded.payload.size
                                    expectedChunkIndex++
                                    if (bytesReceived - lastUiBytes >= 64 * 1024 || bytesReceived == transfer.mediaSizeBytes) {
                                        lastUiBytes = bytesReceived
                                        val pct = ((bytesReceived * 99L) / transfer.mediaSizeBytes).toInt().coerceIn(1, 99)
                                        updateProgress(
                                            transfer.messageId,
                                            P2pTransferProgress(
                                                transferId = transfer.id,
                                                messageId = transfer.messageId,
                                                chatId = transfer.chatId,
                                                isOutgoing = false,
                                                mediaType = transfer.mediaType,
                                                fileName = transfer.fileName,
                                                bytesTransferred = bytesReceived,
                                                totalBytes = transfer.mediaSizeBytes,
                                                percent = pct,
                                                phase = P2pTransferPhase.TRANSFERRING
                                            )
                                        )
                                    }
                                } catch (e: Exception) {
                                    sendTextControl(incomingChannel, P2pChunkProtocol.encodeControl(P2pChunkProtocol.ControlMessage.Error(transfer.id, e.message ?: "Write error")))
                                    completedSignal.complete(false)
                                }
                            }
                        }
                    })
                }

                override fun onIceConnectionChange(newState: PeerConnection.IceConnectionState) {
                    if (newState == PeerConnection.IceConnectionState.FAILED && !completedSignal.isCompleted) {
                        completedSignal.complete(false)
                    }
                }

                override fun onSignalingChange(p0: PeerConnection.SignalingState?) {}
                override fun onIceConnectionReceivingChange(p0: Boolean) {}
                override fun onIceGatheringChange(p0: PeerConnection.IceGatheringState?) {}
                override fun onIceCandidatesRemoved(p0: Array<out IceCandidate>?) {}
                override fun onAddStream(p0: MediaStream?) {}
                override fun onRemoveStream(p0: MediaStream?) {}
                override fun onRenegotiationNeeded() {}
                override fun onAddTrack(p0: RtpReceiver?, p1: Array<out MediaStream>?) {}
                override fun onTrack(p0: RtpTransceiver?) {}
            }) ?: return
            pc = createdPc

            val offer = SessionDescription(SessionDescription.Type.OFFER, transfer.offerSdp)
            if (!setRemoteDescriptionSuspend(createdPc, offer)) {
                repository.updateMediaTransferStatus(transfer.id, "failed")
                return
            }
            remoteDescSet = true

            val seenCallerCandIds = Collections.synchronizedSet(mutableSetOf<String>())
            candidateObserverJob = scope.launch {
                repository.observeTransferIceCandidates(transfer.id, fromSender = true, uid = currentUserId)
                    .catch { e -> if (e is CancellationException) throw e }
                    .collect { cands ->
                        cands.forEach { rec ->
                            if (rec.candidate.isBlank()) return@forEach
                            if (rec.id.isNotBlank() && !seenCallerCandIds.add(rec.id)) return@forEach
                            if (remoteDescSet) {
                                try {
                                    createdPc.addIceCandidate(IceCandidate(rec.sdpMid, rec.sdpMLineIndex, rec.candidate))
                                } catch (_: Exception) {}
                            }
                        }
                    }
            }

            statusObserverJob = scope.launch {
                repository.observeMediaTransfer(transfer.id)
                    .catch { e -> if (e is CancellationException) throw e }
                    .collect { live ->
                        if (live != null && live.status == "cancelled" && !completedSignal.isCompleted) {
                            cancelSignal.complete("Sender cancelled")
                            completedSignal.complete(false)
                        }
                    }
            }

            val answer = createAnswerSuspend(createdPc) ?: run {
                repository.updateMediaTransferStatus(transfer.id, "failed")
                return
            }
            if (!setLocalDescriptionSuspend(createdPc, answer)) {
                repository.updateMediaTransferStatus(transfer.id, "failed")
                return
            }
            repository.saveTransferAnswerSdp(transfer.id, answer.description)

            // Wait up to 3 minutes for large videos/media to finish transferring
            val ok = withTimeoutOrNull(180_000L) { completedSignal.await() } ?: false
            if (ok) {
                repository.updateMessageTransferStatus(transfer.chatId, transfer.messageId, "delivered")
                updateProgress(
                    transfer.messageId,
                    P2pTransferProgress(
                        transferId = transfer.id,
                        messageId = transfer.messageId,
                        chatId = transfer.chatId,
                        isOutgoing = false,
                        mediaType = transfer.mediaType,
                        fileName = transfer.fileName,
                        bytesTransferred = transfer.mediaSizeBytes,
                        totalBytes = transfer.mediaSizeBytes,
                        percent = 100,
                        phase = P2pTransferPhase.DELIVERED
                    )
                )
            } else {
                val cancelled = cancelSignal.isCompleted
                updateProgress(
                    transfer.messageId,
                    P2pTransferProgress(
                        transferId = transfer.id,
                        messageId = transfer.messageId,
                        chatId = transfer.chatId,
                        isOutgoing = false,
                        mediaType = transfer.mediaType,
                        fileName = transfer.fileName,
                        bytesTransferred = bytesReceived,
                        totalBytes = transfer.mediaSizeBytes,
                        percent = 0,
                        phase = if (cancelled) P2pTransferPhase.CANCELLED else P2pTransferPhase.FAILED,
                        errorMessage = if (cancelled) "Cancelled" else "Transfer interrupted"
                    )
                )
            }
        } finally {
            withContext(NonCancellable) {
                statusObserverJob?.cancel()
                candidateObserverJob?.cancel()
                try { outStream?.close() } catch (_: Exception) {}
                if (stagedFile.exists()) {
                    try { stagedFile.delete() } catch (_: Exception) {}
                }
                try { dc?.unregisterObserver() } catch (_: Exception) {}
                try { dc?.close() } catch (_: Exception) {}
                try { dc?.dispose() } catch (_: Exception) {}
                try { pc?.close() } catch (_: Exception) {}
                try { pc?.dispose() } catch (_: Exception) {}
            }
        }
    }

    private fun sendTextControl(channel: DataChannel, json: String): Boolean {
        if (channel.state() != DataChannel.State.OPEN) return false
        val bytes = json.toByteArray(StandardCharsets.UTF_8)
        return channel.send(DataChannel.Buffer(ByteBuffer.wrap(bytes), false))
    }

    private suspend fun createOfferSuspend(pc: PeerConnection): SessionDescription? {
        val deferred = CompletableDeferred<SessionDescription?>()
        pc.createOffer(object : SimpleSdpObserver() {
            override fun onCreateSuccess(desc: SessionDescription) {
                deferred.complete(desc)
            }

            override fun onCreateFailure(error: String?) {
                deferred.complete(null)
            }
        }, MediaConstraints())
        return deferred.await()
    }

    private suspend fun createAnswerSuspend(pc: PeerConnection): SessionDescription? {
        val deferred = CompletableDeferred<SessionDescription?>()
        pc.createAnswer(object : SimpleSdpObserver() {
            override fun onCreateSuccess(desc: SessionDescription) {
                deferred.complete(desc)
            }

            override fun onCreateFailure(error: String?) {
                deferred.complete(null)
            }
        }, MediaConstraints())
        return deferred.await()
    }

    private suspend fun setLocalDescriptionSuspend(pc: PeerConnection, desc: SessionDescription): Boolean {
        val deferred = CompletableDeferred<Boolean>()
        pc.setLocalDescription(object : SimpleSdpObserver() {
            override fun onSetSuccess() {
                deferred.complete(true)
            }

            override fun onSetFailure(error: String?) {
                deferred.complete(false)
            }
        }, desc)
        return deferred.await()
    }

    private suspend fun setRemoteDescriptionSuspend(pc: PeerConnection, desc: SessionDescription): Boolean {
        val deferred = CompletableDeferred<Boolean>()
        pc.setRemoteDescription(object : SimpleSdpObserver() {
            override fun onSetSuccess() {
                deferred.complete(true)
            }

            override fun onSetFailure(error: String?) {
                deferred.complete(false)
            }
        }, desc)
        return deferred.await()
    }

    fun release() {
        if (disposed) return
        disposed = true
        incomingListenerJob?.cancel()
        activeJobsByMessageId.values.forEach { it.cancel() }
        activeJobsByMessageId.clear()
        handledIncomingTransferIds.clear()
        try { factory?.dispose() } catch (_: Exception) {}
        factory = null
        scope.cancel()
    }

    private open class SimpleSdpObserver : SdpObserver {
        override fun onCreateSuccess(desc: SessionDescription) {}
        override fun onSetSuccess() {}
        override fun onCreateFailure(error: String?) {}
        override fun onSetFailure(error: String?) {}
    }
}
