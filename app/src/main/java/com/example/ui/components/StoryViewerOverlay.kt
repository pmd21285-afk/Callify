package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.Image
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.graphics.asImageBitmap
import coil.compose.AsyncImage
import com.example.data.CallifyConstants
import com.example.data.CallifyIdentityResolver
import com.example.data.DirectoryEntry
import com.example.data.StatusUpdate
import com.example.ui.theme.AdminGold
import com.example.ui.theme.CallifyEmerald
import com.example.util.CallifyMediaHelper
import com.example.util.StoryMusicPlayer
import kotlinx.coroutines.delay

/**
 * Full-screen WhatsApp-style Story Viewer with segmented progress bars, tap left/right navigation,
 * hold-to-pause, quick emoji reactions, Reply bar, Viewers list, Privacy menu, and Delete own story.
 */
@Composable
fun StoryViewerOverlay(
    stories: List<StatusUpdate>,
    initialIndex: Int = 0,
    currentUserId: String,
    directory: List<DirectoryEntry>,
    mutedStatusOwners: List<String>,
    defaultPrivacy: String,
    onMarkViewed: (StatusUpdate) -> Unit,
    onToggleReact: (StatusUpdate) -> Unit,
    onSendReply: (StatusUpdate, String) -> Unit,
    onDeleteStory: (String) -> Unit,
    onToggleMuteOwner: (String) -> Unit,
    onChangePrivacy: (String) -> Unit,
    onOpenProfile: (String) -> Unit,
    onDismiss: () -> Unit
) {
    if (stories.isEmpty()) {
        onDismiss()
        return
    }
    var currentIndex by remember(stories) { mutableIntStateOf(initialIndex.coerceIn(0, stories.lastIndex)) }
    var progress by remember(currentIndex) { mutableFloatStateOf(0f) }
    var isPaused by remember { mutableStateOf(false) }
    var replyDraft by remember { mutableStateOf("") }
    var showMenu by remember { mutableStateOf(false) }
    var showViewers by remember { mutableStateOf(false) }
    var showPrivacy by remember { mutableStateOf(false) }
    var reactionBurst by remember { mutableStateOf<String?>(null) }

    val story = stories.getOrElse(currentIndex) { stories.first() }
    val isMine = story.ownerId == currentUserId
    val liked = currentUserId in story.reactedBy
    val isMuted = story.ownerId in mutedStatusOwners
    val context = LocalContext.current
    val directoryByUid = remember(directory) { directory.associateBy { it.userId } }
    val resolvedOwnerName = remember(story, isMine, directoryByUid) {
        when {
            isMine -> "My Status"
            else -> CallifyIdentityResolver.resolveStoryOwnerName(story, directoryByUid)
        }
    }
    val resolvedOwnerAvatar = remember(story, directoryByUid) {
        CallifyIdentityResolver.resolveStoryOwnerAvatar(story, directoryByUid)
    }

    var isMusicMuted by remember { mutableStateOf(false) }
    var musicError by remember(story.id) { mutableStateOf("") }
    val musicPlayer = remember { StoryMusicPlayer() }

    DisposableEffect(Unit) {
        onDispose { musicPlayer.stop() }
    }

    LaunchedEffect(story.id, story.musicUrl) {
        musicError = ""
        if (story.musicUrl.isNotBlank()) {
            val vol = if (isMusicMuted) 0f else (story.musicVolumePct.coerceIn(0L, 100L) / 100f)
            musicPlayer.playSegment(
                url = story.musicUrl,
                startMs = story.musicStartMs,
                endMs = story.musicEndMs,
                volume = vol,
                onError = { err -> musicError = err }
            )
        } else {
            musicPlayer.stop()
        }
    }

    LaunchedEffect(isMusicMuted, story.musicVolumePct) {
        val vol = if (isMusicMuted) 0f else (story.musicVolumePct.coerceIn(0L, 100L) / 100f)
        musicPlayer.setVolume(vol)
    }

    LaunchedEffect(isPaused, showMenu, showViewers, showPrivacy) {
        musicPlayer.setPaused(isPaused || showMenu || showViewers || showPrivacy)
    }

    LaunchedEffect(story.id) {
        onMarkViewed(story)
        progress = 0f
    }

    LaunchedEffect(reactionBurst) {
        if (reactionBurst != null) {
            delay(900L)
            reactionBurst = null
        }
    }

    // Auto-advance segmented progress bar every 6 seconds unless paused or typing/viewing sheet
    LaunchedEffect(currentIndex, isPaused, showMenu, showViewers, showPrivacy, replyDraft.isNotEmpty()) {
        if (isPaused || showMenu || showViewers || showPrivacy || replyDraft.isNotEmpty()) return@LaunchedEffect
        val durationMs = 6000L
        val tickMs = 50L
        while (progress < 1f) {
            delay(tickMs)
            progress = (progress + tickMs.toFloat() / durationMs.toFloat()).coerceAtMost(1f)
        }
        if (currentIndex < stories.lastIndex) {
            currentIndex += 1
        } else {
            onDismiss()
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        BackHandler { onDismiss() }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
        ) {
            // Story background / photo / video preview
            val photoSource = when {
                story.mediaDataUrl.isNotBlank() -> story.mediaDataUrl
                CallifyMediaHelper.isRenderableImageRef(story.content) -> story.content
                else -> ""
            }
            val decodedPhoto = remember(photoSource) {
                if (CallifyMediaHelper.isDataImageUrl(photoSource)) {
                    CallifyMediaHelper.decodeDataUrlBitmap(photoSource)?.asImageBitmap()
                } else null
            }
            val looksLikeImage = story.statusType == "photo" && photoSource.isNotBlank()
            val captionText = story.caption.ifBlank {
                if (looksLikeImage && story.content == photoSource) ""
                else if (looksLikeImage && !story.content.startsWith("Shared photo:")) story.content
                else ""
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                parseHexColor(story.bgHex).copy(alpha = 0.85f),
                                parseHexColor(story.bgHex),
                                Color(0xFF0A0F12)
                            )
                        )
                    )
                    .pointerInput(currentIndex, stories.size) {
                        detectTapGestures(
                            onPress = {
                                isPaused = true
                                tryAwaitRelease()
                                isPaused = false
                            },
                            onTap = { offset ->
                                if (offset.x < size.width * 0.33f) {
                                    if (currentIndex > 0) {
                                        currentIndex -= 1
                                    } else {
                                        progress = 0f
                                    }
                                } else {
                                    if (currentIndex < stories.lastIndex) {
                                        currentIndex += 1
                                    } else {
                                        onDismiss()
                                    }
                                }
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                if (looksLikeImage && decodedPhoto != null) {
                    Image(
                        bitmap = decodedPhoto,
                        contentDescription = captionText.ifBlank { "Story photo" },
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                } else if (looksLikeImage) {
                    AsyncImage(
                        model = photoSource,
                        contentDescription = captionText.ifBlank { "Story photo" },
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    if (story.statusType == "video" && decodedPhoto != null) {
                        Image(
                            bitmap = decodedPhoto,
                            contentDescription = captionText.ifBlank { "Video story preview" },
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.36f))
                        )
                    }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.padding(horizontal = 28.dp)
                    ) {
                        if (story.isOfficial && story.officialCategory.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = AdminGold.copy(alpha = 0.22f)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Verified,
                                        contentDescription = "Official update",
                                        tint = AdminGold,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = story.officialCategory,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = AdminGold,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                        if (story.statusType == "video") {
                            Icon(
                                Icons.Default.PlayCircleOutline,
                                contentDescription = "Video story",
                                tint = Color.White.copy(alpha = 0.9f),
                                modifier = Modifier.size(64.dp)
                            )
                        }
                        Text(
                            text = if (looksLikeImage) captionText else story.content,
                            style = MaterialTheme.typography.headlineMedium,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        if (story.statusType == "video") {
                            Text(
                                text = if (decodedPhoto != null) {
                                    "VIDEO STORY • PREVIEW FRAME (Spark Free Plan — send full video in P2P chat)"
                                } else {
                                    "VIDEO STORY • CAPTION NOTICE (Spark Free Plan)"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.80f),
                                textAlign = TextAlign.Center
                            )
                        } else {
                            Text(
                                text = if (story.isOfficial) "OFFICIAL CALLIFY UPDATE" else story.statusType.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (story.isOfficial) AdminGold else Color.White.copy(alpha = 0.72f),
                                letterSpacing = 1.5.sp
                            )
                        }
                    }
                }

                // Caption bar overlay on photo stories
                if (looksLikeImage && captionText.isNotBlank()) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.62f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(start = 18.dp, end = 18.dp, bottom = 88.dp)
                    ) {
                        Text(
                            text = captionText,
                            color = Color.White,
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                }

                // Quick emoji reaction burst animation
                if (reactionBurst != null) {
                    Text(
                        text = reactionBurst!!,
                        fontSize = 72.sp,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
            }

            // Top gradient scrim for header readability
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(116.dp)
                    .align(Alignment.TopCenter)
                    .background(
                        Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent))
                    )
            )

            // Segmented progress bars + Header
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 10.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    stories.forEachIndexed { idx, _ ->
                        val segmentProgress = when {
                            idx < currentIndex -> 1f
                            idx == currentIndex -> progress
                            else -> 0f
                        }
                        LinearProgressIndicator(
                            progress = { segmentProgress },
                            color = Color.White,
                            trackColor = Color.White.copy(alpha = 0.35f),
                            modifier = Modifier
                                .weight(1f)
                                .height(3.dp)
                                .clip(RoundedCornerShape(2.dp))
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onDismiss, modifier = Modifier.testTag("story_viewer_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Close story", tint = Color.White)
                    }
                    UserAvatar(
                        name = resolvedOwnerName,
                        photoUrl = resolvedOwnerAvatar,
                        size = 40.dp,
                        ringColor = if (story.isOfficial) AdminGold else CallifyEmerald,
                        modifier = Modifier.clickable {
                            if (!story.isOfficial) {
                                onDismiss()
                                onOpenProfile(story.ownerId)
                            }
                        }
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = resolvedOwnerName,
                                color = Color.White,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            if (story.isOfficial) {
                                Icon(
                                    Icons.Default.Verified,
                                    contentDescription = "Official Callify Update",
                                    tint = AdminGold,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        Text(
                            text = buildString {
                                append(formatShortTime(story.createdAt).ifBlank { "Just now" })
                                if (story.isOfficial && story.officialCategory.isNotBlank()) {
                                    append(" • ${story.officialCategory}")
                                }
                            },
                            color = Color.White.copy(alpha = 0.8f),
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                    if (story.musicUrl.isNotBlank()) {
                        IconButton(onClick = { isMusicMuted = !isMusicMuted }, modifier = Modifier.testTag("story_music_mute_btn")) {
                            Icon(
                                imageVector = if (isMusicMuted) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
                                contentDescription = if (isMusicMuted) "Unmute story music" else "Mute story music",
                                tint = Color.White
                            )
                        }
                    }
                    Box {
                        IconButton(onClick = { showMenu = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = "Story options", tint = Color.White)
                        }
                        DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                            if (isMine) {
                                DropdownMenuItem(
                                    text = { Text("Who viewed (${story.viewerUids.size})") },
                                    leadingIcon = { Icon(Icons.Default.Visibility, null) },
                                    onClick = { showMenu = false; showViewers = true }
                                )
                                DropdownMenuItem(
                                    text = { Text("Story privacy") },
                                    leadingIcon = { Icon(Icons.Default.Lock, null) },
                                    onClick = { showMenu = false; showPrivacy = true }
                                )
                                DropdownMenuItem(
                                    text = { Text("Delete story", color = MaterialTheme.colorScheme.error) },
                                    leadingIcon = { Icon(Icons.Default.Delete, null, tint = MaterialTheme.colorScheme.error) },
                                    onClick = {
                                        showMenu = false
                                        onDeleteStory(story.id)
                                        onDismiss()
                                    }
                                )
                            } else {
                                DropdownMenuItem(
                                    text = { Text(if (isMuted) "Unmute updates" else "Mute updates") },
                                    leadingIcon = { Icon(Icons.Default.VolumeOff, null) },
                                    onClick = {
                                        showMenu = false
                                        onToggleMuteOwner(story.ownerId)
                                        onDismiss()
                                    }
                                )
                            }
                        }
                    }
                }

                if (story.musicUrl.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = Color.Black.copy(alpha = 0.56f),
                        modifier = Modifier.padding(start = 48.dp, end = 12.dp).testTag("story_music_pill")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.MusicNote,
                                contentDescription = "Story music",
                                tint = CallifyEmerald,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = buildString {
                                    append(story.musicTitle.ifBlank { "Background Music" })
                                    if (story.musicArtist.isNotBlank()) append(" • ${story.musicArtist}")
                                    if (story.musicLicense.isNotBlank()) append(" (${story.musicLicense})")
                                    if (musicError.isNotBlank()) append(" • Offline")
                                },
                                color = Color.White,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // Bottom gradient scrim + Own viewers bar OR WhatsApp-style Reply + Quick Reactions + Heart
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f)))
                    )
                    .padding(horizontal = 12.dp, vertical = 14.dp)
            ) {
                if (isMine) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(24.dp))
                            .background(Color.White.copy(alpha = 0.14f))
                            .clickable { showViewers = true }
                            .padding(horizontal = 18.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Visibility, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "${story.viewerUids.size} views • ${story.reactionCount} reactions",
                            color = Color.White,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(26.dp),
                            color = Color(0xFF1F2C30).copy(alpha = 0.92f),
                            modifier = Modifier.weight(1f)
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                                    if (replyDraft.isEmpty()) {
                                        Text("Reply", color = Color(0xFFB7C4C7), style = MaterialTheme.typography.bodyMedium)
                                    }
                                    BasicTextField(
                                        value = replyDraft,
                                        onValueChange = { replyDraft = it.take(300) },
                                        textStyle = TextStyle(color = Color.White, fontSize = 15.sp),
                                        cursorBrush = SolidColor(CallifyEmerald),
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth().testTag("story_reply_input")
                                    )
                                }
                                if (replyDraft.isNotBlank()) {
                                    IconButton(
                                        onClick = {
                                            val text = replyDraft.trim()
                                            replyDraft = ""
                                            onSendReply(story, text)
                                        }
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send reply", tint = CallifyEmerald)
                                    }
                                } else {
                                    // Quick reactions matching screenshot (😢 👍)
                                    listOf("😢", "👍").forEach { emoji ->
                                        Text(
                                            text = emoji,
                                            fontSize = 22.sp,
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .clickable {
                                                    reactionBurst = emoji
                                                    onSendReply(story, emoji)
                                                }
                                                .padding(horizontal = 6.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // Heart reaction button matching screenshot
                        Surface(
                            shape = CircleShape,
                            color = Color(0xFF1F2C30).copy(alpha = 0.92f),
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable {
                                    onToggleReact(story)
                                    if (!liked) reactionBurst = "❤️"
                                }
                                .testTag("story_heart_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (liked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                    contentDescription = "Like story",
                                    tint = if (liked) Color(0xFFEF4444) else Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showViewers) {
        AlertDialog(
            onDismissRequest = { showViewers = false },
            title = { Text("Viewed by ${story.viewerUids.size}") },
            text = {
                if (story.viewerUids.isEmpty()) {
                    Text("No views yet.", style = MaterialTheme.typography.bodyMedium)
                } else {
                    LazyColumn(modifier = Modifier.fillMaxHeight(0.4f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(story.viewerUids, key = { it }) { vUid ->
                            val person = directory.firstOrNull { it.userId == vUid }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                UserAvatar(
                                    name = person?.displayName?.ifBlank { "Callify User" } ?: "Callify User",
                                    photoUrl = person?.photoUrl ?: "",
                                    size = 38.dp
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = if (vUid == currentUserId) "You" else person?.displayName?.ifBlank { "@${person.username}" } ?: "Callify User",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showViewers = false }) { Text("Close") }
            }
        )
    }

    if (showPrivacy) {
        AlertDialog(
            onDismissRequest = { showPrivacy = false },
            title = { Text("Story Privacy") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CallifyConstants.PRIVACY_OPTIONS.forEach { (key, label) ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (defaultPrivacy == key) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth().clickable {
                                onChangePrivacy(key)
                                showPrivacy = false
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
            dismissButton = {
                TextButton(onClick = { showPrivacy = false }) { Text("Cancel") }
            }
        )
    }
}
