package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import com.example.data.DirectoryEntry
import com.example.data.FriendRequest
import com.example.ui.components.UserAvatar
import com.example.ui.components.formatShortTime
import com.example.util.QrCodeUtil

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UserProfileScreen(
    targetUserId: String,
    cachedEntry: DirectoryEntry?,
    currentUserId: String,
    isSavedContact: Boolean,
    isBlocked: Boolean,
    isBn: Boolean,
    onLoadEntry: suspend (String) -> DirectoryEntry?,
    onBack: () -> Unit,
    onMessage: (DirectoryEntry) -> Unit,
    onAudioCall: (DirectoryEntry) -> Unit,
    onVideoCall: (DirectoryEntry) -> Unit,
    onSaveContact: (DirectoryEntry) -> Unit,
    onToggleBlock: (DirectoryEntry, Boolean) -> Unit,
    onReportUser: (targetUid: String, reason: String, details: String) -> Unit,
    onNotify: (String) -> Unit,
    friendRequest: FriendRequest? = null,
    qrVerifiedStatus: String = "", // "verified", "invalid_token", or ""
    onSendFriendRequest: ((DirectoryEntry) -> Unit)? = null,
    onAcceptFriendRequest: ((FriendRequest) -> Unit)? = null,
    onRejectFriendRequest: ((FriendRequest) -> Unit)? = null,
    onCancelFriendRequest: ((FriendRequest) -> Unit)? = null
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val isSelf = targetUserId == currentUserId

    var entry by remember(targetUserId, cachedEntry) { mutableStateOf(cachedEntry) }
    var isLoading by remember(targetUserId) { mutableStateOf(cachedEntry == null) }
    var loadError by remember(targetUserId) { mutableStateOf<String?>(null) }
    var showReportDialog by remember { mutableStateOf(false) }

    LaunchedEffect(targetUserId) {
        if (cachedEntry != null) {
            entry = cachedEntry
            isLoading = false
        }
        val fresh = onLoadEntry(targetUserId)
        if (fresh != null) {
            entry = fresh
            loadError = null
        } else if (entry == null) {
            loadError = if (isBn) "প্রোফাইল খুঁজে পাওয়া যায়নি।" else "Profile not found."
        }
        isLoading = false
    }

    val copyText: (String, String) -> Unit = { label, value ->
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, value))
        onNotify(if (isBn) "$label কপি হয়েছে" else "$label copied")
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                ),
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("user_profile_back")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    Text(
                        text = if (isSelf) {
                            if (isBn) "আমার প্রোফাইল" else "My Profile"
                        } else {
                            if (isBn) "প্রোফাইল" else "Profile"
                        },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.TopCenter
        ) {
            when {
                isLoading && entry == null -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                entry == null -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(32.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            Icons.Default.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = loadError ?: if (isBn) "প্রোফাইল পাওয়া যায়নি" else "Profile unavailable",
                            style = MaterialTheme.typography.titleMedium,
                            textAlign = TextAlign.Center
                        )
                    }
                }
                else -> {
                    val profile = com.example.data.CallifyIdentityResolver.sanitizePublicDirectoryEntry(entry!!)
                    val isOnline = profile.presence == "online"
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 560.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // Hero Identity Card
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(
                                                MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                                Color.Transparent
                                            )
                                        )
                                    )
                                    .padding(horizontal = 20.dp, vertical = 24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                UserAvatar(
                                    name = profile.displayName.ifBlank { "Callify User" },
                                    photoUrl = profile.photoUrl,
                                    size = 96.dp,
                                    online = isOnline
                                )
                                Spacer(Modifier.height(14.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        text = profile.displayName.ifBlank { "Callify User" },
                                        style = MaterialTheme.typography.headlineSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Icon(
                                        Icons.Default.Verified,
                                        contentDescription = "Verified Callify Account",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                                    modifier = Modifier
                                        .clickable {
                                            copyText(
                                                if (isBn) "Callify ID" else "Callify ID",
                                                "@${profile.username}"
                                            )
                                        }
                                        .testTag("user_profile_copy_username")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "@${profile.username.ifBlank { targetUserId.take(10) }}",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Icon(
                                            Icons.Default.ContentCopy,
                                            contentDescription = "Copy ID",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = when {
                                        isOnline -> if (isBn) "● অনলাইনে আছেন" else "● Online"
                                        profile.lastSeenAt != null -> {
                                            val t = formatShortTime(profile.lastSeenAt)
                                            if (isBn) "সর্বশেষ দেখা: $t" else "Last seen $t"
                                        }
                                        else -> if (isBn) "অফলাইন" else "Offline"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isOnline) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                if (!isSelf && qrVerifiedStatus.isNotBlank()) {
                                    Spacer(Modifier.height(10.dp))
                                    val isVerified = qrVerifiedStatus == "verified"
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (isVerified) {
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                        } else {
                                            MaterialTheme.colorScheme.errorContainer
                                        },
                                        modifier = Modifier.testTag("user_profile_qr_status")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (isVerified) Icons.Default.Verified else Icons.Default.Warning,
                                                contentDescription = null,
                                                tint = if (isVerified) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onErrorContainer,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Text(
                                                text = if (isVerified) {
                                                    if (isBn) "Callify QR দ্বারা যাচাইকৃত" else "Verified via Callify QR"
                                                } else {
                                                    if (isBn) "QR টোকেনের মেয়াদ শেষ — নতুন QR স্ক্যান করুন" else "QR token expired — ask for latest QR"
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (isVerified) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onErrorContainer
                                            )
                                        }
                                    }
                                }

                                if (!isSelf) {
                                    Spacer(Modifier.height(16.dp))
                                    if (!isBlocked && onSendFriendRequest != null) {
                                        val req = friendRequest
                                        when {
                                            req?.status == "accepted" -> {
                                                Surface(
                                                    shape = RoundedCornerShape(14.dp),
                                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .testTag("user_profile_friends_badge")
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(vertical = 10.dp),
                                                        horizontalArrangement = Arrangement.Center,
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Icon(
                                                            Icons.Default.Check,
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme.primary,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                        Spacer(Modifier.width(6.dp))
                                                        Text(
                                                            text = if (isBn) "বন্ধু (Connected)" else "Friends",
                                                            style = MaterialTheme.typography.labelLarge,
                                                            fontWeight = FontWeight.Bold,
                                                            color = MaterialTheme.colorScheme.primary
                                                        )
                                                    }
                                                }
                                            }
                                            req?.status == "pending" && req.toUid == currentUserId -> {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                                ) {
                                                    Button(
                                                        onClick = { onAcceptFriendRequest?.invoke(req) },
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .testTag("user_profile_accept_friend_btn")
                                                    ) {
                                                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                                        Spacer(Modifier.width(6.dp))
                                                        Text(if (isBn) "গ্রহণ করুন" else "Accept")
                                                    }
                                                    OutlinedButton(
                                                        onClick = { onRejectFriendRequest?.invoke(req) },
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .testTag("user_profile_reject_friend_btn")
                                                    ) {
                                                        Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                                        Spacer(Modifier.width(6.dp))
                                                        Text(if (isBn) "প্রত্যাখ্যান" else "Decline")
                                                    }
                                                }
                                            }
                                            req?.status == "pending" && req.fromUid == currentUserId -> {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Surface(
                                                        shape = RoundedCornerShape(14.dp),
                                                        color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.2f),
                                                        modifier = Modifier.weight(1f)
                                                    ) {
                                                        Row(
                                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                                                            horizontalArrangement = Arrangement.Center,
                                                            verticalAlignment = Alignment.CenterVertically
                                                        ) {
                                                            Icon(
                                                                Icons.Default.HourglassTop,
                                                                contentDescription = null,
                                                                tint = MaterialTheme.colorScheme.primary,
                                                                modifier = Modifier.size(16.dp)
                                                            )
                                                            Spacer(Modifier.width(6.dp))
                                                            Text(
                                                                text = if (isBn) "অনুরোধ পাঠানো হয়েছে" else "Request Pending",
                                                                style = MaterialTheme.typography.labelLarge,
                                                                color = MaterialTheme.colorScheme.primary,
                                                                fontWeight = FontWeight.SemiBold,
                                                                maxLines = 1
                                                            )
                                                        }
                                                    }
                                                    OutlinedButton(
                                                        onClick = { onCancelFriendRequest?.invoke(req) },
                                                        modifier = Modifier.testTag("user_profile_cancel_friend_btn")
                                                    ) {
                                                        Text(if (isBn) "বাতিল" else "Cancel")
                                                    }
                                                }
                                            }
                                            else -> {
                                                Button(
                                                    onClick = { onSendFriendRequest(profile) },
                                                    enabled = qrVerifiedStatus != "invalid_token",
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .testTag("user_profile_add_friend_btn")
                                                ) {
                                                    Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                                    Spacer(Modifier.width(8.dp))
                                                    Text(
                                                        if (isBn) "বন্ধু অনুরোধ পাঠান" else "Add Friend / Send Request",
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }
                                        }
                                        Spacer(Modifier.height(14.dp))
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceEvenly
                                    ) {
                                        ProfileQuickAction(
                                            icon = Icons.Default.ChatBubble,
                                            label = if (isBn) "মেসেজ" else "Message",
                                            containerColor = MaterialTheme.colorScheme.primary,
                                            contentColor = MaterialTheme.colorScheme.onPrimary,
                                            testTag = "user_profile_message_button",
                                            onClick = { onMessage(profile) }
                                        )
                                        ProfileQuickAction(
                                            icon = Icons.Default.Call,
                                            label = if (isBn) "অডিও" else "Audio",
                                            containerColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.22f),
                                            contentColor = MaterialTheme.colorScheme.primary,
                                            testTag = "user_profile_audio_button",
                                            onClick = { onAudioCall(profile) }
                                        )
                                        ProfileQuickAction(
                                            icon = Icons.Default.Videocam,
                                            label = if (isBn) "ভিডিও" else "Video",
                                            containerColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.22f),
                                            contentColor = MaterialTheme.colorScheme.primary,
                                            testTag = "user_profile_video_button",
                                            onClick = { onVideoCall(profile) }
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(14.dp))

                        // About & Details Card
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text(
                                    text = if (isBn) "বায়ো / সম্পর্কে" else "About",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = profile.bio.ifBlank {
                                        if (isBn) "Hey there! I am using Callify." else "Hey there! I am using Callify."
                                    },
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )

                                if (profile.phone.isNotBlank()) {
                                    HorizontalDivider(
                                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                                        modifier = Modifier.padding(vertical = 12.dp)
                                    )
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                val cleaned = profile.phone.filter { it.isDigit() || it == '+' }
                                                try {
                                                    context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$cleaned")))
                                                } catch (_: Exception) {
                                                    copyText(if (isBn) "ফোন নাম্বার" else "Phone", profile.phone)
                                                }
                                            },
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            Icons.Default.Phone,
                                            contentDescription = "Phone number",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = profile.phone,
                                                style = MaterialTheme.typography.bodyLarge,
                                                fontWeight = FontWeight.Medium
                                            )
                                            Text(
                                                text = if (isBn) "ডায়াল করতে ট্যাপ করুন" else "Tap to dial",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }

                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                                    modifier = Modifier.padding(vertical = 12.dp)
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            copyText(if (isBn) "ইউজার আইডি" else "User ID", profile.userId.ifBlank { targetUserId })
                                        },
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Default.ContentCopy,
                                        contentDescription = "Copy User ID",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (isBn) "Callify ইউজার আইডি" else "Callify User ID",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = profile.userId.ifBlank { targetUserId },
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                if (profile.username.isNotBlank()) {
                                    HorizontalDivider(
                                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                                        modifier = Modifier.padding(vertical = 12.dp)
                                    )
                                    val publicProfileUrl = QrCodeUtil.buildPublicProfileUrl(profile.username)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                copyText(
                                                    if (isBn) "প্রোফাইল লিঙ্ক" else "Profile link",
                                                    publicProfileUrl
                                                )
                                            }
                                            .testTag("user_profile_copy_link"),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            Icons.Default.Link,
                                            contentDescription = "Copy Profile Link",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = if (isBn) "পাবলিক প্রোফাইল লিঙ্ক" else "Public Profile Link",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                text = publicProfileUrl,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.primary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (!isSelf) {
                            Spacer(Modifier.height(14.dp))
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column {
                                    ProfileActionRow(
                                        icon = if (isSavedContact) Icons.Default.Check else Icons.Default.PersonAdd,
                                        label = if (isSavedContact) {
                                            if (isBn) "কনট্যাক্টে সেভ করা আছে" else "Saved in contacts"
                                        } else {
                                            if (isBn) "বন্ধু / কনট্যাক্টে যোগ করুন" else "Add to contacts"
                                        },
                                        tint = MaterialTheme.colorScheme.primary,
                                        enabled = !isSavedContact,
                                        testTag = "user_profile_save_contact",
                                        onClick = { onSaveContact(profile) }
                                    )
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                                    ProfileActionRow(
                                        icon = Icons.Default.Block,
                                        label = if (isBlocked) {
                                            if (isBn) "আনব্লক করুন" else "Unblock user"
                                        } else {
                                            if (isBn) "ব্লক করুন" else "Block user"
                                        },
                                        tint = MaterialTheme.colorScheme.error,
                                        testTag = "user_profile_block_button",
                                        onClick = { onToggleBlock(profile, isBlocked) }
                                    )
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                                    ProfileActionRow(
                                        icon = Icons.Default.Flag,
                                        label = if (isBn) "রিপোর্ট করুন" else "Report user",
                                        tint = MaterialTheme.colorScheme.error,
                                        testTag = "user_profile_report_button",
                                        onClick = { showReportDialog = true }
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(24.dp))
                    }
                }
            }
        }
    }

    if (showReportDialog) {
        var reason by remember { mutableStateOf("") }
        var details by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showReportDialog = false },
            title = { Text(if (isBn) "ইউজার রিপোর্ট করুন" else "Report User") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text(if (isBn) "কারণ" else "Reason") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = details,
                        onValueChange = { details = it },
                        label = { Text(if (isBn) "বিস্তারিত (ঐচ্ছিক)" else "Details (optional)") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = reason.trim().length >= 2,
                    onClick = {
                        onReportUser(targetUserId, reason.trim(), details.trim())
                        showReportDialog = false
                    }
                ) {
                    Text(if (isBn) "সাবমিট" else "Submit")
                }
            },
            dismissButton = {
                TextButton(onClick = { showReportDialog = false }) {
                    Text(if (isBn) "বাতিল" else "Cancel")
                }
            }
        )
    }
}

@Composable
private fun ProfileQuickAction(
    icon: ImageVector,
    label: String,
    containerColor: Color,
    contentColor: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .testTag(testTag)
    ) {
        Box(
            modifier = Modifier
                .size(50.dp)
                .clip(CircleShape)
                .background(containerColor),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = label, tint = contentColor, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun ProfileActionRow(
    icon: ImageVector,
    label: String,
    tint: Color,
    enabled: Boolean = true,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 15.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(14.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = if (enabled) tint else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.Medium
        )
    }
}
