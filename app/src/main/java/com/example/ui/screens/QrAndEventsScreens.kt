package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.CallifyRepository
import com.example.data.Chat
import com.example.data.DirectoryEntry
import com.example.data.Message
import com.example.ui.components.EmeraldIconBadge
import com.example.ui.components.EmptyStatePanel
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.People
import androidx.compose.material3.OutlinedButton
import com.example.data.FriendRequest
import com.example.ui.components.QrProfileMatrix
import com.example.ui.components.UserAvatar
import com.example.ui.components.generateQrBitmap
import com.example.util.ParsedCallifyQr
import com.example.util.QrCodeUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QrCodeFullScreen(
    displayName: String,
    username: String,
    currentUserId: String,
    isBn: Boolean,
    directory: List<DirectoryEntry> = emptyList(),
    friendRequests: List<FriendRequest> = emptyList(),
    onOpenProfile: (String) -> Unit = {},
    onAddContact: (DirectoryEntry) -> Unit = {},
    onSendFriendRequest: (DirectoryEntry, String) -> Unit = { entry, _ -> onAddContact(entry) },
    onAcceptFriendRequest: (FriendRequest) -> Unit = {},
    onRejectFriendRequest: (FriendRequest) -> Unit = {},
    onCancelFriendRequest: (FriendRequest) -> Unit = {},
    onSyncQrTokenHash: (String) -> Unit = {},
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val handle = username.ifBlank { currentUserId.take(12) }
    var qrToken by remember(currentUserId) { mutableStateOf(QrCodeUtil.getOrCreateToken(context, currentUserId)) }
    val qrPayload = remember(handle, qrToken) { QrCodeUtil.buildSmartQrPayload(handle, qrToken) }
    val publicProfileUrl = remember(handle) { QrCodeUtil.buildPublicProfileUrl(handle) }

    LaunchedEffect(qrToken) {
        onSyncQrTokenHash(qrToken)
    }

    val incomingPending = remember(friendRequests, currentUserId) {
        friendRequests.filter { it.status == "pending" && it.toUid == currentUserId }
    }
    val outgoingPending = remember(friendRequests, currentUserId) {
        friendRequests.filter { it.status == "pending" && it.fromUid == currentUserId }
    }
    val acceptedFriends = remember(friendRequests) {
        friendRequests.filter { it.status == "accepted" }
    }

    var activeTab by remember { mutableIntStateOf(0) } // 0 = My QR, 1 = Scan QR, 2 = Requests
    var scanError by remember { mutableStateOf("") }
    var scannedResult by remember { mutableStateOf<ParsedCallifyQr?>(null) }
    var manualInput by remember { mutableStateOf("") }
    var isDecoding by remember { mutableStateOf(false) }

    fun handleRawQr(raw: String?) {
        if (raw.isNullOrBlank()) {
            scannedResult = null
            scanError = if (isBn) "ছবিতে কোনো QR কোড পাওয়া যায়নি।" else "No QR code detected in the image."
            return
        }
        val parsed = QrCodeUtil.parseAndValidatePayload(raw)
        if (parsed == null) {
            scannedResult = null
            scanError = if (isBn) "অবৈধ Callify QR কোড। সঠিক QR স্ক্যান করুন।" else "Invalid Callify QR code. Please scan a valid Callify profile QR."
        } else {
            scanError = ""
            scannedResult = parsed
        }
    }

    val galleryScanLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            isDecoding = true
            scanError = ""
            scope.launch {
                val decoded = withContext(Dispatchers.IO) { QrCodeUtil.decodeFromUri(context, uri) }
                isDecoding = false
                handleRawQr(decoded)
            }
        }
    }

    val cameraScanLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bmp ->
        if (bmp != null) {
            isDecoding = true
            scanError = ""
            scope.launch {
                val decoded = withContext(Dispatchers.IO) { QrCodeUtil.decodeFromBitmap(bmp) }
                isDecoding = false
                handleRawQr(decoded)
            }
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("qr_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    Text(
                        if (isBn) "QR কোড ও স্ক্যানার" else "QR Code & Scanner",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                },
                actions = {
                    if (activeTab == 0) {
                        IconButton(
                            onClick = {
                                qrToken = QrCodeUtil.regenerateToken(context, currentUserId)
                                onSyncQrTokenHash(qrToken)
                                Toast.makeText(
                                    context,
                                    if (isBn) "নতুন নিরাপদ QR তৈরি হয়েছে" else "QR code rotated & synced",
                                    Toast.LENGTH_SHORT
                                ).show()
                            },
                            modifier = Modifier.testTag("qr_regenerate_button")
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = "Regenerate QR")
                        }
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = activeTab == 0,
                    onClick = { activeTab = 0 },
                    label = { Text(if (isBn) "আমার QR" else "My QR", maxLines = 1) },
                    modifier = Modifier.weight(1f).testTag("qr_tab_my")
                )
                FilterChip(
                    selected = activeTab == 1,
                    onClick = { activeTab = 1 },
                    leadingIcon = { Icon(Icons.Default.QrCodeScanner, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text(if (isBn) "স্ক্যান" else "Scan", maxLines = 1) },
                    modifier = Modifier.weight(1f).testTag("qr_tab_scan")
                )
                FilterChip(
                    selected = activeTab == 2,
                    onClick = { activeTab = 2 },
                    leadingIcon = { Icon(Icons.Default.People, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = {
                        val badge = if (incomingPending.isNotEmpty()) " (${incomingPending.size})" else ""
                        Text(if (isBn) "রিকোয়েস্ট$badge" else "Requests$badge", maxLines = 1)
                    },
                    modifier = Modifier.weight(1f).testTag("qr_tab_requests")
                )
            }

            if (activeTab == 0) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                Spacer(Modifier.height(6.dp))
                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        QrProfileMatrix(
                            seedText = qrPayload,
                            modifier = Modifier.size(216.dp),
                            showCenterLogo = true
                        )
                        Spacer(Modifier.height(16.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = displayName.ifBlank { "Callify User" },
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            IconButton(onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("Callify ID", "@$handle"))
                                Toast.makeText(context, "Copied @$handle", Toast.LENGTH_SHORT).show()
                            }) {
                                Icon(
                                    Icons.Default.ContentCopy,
                                    contentDescription = "Copy Callify ID",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Text(
                            text = "@$handle",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = publicProfileUrl,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))
                Text(
                    text = if (isBn) "Callify থাকলে সরাসরি অ্যাপে প্রোফাইল খুলবে; না থাকলে ডাউনলোড পেজ খুলবে।"
                    else "Opens your profile directly in Callify if installed, or the download page in a browser.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )

                Spacer(Modifier.height(14.dp))
                OutlinedButton(
                    onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("Callify Profile Link", publicProfileUrl))
                        Toast.makeText(
                            context,
                            if (isBn) "প্রোফাইল লিঙ্ক কপি হয়েছে" else "Public profile link copied",
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                    modifier = Modifier.fillMaxWidth().testTag("qr_copy_link_button")
                ) {
                    Icon(Icons.Default.Link, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (isBn) "পাবলিক প্রোফাইল লিঙ্ক কপি" else "Copy Profile Link")
                }

                Spacer(Modifier.height(22.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.8f)),
                        modifier = Modifier
                            .weight(1f)
                            .clickable {
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(
                                        Intent.EXTRA_TEXT,
                                        "Connect with ${displayName.ifBlank { "me" }} on CALLIFY: @$handle ($qrPayload)"
                                    )
                                }
                                context.startActivity(Intent.createChooser(intent, "Share Callify QR"))
                            }
                            .testTag("qr_share_button")
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface)
                            Text(
                                if (isBn) "শেয়ার QR" else "Share QR",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.8f)),
                        modifier = Modifier
                            .weight(1f)
                            .clickable {
                                scope.launch {
                                    val saved = withContext(Dispatchers.IO) {
                                        saveQrBitmapToGallery(context, qrPayload, handle)
                                    }
                                    Toast.makeText(
                                        context,
                                        if (saved) "Saved QR to Pictures/Callify" else "Could not save QR image",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                            .testTag("qr_save_button")
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface)
                            Text(
                                if (isBn) "গ্যালারিতে সেভ" else "Save to gallery",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                }
            } else if (activeTab == 1) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                // Scan QR Tab
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            Icons.Default.QrCodeScanner,
                            contentDescription = "QR Scanner",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(56.dp)
                        )
                        Text(
                            text = if (isBn) "ক্যামেরা বা গ্যালারি থেকে QR স্ক্যান করুন" else "Scan a Callify QR code",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Button(
                                onClick = { cameraScanLauncher.launch(null) },
                                modifier = Modifier.weight(1f).testTag("qr_scan_camera_btn")
                            ) {
                                Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (isBn) "ক্যামেরা" else "Camera", maxLines = 1)
                            }
                            Button(
                                onClick = {
                                    galleryScanLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                colors = ButtonDefaults.filledTonalButtonColors(),
                                modifier = Modifier.weight(1f).testTag("qr_scan_gallery_btn")
                            ) {
                                Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (isBn) "গ্যালারি" else "Gallery", maxLines = 1)
                            }
                        }
                        if (isDecoding) {
                            CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 2.dp)
                        }
                        OutlinedTextField(
                            value = manualInput,
                            onValueChange = { manualInput = it },
                            label = {
                                Text(
                                    if (isBn) "https://callify.app/u/... বা callify://u/..."
                                    else "Paste https://callify.app/u/... or callify://u/..."
                                )
                            },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("qr_manual_input")
                        )
                        TextButton(
                            enabled = manualInput.isNotBlank(),
                            onClick = { handleRawQr(manualInput) }
                        ) {
                            Text(if (isBn) "যাচাই করুন" else "Validate QR Link")
                        }
                    }
                }

                if (scanError.isNotBlank()) {
                    Spacer(Modifier.height(14.dp))
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = scanError,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }

                scannedResult?.let { parsed ->
                    val matched = directory.firstOrNull {
                        it.username.equals(parsed.handle, ignoreCase = true) ||
                            it.userId.startsWith(parsed.handle, ignoreCase = true)
                    }
                    val tokenValid = matched == null || parsed.token.isBlank() ||
                        QrCodeUtil.verifyTokenAgainstHash(parsed.token, matched.qrTokenHash)
                    val existingReq = matched?.let { peer ->
                        friendRequests.firstOrNull { peer.userId in it.participantUids }
                    }
                    val isSelfScan = matched?.userId == currentUserId

                    Spacer(Modifier.height(14.dp))
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            1.5.dp,
                            if (tokenValid) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (matched != null) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    UserAvatar(name = matched.displayName, photoUrl = matched.photoUrl, size = 48.dp)
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(matched.displayName, fontWeight = FontWeight.Bold)
                                        Text("@${matched.username}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                                        if (!tokenValid) {
                                            Text(
                                                text = if (isBn) "QR মেয়াদোত্তীর্ণ — নতুন QR নিন" else "QR expired — ask for latest QR",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.error
                                            )
                                        }
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                    Button(
                                        onClick = {
                                            onBack()
                                            onOpenProfile(matched.userId)
                                        },
                                        modifier = Modifier.weight(1f).testTag("qr_open_profile_btn")
                                    ) { Text(if (isBn) "প্রোফাইল" else "Open Profile", maxLines = 1) }

                                    if (!isSelfScan) {
                                        val btnLabel = when {
                                            existingReq?.status == "accepted" -> if (isBn) "বন্ধু" else "Friends"
                                            existingReq?.status == "pending" && existingReq.fromUid == currentUserId ->
                                                if (isBn) "Pending" else "Pending"
                                            existingReq?.status == "pending" && existingReq.toUid == currentUserId ->
                                                if (isBn) "গ্রহণ করুন" else "Accept"
                                            else -> if (isBn) "Add Friend" else "Add Friend"
                                        }
                                        val btnEnabled = tokenValid &&
                                            existingReq?.status != "accepted" &&
                                            !(existingReq?.status == "pending" && existingReq.fromUid == currentUserId)

                                        Button(
                                            onClick = {
                                                if (existingReq?.status == "pending" && existingReq.toUid == currentUserId) {
                                                    onAcceptFriendRequest(existingReq)
                                                } else {
                                                    onSendFriendRequest(matched, parsed.token)
                                                }
                                            },
                                            enabled = btnEnabled,
                                            colors = ButtonDefaults.filledTonalButtonColors(),
                                            modifier = Modifier.weight(1f).testTag("qr_add_friend_btn")
                                        ) {
                                            Icon(
                                                if (existingReq?.status == "accepted") Icons.Default.Check else Icons.Default.PersonAdd,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(Modifier.width(4.dp))
                                            Text(btnLabel, maxLines = 1)
                                        }
                                    }
                                }
                            } else {
                                Text(
                                    text = if (isBn) "Callify QR শনাক্ত হয়েছে: @${parsed.handle}"
                                    else "Verified Callify QR: @${parsed.handle}",
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (isBn) "ব্যবহারকারীকে ডিরেক্টরিতে খুঁজে পাওয়া যায়নি অথবা সে প্রাইভেট।"
                                    else "User not found in public directory yet.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                }
            } else {
                // Requests Tab (Incoming, Sent, Friends)
                if (incomingPending.isEmpty() && outgoingPending.isEmpty() && acceptedFriends.isEmpty()) {
                    EmptyStatePanel(
                        icon = Icons.Default.People,
                        title = if (isBn) "কোনো বন্ধু অনুরোধ নেই" else "No Friend Requests",
                        subtitle = if (isBn) "কারও QR স্ক্যান করে বা প্রোফাইল লিঙ্ক থেকে বন্ধু অনুরোধ পাঠান।"
                        else "Scan a Callify QR code or open a profile link to connect with friends."
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 24.dp)
                    ) {
                        if (incomingPending.isNotEmpty()) {
                            item {
                                Text(
                                    text = if (isBn) "আগত অনুরোধ (${incomingPending.size})" else "Incoming (${incomingPending.size})",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            items(incomingPending, key = { "in_${it.id}" }) { req ->
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.clickable {
                                                onBack()
                                                onOpenProfile(req.fromUid)
                                            }
                                        ) {
                                            UserAvatar(name = req.fromName, photoUrl = req.fromPhotoUrl, size = 44.dp)
                                            Spacer(Modifier.width(12.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(req.fromName, fontWeight = FontWeight.Bold)
                                                Text(
                                                    text = buildString {
                                                        if (req.fromUsername.isNotBlank()) append("@${req.fromUsername}")
                                                        if (req.qrVerified) {
                                                            if (isNotEmpty()) append(" • ")
                                                            append(if (isBn) "QR যাচাইকৃত" else "QR Verified")
                                                        }
                                                    }.ifBlank { if (isBn) "Callify ইউজার" else "Callify User" },
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                            Button(
                                                onClick = { onAcceptFriendRequest(req) },
                                                modifier = Modifier.weight(1f).testTag("qr_req_accept_${req.id}")
                                            ) {
                                                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text(if (isBn) "Accept" else "Accept")
                                            }
                                            OutlinedButton(
                                                onClick = { onRejectFriendRequest(req) },
                                                modifier = Modifier.weight(1f).testTag("qr_req_decline_${req.id}")
                                            ) {
                                                Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text(if (isBn) "Decline" else "Decline")
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (outgoingPending.isNotEmpty()) {
                            item {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = if (isBn) "পাঠানো অনুরোধ (${outgoingPending.size})" else "Sent (${outgoingPending.size})",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            items(outgoingPending, key = { "out_${it.id}" }) { req ->
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        UserAvatar(name = req.toName, photoUrl = "", size = 40.dp)
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(req.toName, fontWeight = FontWeight.SemiBold)
                                            Text(
                                                text = if (req.toUsername.isNotBlank()) "@${req.toUsername} • Pending" else "Pending",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        TextButton(
                                            onClick = { onCancelFriendRequest(req) },
                                            modifier = Modifier.testTag("qr_req_cancel_${req.id}")
                                        ) {
                                            Text(if (isBn) "বাতিল" else "Cancel")
                                        }
                                    }
                                }
                            }
                        }

                        if (acceptedFriends.isNotEmpty()) {
                            item {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = if (isBn) "বন্ধু (${acceptedFriends.size})" else "Friends (${acceptedFriends.size})",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            items(acceptedFriends, key = { "fr_${it.id}" }) { req ->
                                val peerUid = if (req.fromUid == currentUserId) req.toUid else req.fromUid
                                val peerName = if (req.fromUid == currentUserId) req.toName else req.fromName
                                val peerHandle = if (req.fromUid == currentUserId) req.toUsername else req.fromUsername
                                val peerPhoto = if (req.fromUid == currentUserId) "" else req.fromPhotoUrl
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            onBack()
                                            onOpenProfile(peerUid)
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        UserAvatar(name = peerName, photoUrl = peerPhoto, size = 40.dp)
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(peerName, fontWeight = FontWeight.SemiBold)
                                            if (peerHandle.isNotBlank()) {
                                                Text("@$peerHandle", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                                            }
                                        }
                                        Icon(Icons.Default.Check, contentDescription = "Friend", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun saveQrBitmapToGallery(context: Context, payload: String, handle: String): Boolean {
    return try {
        val bmp = generateQrBitmap(payload, 800)
        val fileName = "callify_qr_${handle.replace(Regex("[^a-zA-Z0-9_]"), "_")}.png"
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Callify")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
        resolver.openOutputStream(uri)?.use { out ->
            bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        } ?: return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        }
        true
    } catch (_: Exception) {
        false
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EventsFullScreen(
    repository: CallifyRepository,
    chats: List<Chat>,
    selfName: String,
    currentUserId: String,
    isBn: Boolean,
    onOpenChat: (String) -> Unit,
    onNotify: (String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val scope = rememberCoroutineScope()
    var loading by remember { mutableStateOf(true) }
    var events by remember { mutableStateOf<List<Message>>(emptyList()) }
    var tab by remember { mutableStateOf("upcoming") }
    var showCreateDialog by remember { mutableStateOf(false) }
    var reloadKey by remember { mutableIntStateOf(0) }

    LaunchedEffect(chats, currentUserId, reloadKey) {
        loading = true
        events = repository.getAllEvents(chats, currentUserId)
        loading = false
    }

    val now = System.currentTimeMillis()
    val displayed = events.filter { ev ->
        val createdMs = ev.createdAt?.toDate()?.time ?: now
        val isPast = (now - createdMs) > 7L * 24L * 60L * 60L * 1000L
        if (tab == "past") isPast else !isPast
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("events_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    Text(
                        if (isBn) "ইভেন্টস" else "Events",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                },
                actions = {
                    Button(
                        onClick = { showCreateDialog = true },
                        shape = RoundedCornerShape(22.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        modifier = Modifier.padding(end = 10.dp).testTag("events_create_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (isBn) "তৈরি" else "Create event", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp)
        ) {
            Spacer(Modifier.height(6.dp))
            // Segmented Upcoming / Past toggle pill
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.padding(4.dp)) {
                    listOf(
                        "upcoming" to if (isBn) "আসন্ন" else "Upcoming",
                        "past" to if (isBn) "পূর্বের" else "Past"
                    ).forEach { (key, label) ->
                        val active = tab == key
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(20.dp))
                                .background(if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
                                .clickable { tab = key }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            when {
                loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                displayed.isEmpty() -> EmptyStatePanel(
                    icon = Icons.Default.Event,
                    title = if (isBn) "কোনো ইভেন্ট নেই" else if (tab == "past") "No past events" else "No upcoming events",
                    subtitle = if (isBn) "উপরের + তৈরি বাটনে চাপ দিয়ে নতুন ইভেন্ট যোগ করুন।"
                    else "Tap + Create event above to schedule an event inside any chat or group."
                )
                else -> LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 28.dp)
                ) {
                    items(displayed, key = { "${it.chatId}_${it.id}" }) { ev ->
                        val chatTitle = chats.firstOrNull { it.id == ev.chatId }?.title ?: "Chat"
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenChat(ev.chatId) }
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                EmeraldIconBadge(
                                    icon = Icons.Default.Event,
                                    size = 46.dp,
                                    iconSize = 23.dp,
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = ev.text,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = ev.eventTimeLabel.ifBlank { "Scheduled" },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            Icons.Default.LocationOn,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Spacer(Modifier.width(3.dp))
                                        Text(
                                            text = chatTitle,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Icon(
                                    Icons.Default.CalendarMonth,
                                    contentDescription = "Open chat",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        var title by remember { mutableStateOf("") }
        var timeLabel by remember { mutableStateOf("Tomorrow • 7:00 PM") }
        var selectedChat by remember { mutableStateOf(chats.firstOrNull()) }

        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text(if (isBn) "নতুন ইভেন্ট" else "Create event") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text(if (isBn) "ইভেন্টের নাম" else "Event title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = timeLabel,
                        onValueChange = { timeLabel = it },
                        label = { Text(if (isBn) "তারিখ ও সময়" else "Date & time") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (chats.isEmpty()) {
                        Text(
                            if (isBn) "ইভেন্ট তৈরি করতে আগে একটি চ্যাট বা গ্রুপ শুরু করুন।"
                            else "Start a chat or group first to attach an event.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Text(if (isBn) "চ্যাট বেছে নিন:" else "Post in chat:", style = MaterialTheme.typography.labelMedium)
                        chats.take(4).forEach { c ->
                            FilterChip(
                                selected = selectedChat?.id == c.id,
                                onClick = { selectedChat = c },
                                label = { Text(c.title, maxLines = 1) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = title.isNotBlank() && selectedChat != null,
                    onClick = {
                        val target = selectedChat ?: return@TextButton
                        showCreateDialog = false
                        scope.launch {
                            repository.sendMessage(
                                chat = target,
                                senderName = selfName,
                                text = title.trim(),
                                messageType = "event",
                                eventTimeLabel = timeLabel.trim()
                            ).onSuccess {
                                onNotify("Event created")
                                reloadKey += 1
                            }.onFailure {
                                onNotify(it.message ?: "Failed to create event")
                            }
                        }
                    }
                ) { Text(if (isBn) "তৈরি" else "Create") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) { Text(if (isBn) "বাতিল" else "Cancel") }
            }
        )
    }
}
