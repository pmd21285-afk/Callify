package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import java.io.File
import java.io.FileOutputStream
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.Canvas
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Forward
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Poll
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.ripple
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.example.data.DirectoryEntry
import com.example.data.P2pTransferProgress
import com.example.data.WebRtcMediaTransferManager
import com.example.util.CallifyAudioPlayer
import com.example.util.CallifyAudioRecorder
import com.example.util.CallifyCrypto
import com.example.util.LocalMediaStore
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.text.style.TextAlign
import com.example.data.CallifyConstants
import com.example.data.CallifyViewModel
import com.example.data.Chat
import com.example.data.ChatMediaRepository
import com.example.data.Message
import com.example.data.UiState
import com.example.i18n.LocalCallifyStrings
import com.example.ui.components.CallifySprings
import com.example.ui.components.ChatDocumentBubbleContent
import com.example.ui.components.ChatImageBubbleContent
import com.example.ui.components.ChatVideoBubbleContent
import com.example.ui.components.FullScreenImageDialog
import com.example.ui.components.FullScreenVideoDialog
import com.example.ui.components.MediaUploadPreviewDialog
import com.example.ui.components.P2pTransferStatusBanner
import com.example.ui.components.UserAvatar
import com.example.ui.components.formatShortTime
import com.example.ui.components.matchesDirectoryByNumberOrId
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.SentimentSatisfiedAlt
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.example.ui.components.ChatLocationBubbleContent
import com.example.ui.components.ShareLocationDialog
import com.example.ui.components.StickerBubbleContent
import com.example.ui.components.StickerPanel
import com.example.util.AppearanceStore
import com.example.util.LocationAndFileHelper
import com.example.util.LocationPayload
import com.example.ui.components.waterPressScale
import com.example.ui.theme.DarkBubbleIncoming
import com.example.ui.theme.DarkBubbleOutgoing
import com.example.ui.theme.InfoBlue
import com.example.ui.theme.LightBubbleIncoming
import com.example.ui.theme.LightBubbleOutgoing
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatDetailScreen(
    chat: Chat,
    allChats: List<Chat>,
    selfName: String,
    viewModel: CallifyViewModel,
    transferManager: WebRtcMediaTransferManager? = null,
    onOpenProfile: (String) -> Unit = {},
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val strings = LocalCallifyStrings.current
    val uid = viewModel.currentUserId
    val isDark = MaterialTheme.colorScheme.background.red < 0.2f || isSystemInDarkTheme() && MaterialTheme.colorScheme.surface.red < 0.2f

    val messagesState by remember(chat.id) { viewModel.observeMessages(chat.id) }
        .collectAsStateWithLifecycle(initialValue = UiState.Loading)
    val typingList by remember(chat.id) { viewModel.observeTyping(chat.id) }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val directoryState by viewModel.directoryState.collectAsStateWithLifecycle()
    val directory = (directoryState as? UiState.Success)?.data.orEmpty()
    val activeTransfersFlow = remember(transferManager) {
        transferManager?.activeTransfers ?: MutableStateFlow(emptyMap())
    }
    val activeTransfers by activeTransfersFlow.collectAsStateWithLifecycle()
    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val userProfile = (profileState as? UiState.Success)?.data
    val enterToSend = userProfile?.enterToSend ?: false
    val chatTheme = userProfile?.chatTheme ?: "gold"

    var draft by remember { mutableStateOf("") }
    var replyTarget by remember { mutableStateOf<Message?>(null) }
    var editTarget by remember { mutableStateOf<Message?>(null) }
    var selectedMessage by remember { mutableStateOf<Message?>(null) }
    var forwardTarget by remember { mutableStateOf<Message?>(null) }
    var showMenu by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var showAttachSheet by remember { mutableStateOf(false) }
    var showPollDialog by remember { mutableStateOf(false) }
    var showEventDialog by remember { mutableStateOf(false) }
    var showWallpaperDialog by remember { mutableStateOf(false) }
    var showDisappearingDialog by remember { mutableStateOf(false) }
    var showReportDialog by remember { mutableStateOf(false) }
    var showE2eDialog by remember { mutableStateOf(false) }
    var showGroupDialog by remember { mutableStateOf(false) }
    var showAddFriendDialog by remember { mutableStateOf(false) }
    var showContactShareDialog by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }
    var showDeleteChatConfirm by remember { mutableStateOf(false) }
    var pendingMedia by remember { mutableStateOf<Pair<Uri, String>?>(null) }
    var pendingMultiImages by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var showStickerPanel by remember { mutableStateOf(false) }
    var showLocationDialog by remember { mutableStateOf(false) }
    var activeLiveLocationMsgId by remember { mutableStateOf<String?>(null) }
    var pendingLiveDurationMins by remember { mutableLongStateOf(0L) }
    val wallpaperRevision by AppearanceStore.revision.collectAsStateWithLifecycle()
    var fullScreenImage by remember { mutableStateOf<Message?>(null) }
    var fullScreenVideo by remember { mutableStateOf<Message?>(null) }

    // Real voice recording & playback
    val audioRecorder = remember(context) { CallifyAudioRecorder(context) }
    val audioPlayer = remember { CallifyAudioPlayer() }
    var isRecording by remember { mutableStateOf(false) }
    var isRecordingPaused by remember { mutableStateOf(false) }
    var recordingSeconds by remember { mutableLongStateOf(0L) }
    val recordingWaveform = remember { mutableStateListOf<Float>() }
    var playingMsgId by remember { mutableStateOf<String?>(null) }
    var isPausedAudio by remember { mutableStateOf(false) }
    var audioBuffering by remember { mutableStateOf(false) }
    var audioProgress by remember { mutableFloatStateOf(0f) }
    var audioCurrentMs by remember { mutableIntStateOf(0) }
    var audioDurationMs by remember { mutableIntStateOf(0) }

    DisposableEffect(Unit) {
        onDispose {
            audioRecorder.cancelRecording()
            audioPlayer.stop()
        }
    }

    LaunchedEffect(playingMsgId) {
        if (playingMsgId != null) {
            while (playingMsgId != null) {
                audioBuffering = audioPlayer.isBuffering
                isPausedAudio = audioPlayer.isPaused
                val dur = audioPlayer.durationMs
                val pos = audioPlayer.currentPositionMs
                audioDurationMs = dur
                audioCurrentMs = pos
                audioProgress = if (dur > 0) (pos.toFloat() / dur.toFloat()).coerceIn(0f, 1f) else 0f
                delay(120L)
            }
        } else {
            audioBuffering = false
            isPausedAudio = false
            audioProgress = 0f
            audioCurrentMs = 0
            audioDurationMs = 0
        }
    }

    LaunchedEffect(isRecording, isRecordingPaused) {
        if (isRecording) {
            if (!isRecordingPaused && recordingSeconds == 0L && recordingWaveform.isEmpty()) {
                recordingWaveform.clear()
            }
            while (isRecording) {
                recordingSeconds = (audioRecorder.elapsedMs() / 1000L).coerceAtLeast(0L)
                if (!isRecordingPaused) {
                    val amp = audioRecorder.amplitudeNormalized()
                    recordingWaveform.add(amp)
                    if (recordingWaveform.size > 34) {
                        recordingWaveform.removeAt(0)
                    }
                }
                delay(120L)
            }
        } else {
            recordingSeconds = 0L
            isRecordingPaused = false
            recordingWaveform.clear()
        }
    }

    val recordAudioPermission = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val started = audioRecorder.startRecording()
            if (started != null) {
                recordingWaveform.clear()
                recordingSeconds = 0L
                isRecordingPaused = false
                isRecording = true
            } else {
                viewModel.notify("Could not start microphone recording")
            }
        } else {
            viewModel.notify("Microphone permission is required for voice messages")
        }
    }

    val listState = rememberLazyListState()
    val peerUids = chat.memberUids.filter { it != uid }
    val activeTypers = typingList.filter { it.uid != uid && it.typingActive }
    val isMuted = uid in chat.mutedBy
    val isArchived = uid in chat.archivedBy
    val isGroupAdmin = uid in chat.adminUids || viewModel.isSuperAdmin
    val isBn = strings.tabCalls == "কল"

    val multiPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(10)
    ) { uris ->
        if (uris.size == 1) {
            pendingMedia = uris.first() to "image"
        } else if (uris.size > 1) {
            pendingMultiImages = uris
        }
    }

    val sendLocationMessage: (Long) -> Unit = { durationMins ->
        scope.launch {
            val loc = LocationAndFileHelper.getCurrentLocation(context)
            if (loc == null) {
                viewModel.notify(if (isBn) "লোকেশন পাওয়া যায়নি। GPS চালু করুন।" else "Could not fetch location. Please enable GPS.")
                return@launch
            }
            val isLive = durationMins > 0L
            val until = if (isLive) System.currentTimeMillis() + durationMins * 60_000L else 0L
            val payload = LocationPayload(
                latitude = loc.latitude,
                longitude = loc.longitude,
                accuracyMeters = loc.accuracy,
                isLive = isLive,
                liveUntilMillis = until
            )
            viewModel.repository.sendMessage(
                chat = chat,
                senderName = selfName,
                text = payload.toJsonString(),
                messageType = "location",
                replyTo = replyTarget
            ).onSuccess {
                replyTarget = null
                viewModel.notify(
                    if (isLive) {
                        if (isBn) "লাইভ লোকেশন শেয়ার হচ্ছে" else "Live location sharing started"
                    } else {
                        if (isBn) "লোকেশন পাঠানো হয়েছে" else "Location sent"
                    }
                )
            }.onFailure {
                viewModel.notify(it.message ?: "Failed to share location")
            }
        }
    }

    val locationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val granted = results[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            results[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            sendLocationMessage(pendingLiveDurationMins)
        } else {
            viewModel.notify(if (isBn) "লোকেশন পারমিশন প্রয়োজন" else "Location permission is required")
        }
    }

    val requestAndShareLocation: (Long) -> Unit = { durationMins ->
        pendingLiveDurationMins = durationMins
        showLocationDialog = false
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (fine || coarse) {
            sendLocationMessage(durationMins)
        } else {
            locationPermLauncher.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            )
        }
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pendingMedia = uri to "image"
        }
    }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pendingMedia = uri to "video"
        }
    }

    val cameraPreviewLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bitmap ->
        if (bitmap != null) {
            runCatching {
                val outFile = File(context.cacheDir, "callify_cam_${System.currentTimeMillis()}.jpg")
                FileOutputStream(outFile).use { fos ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 90, fos)
                }
                pendingMedia = Uri.fromFile(outFile) to "image"
            }.onFailure {
                viewModel.notify("Could not save captured photo")
            }
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            runCatching { cameraPreviewLauncher.launch(null) }
                .onFailure { viewModel.notify("Camera unavailable on this device") }
        } else {
            viewModel.notify("Camera permission is required to capture photos")
        }
    }

    val docPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pendingMedia = uri to "document"
        }
    }

    val audioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pendingMedia = uri to "voice"
        }
    }

    val startVoiceRecording: () -> Unit = {
        showAttachSheet = false
        val granted = ContextCompat.checkSelfPermission(
            context, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            val started = audioRecorder.startRecording()
            if (started != null) {
                recordingWaveform.clear()
                recordingSeconds = 0L
                isRecordingPaused = false
                isRecording = true
            } else {
                viewModel.notify("Microphone unavailable on this device")
            }
        } else {
            recordAudioPermission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val stopAndSendVoiceRecording: () -> Unit = {
        isRecording = false
        isRecordingPaused = false
        val result = audioRecorder.stopRecording()
        if (result != null) {
            val (file, secs) = result
            val replySnap = replyTarget
            replyTarget = null
            val tm = transferManager
            if (tm != null) {
                tm.sendMediaMessage(
                    chat = chat,
                    senderName = selfName,
                    sourceUri = Uri.fromFile(file),
                    mediaType = "voice",
                    originalNameHint = file.name,
                    mimeHint = "audio/mp4",
                    durationSecHint = secs,
                    replyTo = replySnap,
                    onPreparedMessageCreated = { res ->
                        try { file.delete() } catch (_: Exception) {}
                        if (res.isFailure) {
                            viewModel.notify(res.exceptionOrNull()?.message ?: "Could not prepare voice message")
                        }
                    }
                )
            } else {
                try { file.delete() } catch (_: Exception) {}
                viewModel.notify("Could not send voice message right now.")
            }
        } else {
            viewModel.notify("Recording was too short or failed. Speak for at least 1 second.")
        }
    }

    val cancelVoiceRecording: () -> Unit = {
        isRecording = false
        isRecordingPaused = false
        audioRecorder.cancelRecording()
    }

    val openCameraCapture: () -> Unit = {
        showAttachSheet = false
        val granted = ContextCompat.checkSelfPermission(
            context, Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            runCatching { cameraPreviewLauncher.launch(null) }
                .onFailure { viewModel.notify("Camera unavailable on this device") }
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val messages = (messagesState as? UiState.Success)?.data.orEmpty()
    val displayed = if (searchQuery.isBlank()) messages else messages.filter {
        it.text.contains(searchQuery, ignoreCase = true) || it.senderName.contains(searchQuery, ignoreCase = true)
    }
    val pinnedMessage = messages.firstOrNull { it.id == chat.pinnedMessageId }

    val readReceiptsEnabled = userProfile?.readReceiptsEnabled ?: true
    val directoryByUid = remember(directory) { directory.associateBy { it.userId } }
    val primaryPeerEntry = if (chat.chatType == "direct" && peerUids.isNotEmpty()) {
        directoryByUid[peerUids.first()]
    } else null
    val resolvedChatTitle = remember(chat, uid, directoryByUid) {
        com.example.data.CallifyIdentityResolver.resolveChatDisplayName(chat, uid, directoryByUid)
    }
    val resolvedChatAvatar = remember(chat, uid, directoryByUid) {
        com.example.data.CallifyIdentityResolver.resolveChatAvatarUrl(chat, uid, directoryByUid)
    }

    LaunchedEffect(displayed.size) {
        if (displayed.isNotEmpty() && searchQuery.isBlank()) {
            listState.animateScrollToItem(displayed.size - 1)
        }
    }

    // Acknowledge delivered & read receipts accurately when this chat is open
    LaunchedEffect(messages, readReceiptsEnabled, uid) {
        val unseenIds = messages.filter { msg ->
            msg.senderId != uid &&
                !msg.isPendingWrite &&
                (uid !in msg.deliveredBy || (readReceiptsEnabled && uid !in msg.readBy))
        }.map { it.id }
        if (unseenIds.isNotEmpty()) {
            viewModel.repository.markMessagesRead(
                chatId = chat.id,
                messageIds = unseenIds,
                includeReadReceipt = readReceiptsEnabled
            )
        }
    }

    LaunchedEffect(draft) {
        viewModel.repository.setTyping(chat, selfName, draft.isNotBlank())
    }

    val effectiveWallpaperKey = remember(chat.id, chat.wallpaperKey, wallpaperRevision) {
        AppearanceStore.getEffectiveWallpaperKey(context, chat.id, chat.wallpaperKey)
    }
    val customWallpaperPath = remember(chat.id, wallpaperRevision) {
        AppearanceStore.getEffectiveWallpaperPath(context, chat.id)
    }
    val customWallpaperBitmap = remember(customWallpaperPath) {
        customWallpaperPath?.let { path ->
            runCatching { BitmapFactory.decodeFile(path)?.asImageBitmap() }.getOrNull()
        }
    }

    val wallpaperBrush = when (effectiveWallpaperKey) {
        "ocean" -> Brush.verticalGradient(listOf(Color(0xFF0A1F2C), Color(0xFF0D2B38)))
        "warm" -> Brush.verticalGradient(
            if (isDark) listOf(Color(0xFF231D17), Color(0xFF1A1612))
            else listOf(Color(0xFFF3ECE2), Color(0xFFEAE0D2))
        )
        "slate" -> Brush.verticalGradient(
            if (isDark) listOf(Color(0xFF0F172A), Color(0xFF020617))
            else listOf(Color(0xFFE2E8F0), Color(0xFFCBD5E1))
        )
        "obsidian" -> Brush.verticalGradient(listOf(Color(0xFF050809), Color(0xFF0A1012)))
        "violet" -> Brush.verticalGradient(listOf(Color(0xFF1A102B), Color(0xFF0C0A18)))
        else -> Brush.verticalGradient(
            if (isDark) listOf(Color(0xFF0B141A), Color(0xFF0E1B18))
            else listOf(Color(0xFFECE5DD), Color(0xFFE3EBE7))
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("chat_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                if (chat.chatType == "group") {
                                    showGroupDialog = true
                                } else if (peerUids.isNotEmpty()) {
                                    onOpenProfile(peerUids.first())
                                }
                            }
                            .padding(vertical = 4.dp, horizontal = 2.dp)
                            .testTag("chat_header_profile_trigger")
                    ) {
                        UserAvatar(name = resolvedChatTitle, photoUrl = resolvedChatAvatar, size = 38.dp)
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = resolvedChatTitle,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = when {
                                    activeTypers.isNotEmpty() -> "${activeTypers.first().displayName} ${strings.typing}"
                                    chat.chatType == "group" -> "${chat.memberUids.size} members • tap info"
                                    primaryPeerEntry?.presence == "online" -> "online"
                                    primaryPeerEntry?.lastSeenAt != null -> "last seen ${formatShortTime(primaryPeerEntry.lastSeenAt)}"
                                    chat.disappearingHours > 0 -> "Disappearing (${chat.disappearingHours}h)"
                                    else -> "Tap to view profile"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (activeTypers.isNotEmpty() || primaryPeerEntry?.presence == "online") {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1
                            )
                        }
                    }
                },
                actions = {
                    if (chat.chatType == "group" && isGroupAdmin) {
                        IconButton(
                            onClick = { showAddFriendDialog = true },
                            modifier = Modifier.testTag("group_add_friend_button")
                        ) {
                            Icon(
                                Icons.Default.PersonAdd,
                                contentDescription = if (isBn) "বন্ধু যোগ করুন" else "Add friend to group",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    IconButton(
                        onClick = {
                            viewModel.startVoiceOrVideoCall(
                                calleeIds = peerUids,
                                callType = if (chat.chatType == "group") "group_voice" else "voice"
                            )
                        },
                        modifier = Modifier.testTag("chat_voice_call_button")
                    ) {
                        Icon(Icons.Default.Call, contentDescription = "Voice call")
                    }
                    IconButton(
                        onClick = {
                            viewModel.startVoiceOrVideoCall(
                                calleeIds = peerUids,
                                callType = if (chat.chatType == "group") "group_video" else "video"
                            )
                        },
                        modifier = Modifier.testTag("chat_video_call_button")
                    ) {
                        Icon(Icons.Default.Videocam, contentDescription = "Video call")
                    }
                    Box {
                        IconButton(onClick = { showMenu = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = "More options")
                        }
                        DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                            DropdownMenuItem(
                                text = { Text("Search messages") },
                                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                                onClick = { showMenu = false; showSearch = !showSearch }
                            )
                            DropdownMenuItem(
                                text = { Text(if (isMuted) "Unmute chat" else "Mute chat") },
                                onClick = {
                                    showMenu = false
                                    val updated = if (isMuted) chat.mutedBy - uid else (chat.mutedBy + uid).distinct()
                                    viewModel.runAction { viewModel.repository.updateChat(chat.id, mapOf("mutedBy" to updated)) }
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(if (isArchived) "Unarchive chat" else "Archive chat") },
                                onClick = {
                                    showMenu = false
                                    val updated = if (isArchived) chat.archivedBy - uid else (chat.archivedBy + uid).distinct()
                                    viewModel.runAction { viewModel.repository.updateChat(chat.id, mapOf("archivedBy" to updated)) }
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Chat wallpaper") },
                                onClick = { showMenu = false; showWallpaperDialog = true }
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        when (chat.disappearingHours) {
                                            24L -> "Disappearing: 24 hours"
                                            168L -> "Disappearing: 7 days"
                                            2160L -> "Disappearing: 90 days"
                                            0L -> "Disappearing messages"
                                            else -> "Disappearing: ${chat.disappearingHours}h"
                                        }
                                    )
                                },
                                leadingIcon = { Icon(Icons.Default.Timer, contentDescription = null) },
                                onClick = {
                                    showMenu = false
                                    showDisappearingDialog = true
                                }
                            )
                            if (peerUids.isNotEmpty()) {
                                DropdownMenuItem(
                                    text = { Text(strings.block) },
                                    onClick = {
                                        showMenu = false
                                        viewModel.runAction("User blocked") {
                                            viewModel.repository.blockUser(peerUids.first(), resolvedChatTitle)
                                        }
                                    }
                                )
                            }
                            if (chat.chatType == "group") {
                                if (isGroupAdmin) {
                                    DropdownMenuItem(
                                        text = { Text(if (isBn) "নতুন বন্ধু যোগ করুন" else "Add friend to group") },
                                        leadingIcon = { Icon(Icons.Default.PersonAdd, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                                        onClick = { showMenu = false; showAddFriendDialog = true }
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text(if (isBn) "গ্রুপ তথ্য ও সদস্য" else "Group info & members") },
                                    leadingIcon = { Icon(Icons.Default.Group, contentDescription = null) },
                                    onClick = { showMenu = false; showGroupDialog = true }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Verify E2E safety number") },
                                leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                                onClick = { showMenu = false; showE2eDialog = true }
                            )
                            DropdownMenuItem(
                                text = { Text(strings.report) },
                                onClick = { showMenu = false; showReportDialog = true }
                            )
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text("Clear chat") },
                                leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null) },
                                onClick = { showMenu = false; showClearConfirm = true }
                            )
                            DropdownMenuItem(
                                text = { Text("Delete chat", color = MaterialTheme.colorScheme.error) },
                                leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                                onClick = { showMenu = false; showDeleteChatConfirm = true }
                            )
                        }
                    }
                }
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(wallpaperBrush)
        ) {
            if (customWallpaperBitmap != null) {
                Image(
                    bitmap = customWallpaperBitmap,
                    contentDescription = "Chat wallpaper",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(if (isDark) Color.Black.copy(alpha = 0.42f) else Color.White.copy(alpha = 0.25f))
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .imePadding()
                    .navigationBarsPadding()
            ) {
            AnimatedVisibility(
                visible = showSearch,
                enter = expandVertically(tween(200, easing = FastOutSlowInEasing)) + fadeIn(tween(180)),
                exit = shrinkVertically(tween(160)) + fadeOut(tween(140))
            ) {
                Surface(tonalElevation = 3.dp, modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search in conversation…") },
                        singleLine = true,
                        trailingIcon = {
                            IconButton(onClick = { searchQuery = ""; showSearch = false }) {
                                Icon(Icons.Default.Close, contentDescription = "Close search")
                            }
                        },
                        modifier = Modifier.fillMaxWidth().padding(8.dp)
                    )
                }
            }

            if (pinnedMessage != null) {
                Surface(
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                    tonalElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.PushPin, contentDescription = "Pinned", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = pinnedMessage.text,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = {
                            viewModel.runAction { viewModel.repository.updateChat(chat.id, mapOf("pinnedMessageId" to "")) }
                        }) {
                            Icon(Icons.Default.Close, contentDescription = "Unpin", modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            // Messages List
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f).fillMaxWidth()
            ) {
                item(key = "chat_e2e_and_disappearing_banners") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Centered E2E encryption notice (matches WhatsApp design)
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = if (isDark) 0.86f else 0.92f),
                            modifier = Modifier
                                .widthIn(max = 320.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { showE2eDialog = true }
                                .testTag("chat_e2e_banner")
                        ) {
                            Text(
                                text = androidx.compose.ui.text.buildAnnotatedString {
                                    append("🔒 ")
                                    append(
                                        if (isBn) "মেসেজ ও কল এন্ড-টু-এন্ড এনক্রিপ্টেড। শুধুমাত্র এই চ্যাটের সদস্যরা এগুলো পড়তে বা শুনতে পারবেন। "
                                        else "Messages and calls are end-to-end encrypted. Only people in this chat can read, listen to, or share them. "
                                    )
                                    pushStyle(
                                        androidx.compose.ui.text.SpanStyle(
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    )
                                    append(if (isBn) "আরও জানুন" else "Learn more")
                                    pop()
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isDark) Color(0xFFFFD54F) else MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            )
                        }

                        // Centered Disappearing Messages system notice with "Set your default timer"
                        if (chat.disappearingHours > 0L) {
                            val timerLabel = when (chat.disappearingHours) {
                                24L -> if (isBn) "২৪ ঘণ্টা" else "24 hours"
                                168L -> if (isBn) "৭ দিন" else "7 days"
                                2160L -> if (isBn) "৯০ দিন" else "90 days"
                                else -> "${chat.disappearingHours}h"
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = if (isDark) 0.86f else 0.92f),
                                modifier = Modifier
                                    .widthIn(max = 320.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { showDisappearingDialog = true }
                                    .testTag("chat_disappearing_banner")
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                                ) {
                                    Text(
                                        text = if (isBn) {
                                            "⏱ $resolvedChatTitle এই চ্যাটে অদৃশ্য মেসেজের ডিফল্ট টাইমার ব্যবহার করছে। পাঠানোর $timerLabel পর নতুন মেসেজ স্বয়ংক্রিয়ভাবে মুছে যাবে।"
                                        } else {
                                            "⏱ $resolvedChatTitle uses a default timer for disappearing messages in this chat. New messages will disappear from this chat $timerLabel after they're sent, except when kept."
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = if (isBn) "আপনার ডিফল্ট টাইমার সেট করুন" else "Set your default timer",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.testTag("set_default_timer_link")
                                    )
                                }
                            }
                        }
                    }
                }
                items(displayed, key = { it.id }) { msg ->
                    Box(modifier = Modifier.animateItem()) {
                        val msgTransfer = activeTransfers[msg.id]
                        MessageBubble(
                            message = msg,
                            isMine = msg.senderId == uid,
                            isDark = isDark,
                            chatTheme = chatTheme,
                            currentUserId = uid,
                            readReceiptsEnabled = readReceiptsEnabled,
                            transferProgress = msgTransfer,
                            isBn = isBn,
                            onStopLiveLocation = {
                                val parsed = LocationPayload.parse(msg.text)
                                if (parsed != null) {
                                    val ended = parsed.copy(isLive = true, liveUntilMillis = 0L).toJsonString()
                                    viewModel.runAction(if (isBn) "লাইভ লোকেশন বন্ধ হয়েছে" else "Live location stopped") {
                                        viewModel.repository.updateMessage(chat.id, msg.id, mapOf("text" to ended))
                                    }
                                    if (activeLiveLocationMsgId == msg.id) activeLiveLocationMsgId = null
                                }
                            },
                            onQuickForward = { forwardTarget = msg },
                            isPlayingAudio = playingMsgId == msg.id,
                            isPausedAudio = playingMsgId == msg.id && isPausedAudio,
                            isBufferingAudio = playingMsgId == msg.id && audioBuffering,
                            audioProgress = if (playingMsgId == msg.id) audioProgress else 0f,
                            audioCurrentMs = if (playingMsgId == msg.id) audioCurrentMs else 0,
                            audioDurationMs = if (playingMsgId == msg.id) audioDurationMs else 0,
                            onTogglePlayAudio = {
                                if (playingMsgId == msg.id) {
                                    if (audioPlayer.isPlaying) {
                                        audioPlayer.pause()
                                        isPausedAudio = true
                                    } else if (audioPlayer.isPaused) {
                                        audioPlayer.resume()
                                        isPausedAudio = false
                                    } else {
                                        audioPlayer.stop()
                                        playingMsgId = null
                                        isPausedAudio = false
                                    }
                                } else {
                                    val localAudio = LocalMediaStore.resolveLocalFile(context, msg)
                                    when {
                                        localAudio != null -> {
                                            playingMsgId = msg.id
                                            audioBuffering = false
                                            isPausedAudio = false
                                            audioPlayer.playFile(
                                                path = localAudio.absolutePath,
                                                onError = { errMsg -> viewModel.notify(errMsg) },
                                                onComplete = {
                                                    playingMsgId = null
                                                    isPausedAudio = false
                                                }
                                            )
                                        }
                                        msg.mediaUrl.startsWith("https://") -> {
                                            playingMsgId = msg.id
                                            audioBuffering = true
                                            isPausedAudio = false
                                            audioPlayer.playUrl(
                                                url = msg.mediaUrl,
                                                onError = { errMsg -> viewModel.notify(errMsg) },
                                                onComplete = {
                                                    playingMsgId = null
                                                    isPausedAudio = false
                                                }
                                            )
                                        }
                                        msg.mediaLabel.startsWith("/") -> {
                                            playingMsgId = msg.id
                                            audioBuffering = false
                                            isPausedAudio = false
                                            audioPlayer.playFile(
                                                path = msg.mediaLabel,
                                                onError = { errMsg -> viewModel.notify(errMsg) },
                                                onComplete = {
                                                    playingMsgId = null
                                                    isPausedAudio = false
                                                }
                                            )
                                        }
                                        else -> {
                                            viewModel.notify("Voice message is still loading...")
                                        }
                                    }
                                }
                            },
                            onStopAudio = {
                                audioPlayer.stop()
                                playingMsgId = null
                                isPausedAudio = false
                            },
                            onSeekAudio = { targetMs ->
                                if (playingMsgId == msg.id) {
                                    audioPlayer.seekTo(targetMs)
                                }
                            },
                            onOpenImage = {
                                val localFile = LocalMediaStore.resolveLocalFile(context, msg)
                                if (localFile != null || msg.mediaUrl.startsWith("https://")) {
                                    fullScreenImage = msg
                                } else {
                                    viewModel.notify("Photo is still loading...")
                                }
                            },
                            onPlayVideo = {
                                val localFile = LocalMediaStore.resolveLocalFile(context, msg)
                                if (localFile != null || msg.mediaUrl.startsWith("https://")) {
                                    fullScreenVideo = msg
                                } else {
                                    viewModel.notify("Video is still loading...")
                                }
                            },
                            onDownloadMedia = {
                                ChatMediaRepository.saveMediaToDevice(context, msg)
                                    .onSuccess { viewModel.notify(it) }
                                    .onFailure { viewModel.notify(it.message ?: "Save failed") }
                            },
                            onCancelTransfer = {
                                transferManager?.cancelTransfer(
                                    chatId = chat.id,
                                    messageId = msg.id,
                                    transferId = msgTransfer?.transferId ?: msg.transferId
                                )
                            },
                            onRetryTransfer = {
                                if (transferManager != null) {
                                    transferManager.retryOutgoingTransfer(chat, msg)
                                } else {
                                    viewModel.notify("Unable to retry right now.")
                                }
                            },
                            onLongOrTap = { selectedMessage = msg },
                            onOpenSenderProfile = { senderUid ->
                                if (senderUid.isNotBlank() && senderUid != uid) {
                                    onOpenProfile(senderUid)
                                }
                            },
                            onVotePoll = { optionIndex ->
                                val voteKey = "$uid:$optionIndex"
                                val withoutPrev = msg.pollVotes.filterNot { it.startsWith("$uid:") }
                                val updated = (withoutPrev + voteKey).take(200)
                                viewModel.runAction {
                                    viewModel.repository.updateMessage(chat.id, msg.id, mapOf("pollVotes" to updated))
                                }
                            }
                        )
                    }
                }
            }

            // Reply / Edit Preview
            AnimatedVisibility(
                visible = replyTarget != null || editTarget != null,
                enter = expandVertically(tween(200, easing = FastOutSlowInEasing)) + fadeIn(tween(180)),
                exit = shrinkVertically(tween(160)) + fadeOut(tween(140))
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 3.dp,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (editTarget != null) "Editing message" else "Replying to ${replyTarget?.senderName ?: ""}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = (editTarget ?: replyTarget)?.text ?: "",
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = { replyTarget = null; editTarget = null; draft = "" }) {
                            Icon(Icons.Default.Close, contentDescription = "Cancel")
                        }
                    }
                }
            }

            // WhatsApp-style 3x3 Attachment Grid Sheet with fluid spring animation
            AnimatedVisibility(
                visible = showAttachSheet && !isRecording,
                enter = expandVertically(
                    animationSpec = CallifySprings.waterSize,
                    expandFrom = Alignment.Bottom
                ) + fadeIn(tween(180)),
                exit = shrinkVertically(
                    animationSpec = CallifySprings.waterSize,
                    shrinkTowards = Alignment.Bottom
                ) + fadeOut(tween(140))
            ) {
                Surface(
                    color = if (isDark) Color(0xFF141C21) else MaterialTheme.colorScheme.surface,
                    tonalElevation = 6.dp,
                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp)
                        .testTag("chat_attach_grid_sheet")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .width(38.dp)
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f))
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            AttachOption(
                                icon = Icons.Default.PhotoLibrary,
                                label = if (isBn) "গ্যালারি" else "Gallery",
                                accentColor = Color(0xFF2563EB),
                                isDark = isDark
                            ) {
                                showAttachSheet = false
                                multiPhotoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            }
                            AttachOption(
                                icon = Icons.Default.CameraAlt,
                                label = if (isBn) "ক্যামেরা" else "Camera",
                                accentColor = Color(0xFFEC4899),
                                isDark = isDark,
                                onClick = openCameraCapture
                            )
                            AttachOption(
                                icon = Icons.Default.Videocam,
                                label = if (isBn) "ভিডিও" else "Video",
                                accentColor = Color(0xFFC026D3),
                                isDark = isDark
                            ) {
                                showAttachSheet = false
                                videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            AttachOption(
                                icon = Icons.Default.Person,
                                label = if (isBn) "কনট্যাক্ট" else "Contact",
                                accentColor = Color(0xFF06B6D4),
                                isDark = isDark
                            ) {
                                showAttachSheet = false
                                showContactShareDialog = true
                            }
                            AttachOption(
                                icon = Icons.Default.Description,
                                label = if (isBn) "ডকুমেন্ট" else "Document",
                                accentColor = Color(0xFF6366F1),
                                isDark = isDark
                            ) {
                                showAttachSheet = false
                                docPicker.launch(arrayOf("application/pdf", "application/*", "*/*"))
                            }
                            AttachOption(
                                icon = Icons.Default.Headphones,
                                label = if (isBn) "অডিও" else "Audio",
                                accentColor = Color(0xFFF97316),
                                isDark = isDark
                            ) {
                                showAttachSheet = false
                                audioPicker.launch(arrayOf("audio/*"))
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            AttachOption(
                                icon = Icons.Default.Poll,
                                label = if (isBn) "পোল" else "Poll",
                                accentColor = Color(0xFFF59E0B),
                                isDark = isDark
                            ) {
                                showAttachSheet = false
                                showPollDialog = true
                            }
                            AttachOption(
                                icon = Icons.Default.Event,
                                label = if (isBn) "ইভেন্ট" else "Event",
                                accentColor = Color(0xFFE11D48),
                                isDark = isDark
                            ) {
                                showAttachSheet = false
                                showEventDialog = true
                            }
                            AttachOption(
                                icon = Icons.Default.LocationOn,
                                label = if (isBn) "লোকেশন" else "Location",
                                accentColor = Color(0xFF10B981),
                                isDark = isDark
                            ) {
                                showAttachSheet = false
                                showLocationDialog = true
                            }
                        }
                    }
                }
            }

            // Smooth spring switch between normal Composer Bar and WhatsApp-style Voice Recording Panel
            AnimatedContent(
                targetState = isRecording,
                transitionSpec = {
                    (fadeIn(tween(180)) + expandVertically(CallifySprings.waterSize, expandFrom = Alignment.Bottom)) togetherWith
                        (fadeOut(tween(130)) + shrinkVertically(CallifySprings.waterSize, shrinkTowards = Alignment.Bottom))
                },
                label = "composer_recording_swap"
            ) { recordingActive ->
                if (recordingActive) {
                    VoiceRecordingPanel(
                        seconds = recordingSeconds,
                        isPaused = isRecordingPaused,
                        canPauseResume = audioRecorder.canPauseResume(),
                        waveform = recordingWaveform,
                        isDark = isDark,
                        isBn = isBn,
                        onDelete = cancelVoiceRecording,
                        onTogglePauseResume = {
                            if (audioRecorder.canPauseResume()) {
                                if (isRecordingPaused) {
                                    if (audioRecorder.resumeRecording()) {
                                        isRecordingPaused = false
                                    }
                                } else {
                                    if (audioRecorder.pauseRecording()) {
                                        isRecordingPaused = true
                                    }
                                }
                            } else {
                                viewModel.notify("Pause/Resume requires Android 7.0 or newer")
                            }
                        },
                        onSend = stopAndSendVoiceRecording
                    )
                } else {
                    // Composer Bar matching reference screenshots
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Surface(
                            shape = RoundedCornerShape(26.dp),
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 2.dp,
                            modifier = Modifier.weight(1f)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = {
                                        showAttachSheet = false
                                        showStickerPanel = !showStickerPanel
                                    },
                                    modifier = Modifier.testTag("chat_sticker_button")
                                ) {
                                    Icon(
                                        Icons.Default.SentimentSatisfiedAlt,
                                        contentDescription = "Stickers",
                                        tint = if (showStickerPanel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                OutlinedTextField(
                                    value = draft,
                                    onValueChange = { draft = it },
                                    placeholder = { Text(strings.typeMessage) },
                                    maxLines = 4,
                                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                                        imeAction = if (enterToSend) androidx.compose.ui.text.input.ImeAction.Send
                                        else androidx.compose.ui.text.input.ImeAction.Default
                                    ),
                                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(
                                        onSend = {
                                            val textToSend = draft.trim()
                                            if (textToSend.isNotBlank()) {
                                                val r = replyTarget
                                                draft = ""
                                                replyTarget = null
                                                scope.launch {
                                                    viewModel.repository.sendMessage(
                                                        chat = chat,
                                                        senderName = selfName,
                                                        text = textToSend,
                                                        replyTo = r
                                                    ).onFailure { viewModel.notify(it.message ?: "Send failed") }
                                                }
                                            }
                                        }
                                    ),
                                    colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = Color.Transparent,
                                        unfocusedBorderColor = Color.Transparent
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("chat_message_input")
                                )
                                val attachInteraction = remember { MutableInteractionSource() }
                                IconButton(
                                    onClick = { showAttachSheet = !showAttachSheet },
                                    interactionSource = attachInteraction,
                                    modifier = Modifier
                                        .waterPressScale(attachInteraction, pressedScale = 0.86f)
                                        .testTag("chat_attach_button")
                                ) {
                                    Icon(
                                        Icons.Default.AttachFile,
                                        contentDescription = "Attach",
                                        tint = if (showAttachSheet) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (draft.isBlank()) {
                                    val camInteraction = remember { MutableInteractionSource() }
                                    IconButton(
                                        onClick = openCameraCapture,
                                        interactionSource = camInteraction,
                                        modifier = Modifier
                                            .waterPressScale(camInteraction, pressedScale = 0.86f)
                                            .testTag("chat_camera_button")
                                    ) {
                                        Icon(
                                            Icons.Default.CameraAlt,
                                            contentDescription = "Camera",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.width(8.dp))

                        val hasDraft = draft.isNotBlank()
                        val actionInteraction = remember { MutableInteractionSource() }
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary,
                            shadowElevation = 3.dp,
                            modifier = Modifier
                                .size(50.dp)
                                .waterPressScale(actionInteraction, pressedScale = 0.86f)
                        ) {
                            IconButton(
                                onClick = {
                                    if (hasDraft) {
                                        val textToSend = draft.trim()
                                        if (textToSend.isBlank()) return@IconButton
                                        val editing = editTarget
                                        if (editing != null) {
                                            viewModel.runAction("Message edited") {
                                                viewModel.repository.updateMessage(
                                                    chat.id, editing.id,
                                                    mapOf("text" to textToSend, "edited" to true)
                                                )
                                            }
                                            editTarget = null
                                            draft = ""
                                        } else {
                                            val r = replyTarget
                                            draft = ""
                                            replyTarget = null
                                            scope.launch {
                                                viewModel.repository.sendMessage(
                                                    chat = chat,
                                                    senderName = selfName,
                                                    text = textToSend,
                                                    replyTo = r
                                                ).onFailure { viewModel.notify(it.message ?: "Send failed") }
                                            }
                                        }
                                    } else {
                                        startVoiceRecording()
                                    }
                                },
                                interactionSource = actionInteraction,
                                modifier = Modifier.testTag(if (hasDraft) "chat_send_button" else "chat_voice_note_button")
                            ) {
                                AnimatedContent(
                                    targetState = hasDraft,
                                    transitionSpec = {
                                        (scaleIn(initialScale = 0.55f, animationSpec = CallifySprings.waterFloat) + fadeIn(tween(120))) togetherWith
                                            (scaleOut(targetScale = 0.55f, animationSpec = CallifySprings.waterFloat) + fadeOut(tween(100)))
                                    },
                                    label = "mic_send_icon"
                                ) { showSend ->
                                    Icon(
                                        imageVector = if (showSend) Icons.AutoMirrored.Filled.Send else Icons.Default.Mic,
                                        contentDescription = if (showSend) strings.send else "Record voice message",
                                        tint = MaterialTheme.colorScheme.onPrimary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = showStickerPanel && !isRecording,
                enter = expandVertically(CallifySprings.waterSize, expandFrom = Alignment.Bottom) + fadeIn(tween(180)),
                exit = shrinkVertically(CallifySprings.waterSize, shrinkTowards = Alignment.Bottom) + fadeOut(tween(130))
            ) {
                StickerPanel(
                    isBn = isBn,
                    onSendBuiltinSticker = { stickerText ->
                        val r = replyTarget
                        replyTarget = null
                        scope.launch {
                            viewModel.repository.sendMessage(
                                chat = chat,
                                senderName = selfName,
                                text = stickerText,
                                messageType = "sticker",
                                replyTo = r
                            )
                        }
                    },
                    onSendCustomSticker = { file ->
                        val tm = transferManager
                        if (tm != null) {
                            tm.sendMediaMessage(
                                chat = chat,
                                senderName = selfName,
                                sourceUri = Uri.fromFile(file),
                                mediaType = "image",
                                caption = "Sticker",
                                replyTo = replyTarget
                            )
                            replyTarget = null
                        }
                    },
                    onFavoriteToggled = { added ->
                        viewModel.notify(
                            if (added) {
                                if (isBn) "ফেভারিট স্টিকারে যোগ হয়েছে" else "Added to favorites"
                            } else {
                                if (isBn) "ফেভারিট থেকে সরানো হয়েছে" else "Removed from favorites"
                            }
                        )
                    },
                    onInsertEmoji = { emoji ->
                        draft += emoji
                    },
                    onClose = { showStickerPanel = false }
                )
            }
        }
        }
    }

    if (showLocationDialog) {
        ShareLocationDialog(
            isBn = isBn,
            onShareCurrent = { requestAndShareLocation(0L) },
            onShareLive = { mins -> requestAndShareLocation(mins) },
            onDismiss = { showLocationDialog = false }
        )
    }

    if (pendingMultiImages.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { pendingMultiImages = emptyList() },
            title = { Text(if (isBn) "${pendingMultiImages.size} টি ছবি পাঠান" else "Send ${pendingMultiImages.size} photos") },
            text = {
                Text(
                    if (isBn) "নির্বাচিত সব ছবি একসাথে পাঠানো হবে।" else "All ${pendingMultiImages.size} selected photos will be sent.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(onClick = {
                    val uris = pendingMultiImages.toList()
                    pendingMultiImages = emptyList()
                    val tm = transferManager
                    if (tm != null) {
                        uris.forEach { u ->
                            tm.sendMediaMessage(
                                chat = chat,
                                senderName = selfName,
                                sourceUri = u,
                                mediaType = "image",
                                caption = ""
                            )
                        }
                        viewModel.notify(if (isBn) "${uris.size} টি ছবি পাঠানো হচ্ছে..." else "Sending ${uris.size} photos...")
                    }
                }) {
                    Text(if (isBn) "সব পাঠান" else "Send All")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingMultiImages = emptyList() }) {
                    Text(if (isBn) "বাতিল" else "Cancel")
                }
            }
        )
    }

    // Message Actions Dialog
    selectedMessage?.let { msg ->
        val isMine = msg.senderId == uid
        val starred = uid in msg.starredBy
        AlertDialog(
            onDismissRequest = { selectedMessage = null },
            title = { Text("Message actions") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    // Reactions bar
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        CallifyConstants.REACTION_EMOJIS.forEach { emoji ->
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clickable {
                                        val withoutMine = msg.reactions.filterNot { it.startsWith("$uid:") }
                                        val already = msg.reactions.contains("$uid:$emoji")
                                        val updated = if (already) withoutMine else (withoutMine + "$uid:$emoji").take(100)
                                        viewModel.runAction {
                                            viewModel.repository.updateMessage(chat.id, msg.id, mapOf("reactions" to updated))
                                        }
                                        selectedMessage = null
                                    }
                            ) {
                                Text(emoji, modifier = Modifier.padding(10.dp), style = MaterialTheme.typography.titleMedium)
                            }
                        }
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    ActionMenuRow(Icons.AutoMirrored.Filled.Reply, strings.reply) {
                        replyTarget = msg; selectedMessage = null
                    }
                    ActionMenuRow(Icons.Default.Forward, strings.forward) {
                        forwardTarget = msg; selectedMessage = null
                    }
                    ActionMenuRow(Icons.Default.Star, if (starred) "Unstar" else strings.star) {
                        val updated = if (starred) msg.starredBy - uid else (msg.starredBy + uid).take(50)
                        viewModel.runAction(if (starred) "Removed star" else "Starred") {
                            viewModel.repository.updateMessage(chat.id, msg.id, mapOf("starredBy" to updated))
                        }
                        selectedMessage = null
                    }
                    ActionMenuRow(Icons.Default.PushPin, strings.pin) {
                        viewModel.runAction("Message pinned") {
                            viewModel.repository.updateChat(chat.id, mapOf("pinnedMessageId" to msg.id))
                        }
                        selectedMessage = null
                    }
                    ActionMenuRow(Icons.Default.ContentCopy, strings.copy) {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("Callify message", msg.text))
                        viewModel.notify("Copied")
                        selectedMessage = null
                    }
                    if (isMine && !msg.deleted) {
                        ActionMenuRow(Icons.Default.Edit, strings.edit) {
                            editTarget = msg; draft = msg.text; selectedMessage = null
                        }
                        ActionMenuRow(Icons.Default.Delete, strings.delete) {
                            viewModel.runAction("Message deleted") {
                                viewModel.repository.updateMessage(
                                    chat.id, msg.id,
                                    mapOf("text" to "This message was deleted", "deleted" to true)
                                )
                            }
                            selectedMessage = null
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { selectedMessage = null }) { Text("Close") } }
        )
    }

    forwardTarget?.let { msg ->
        AlertDialog(
            onDismissRequest = { forwardTarget = null },
            title = { Text("Forward message") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    allChats.filter { it.id != chat.id }.take(8).forEach { target ->
                        TextButton(
                            onClick = {
                                val localFile = LocalMediaStore.resolveLocalFile(context, msg)
                                if (localFile != null && msg.messageType in listOf("image", "video", "voice", "document")) {
                                    val tm = transferManager
                                    if (tm != null) {
                                        tm.sendMediaMessage(
                                            chat = target,
                                            senderName = selfName,
                                            sourceUri = Uri.fromFile(localFile),
                                            mediaType = msg.messageType,
                                            caption = msg.text,
                                            originalNameHint = msg.mediaLabel.takeIf { it.isNotBlank() },
                                            mimeHint = msg.mediaMime.takeIf { it.isNotBlank() },
                                            durationSecHint = msg.mediaDurationSec
                                        )
                                        viewModel.notify("Forwarding to ${target.title}")
                                    } else {
                                        viewModel.notify("Unable to forward right now.")
                                    }
                                } else {
                                    viewModel.runAction("Forwarded to ${target.title}") {
                                        viewModel.repository.sendMessage(
                                            chat = target,
                                            senderName = selfName,
                                            text = msg.text,
                                            messageType = msg.messageType,
                                            mediaLabel = msg.mediaLabel.takeIf { it.isNotBlank() },
                                            mediaUrl = msg.mediaUrl.takeIf { it.startsWith("https://") },
                                            storagePath = msg.storagePath.takeIf { it.isNotBlank() },
                                            mediaMime = msg.mediaMime.takeIf { it.isNotBlank() },
                                            mediaSizeBytes = msg.mediaSizeBytes.takeIf { it > 0L },
                                            forwarded = true
                                        )
                                    }
                                }
                                forwardTarget = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(target.title, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { forwardTarget = null }) { Text("Cancel") } }
        )
    }

    if (showPollDialog) {
        var q by remember { mutableStateOf("") }
        var o1 by remember { mutableStateOf("Yes") }
        var o2 by remember { mutableStateOf("No") }
        AlertDialog(
            onDismissRequest = { showPollDialog = false },
            title = { Text("Create Group Poll") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(q, { q = it }, label = { Text("Question") }, singleLine = true)
                    OutlinedTextField(o1, { o1 = it }, label = { Text("Option 1") }, singleLine = true)
                    OutlinedTextField(o2, { o2 = it }, label = { Text("Option 2") }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(
                    enabled = q.isNotBlank() && o1.isNotBlank() && o2.isNotBlank(),
                    onClick = {
                        viewModel.runAction("Poll sent") {
                            viewModel.repository.sendMessage(
                                chat = chat,
                                senderName = selfName,
                                text = q,
                                messageType = "poll",
                                pollOptions = listOf(o1.trim(), o2.trim())
                            )
                        }
                        showPollDialog = false
                    }
                ) { Text("Send") }
            },
            dismissButton = { TextButton(onClick = { showPollDialog = false }) { Text("Cancel") } }
        )
    }

    if (showEventDialog) {
        var title by remember { mutableStateOf("") }
        var timeLabel by remember { mutableStateOf("Tomorrow • 19:00") }
        AlertDialog(
            onDismissRequest = { showEventDialog = false },
            title = { Text("Schedule Event") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(title, { title = it }, label = { Text("Event title") }, singleLine = true)
                    OutlinedTextField(timeLabel, { timeLabel = it }, label = { Text("Date & time") }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(
                    enabled = title.isNotBlank(),
                    onClick = {
                        viewModel.runAction("Event created") {
                            viewModel.repository.sendMessage(
                                chat = chat,
                                senderName = selfName,
                                text = title,
                                messageType = "event",
                                eventTimeLabel = timeLabel
                            )
                        }
                        showEventDialog = false
                    }
                ) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showEventDialog = false }) { Text("Cancel") } }
        )
    }

    if (showContactShareDialog) {
        val shareable = directory.filter { it.userId != uid }.take(12)
        AlertDialog(
            onDismissRequest = { showContactShareDialog = false },
            title = { Text(if (isBn) "কনট্যাক্ট শেয়ার করুন" else "Share Contact") },
            text = {
                if (shareable.isEmpty()) {
                    Text(
                        if (isBn) "কোনো Callify কনট্যাক্ট পাওয়া যায়নি।" else "No Callify contacts available to share yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        shareable.forEach { entry ->
                            val rowInt = remember { MutableInteractionSource() }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .waterPressScale(rowInt, pressedScale = 0.96f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(
                                        interactionSource = rowInt,
                                        indication = ripple()
                                    ) {
                                        showContactShareDialog = false
                                        val handle = if (entry.username.isNotBlank()) " (@${entry.username})" else ""
                                        val phoneLine = if (entry.phone.isNotBlank()) "\n${entry.phone}" else ""
                                        val cardText = "Contact: ${entry.displayName}$handle$phoneLine"
                                        scope.launch {
                                            viewModel.repository.sendMessage(
                                                chat = chat,
                                                senderName = selfName,
                                                text = cardText
                                            ).onFailure { viewModel.notify(it.message ?: "Send failed") }
                                        }
                                    }
                                    .padding(horizontal = 8.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                UserAvatar(name = entry.displayName, photoUrl = entry.photoUrl, size = 38.dp)
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(entry.displayName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        entry.phone.ifBlank { "@${entry.username}" },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { showContactShareDialog = false }) { Text(if (isBn) "বন্ধ করুন" else "Close") } }
        )
    }

    if (showWallpaperDialog) {
        val galleryWallpaperPicker = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.PickVisualMedia()
        ) { uri ->
            if (uri != null) {
                val saved = AppearanceStore.setChatWallpaperImage(context, chat.id, uri)
                if (saved != null) {
                    viewModel.notify(if (isBn) "গ্যালারি ওয়ালপেপার সেট হয়েছে" else "Custom wallpaper applied")
                }
                showWallpaperDialog = false
            }
        }
        AlertDialog(
            onDismissRequest = { showWallpaperDialog = false },
            title = { Text(if (isBn) "চ্যাট ওয়ালপেপার" else "Chat Wallpaper") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Button(
                        onClick = {
                            galleryWallpaperPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier.fillMaxWidth().testTag("pick_gallery_wallpaper_btn")
                    ) {
                        Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (isBn) "গ্যালারি থেকে ছবি নির্বাচন" else "Pick from Gallery")
                    }
                    Spacer(Modifier.height(4.dp))
                    CallifyConstants.WALLPAPER_PRESETS.forEach { (key, label) ->
                        TextButton(
                            onClick = {
                                AppearanceStore.setChatWallpaperKey(context, chat.id, key)
                                viewModel.runAction("Wallpaper updated") {
                                    viewModel.repository.updateChat(chat.id, mapOf("wallpaperKey" to key))
                                }
                                showWallpaperDialog = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(label, modifier = Modifier.fillMaxWidth()) }
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    TextButton(
                        onClick = {
                            AppearanceStore.resetChatWallpaper(context, chat.id)
                            viewModel.runAction(if (isBn) "ডিফল্ট ওয়ালপেপার ফিরে এসেছে" else "Default wallpaper restored") {
                                viewModel.repository.updateChat(chat.id, mapOf("wallpaperKey" to "default"))
                            }
                            showWallpaperDialog = false
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            if (isBn) "ডিফল্ট ওয়ালপেপার রিসেট করুন" else "Reset to default",
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { showWallpaperDialog = false }) { Text("Close") } }
        )
    }

    if (showReportDialog) {
        var reason by remember { mutableStateOf("") }
        var details by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showReportDialog = false },
            title = { Text("Report Conversation") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(reason, { reason = it }, label = { Text("Reason") }, singleLine = true)
                    OutlinedTextField(details, { details = it }, label = { Text("Details (optional)") }, maxLines = 3)
                }
            },
            confirmButton = {
                TextButton(
                    enabled = reason.trim().length >= 2,
                    onClick = {
                        viewModel.runAction("Report submitted for admin review") {
                            viewModel.repository.submitReport(
                                targetUid = peerUids.firstOrNull() ?: chat.id,
                                targetType = if (chat.chatType == "group") "group" else "user",
                                reason = reason,
                                details = details
                            )
                        }
                        showReportDialog = false
                    }
                ) { Text("Submit") }
            },
            dismissButton = { TextButton(onClick = { showReportDialog = false }) { Text("Cancel") } }
        )
    }

    if (showDisappearingDialog) {
        val options = listOf(
            0L to (if (isBn) "বন্ধ (Off)" else "Off"),
            24L to (if (isBn) "২৪ ঘণ্টা" else "24 hours"),
            168L to (if (isBn) "৭ দিন" else "7 days"),
            2160L to (if (isBn) "৯০ দিন" else "90 days")
        )
        AlertDialog(
            onDismissRequest = { showDisappearingDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Timer, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(
                        text = if (isBn) "অদৃশ্য মেসেজ টাইমার" else "Disappearing Messages",
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (isBn) {
                            "নতুন মেসেজগুলো কত সময় পর স্বয়ংক্রিয়ভাবে মুছে যাবে তা নির্বাচন করুন। এটি এই চ্যাট এবং আপনার ডিফল্ট সেটিংসে প্রয়োগ হবে।"
                        } else {
                            "Choose how long new messages stay before disappearing automatically in this chat."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    options.forEach { (hours, label) ->
                        val selected = chat.disappearingHours == hours
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showDisappearingDialog = false
                                    viewModel.runAction(
                                        if (hours == 0L) (if (isBn) "টাইমার বন্ধ হয়েছে" else "Disappearing timer turned off")
                                        else (if (isBn) "টাইমার সেট হয়েছে: $label" else "Timer set to $label")
                                    ) {
                                        val r1 = viewModel.repository.updateChat(chat.id, mapOf("disappearingHours" to hours))
                                        viewModel.repository.updatePreferences(mapOf("disappearingDefaultHours" to hours))
                                        r1
                                    }
                                }
                                .testTag("disappearing_option_${hours}h")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    modifier = Modifier.weight(1f)
                                )
                                if (selected) {
                                    Icon(
                                        Icons.Default.Check,
                                        contentDescription = "Selected",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showDisappearingDialog = false }) {
                    Text(if (isBn) "বন্ধ করুন" else "Close")
                }
            }
        )
    }

    if (showE2eDialog) {
        val safetyCode = remember(chat.memberUids) { CallifyCrypto.safetyNumber(chat.memberUids) }
        AlertDialog(
            onDismissRequest = { showE2eDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("Verify Safety Number")
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Compare this SHA-256 verification fingerprint with participants in this conversation to confirm chat identity.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = safetyCode,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                    Text(
                        text = "Note: Participant messages are protected by server-side member-only Firestore rules. Full Signal-protocol client-side key exchange is not enabled in this prototype.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = { TextButton(onClick = { showE2eDialog = false }) { Text("Done") } }
        )
    }

    if (showGroupDialog) {
        var gTitle by remember(chat.id, chat.title) { mutableStateOf(chat.title) }
        var gDesc by remember(chat.id, chat.description) { mutableStateOf(chat.description) }
        val selectedMembers = remember(chat.id, chat.memberUids) {
            mutableStateListOf<String>().apply { addAll(chat.memberUids) }
        }
        AlertDialog(
            onDismissRequest = { showGroupDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Group, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(
                        if (isGroupAdmin) {
                            if (isBn) "গ্রুপ পরিচালনা" else "Manage Group"
                        } else {
                            if (isBn) "গ্রুপ তথ্য ও সদস্য" else "Group Info"
                        }
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = gTitle,
                        onValueChange = { gTitle = it },
                        label = { Text(if (isBn) "গ্রুপের নাম" else "Group name") },
                        singleLine = true,
                        enabled = isGroupAdmin,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = gDesc,
                        onValueChange = { gDesc = it },
                        label = { Text(if (isBn) "বিবরণ" else "Description") },
                        maxLines = 2,
                        enabled = isGroupAdmin,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (isGroupAdmin) {
                        Button(
                            onClick = {
                                showGroupDialog = false
                                showAddFriendDialog = true
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("group_info_add_friend_button")
                        ) {
                            Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(if (isBn) "নতুন বন্ধু যোগ করুন" else "Add New Friend")
                        }
                    } else {
                        Text(
                            text = if (isBn) "শুধুমাত্র গ্রুপ অ্যাডমিন নতুন সদস্য যোগ করতে পারবেন।"
                            else "Only group admins can add or remove members.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = if (isBn) "সদস্য (${selectedMembers.size}) • প্রোফাইল দেখতে ID-তে ট্যাপ করুন"
                        else "Members (${selectedMembers.size}) • Tap ID to view profile",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                    LazyColumn(modifier = Modifier.fillMaxWidth().height(190.dp)) {
                        items(directory, key = { it.userId }) { entry ->
                            val isSelf = entry.userId == uid
                            val checked = entry.userId in selectedMembers
                            val isMemberAdmin = entry.userId in chat.adminUids
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        showGroupDialog = false
                                        onOpenProfile(entry.userId)
                                    }
                                    .padding(vertical = 6.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = checked,
                                    enabled = isGroupAdmin && !isSelf,
                                    onCheckedChange = { isChecked ->
                                        if (isChecked && entry.userId !in selectedMembers) {
                                            selectedMembers.add(entry.userId)
                                        } else if (!isChecked && !isSelf) {
                                            selectedMembers.remove(entry.userId)
                                        }
                                    }
                                )
                                Spacer(Modifier.width(4.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = buildString {
                                            append(entry.displayName)
                                            if (isSelf) append(" (You)")
                                            else if (isMemberAdmin) append(" • Admin")
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (checked) FontWeight.SemiBold else FontWeight.Normal,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "@${entry.username}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                if (isGroupAdmin) {
                    TextButton(
                        enabled = gTitle.trim().isNotBlank(),
                        onClick = {
                            val updatedMembers = (selectedMembers.toList() + uid).distinct()
                            viewModel.runAction(if (isBn) "গ্রুপ আপডেট হয়েছে" else "Group updated") {
                                viewModel.repository.updateChat(
                                    chat.id,
                                    mapOf(
                                        "title" to gTitle.trim().take(100),
                                        "description" to gDesc.trim().take(300),
                                        "memberUids" to updatedMembers
                                    )
                                )
                            }
                            showGroupDialog = false
                        }
                    ) { Text(strings.save) }
                }
            },
            dismissButton = {
                TextButton(onClick = { showGroupDialog = false }) { Text(if (isBn) "বন্ধ করুন" else "Close") }
            }
        )
    }

    if (showAddFriendDialog) {
        var friendQuery by remember { mutableStateOf("") }
        val toAddIds = remember { mutableStateListOf<String>() }
        val candidates = remember(directory, chat.memberUids, friendQuery) {
            directory
                .filter { it.userId != uid && it.userId !in chat.memberUids }
                .filter { friendQuery.isBlank() || matchesDirectoryByNumberOrId(it, friendQuery) }
        }
        AlertDialog(
            onDismissRequest = { showAddFriendDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.PersonAdd, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(if (isBn) "গ্রুপে বন্ধু যোগ করুন" else "Add Friend to Group")
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = friendQuery,
                        onValueChange = { friendQuery = it },
                        placeholder = {
                            Text(if (isBn) "নাম, @ID বা নাম্বার খুঁজুন..." else "Search name, @ID or phone...")
                        },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("add_friend_group_search")
                    )
                    if (candidates.isEmpty()) {
                        Text(
                            text = if (isBn) "যোগ করার মতো নতুন বন্ধু পাওয়া যায়নি।"
                            else "No matching friends available to add.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 12.dp)
                        )
                    } else {
                        LazyColumn(modifier = Modifier.fillMaxWidth().height(220.dp)) {
                            items(candidates, key = { it.userId }) { entry ->
                                val selected = entry.userId in toAddIds
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            if (selected) toAddIds.remove(entry.userId)
                                            else toAddIds.add(entry.userId)
                                        }
                                        .padding(vertical = 6.dp, horizontal = 4.dp)
                                        .testTag("add_friend_candidate_${entry.userId}"),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    UserAvatar(
                                        name = entry.displayName,
                                        photoUrl = entry.photoUrl,
                                        size = 38.dp,
                                        online = entry.presence == "online"
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = entry.displayName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "@${entry.username}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.clickable {
                                                showAddFriendDialog = false
                                                onOpenProfile(entry.userId)
                                            }
                                        )
                                    }
                                    Checkbox(
                                        checked = selected,
                                        onCheckedChange = { checked ->
                                            if (checked && entry.userId !in toAddIds) toAddIds.add(entry.userId)
                                            else if (!checked) toAddIds.remove(entry.userId)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = toAddIds.isNotEmpty(),
                    onClick = {
                        val ids = toAddIds.toList()
                        showAddFriendDialog = false
                        scope.launch {
                            viewModel.repository.addMembersToGroup(chat, ids)
                                .onSuccess { added ->
                                    viewModel.notify(
                                        if (isBn) "${added} জন বন্ধু গ্রুপে যোগ হয়েছে"
                                        else "Added $added friend(s) to group"
                                    )
                                }
                                .onFailure { err ->
                                    viewModel.notify(err.message ?: "Could not add friends")
                                }
                        }
                    },
                    modifier = Modifier.testTag("confirm_add_friend_group")
                ) {
                    Text(
                        if (isBn) "যোগ করুন (${toAddIds.size})"
                        else "Add (${toAddIds.size})"
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddFriendDialog = false }) {
                    Text(if (isBn) "বাতিল" else "Cancel")
                }
            }
        )
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("Clear chat?") },
            text = { Text("Clears your sent messages in this conversation and resets the preview.", style = MaterialTheme.typography.bodySmall) },
            confirmButton = {
                TextButton(onClick = {
                    showClearConfirm = false
                    scope.launch {
                        viewModel.repository.clearChatMessages(chat, uid)
                            .onSuccess { viewModel.notify("Cleared $it messages") }
                            .onFailure { viewModel.notify(it.message ?: "Could not clear chat") }
                    }
                }) { Text("Clear", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { showClearConfirm = false }) { Text("Cancel") } }
        )
    }

    if (showDeleteChatConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteChatConfirm = false },
            title = { Text("Delete chat?") },
            text = { Text("Removes this chat from your active list (creators delete the conversation permanently; other members archive it).", style = MaterialTheme.typography.bodySmall) },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteChatConfirm = false
                    scope.launch {
                        viewModel.repository.deleteChat(chat, uid)
                            .onSuccess { hardDeleted ->
                                viewModel.notify(if (hardDeleted) "Chat deleted" else "Chat removed from active list")
                                onBack()
                            }
                            .onFailure { viewModel.notify(it.message ?: "Could not delete chat") }
                    }
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { showDeleteChatConfirm = false }) { Text("Cancel") } }
        )
    }

    pendingMedia?.let { (uri, mediaType) ->
        val remotePeerUids = chat.memberUids.filter { it != uid }
        val peerIsOnline = directory.any { it.userId in remotePeerUids && it.presence == "online" }
        MediaUploadPreviewDialog(
            uri = uri,
            messageType = mediaType,
            peerIsOnline = peerIsOnline,
            hasRemotePeers = remotePeerUids.isNotEmpty(),
            onDismiss = { pendingMedia = null },
            onSendP2p = { caption ->
                val replySnap = replyTarget
                pendingMedia = null
                replyTarget = null
                val tm = transferManager
                if (tm != null) {
                    tm.sendMediaMessage(
                        chat = chat,
                        senderName = selfName,
                        sourceUri = uri,
                        mediaType = mediaType,
                        caption = caption,
                        replyTo = replySnap,
                        onPreparedMessageCreated = { res ->
                            if (res.isFailure) {
                                viewModel.notify(res.exceptionOrNull()?.message ?: "Could not prepare $mediaType")
                            }
                        }
                    )
                } else {
                    viewModel.notify("Unable to send right now.")
                }
            }
        )
    }

    fullScreenImage?.let { imgMsg ->
        FullScreenImageDialog(
            message = imgMsg,
            onDismiss = { fullScreenImage = null }
        )
    }

    fullScreenVideo?.let { vidMsg ->
        FullScreenVideoDialog(
            message = vidMsg,
            onDismiss = { fullScreenVideo = null }
        )
    }
}


@Composable
private fun VoiceRecordingPanel(
    seconds: Long,
    isPaused: Boolean,
    canPauseResume: Boolean,
    waveform: List<Float>,
    isDark: Boolean,
    isBn: Boolean,
    onDelete: () -> Unit,
    onTogglePauseResume: () -> Unit,
    onSend: () -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "rec_dot_pulse")
    val dotAlpha by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(550, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "rec_dot_alpha"
    )
    val mins = seconds / 60L
    val secs = seconds % 60L
    val timerText = "$mins:${secs.toString().padStart(2, '0')}"

    val cardColor = if (isDark) Color(0xFF141C21) else MaterialTheme.colorScheme.surface
    val accentEmerald = MaterialTheme.colorScheme.primary
    val deleteTint = Color(0xFFFF5A5F)
    val deleteBg = Color(0xFF3A1E24)
    val pausePillBg = if (isDark) Color(0xFF113829) else MaterialTheme.colorScheme.primaryContainer
    val pausePillFg = if (isDark) Color(0xFFD6F9E8) else MaterialTheme.colorScheme.onPrimaryContainer

    Surface(
        color = cardColor,
        tonalElevation = 6.dp,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("voice_recording_panel")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Top row: live indicator, animated waveform, and MM:SS timer
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(
                            if (isPaused) Color(0xFFF59E0B)
                            else accentEmerald.copy(alpha = dotAlpha)
                        )
                )
                Canvas(
                    modifier = Modifier
                        .weight(1f)
                        .height(30.dp)
                ) {
                    val totalBars = 34
                    val slot = size.width / totalBars
                    val barW = (slot * 0.52f).coerceAtLeast(2.dp.toPx())
                    val activeOffset = (totalBars - waveform.size).coerceAtLeast(0)
                    for (i in 0 until totalBars) {
                        val amp = if (i >= activeOffset) waveform[i - activeOffset] else 0.12f
                        val barH = (size.height * amp).coerceAtLeast(3.dp.toPx())
                        val x = i * slot + (slot - barW) / 2f
                        val y = (size.height - barH) / 2f
                        drawRoundRect(
                            color = if (i >= activeOffset) accentEmerald.copy(alpha = if (isPaused) 0.5f else 0.92f)
                            else Color.Gray.copy(alpha = 0.28f),
                            topLeft = Offset(x, y),
                            size = Size(barW, barH),
                            cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                        )
                    }
                }
                Text(
                    text = timerText,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            // Bottom row: Delete circle, Pause/Resume emerald pill, Send emerald circle
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val deleteInt = remember { MutableInteractionSource() }
                Surface(
                    shape = CircleShape,
                    color = deleteBg,
                    modifier = Modifier
                        .size(50.dp)
                        .waterPressScale(deleteInt, pressedScale = 0.86f)
                ) {
                    IconButton(
                        onClick = onDelete,
                        interactionSource = deleteInt,
                        modifier = Modifier.testTag("voice_record_delete_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = if (isBn) "বাতিল করুন" else "Delete recording",
                            tint = deleteTint
                        )
                    }
                }

                val pauseInt = remember { MutableInteractionSource() }
                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = pausePillBg,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .waterPressScale(pauseInt, pressedScale = 0.94f)
                        .clip(RoundedCornerShape(26.dp))
                        .clickable(
                            enabled = canPauseResume,
                            interactionSource = pauseInt,
                            indication = ripple(),
                            onClick = onTogglePauseResume
                        )
                        .testTag("voice_record_pause_resume_button")
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (isPaused) Icons.Default.Mic else Icons.Default.Pause,
                            contentDescription = if (isPaused) "Resume recording" else "Pause recording",
                            tint = pausePillFg,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = when {
                                isPaused && isBn -> "চালিয়ে যান"
                                isPaused -> "Resume"
                                isBn -> "থামান"
                                else -> "Pause"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = pausePillFg
                        )
                    }
                }

                val sendInt = remember { MutableInteractionSource() }
                Surface(
                    shape = CircleShape,
                    color = accentEmerald,
                    shadowElevation = 3.dp,
                    modifier = Modifier
                        .size(50.dp)
                        .waterPressScale(sendInt, pressedScale = 0.86f)
                ) {
                    IconButton(
                        onClick = onSend,
                        interactionSource = sendInt,
                        modifier = Modifier.testTag("voice_record_send_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = if (isBn) "ভয়েস পাঠান" else "Send voice message",
                            tint = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AttachOption(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    isDark: Boolean = true,
    onClick: () -> Unit
) {
    val tileInteraction = remember { MutableInteractionSource() }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(82.dp)
            .waterPressScale(tileInteraction, pressedScale = 0.88f)
            .clip(RoundedCornerShape(18.dp))
            .clickable(
                interactionSource = tileInteraction,
                indication = ripple(),
                onClick = onClick
            )
            .padding(vertical = 4.dp)
            .testTag("attach_tile_${label.lowercase()}")
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = if (isDark) Color(0xFF1B2429) else MaterialTheme.colorScheme.surfaceVariant,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = if (isDark) 0.35f else 0.5f)),
            modifier = Modifier.size(60.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = accentColor,
                    modifier = Modifier.size(28.dp)
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ActionMenuRow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = label, modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(12.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun MessageBubble(
    message: Message,
    isMine: Boolean,
    isDark: Boolean,
    chatTheme: String = "gold",
    currentUserId: String,
    readReceiptsEnabled: Boolean = true,
    transferProgress: P2pTransferProgress? = null,
    isBn: Boolean = false,
    onStopLiveLocation: (() -> Unit)? = null,
    onQuickForward: () -> Unit = {},
    isPlayingAudio: Boolean,
    isPausedAudio: Boolean = false,
    isBufferingAudio: Boolean = false,
    audioProgress: Float = 0f,
    audioCurrentMs: Int = 0,
    audioDurationMs: Int = 0,
    onTogglePlayAudio: () -> Unit,
    onStopAudio: () -> Unit = {},
    onSeekAudio: (Int) -> Unit = {},
    onOpenImage: () -> Unit = {},
    onPlayVideo: () -> Unit = {},
    onDownloadMedia: () -> Unit = {},
    onCancelTransfer: () -> Unit = {},
    onRetryTransfer: () -> Unit = {},
    onLongOrTap: () -> Unit,
    onOpenSenderProfile: (String) -> Unit = {},
    onVotePoll: (Int) -> Unit
) {
    val bgColor = when {
        isMine && isDark && chatTheme == "red" -> Color(0xFF4F1717)
        isMine && isDark && chatTheme == "graphite" -> Color(0xFF2D2D2D)
        isMine && isDark -> DarkBubbleOutgoing
        isMine && chatTheme == "red" -> Color(0xFFFFDAD6)
        isMine -> LightBubbleOutgoing
        isDark -> DarkBubbleIncoming
        else -> LightBubbleIncoming
    }
    val textColor = MaterialTheme.colorScheme.onSurface
    val showQuickForward = !message.deleted &&
        message.messageType in listOf("image", "video", "voice", "document")

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isMine) Alignment.End else Alignment.Start
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start
        ) {
            if (isMine && showQuickForward) {
                IconButton(
                    onClick = onQuickForward,
                    modifier = Modifier.testTag("quick_forward_${message.id}")
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                        modifier = Modifier.size(32.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Default.Forward,
                                contentDescription = "Forward message",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
            Surface(
                color = if (message.messageType == "sticker") Color.Transparent else bgColor,
                shape = RoundedCornerShape(
                    topStart = 16.dp,
                    topEnd = 16.dp,
                    bottomStart = if (isMine) 16.dp else 4.dp,
                    bottomEnd = if (isMine) 4.dp else 16.dp
                ),
                shadowElevation = if (message.messageType == "sticker") 0.dp else 1.dp,
                modifier = Modifier
                    .widthIn(max = 292.dp)
                    .clickable(onClick = onLongOrTap)
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                if (!isMine) {
                    Text(
                        text = message.senderName,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { onOpenSenderProfile(message.senderId) }
                            .padding(vertical = 2.dp)
                    )
                }
                if (message.forwarded) {
                    Text(
                        text = "Forwarded",
                        style = MaterialTheme.typography.labelSmall,
                        fontStyle = FontStyle.Italic,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (message.replyPreview.isNotBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                    ) {
                        Text(
                            text = message.replyPreview,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                when {
                    message.deleted -> {
                        Text(
                            text = message.text.ifBlank { "This message was deleted" },
                            style = MaterialTheme.typography.bodyLarge,
                            fontStyle = FontStyle.Italic,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    message.messageType == "image" -> {
                        ChatImageBubbleContent(
                            message = message,
                            isMine = isMine,
                            transferProgress = transferProgress,
                            onOpenFullScreen = onOpenImage,
                            onCancelTransfer = onCancelTransfer,
                            onRetryTransfer = onRetryTransfer
                        )
                        if (message.text.isNotBlank() &&
                            message.text != message.mediaLabel &&
                            message.text != "Photo" &&
                            message.text != "Shared a photo"
                        ) {
                            Text(
                                text = message.text,
                                style = MaterialTheme.typography.bodyMedium,
                                color = textColor,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }
                    }
                    message.messageType == "video" -> {
                        ChatVideoBubbleContent(
                            message = message,
                            isMine = isMine,
                            transferProgress = transferProgress,
                            onPlayVideo = onPlayVideo,
                            onDownloadVideo = onDownloadMedia,
                            onCancelTransfer = onCancelTransfer,
                            onRetryTransfer = onRetryTransfer
                        )
                        if (message.text.isNotBlank() &&
                            message.text != message.mediaLabel &&
                            message.text != "Video" &&
                            message.text != "Shared a video"
                        ) {
                            Text(
                                text = message.text,
                                style = MaterialTheme.typography.bodyMedium,
                                color = textColor,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }
                    }
                    message.messageType == "document" -> {
                        ChatDocumentBubbleContent(
                            message = message,
                            isMine = isMine,
                            transferProgress = transferProgress,
                            onDownloadOrOpen = onDownloadMedia,
                            onCancelTransfer = onCancelTransfer,
                            onRetryTransfer = onRetryTransfer
                        )
                        if (message.text.isNotBlank() &&
                            message.text != message.mediaLabel &&
                            !message.text.startsWith("Shared file:")
                        ) {
                            Text(
                                text = message.text,
                                style = MaterialTheme.typography.bodyMedium,
                                color = textColor,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }
                    }
                    message.messageType == "poll" -> {
                        Text(message.text, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = textColor)
                        Spacer(Modifier.height(6.dp))
                        message.pollOptions.forEachIndexed { idx, opt ->
                            val votes = message.pollVotes.count { it.endsWith(":$idx") }
                            val votedByMe = "$currentUserId:$idx" in message.pollVotes
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (votedByMe) MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                                else MaterialTheme.colorScheme.surface.copy(alpha = 0.45f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 2.dp)
                                    .clickable { onVotePoll(idx) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(opt, style = MaterialTheme.typography.bodySmall)
                                    Text("$votes", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                    message.messageType == "sticker" -> {
                        StickerBubbleContent(stickerText = message.text)
                    }
                    message.messageType == "location" -> {
                        ChatLocationBubbleContent(
                            rawPayload = message.text,
                            isMine = isMine,
                            isBn = isBn,
                            onStopLiveLocation = onStopLiveLocation
                        )
                    }
                    message.messageType == "event" -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Event, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(message.text, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(message.eventTimeLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    message.messageType == "call_event" -> {
                        val isVideoEvt = message.mediaLabel == "video" || message.text.contains("Video", ignoreCase = true)
                        val title = message.text.substringBefore(" • ").ifBlank { if (isVideoEvt) "Video call" else "Voice call" }
                        val sub = message.text.substringAfter(" • ", "Ended")
                        val isMissedOrDeclined = sub.contains("No answer", ignoreCase = true) || sub.contains("declined", ignoreCase = true)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.widthIn(min = 188.dp).padding(vertical = 2.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = if (isMissedOrDeclined) Color(0xFFE53935).copy(alpha = 0.16f)
                                else MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                                modifier = Modifier.size(38.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = when {
                                            isVideoEvt -> Icons.Default.Videocam
                                            isMine -> Icons.AutoMirrored.Filled.CallMade
                                            else -> Icons.AutoMirrored.Filled.CallReceived
                                        },
                                        contentDescription = title,
                                        tint = if (isMissedOrDeclined) Color(0xFFE53935) else MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = textColor
                                )
                                Text(
                                    text = sub,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isMissedOrDeclined) Color(0xFFE57373) else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    message.messageType == "voice" -> {
                        val context = LocalContext.current
                        val localAudio = remember(
                            message.id,
                            message.storagePath,
                            message.transferStatus,
                            transferProgress?.phase
                        ) {
                            LocalMediaStore.resolveLocalFile(context, message)
                        }
                        val animProgress by animateFloatAsState(
                            targetValue = audioProgress.coerceIn(0f, 1f),
                            animationSpec = tween(140),
                            label = "voice_play_progress"
                        )
                        val curSec = (audioCurrentMs / 1000).coerceAtLeast(0)
                        val totSec = (audioDurationMs / 1000).coerceAtLeast(0)
                        val durLabel = when {
                            isBufferingAudio -> "Buffering…"
                            isPlayingAudio && totSec > 0 -> "${curSec / 60}:${(curSec % 60).toString().padStart(2, '0')} / ${totSec / 60}:${(totSec % 60).toString().padStart(2, '0')}"
                            message.mediaDurationSec > 0L -> "${message.mediaDurationSec / 60}:${(message.mediaDurationSec % 60).toString().padStart(2, '0')}"
                            else -> message.text.ifBlank { "Voice message" }
                        }
                        Column {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .widthIn(min = 210.dp, max = 268.dp)
                                    .padding(vertical = 2.dp)
                            ) {
                                IconButton(
                                    onClick = onTogglePlayAudio,
                                    modifier = Modifier.testTag("voice_play_button_${message.id}")
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            if (isBufferingAudio) {
                                                CircularProgressIndicator(
                                                    strokeWidth = 2.dp,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            } else {
                                                Icon(
                                                    when {
                                                        isPlayingAudio && !isPausedAudio -> Icons.Default.Pause
                                                        else -> Icons.Default.PlayArrow
                                                    },
                                                    contentDescription = when {
                                                        isPlayingAudio && !isPausedAudio -> "Pause voice note"
                                                        isPlayingAudio && isPausedAudio -> "Resume voice note"
                                                        else -> "Play voice note"
                                                    },
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(22.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    if (isPlayingAudio && audioDurationMs > 0) {
                                        Slider(
                                            value = animProgress,
                                            onValueChange = { frac ->
                                                onSeekAudio((frac * audioDurationMs).toInt())
                                            },
                                            modifier = Modifier.fillMaxWidth().height(26.dp)
                                        )
                                    } else {
                                        VoiceWaveformBars(
                                            seed = message.id,
                                            progress = if (isPlayingAudio) animProgress else 0f,
                                            activeColor = MaterialTheme.colorScheme.primary,
                                            inactiveColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.24f),
                                            modifier = Modifier.fillMaxWidth().height(22.dp)
                                        )
                                    }
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        text = durLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = textColor.copy(alpha = 0.85f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (isPlayingAudio) {
                                    IconButton(
                                        onClick = onStopAudio,
                                        modifier = Modifier.testTag("voice_stop_button_${message.id}")
                                    ) {
                                        Icon(
                                            Icons.Default.Stop,
                                            contentDescription = "Stop voice note",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                            P2pTransferStatusBanner(
                                message = message,
                                isMine = isMine,
                                hasLocalCopy = localAudio != null,
                                transferProgress = transferProgress,
                                onCancelTransfer = onCancelTransfer,
                                onRetryTransfer = onRetryTransfer
                            )
                        }
                    }
                    else -> {
                        val firstUrl = remember(message.text) {
                            com.example.ui.components.LinkPreviewHelper.extractFirstUrl(message.text)
                        }
                        if (firstUrl != null) {
                            com.example.ui.components.RichLinkPreviewMessageContent(
                                text = message.text,
                                url = firstUrl,
                                textColor = textColor,
                                isMine = isMine
                            )
                        } else {
                            Text(
                                text = message.text,
                                style = MaterialTheme.typography.bodyLarge,
                                color = textColor
                            )
                        }
                    }
                }

                Spacer(Modifier.height(2.dp))
                Row(
                    modifier = Modifier.align(Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (currentUserId in message.starredBy) {
                        Icon(Icons.Default.Star, contentDescription = "Starred", tint = Color(0xFFFFB300), modifier = Modifier.size(12.dp))
                    }
                    if (message.edited && !message.deleted) {
                        Text("edited", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(
                        text = formatShortTime(message.createdAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (isMine && message.messageType != "call_event") {
                        MessageStatusTicks(
                            message = message,
                            currentUserId = currentUserId,
                            readReceiptsEnabled = readReceiptsEnabled
                        )
                    }
                }
            }
            }
            if (!isMine && showQuickForward) {
                IconButton(
                    onClick = onQuickForward,
                    modifier = Modifier.testTag("quick_forward_${message.id}")
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                        modifier = Modifier.size(32.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Default.Forward,
                                contentDescription = "Forward message",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }

        if (message.reactions.isNotEmpty()) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 2.dp,
                modifier = Modifier.padding(top = 2.dp, start = 6.dp, end = 6.dp)
            ) {
                Text(
                    text = message.reactions.map { it.substringAfter(":") }.distinct().joinToString(" "),
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
        }
    }
}

enum class MessageStatusTickState {
    SENDING,
    SENT,
    DELIVERED,
    READ
}

fun resolveMessageTickState(
    message: Message,
    currentUserId: String,
    readReceiptsEnabled: Boolean
): MessageStatusTickState = when {
    message.isPendingWrite -> MessageStatusTickState.SENDING
    readReceiptsEnabled && message.readBy.any { it != currentUserId } -> MessageStatusTickState.READ
    message.deliveredBy.any { it != currentUserId } -> MessageStatusTickState.DELIVERED
    else -> MessageStatusTickState.SENT
}

@Composable
private fun MessageStatusTicks(
    message: Message,
    currentUserId: String,
    readReceiptsEnabled: Boolean
) {
    val state = resolveMessageTickState(message, currentUserId, readReceiptsEnabled)
    val tint = if (state == MessageStatusTickState.READ) InfoBlue else MaterialTheme.colorScheme.onSurfaceVariant
    val icon = when (state) {
        MessageStatusTickState.SENDING -> Icons.Default.Schedule
        MessageStatusTickState.SENT -> Icons.Default.Done
        MessageStatusTickState.DELIVERED, MessageStatusTickState.READ -> Icons.Default.DoneAll
    }
    val desc = when (state) {
        MessageStatusTickState.SENDING -> "Sending"
        MessageStatusTickState.SENT -> "Sent"
        MessageStatusTickState.DELIVERED -> "Delivered"
        MessageStatusTickState.READ -> "Read"
    }
    Icon(
        imageVector = icon,
        contentDescription = desc,
        tint = tint,
        modifier = Modifier.size(14.dp)
    )
}

@Composable
private fun VoiceWaveformBars(
    seed: String,
    progress: Float,
    activeColor: Color,
    inactiveColor: Color,
    modifier: Modifier = Modifier
) {
    val bars = remember(seed) {
        val h = seed.hashCode()
        List(28) { i ->
            val v = abs(((h xor (i * 2654435761L).toInt()) % 100)) / 100f
            0.22f + (v * 0.78f)
        }
    }
    Canvas(modifier = modifier) {
        val count = bars.size
        val slot = size.width / count
        val barWidth = (slot * 0.56f).coerceAtLeast(2.dp.toPx())
        val activeCutoff = (progress.coerceIn(0f, 1f) * count).toInt()
        bars.forEachIndexed { idx, amp ->
            val barH = (size.height * amp).coerceAtLeast(3.dp.toPx())
            val x = idx * slot + (slot - barWidth) / 2f
            val y = (size.height - barH) / 2f
            drawRoundRect(
                color = if (idx < activeCutoff) activeColor else inactiveColor,
                topLeft = Offset(x, y),
                size = Size(barWidth, barH),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}

