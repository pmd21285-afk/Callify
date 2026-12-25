package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.Image
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Slider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.text.style.TextOverflow
import com.example.data.CallifyConstants
import com.example.data.CallifyIdentityResolver
import com.example.data.DirectoryEntry
import com.example.data.StatusUpdate
import com.example.data.UiState
import com.example.i18n.LocalCallifyStrings
import com.example.ui.components.CallifyNativeAdCard
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.StoryViewerOverlay
import com.example.ui.components.UserAvatar
import com.example.ui.components.SmartUpdateCard
import com.example.ui.components.SmartUpdateCenterDialog
import com.example.util.CallifyUpdateManager
import com.example.ui.components.formatShortTime
import com.example.ui.components.parseHexColor
import com.example.ui.theme.AdminGold
import com.example.util.AppearanceStore
import com.example.util.CallifyMediaHelper
import com.example.util.StoryMusicPlayer
import com.example.util.StoryMusicService
import com.example.util.StoryMusicTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class StoryMusicSelection(
    val track: StoryMusicTrack,
    val startMs: Long = 0L,
    val endMs: Long = 30_000L,
    val volumePct: Long = 80L
)

@Composable
fun UpdatesScreen(
    currentUserId: String,
    selfName: String,
    selfPhotoUrl: String,
    statusesState: UiState<List<StatusUpdate>>,
    onCreateStatus: (type: String, content: String, bgHex: String, privacy: String, caption: String, mediaDataUrl: String) -> Unit,
    onCreateStatusWithMusic: ((type: String, content: String, bgHex: String, privacy: String, caption: String, mediaDataUrl: String, music: StoryMusicSelection?) -> Unit)? = null,
    onViewOrReact: (StatusUpdate, Boolean) -> Unit,
    mutedStatusOwners: List<String> = emptyList(),
    onToggleMuteOwner: (String) -> Unit = {},
    onDeleteStatus: (String) -> Unit = {},
    onOpenProfile: (String) -> Unit = {},
    directory: List<DirectoryEntry> = emptyList(),
    onReplyToStory: (StatusUpdate, String) -> Unit = { _, _ -> },
    showNativeAds: Boolean = false,
    onOpenSmartUpdate: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val strings = LocalCallifyStrings.current
    var showCreate by remember { mutableStateOf(false) }
    var showMuted by remember { mutableStateOf(false) }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var defaultPrivacy by remember { mutableStateOf(AppearanceStore.getStoryPrivacyDefault(context)) }
    var viewerStories by remember { mutableStateOf<List<StatusUpdate>?>(null) }
    val directoryByUid = remember(directory) { directory.associateBy { it.userId } }
    val updateManager = remember { CallifyUpdateManager(context) }
    var showUpdateCenterDialog by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        LazyColumn(
            contentPadding = PaddingValues(16.dp, 12.dp, 16.dp, 100.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            // Callify Smart Update Center Header Card (matching screenshot)
            item {
                SmartUpdateCard(
                    modifier = Modifier.padding(bottom = 2.dp),
                    onClick = {
                        if (onOpenSmartUpdate != null) onOpenSmartUpdate()
                        else showUpdateCenterDialog = true
                    }
                )
            }
            item {
                val myStories = (statusesState as? UiState.Success)?.data
                    ?.filter { it.ownerId == currentUserId && (it.expiresAt?.toDate()?.time ?: Long.MAX_VALUE) > System.currentTimeMillis() }
                    .orEmpty()
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            if (myStories.isNotEmpty()) viewerStories = myStories else showCreate = true
                        }
                        .testTag("my_status_card")
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.clickable { showCreate = true }) {
                            UserAvatar(
                                name = selfName,
                                photoUrl = selfPhotoUrl,
                                size = 56.dp,
                                ringColor = if (myStories.isNotEmpty()) MaterialTheme.colorScheme.primary else null
                            )
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .align(Alignment.BottomEnd)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Add, contentDescription = "Add status", tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(15.dp))
                            }
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(strings.myStatus, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                text = if (myStories.isNotEmpty()) "${myStories.size} active • Tap to view" else strings.addStatus,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { showPrivacyDialog = true }) {
                            Icon(Icons.Default.Lock, contentDescription = "Story privacy", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            item {
                Text(
                    text = strings.statusUpdates,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }

            when (statusesState) {
                UiState.Loading -> item {
                    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                is UiState.Error -> item {
                    EmptyStatePanel(Icons.Default.AutoAwesome, "Status error", statusesState.message)
                }
                is UiState.Success -> {
                    val nowMs = System.currentTimeMillis()
                    val active = statusesState.data.filter { st ->
                        val expMs = st.expiresAt?.toDate()?.time ?: Long.MAX_VALUE
                        expMs > nowMs
                    }
                    // Group stories by owner so tapping opens a full multi-story sequence!
                    val visibleGroups = active
                        .filter { it.ownerId != currentUserId && it.ownerId !in mutedStatusOwners }
                        .groupBy { it.ownerId }
                        .values
                        .toList()
                    val muted = active.filter { it.ownerId in mutedStatusOwners && it.ownerId != currentUserId }

                    if (visibleGroups.isEmpty() && muted.isEmpty()) {
                        item {
                            EmptyStatePanel(
                                icon = Icons.Default.AutoAwesome,
                                title = strings.noStatusesYet,
                                subtitle = "Updates stay live for 24 hours with full-screen viewer, replies, reactions, and privacy controls."
                            )
                        }
                    } else {
                        items(visibleGroups, key = { it.first().ownerId }) { ownerStories ->
                            val latest = ownerStories.first()
                            val resolvedName = CallifyIdentityResolver.resolveStoryOwnerName(latest, directoryByUid)
                            val resolvedAvatar = CallifyIdentityResolver.resolveStoryOwnerAvatar(latest, directoryByUid)
                            val allSeen = ownerStories.all { currentUserId in it.viewerUids }
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        viewerStories = ownerStories
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    UserAvatar(
                                        name = resolvedName,
                                        photoUrl = resolvedAvatar,
                                        size = 52.dp,
                                        ringColor = if (latest.isOfficial) AdminGold else if (allSeen) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                            Text(
                                                text = resolvedName,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            if (latest.isOfficial) {
                                                Icon(
                                                    Icons.Default.Verified,
                                                    contentDescription = "Official Callify Update",
                                                    tint = AdminGold,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                            if (latest.musicUrl.isNotBlank()) {
                                                Icon(
                                                    Icons.Default.MusicNote,
                                                    contentDescription = "Story has music",
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            text = buildString {
                                                if (latest.isOfficial && latest.officialCategory.isNotBlank()) {
                                                    append(latest.officialCategory)
                                                    append(" • ")
                                                }
                                                append(formatShortTime(latest.createdAt))
                                                if (ownerStories.size > 1) append(" • ${ownerStories.size} stories")
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (latest.isOfficial) AdminGold else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.Visibility, contentDescription = "Viewers", modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Spacer(Modifier.width(3.dp))
                                        Text("${latest.viewerUids.size}", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                        if (muted.isNotEmpty()) {
                            item(key = "muted_header") {
                                TextButton(onClick = { showMuted = !showMuted }) {
                                    Text(if (showMuted) "Hide muted updates (${muted.size})" else "Muted updates (${muted.size})")
                                }
                            }
                            if (showMuted) {
                                items(muted, key = { "muted_${it.id}" }) { status ->
                                    Card(
                                        shape = RoundedCornerShape(14.dp),
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)),
                                        modifier = Modifier.fillMaxWidth().clickable {
                                            viewerStories = listOf(status)
                                        }
                                    ) {
                                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                            val mutedName = CallifyIdentityResolver.resolveStoryOwnerName(status, directoryByUid)
                                            val mutedAvatar = CallifyIdentityResolver.resolveStoryOwnerAvatar(status, directoryByUid)
                                            UserAvatar(name = mutedName, photoUrl = mutedAvatar, size = 40.dp)
                                            Spacer(Modifier.width(10.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(mutedName, style = MaterialTheme.typography.bodyMedium)
                                                Text(status.content, style = MaterialTheme.typography.bodySmall, maxLines = 1, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                            TextButton(onClick = { onToggleMuteOwner(status.ownerId) }) {
                                                Text("Unmute")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (CallifyConstants.ADS_ENABLED && showNativeAds) {
                item(key = "updates_native_ad") {
                    Spacer(Modifier.height(4.dp))
                    CallifyNativeAdCard()
                }
            }
        }

        FloatingActionButton(
            onClick = { showCreate = true },
            shape = CircleShape,
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.align(Alignment.BottomEnd).padding(18.dp).size(56.dp).testTag("create_status_fab")
        ) {
            Icon(Icons.Default.Add, contentDescription = "New status", modifier = Modifier.size(28.dp))
        }
    }

    if (showCreate) {
        val scope = rememberCoroutineScope()
        var content by remember { mutableStateOf("") }
        var statusType by remember { mutableStateOf("text") }
        var privacy by remember { mutableStateOf(defaultPrivacy) }
        var selectedBg by remember { mutableStateOf(CallifyConstants.STATUS_BG_PRESETS.first()) }
        var previewDataUrl by remember { mutableStateOf("") }
        var selectedVideoLabel by remember { mutableStateOf("") }
        var isProcessing by remember { mutableStateOf(false) }
        var statusError by remember { mutableStateOf("") }

        // Free Online Creative Commons Music state
        var showMusicSection by remember { mutableStateOf(false) }
        var musicQuery by remember { mutableStateOf("") }
        var musicSearching by remember { mutableStateOf(false) }
        var musicSearchError by remember { mutableStateOf("") }
        var musicResults by remember { mutableStateOf<List<StoryMusicTrack>>(emptyList()) }
        var selectedMusic by remember { mutableStateOf<StoryMusicTrack?>(null) }
        var musicStartSec by remember { mutableStateOf(0f) }
        var musicClipSec by remember { mutableStateOf(15) }
        var musicVolumePct by remember { mutableStateOf(80f) }
        var previewingTrackId by remember { mutableStateOf<String?>(null) }
        val previewPlayer = remember { StoryMusicPlayer() }

        DisposableEffect(Unit) {
            onDispose { previewPlayer.stop() }
        }

        val previewBitmap = remember(previewDataUrl) {
            if (previewDataUrl.isNotBlank()) CallifyMediaHelper.decodeDataUrlBitmap(previewDataUrl)?.asImageBitmap()
            else null
        }

        val mediaPicker = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.PickVisualMedia()
        ) { uri ->
            if (uri != null) {
                statusError = ""
                if (statusType == "photo") {
                    isProcessing = true
                    scope.launch {
                        val compressed = withContext(Dispatchers.IO) {
                            CallifyMediaHelper.compressStoryPhotoDataUrl(context, uri)
                        }
                        isProcessing = false
                        if (compressed != null) {
                            previewDataUrl = compressed
                        } else {
                            statusError = "Could not compress this image. Try another photo."
                        }
                    }
                } else if (statusType == "video") {
                    isProcessing = true
                    scope.launch {
                        val thumb = withContext(Dispatchers.IO) {
                            CallifyMediaHelper.extractVideoThumbnailDataUrl(context, uri)
                        }
                        isProcessing = false
                        if (thumb != null) {
                            previewDataUrl = thumb.first
                            val secs = thumb.second
                            val durLabel = if (secs > 0L) String.format("%d:%02d", secs / 60, secs % 60) else "clip"
                            selectedVideoLabel = "Video story ($durLabel)"
                        } else {
                            previewDataUrl = ""
                            selectedVideoLabel = "Video clip ready"
                        }
                    }
                }
            }
        }

        val cameraPreviewLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.TakePicturePreview()
        ) { bmp ->
            if (bmp != null) {
                statusError = ""
                statusType = "photo"
                isProcessing = true
                scope.launch {
                    val compressed = withContext(Dispatchers.IO) {
                        CallifyMediaHelper.compressStoryBitmapToDataUrl(bmp)
                    }
                    isProcessing = false
                    if (compressed != null) {
                        previewDataUrl = compressed
                    } else {
                        statusError = "Could not prepare camera photo."
                    }
                }
            }
        }

        AlertDialog(
            onDismissRequest = {
                if (!isProcessing) {
                    previewPlayer.stop()
                    showCreate = false
                }
            },
            title = { Text("Create 24h Story", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    // Story type selector (Text / Photo / Video)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            Triple("text", "Text", Icons.Default.TextFields),
                            Triple("photo", "Photo", Icons.Default.PhotoLibrary),
                            Triple("video", "Video", Icons.Default.Videocam)
                        ).forEach { (key, label, icon) ->
                            FilterChip(
                                selected = statusType == key,
                                onClick = {
                                    statusType = key
                                    statusError = ""
                                },
                                leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                label = { Text(label) }
                            )
                        }
                    }

                    // Live Story Preview Card
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = parseHexColor(selectedBg),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            if (statusType == "photo" && previewBitmap != null) {
                                Image(
                                    bitmap = previewBitmap,
                                    contentDescription = "Story preview",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                if (content.isNotBlank()) {
                                    Surface(
                                        color = Color.Black.copy(alpha = 0.6f),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .align(Alignment.BottomCenter)
                                            .padding(10.dp)
                                    ) {
                                        Text(
                                            text = content,
                                            color = Color.White,
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 2,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            } else if (statusType == "video") {
                                if (previewBitmap != null) {
                                    Image(
                                        bitmap = previewBitmap,
                                        contentDescription = "Video story thumbnail",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(Color.Black.copy(alpha = 0.28f))
                                    )
                                }
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.padding(12.dp)
                                ) {
                                    Icon(
                                        Icons.Default.PlayCircleOutline,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(40.dp)
                                    )
                                    Text(
                                        text = content.ifBlank { selectedVideoLabel.ifBlank { "Pick a video clip" } },
                                        color = Color.White,
                                        style = MaterialTheme.typography.bodySmall,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            } else {
                                Text(
                                    text = content.ifBlank { "Your story preview" },
                                    color = Color.White,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                            if (isProcessing) {
                                LinearProgressIndicator(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .align(Alignment.BottomCenter)
                                )
                            }
                        }
                    }

                    if (statusType == "photo" || statusType == "video") {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            TextButton(
                                onClick = {
                                    val type = if (statusType == "video") {
                                        ActivityResultContracts.PickVisualMedia.VideoOnly
                                    } else {
                                        ActivityResultContracts.PickVisualMedia.ImageOnly
                                    }
                                    mediaPicker.launch(PickVisualMediaRequest(type))
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Gallery")
                            }
                            if (statusType == "photo") {
                                TextButton(
                                    onClick = { cameraPreviewLauncher.launch(null) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Camera")
                                }
                            }
                        }
                    }

                    if (statusType == "video") {
                        Text(
                            text = "Zero-Budget Spark plan: preview frame, duration & caption sync cross-device. Full video streaming requires Firebase Storage (Blaze) or sending via P2P chat.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (statusError.isNotBlank()) {
                        Text(
                            text = statusError,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    OutlinedTextField(
                        value = content,
                        onValueChange = { content = it.take(400) },
                        label = { Text(if (statusType == "photo") "Add caption..." else "Write a story update...") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth().testTag("story_caption_input")
                    )

                    // Free Online Music (Creative Commons — Zero Budget)
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        border = BorderStroke(
                            1.dp,
                            if (selectedMusic != null) MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                            else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showMusicSection = !showMusicSection }
                                    .testTag("story_add_music_toggle")
                            ) {
                                Icon(
                                    Icons.Default.MusicNote,
                                    contentDescription = "Add Music",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = selectedMusic?.let { "Music: ${it.title}" } ?: "Add Free Music (CC)",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (selectedMusic != null) {
                                    IconButton(
                                        onClick = {
                                            previewPlayer.stop()
                                            previewingTrackId = null
                                            selectedMusic = null
                                        }
                                    ) {
                                        Icon(Icons.Default.Close, contentDescription = "Remove music", modifier = Modifier.size(16.dp))
                                    }
                                }
                            }

                            selectedMusic?.let { track ->
                                val maxStart = ((track.durationMs / 1000L) - 5L).coerceAtLeast(1L).toFloat()
                                val clampedStart = musicStartSec.coerceIn(0f, maxStart)
                                val endMs = (clampedStart.toLong() + musicClipSec) * 1000L
                                Text(
                                    text = "${track.artist} • ${track.licenseLabel} • ${StoryMusicService.formatMs(clampedStart.toLong() * 1000L)}–${StoryMusicService.formatMs(minOf(endMs, track.durationMs))}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf(15, 20, 30).forEach { sec ->
                                        FilterChip(
                                            selected = musicClipSec == sec,
                                            onClick = { musicClipSec = sec },
                                            label = { Text("${sec}s") }
                                        )
                                    }
                                }
                                Text("Start Position", style = MaterialTheme.typography.labelSmall)
                                Slider(
                                    value = clampedStart,
                                    onValueChange = { musicStartSec = it },
                                    valueRange = 0f..maxStart,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.VolumeUp, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Volume: ${musicVolumePct.toInt()}%", style = MaterialTheme.typography.labelSmall)
                                }
                                Slider(
                                    value = musicVolumePct,
                                    onValueChange = {
                                        musicVolumePct = it
                                        previewPlayer.setVolume(it / 100f)
                                    },
                                    valueRange = 0f..100f,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                TextButton(
                                    onClick = {
                                        if (previewingTrackId == track.id) {
                                            previewPlayer.stop()
                                            previewingTrackId = null
                                        } else {
                                            previewingTrackId = track.id
                                            previewPlayer.playSegment(
                                                url = track.streamUrl,
                                                startMs = clampedStart.toLong() * 1000L,
                                                endMs = endMs,
                                                volume = musicVolumePct / 100f,
                                                onError = { err ->
                                                    musicSearchError = err
                                                    previewingTrackId = null
                                                }
                                            )
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = if (previewingTrackId == track.id) Icons.Default.Pause else Icons.Default.PlayArrow,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (previewingTrackId == track.id) "Stop Preview" else "Preview Clip")
                                }
                            }

                            if (showMusicSection) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    OutlinedTextField(
                                        value = musicQuery,
                                        onValueChange = { musicQuery = it.take(60) },
                                        placeholder = { Text("Search chill, acoustic, lofi...") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f).testTag("story_music_search_input")
                                    )
                                    IconButton(
                                        enabled = !musicSearching,
                                        onClick = {
                                            musicSearching = true
                                            musicSearchError = ""
                                            scope.launch {
                                                StoryMusicService.searchFreeCreativeCommonsMusic(musicQuery, limit = 6)
                                                    .onSuccess { list ->
                                                        musicResults = list
                                                        if (list.isEmpty()) musicSearchError = "No free CC tracks found. Try another keyword."
                                                    }
                                                    .onFailure { err ->
                                                        musicSearchError = err.message ?: "Music search failed."
                                                    }
                                                musicSearching = false
                                            }
                                        },
                                        modifier = Modifier.testTag("story_music_search_btn")
                                    ) {
                                        if (musicSearching) CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                        else Icon(Icons.Default.Search, contentDescription = "Search music")
                                    }
                                }
                                if (musicSearchError.isNotBlank()) {
                                    Text(musicSearchError, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                                }
                                musicResults.forEach { track ->
                                    val isChosen = selectedMusic?.id == track.id
                                    val isPlaying = previewingTrackId == track.id
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (isChosen) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                selectedMusic = track
                                                musicStartSec = 0f
                                            }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            IconButton(
                                                onClick = {
                                                    if (isPlaying) {
                                                        previewPlayer.stop()
                                                        previewingTrackId = null
                                                    } else {
                                                        previewingTrackId = track.id
                                                        previewPlayer.playSegment(
                                                            url = track.streamUrl,
                                                            startMs = 0L,
                                                            endMs = 15_000L,
                                                            volume = musicVolumePct / 100f,
                                                            onError = { err ->
                                                                musicSearchError = err
                                                                previewingTrackId = null
                                                            }
                                                        )
                                                    }
                                                }
                                            ) {
                                                Icon(
                                                    imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                                    contentDescription = "Preview track",
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(track.title, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text(
                                                    "${track.artist} • ${track.licenseLabel} • ${StoryMusicService.formatMs(track.durationMs)}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                                Text(
                                    text = "Free copyright-safe Creative Commons audio via Internet Archive. Zero API key or subscription required.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CallifyConstants.STATUS_BG_PRESETS.take(6).forEach { hex ->
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(parseHexColor(hex))
                                    .clickable { selectedBg = hex }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CallifyConstants.PRIVACY_OPTIONS.filter { it.first != "nobody" }.forEach { (key, label) ->
                            FilterChip(selected = privacy == key, onClick = { privacy = key }, label = { Text(label) })
                        }
                    }
                }
            },
            confirmButton = {
                val canPost = !isProcessing && when (statusType) {
                    "photo" -> previewDataUrl.isNotBlank()
                    "video" -> content.isNotBlank() || selectedVideoLabel.isNotBlank()
                    else -> content.isNotBlank()
                }
                Button(
                    enabled = canPost,
                    onClick = {
                        previewPlayer.stop()
                        val finalContent = when (statusType) {
                            "photo" -> content.trim().ifBlank { "Photo story" }
                            "video" -> content.trim().ifBlank { selectedVideoLabel }
                            else -> content.trim()
                        }
                        val selection = selectedMusic?.let { track ->
                            val startMs = (musicStartSec.toLong().coerceAtLeast(0L)) * 1000L
                            val endMs = minOf(startMs + musicClipSec * 1000L, track.durationMs.coerceAtLeast(startMs + 1000L))
                            StoryMusicSelection(
                                track = track,
                                startMs = startMs,
                                endMs = endMs,
                                volumePct = musicVolumePct.toLong().coerceIn(0L, 100L)
                            )
                        }
                        val captionVal = if (statusType == "photo" || statusType == "video") content.trim() else ""
                        val mediaVal = if (statusType == "photo" || statusType == "video") previewDataUrl else ""
                        if (onCreateStatusWithMusic != null) {
                            onCreateStatusWithMusic(statusType, finalContent, selectedBg, privacy, captionVal, mediaVal, selection)
                        } else {
                            onCreateStatus(statusType, finalContent, selectedBg, privacy, captionVal, mediaVal)
                        }
                        showCreate = false
                    },
                    modifier = Modifier.testTag("story_post_button")
                ) { Text("Post") }
            },
            dismissButton = {
                TextButton(
                    enabled = !isProcessing,
                    onClick = {
                        previewPlayer.stop()
                        showCreate = false
                    }
                ) { Text("Cancel") }
            }
        )
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            title = { Text("Story Privacy Settings") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CallifyConstants.PRIVACY_OPTIONS.forEach { (key, label) ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (defaultPrivacy == key) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth().clickable {
                                defaultPrivacy = key
                                AppearanceStore.setStoryPrivacyDefault(context, key)
                                showPrivacyDialog = false
                            }
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (defaultPrivacy == key) FontWeight.Bold else FontWeight.Normal,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { showPrivacyDialog = false }) { Text("Close") } }
        )
    }

    viewerStories?.let { list ->
        StoryViewerOverlay(
            stories = list,
            currentUserId = currentUserId,
            directory = directory,
            mutedStatusOwners = mutedStatusOwners,
            defaultPrivacy = defaultPrivacy,
            onMarkViewed = { st -> onViewOrReact(st, false) },
            onToggleReact = { st -> onViewOrReact(st, true) },
            onSendReply = { st, replyText -> onReplyToStory(st, replyText) },
            onDeleteStory = onDeleteStatus,
            onToggleMuteOwner = onToggleMuteOwner,
            onChangePrivacy = { p ->
                defaultPrivacy = p
                AppearanceStore.setStoryPrivacyDefault(context, p)
            },
            onOpenProfile = onOpenProfile,
            onDismiss = { viewerStories = null }
        )
    }

    if (showUpdateCenterDialog) {
        SmartUpdateCenterDialog(
            updateManager = updateManager,
            onDismiss = { showUpdateCenterDialog = false }
        )
    }
}
