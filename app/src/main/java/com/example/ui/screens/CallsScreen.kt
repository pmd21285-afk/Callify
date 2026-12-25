package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import android.app.Activity
import android.app.PictureInPictureParams
import android.content.ContextWrapper
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.util.Rational
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.filled.AddIcCall
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloseFullscreen
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.FilterVintage
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ScreenShare
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SignalCellularAlt
import androidx.compose.material.icons.filled.StopScreenShare
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.ActiveCallSessionManager
import com.example.data.CallNetworkQuality
import com.example.data.CallRecord
import com.example.data.CallifyRepository
import com.example.data.ContactEntry
import com.example.data.DirectoryEntry
import com.example.data.LiveCameraFilter
import com.example.data.UiState
import com.example.i18n.LocalCallifyStrings
import com.example.ui.components.CallifyFilterChipPill
import com.example.ui.components.DirectoryLookupCard
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.WebRtcVideoView
import com.example.ui.components.NotOnCallifyNumberCard
import com.example.ui.components.UserAvatar
import com.example.ui.components.formatDuration
import com.example.ui.components.formatShortTime
import com.example.ui.components.looksLikePhoneQuery
import com.example.ui.components.matchesDirectoryByNumberOrId
import com.example.ui.components.normalizePhoneDigits
import com.example.ui.theme.CallRed
import com.example.ui.theme.CallifyEmerald
import com.example.ui.theme.CallifyOnEmerald
import com.example.util.ContactsReader
import com.example.util.DevicePhoneContact
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.math.roundToInt

private tailrec fun Context.findCallifyActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findCallifyActivity()
    else -> null
}

private fun enterAndroidPipIfSupported(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
    val activity = context.findCallifyActivity() ?: return false
    return try {
        val params = PictureInPictureParams.Builder()
            .setAspectRatio(Rational(9, 16))
            .build()
        activity.enterPictureInPictureMode(params)
    } catch (_: Exception) {
        false
    }
}

private fun formatCallHistoryDateTime(timestamp: com.google.firebase.Timestamp?): String {
    if (timestamp == null) return ""
    return try {
        val sdf = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault())
        sdf.format(timestamp.toDate())
    } catch (_: Exception) {
        formatShortTime(timestamp)
    }
}

private fun openSystemDialer(context: Context, phone: String) {
    val cleaned = phone.filter { it.isDigit() || it == '+' }
    if (cleaned.isBlank()) {
        Toast.makeText(context, "Valid phone number required", Toast.LENGTH_SHORT).show()
        return
    }
    try {
        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$cleaned"))
        context.startActivity(intent)
    } catch (_: Exception) {
        Toast.makeText(context, "No dialer app available", Toast.LENGTH_SHORT).show()
    }
}

@Composable
fun CallsScreen(
    currentUserId: String,
    callsState: UiState<List<CallRecord>>,
    directoryState: UiState<List<DirectoryEntry>>,
    contactsState: UiState<List<ContactEntry>> = UiState.Success(emptyList()),
    onStartCall: (calleeIds: List<String>, callType: String) -> Unit,
    onOpenCall: (String) -> Unit,
    onStartDirectChat: (DirectoryEntry) -> Unit = {},
    onOpenProfile: (String) -> Unit = {},
    onAddContact: (name: String, username: String, phone: String, contactUid: String?) -> Unit = { _, _, _, _ -> },
    onDeleteContact: (contactId: String) -> Unit = {},
    onDeleteCall: (String) -> Unit = {},
    onDeleteMultipleCalls: (List<String>) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val strings = LocalCallifyStrings.current
    val isBn = strings.tabCalls == "কল"

    var selectedSection by remember { mutableStateOf("all") } // all, missed, outgoing, incoming, saved
    var selectedCallIds by remember { mutableStateOf(setOf<String>()) }
    var searchQuery by remember { mutableStateOf("") }
    var showNewCall by remember { mutableStateOf(false) }
    var showAddContact by remember { mutableStateOf(false) }
    var showImportDialog by remember { mutableStateOf(false) }
    var deviceContacts by remember { mutableStateOf<List<DevicePhoneContact>>(emptyList()) }

    val peers = (directoryState as? UiState.Success)?.data.orEmpty().filter { it.userId != currentUserId }
    val savedContacts = (contactsState as? UiState.Success)?.data.orEmpty()
    val filteredSaved = savedContacts.filter {
        val qDigits = normalizePhoneDigits(searchQuery)
        val cDigits = normalizePhoneDigits(it.phone)
        searchQuery.isBlank() ||
            it.displayName.contains(searchQuery, ignoreCase = true) ||
            it.phone.contains(searchQuery, ignoreCase = true) ||
            it.username.contains(searchQuery.removePrefix("@"), ignoreCase = true) ||
            (qDigits.length >= 4 && cDigits.contains(qDigits))
    }
    val matchedDirectory = if (searchQuery.isBlank()) emptyList() else peers.filter {
        matchesDirectoryByNumberOrId(it, searchQuery)
    }

    val contactsPerm = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            deviceContacts = ContactsReader.loadDeviceContacts(context)
            showImportDialog = true
        } else {
            Toast.makeText(
                context,
                if (isBn) "ফোনের নাম্বার আমদানি করতে Contacts অনুমতি দিন" else "Allow Contacts permission to import numbers",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    fun resolvePeerUid(contact: ContactEntry): String? {
        if (contact.contactUid.isNotBlank()) return contact.contactUid
        if (contact.username.isNotBlank()) {
            return peers.firstOrNull { it.username.equals(contact.username, ignoreCase = true) }?.userId
        }
        if (contact.phone.isNotBlank()) {
            peers.firstOrNull { matchesDirectoryByNumberOrId(it, contact.phone) }?.let { return it.userId }
        }
        return peers.firstOrNull { it.displayName.equals(contact.displayName, ignoreCase = true) }?.userId
    }

    fun placeSmartAudioCall(contact: ContactEntry) {
        val peerUid = resolvePeerUid(contact)
        if (peerUid != null) {
            onStartCall(listOf(peerUid), "voice")
        } else if (contact.phone.isNotBlank()) {
            openSystemDialer(context, contact.phone)
        } else {
            onStartCall(emptyList(), "voice")
        }
    }

    fun placeSmartVideoCall(contact: ContactEntry) {
        val peerUid = resolvePeerUid(contact)
        if (peerUid != null) {
            onStartCall(listOf(peerUid), "video")
        } else {
            onStartCall(emptyList(), "video")
        }
    }

    Box(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Mockup pill tabs: All / Missed / Outgoing / Incoming / Saved
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CallifyFilterChipPill(
                    label = if (isBn) "সব" else "All",
                    selected = selectedSection == "all",
                    onClick = { selectedSection = "all" },
                    modifier = Modifier.testTag("calls_tab_history")
                )
                CallifyFilterChipPill(
                    label = if (isBn) "মিসড" else "Missed",
                    selected = selectedSection == "missed",
                    onClick = { selectedSection = "missed" }
                )
                CallifyFilterChipPill(
                    label = if (isBn) "আউটগোয়িং" else "Outgoing",
                    selected = selectedSection == "outgoing",
                    onClick = { selectedSection = "outgoing" }
                )
                CallifyFilterChipPill(
                    label = if (isBn) "ইনকামিং" else "Incoming",
                    selected = selectedSection == "incoming",
                    onClick = { selectedSection = "incoming" }
                )
                CallifyFilterChipPill(
                    label = if (isBn) "সেভ (${savedContacts.size})" else "Saved (${savedContacts.size})",
                    selected = selectedSection == "saved",
                    onClick = { selectedSection = "saved" },
                    modifier = Modifier.testTag("calls_tab_saved")
                )
            }

            // WhatsApp-style "Call a number" quick launcher row
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .clickable { showNewCall = true }
                    .testTag("call_new_number_card")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Default.Dialpad,
                                contentDescription = if (isBn) "নতুন নাম্বারে কল" else "Call a number",
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isBn) "নতুন নাম্বারে কল করুন" else "Call a number",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (isBn) "ডায়ালপ্যাডে নাম্বার লিখে অডিও/ভিডিও কল বা সেভ করুন"
                            else "Dial a phone number, check Callify ID, call or save",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        Icons.Default.Call,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            if (selectedSection != "saved") {
                when (callsState) {
                    UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                    is UiState.Error -> EmptyStatePanel(Icons.Default.Call, "Call log error", callsState.message)
                    is UiState.Success -> {
                        val filteredCalls = callsState.data.filter { call ->
                            val isOutgoing = call.callerId == currentUserId
                            val isMissed = call.status == "missed" || call.status == "rejected"
                            when (selectedSection) {
                                "missed" -> isMissed
                                "outgoing" -> isOutgoing
                                "incoming" -> !isOutgoing
                                else -> true
                            }
                        }
                        if (selectedCallIds.isNotEmpty()) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${selectedCallIds.size} selected",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(onClick = {
                                        onDeleteMultipleCalls(selectedCallIds.toList())
                                        selectedCallIds = emptySet()
                                    }) {
                                        Icon(Icons.Default.Delete, contentDescription = "Delete selected", tint = MaterialTheme.colorScheme.onPrimaryContainer)
                                    }
                                    IconButton(onClick = { selectedCallIds = emptySet() }) {
                                        Icon(Icons.Default.Close, contentDescription = "Cancel selection", tint = MaterialTheme.colorScheme.onPrimaryContainer)
                                    }
                                }
                            }
                        }

                        if (filteredCalls.isEmpty()) {
                            EmptyStatePanel(
                                icon = Icons.Default.Call,
                                title = if (isBn) "এখনও কোনো কল নেই" else strings.noCallsYet,
                                subtitle = if (isBn) "নতুন নাম্বার এড করুন বা অডিও/ভিডিও কল শুরু করুন।"
                                else "Add a number or start a 1-to-1 or group voice and video call."
                            )
                        } else {
                            LazyColumn(
                                contentPadding = PaddingValues(16.dp, 6.dp, 16.dp, 130.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(filteredCalls, key = { it.id }) { call ->
                                    val isOutgoing = call.callerId == currentUserId
                                    val isMissed = call.status == "missed" || call.status == "rejected"
                                    val targets = call.participantUids.filter { it != currentUserId }
                                    val peerUid = com.example.data.CallifyIdentityResolver.resolveCallPeerUid(call, currentUserId)
                                    val peersByUid = remember(peers) { peers.associateBy { it.userId } }
                                    val displayName = if (isOutgoing && targets.size > 1 && (call.callType.startsWith("group") || call.participantUids.size > 2)) {
                                        "Group Call (${targets.size})"
                                    } else {
                                        com.example.data.CallifyIdentityResolver.resolveCallDisplayName(call, currentUserId, peersByUid)
                                    }
                                    val displayPhoto = com.example.data.CallifyIdentityResolver.resolveCallAvatarUrl(call, currentUserId, peersByUid)
                                    val isSelected = call.id in selectedCallIds

                                    Surface(
                                        shape = RoundedCornerShape(18.dp),
                                        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f) else MaterialTheme.colorScheme.surface,
                                        border = BorderStroke(1.dp, if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                if (selectedCallIds.isNotEmpty()) {
                                                    selectedCallIds = if (isSelected) selectedCallIds - call.id else selectedCallIds + call.id
                                                } else if (call.status == "ringing" || call.status == "active") {
                                                    onOpenCall(call.id)
                                                }
                                            }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            UserAvatar(
                                                name = displayName,
                                                photoUrl = displayPhoto,
                                                size = 48.dp,
                                                modifier = if (peerUid != null) {
                                                    Modifier.clickable { onOpenProfile(peerUid) }
                                                } else Modifier
                                            )
                                            Spacer(Modifier.width(12.dp))
                                            Column(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .let {
                                                        if (peerUid != null) it.clickable { onOpenProfile(peerUid) } else it
                                                    }
                                            ) {
                                                val isGroupHistory = call.callType.startsWith("group") || call.participantUids.size > 2
                                                val isVideoHistory = call.callType.contains("video")
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Text(
                                                        text = displayName,
                                                        style = MaterialTheme.typography.titleMedium,
                                                        fontWeight = FontWeight.Bold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f, fill = false)
                                                    )
                                                    if (isGroupHistory) {
                                                        Surface(
                                                            shape = RoundedCornerShape(8.dp),
                                                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                                        ) {
                                                            Row(
                                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                                verticalAlignment = Alignment.CenterVertically,
                                                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                                                            ) {
                                                                Icon(
                                                                    imageVector = Icons.Default.Group,
                                                                    contentDescription = "Group call",
                                                                    tint = MaterialTheme.colorScheme.primary,
                                                                    modifier = Modifier.size(12.dp)
                                                                )
                                                                Text(
                                                                    text = "${call.participantUids.size}",
                                                                    style = MaterialTheme.typography.labelSmall,
                                                                    color = MaterialTheme.colorScheme.primary,
                                                                    fontWeight = FontWeight.SemiBold
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                                Spacer(Modifier.height(2.dp))
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Icon(
                                                        if (isOutgoing) Icons.AutoMirrored.Filled.CallMade
                                                        else Icons.AutoMirrored.Filled.CallReceived,
                                                        contentDescription = null,
                                                        tint = if (isMissed) CallRed else MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(14.dp)
                                                    )
                                                    Spacer(Modifier.width(4.dp))
                                                    val statusLabel = when {
                                                        call.status == "rejected" -> if (isBn) "প্রত্যাখ্যাত" else "Rejected"
                                                        call.status == "missed" -> if (isBn) "মিসড" else "Missed"
                                                        call.status == "ended" -> if (isBn) "সমাপ্ত" else "Ended"
                                                        isOutgoing -> if (isBn) "আউটগোয়িং" else "Outgoing"
                                                        else -> if (isBn) "ইনকামিং" else "Incoming"
                                                    }
                                                    val typeLabel = if (isVideoHistory) {
                                                        if (isBn) "ভিডিও" else "Video"
                                                    } else {
                                                        if (isBn) "ভয়েস" else "Voice"
                                                    }
                                                    val durationPart = if (call.durationSeconds > 0L) {
                                                        " • ${formatDuration(call.durationSeconds)}"
                                                    } else ""
                                                    val dateTimeLabel = if (isGroupHistory) {
                                                        formatCallHistoryDateTime(call.createdAt).ifBlank { formatShortTime(call.createdAt) }
                                                    } else {
                                                        formatShortTime(call.createdAt)
                                                    }
                                                    Text(
                                                        text = "$typeLabel • $statusLabel$durationPart • $dateTimeLabel",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = if (isMissed) CallRed else MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                            IconButton(onClick = { onStartCall(targets, "video") }) {
                                                Icon(
                                                    Icons.Default.Videocam,
                                                    contentDescription = "Video call",
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                            IconButton(onClick = { onStartCall(targets, "voice") }) {
                                                Icon(
                                                    Icons.Default.Call,
                                                    contentDescription = "Audio call",
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                            IconButton(onClick = { onDeleteCall(call.id) }) {
                                                Icon(
                                                    Icons.Default.Delete,
                                                    contentDescription = "Delete call log",
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                // Saved Numbers & Accounts Section
                Column(modifier = Modifier.fillMaxSize()) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text(if (isBn) "নাম, @ID বা ফোন নাম্বার খুঁজুন…" else "Search name, @ID or phone number…") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search") },
                        singleLine = true,
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                            .testTag("saved_numbers_search")
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showAddContact = true },
                            modifier = Modifier.weight(1f).testTag("add_saved_number_button")
                        ) {
                            Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isBn) "নাম্বার এড" else "Add Number", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { contactsPerm.launch(Manifest.permission.READ_CONTACTS) },
                            modifier = Modifier.weight(1f).testTag("import_phone_contacts_button")
                        ) {
                            Icon(Icons.Default.Contacts, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isBn) "ফোন থেকে আনুন" else "Import", maxLines = 1)
                        }
                    }

                    when (contactsState) {
                        UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                        is UiState.Error -> EmptyStatePanel(Icons.Default.Contacts, "Contacts error", contactsState.message)
                        is UiState.Success -> {
                            val showNotOnCallify = searchQuery.isNotBlank() &&
                                filteredSaved.isEmpty() &&
                                matchedDirectory.isEmpty() &&
                                looksLikePhoneQuery(searchQuery)

                            if (filteredSaved.isEmpty() && matchedDirectory.isEmpty() && !showNotOnCallify) {
                                EmptyStatePanel(
                                    icon = Icons.Default.PersonAdd,
                                    title = if (isBn) "কোনো সেভ করা নাম্বার নেই" else "No saved numbers yet",
                                    subtitle = if (isBn) "নতুন একাউন্ট বা ফোন নাম্বার এড করে সহজে অডিও/ভিডিও কল করুন।"
                                    else "Save a phone number or Callify account for 1-tap audio & video calling."
                                )
                            } else {
                                LazyColumn(
                                    contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 130.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    if (matchedDirectory.isNotEmpty()) {
                                        item {
                                            Text(
                                                text = if (isBn) "Callify একাউন্ট পাওয়া গেছে" else "Matched Callify ID",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.primary,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(top = 4.dp)
                                            )
                                        }
                                        items(matchedDirectory, key = { "dir_${it.userId}" }) { peer ->
                                            DirectoryLookupCard(
                                                entry = peer,
                                                isBn = isBn,
                                                onCardClick = { onOpenProfile(peer.userId) },
                                                onChat = { onStartDirectChat(peer) },
                                                onAudioCall = { onStartCall(listOf(peer.userId), "voice") },
                                                onVideoCall = { onStartCall(listOf(peer.userId), "video") },
                                                onSave = {
                                                    onAddContact(peer.displayName, peer.username, peer.phone, peer.userId)
                                                }
                                            )
                                        }
                                    }
                                    if (showNotOnCallify) {
                                        item {
                                            NotOnCallifyNumberCard(
                                                phoneQuery = searchQuery,
                                                isBn = isBn,
                                                onDial = { openSystemDialer(context, searchQuery) },
                                                onSave = {
                                                    val clean = searchQuery.trim()
                                                    onAddContact(clean, "", clean, null)
                                                }
                                            )
                                        }
                                    }
                                    items(filteredSaved, key = { it.id }) { contact ->
                                        val linkedUid = resolvePeerUid(contact)
                                        val isLinked = linkedUid != null
                                        Card(
                                            shape = RoundedCornerShape(16.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .let {
                                                    if (linkedUid != null) it.clickable { onOpenProfile(linkedUid) } else it
                                                }
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(12.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                UserAvatar(name = contact.displayName, size = 44.dp, online = isLinked)
                                                Spacer(Modifier.width(12.dp))
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = contact.displayName,
                                                        style = MaterialTheme.typography.titleSmall,
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    val subtitle = buildList {
                                                        if (contact.phone.isNotBlank()) add(contact.phone)
                                                        if (contact.username.isNotBlank()) add("@${contact.username}")
                                                        if (isLinked) add("Callify")
                                                    }.joinToString(" • ").ifBlank { if (isBn) "সেভ করা একাউন্ট" else "Saved contact" }
                                                    Text(
                                                        text = subtitle,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                IconButton(onClick = { placeSmartAudioCall(contact) }) {
                                                    Icon(
                                                        Icons.Default.Call,
                                                        contentDescription = "Audio call ${contact.displayName}",
                                                        tint = MaterialTheme.colorScheme.primary
                                                    )
                                                }
                                                IconButton(onClick = { placeSmartVideoCall(contact) }) {
                                                    Icon(
                                                        Icons.Default.Videocam,
                                                        contentDescription = "Video call ${contact.displayName}",
                                                        tint = MaterialTheme.colorScheme.secondary
                                                    )
                                                }
                                                IconButton(onClick = { onDeleteContact(contact.id) }) {
                                                    Icon(
                                                        Icons.Default.Delete,
                                                        contentDescription = "Delete ${contact.displayName}",
                                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.size(18.dp)
                                                    )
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
        }

        // Bottom-right FABs: Add Number + Start Call
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SmallFloatingActionButton(
                onClick = { showAddContact = true },
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.testTag("add_contact_fab")
            ) {
                Icon(Icons.Default.PersonAdd, contentDescription = if (isBn) "নতুন নাম্বার এড" else "Add number")
            }
            FloatingActionButton(
                onClick = { showNewCall = true },
                shape = CircleShape,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(56.dp).testTag("new_call_fab")
            ) {
                Icon(Icons.Default.AddIcCall, contentDescription = strings.startCall, modifier = Modifier.size(26.dp))
            }
        }
    }

    if (showAddContact) {
        AddAccountNumberDialog(
            isBn = isBn,
            peers = peers,
            onDismiss = { showAddContact = false },
            onSave = { name, username, phone, uid ->
                onAddContact(name, username, phone, uid)
                showAddContact = false
                selectedSection = "saved"
            }
        )
    }

    if (showImportDialog) {
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            title = { Text(if (isBn) "ফোন কনট্যাক্ট থেকে সেভ করুন" else "Import from Device Contacts") },
            text = {
                if (deviceContacts.isEmpty()) {
                    Text(
                        if (isBn) "কোনো ফোন কনট্যাক্ট পাওয়া যায়নি।" else "No contacts found on this device.",
                        style = MaterialTheme.typography.bodySmall
                    )
                } else {
                    LazyColumn(modifier = Modifier.fillMaxWidth().height(260.dp)) {
                        items(deviceContacts, key = { "${it.name}|${it.phone}" }) { dc ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(dc.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(dc.phone, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                TextButton(onClick = { onAddContact(dc.name, "", dc.phone, null) }) {
                                    Text(if (isBn) "সেভ" else "Save")
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showImportDialog = false; selectedSection = "saved" }) {
                    Text(if (isBn) "বন্ধ করুন" else "Done")
                }
            }
        )
    }

    if (showNewCall) {
        CallNumberDialog(
            isBn = isBn,
            peers = peers,
            onDismiss = { showNewCall = false },
            onStartCall = onStartCall,
            onStartChat = onStartDirectChat,
            onSaveNumber = { name, username, phone, uid ->
                onAddContact(name, username, phone, uid)
                selectedSection = "saved"
            }
        )
    }
}

@Composable
private fun AddAccountNumberDialog(
    isBn: Boolean,
    peers: List<DirectoryEntry>,
    onDismiss: () -> Unit,
    onSave: (name: String, username: String, phone: String, contactUid: String?) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var linkedUid by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isBn) "নতুন একাউন্ট / নাম্বার এড করুন" else "Add New Account / Number") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(if (isBn) "নাম *" else "Name *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("new_contact_name_input")
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it.filter { ch -> ch.isDigit() || ch == '+' || ch == ' ' }.take(20) },
                    label = { Text(if (isBn) "ফোন নাম্বার" else "Phone Number") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth().testTag("new_contact_phone_input")
                )
                val phoneMatch = if (looksLikePhoneQuery(phone)) {
                    peers.firstOrNull { matchesDirectoryByNumberOrId(it, phone) }
                } else null
                if (phoneMatch != null) {
                    DirectoryLookupCard(
                        entry = phoneMatch,
                        isBn = isBn,
                        onCardClick = {
                            name = phoneMatch.displayName
                            username = phoneMatch.username
                            if (phoneMatch.phone.isNotBlank()) phone = phoneMatch.phone
                            linkedUid = phoneMatch.userId
                        }
                    )
                }
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it.trim().take(32) },
                    label = { Text(if (isBn) "Callify @username (ঐচ্ছিক)" else "Callify @username (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (peers.isNotEmpty()) {
                    Text(
                        if (isBn) "নিবন্ধিত একাউন্ট থেকে বেছে নিন:" else "Pick from registered accounts:",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    LazyColumn(modifier = Modifier.fillMaxWidth().height(110.dp)) {
                        items(peers, key = { it.userId }) { p ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        name = p.displayName
                                        username = p.username
                                        if (p.phone.isNotBlank()) phone = p.phone
                                        linkedUid = p.userId
                                    }
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                UserAvatar(name = p.displayName, photoUrl = p.photoUrl, size = 30.dp)
                                Spacer(Modifier.width(8.dp))
                                Column {
                                    Text("${p.displayName} (@${p.username})", style = MaterialTheme.typography.bodySmall, maxLines = 1)
                                    if (p.phone.isNotBlank()) {
                                        Text(p.phone, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.trim().isNotBlank(),
                onClick = {
                    val matchedUid = linkedUid ?: peers.firstOrNull {
                        username.isNotBlank() && it.username.equals(username.removePrefix("@"), ignoreCase = true)
                    }?.userId
                    onSave(name.trim(), username.removePrefix("@").trim(), phone.trim(), matchedUid)
                },
                modifier = Modifier.testTag("save_new_contact_button")
            ) {
                Text(if (isBn) "সেভ করুন" else "Save")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(if (isBn) "বাতিল" else "Cancel") } }
    )
}

@Composable
fun ActiveCallOverlay(
    call: CallRecord,
    currentUserId: String,
    repository: CallifyRepository,
    directory: List<DirectoryEntry> = emptyList(),
    peerDisplayName: String = "",
    peerPhotoUrl: String = "",
    isOffline: Boolean = false,
    ringtoneName: String = "Callify Pulse",
    autoAccept: Boolean = false,
    onAccept: () -> Unit = {},
    onMinimize: () -> Unit = {},
    onSilenceRinger: () -> Unit = {},
    onUpdateStatus: (status: String, duration: Long) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val strings = LocalCallifyStrings.current
    val scope = rememberCoroutineScope()

    val isCaller = call.callerId == currentUserId
    val isIncoming = !isCaller && call.status == "ringing"
    val isGroupCall = call.callType.startsWith("group_") || call.participantUids.size > 2
    val callIsVideoInitial = call.callType.contains("video")
    val resolvedName = peerDisplayName.ifBlank {
        when {
            isGroupCall -> "Group Call"
            isCaller -> "Callify User"
            else -> call.callerName.ifBlank { "Incoming Call" }
        }
    }

    val rtcController = remember(call.id, currentUserId) {
        ActiveCallSessionManager.ensureSession(
            context = context,
            call = call,
            currentUserId = currentUserId,
            repository = repository,
            peerName = resolvedName,
            peerPhotoUrl = peerPhotoUrl,
            isCaller = isCaller,
            isVideo = callIsVideoInitial,
            isGroup = isGroupCall,
            autoAccept = autoAccept
        )
    }
    val session by ActiveCallSessionManager.state.collectAsStateWithLifecycle()
    val rtcState = session.rtcState
    val isVideoActive = session.isVideo || callIsVideoInitial

    var showMoreDialog by remember { mutableStateOf(false) }
    var showCallInfoDialog by remember { mutableStateOf(false) }
    var showAddParticipantDialog by remember { mutableStateOf(false) }
    var showFilterBar by remember { mutableStateOf(false) }
    var controlsVisible by remember { mutableStateOf(true) }
    var pipExpanded by remember { mutableStateOf(false) }
    var pipCorner by remember { mutableIntStateOf(1) } // 0=TL, 1=TR, 2=BL, 3=BR
    var pipDragOffsetX by remember { mutableFloatStateOf(0f) }
    var pipDragOffsetY by remember { mutableFloatStateOf(0f) }
    var participantQuery by remember { mutableStateOf("") }

    var hasAudioPerm by remember(call.id) {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var hasCameraPerm by remember(call.id) {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var permissionsChecked by remember(call.id) {
        mutableStateOf(hasAudioPerm && (!callIsVideoInitial || hasCameraPerm))
    }

    // Back button minimizes an active call cleanly instead of dropping it
    BackHandler {
        if (isIncoming && !session.receiverAccepted) {
            // Require explicit Accept/Decline while ringing
        } else {
            ActiveCallSessionManager.setMinimized(true)
            onMinimize()
        }
    }

    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        hasAudioPerm = results[Manifest.permission.RECORD_AUDIO]
            ?: (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
        hasCameraPerm = results[Manifest.permission.CAMERA]
            ?: (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
        permissionsChecked = true
    }

    val upgradeVideoPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPerm = granted
        if (granted) {
            ActiveCallSessionManager.toggleOrUpgradeVideo(hasCameraPerm = true)
            if (isCaller) {
                scope.launch {
                    repository.updateCallType(call.id, if (isGroupCall) "group_video" else "video")
                }
            }
        } else {
            Toast.makeText(context, "Camera permission is required for video", Toast.LENGTH_SHORT).show()
        }
    }

    val screenShareLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { res ->
        val data = res.data
        if (res.resultCode == Activity.RESULT_OK && data != null) {
            val started = ActiveCallSessionManager.startScreenShare(context, data)
            if (!started) {
                Toast.makeText(context, "Screen sharing unavailable on this device", Toast.LENGTH_SHORT).show()
            }
        } else {
            Toast.makeText(context, "Screen sharing cancelled", Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(call.id) {
        val missing = buildList {
            if (!hasAudioPerm) add(Manifest.permission.RECORD_AUDIO)
            if (callIsVideoInitial && !hasCameraPerm) add(Manifest.permission.CAMERA)
        }
        if (missing.isNotEmpty()) {
            permLauncher.launch(missing.toTypedArray())
        } else {
            permissionsChecked = true
        }
    }

    LaunchedEffect(call.id, autoAccept) {
        if (autoAccept && !isCaller) {
            onSilenceRinger()
            ActiveCallSessionManager.markReceiverAccepted()
            onAccept()
        }
    }

    LaunchedEffect(call.id, isCaller, session.receiverAccepted, hasAudioPerm, hasCameraPerm) {
        if (hasAudioPerm || (isVideoActive && hasCameraPerm)) {
            ActiveCallSessionManager.startForegroundServiceIfActive(context, hasMicOrCameraPerm = true)
        }
    }

    LaunchedEffect(isOffline) {
        ActiveCallSessionManager.setNetworkOffline(isOffline)
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                ActiveCallSessionManager.resumeCameraIfActive()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Caller signaling
    LaunchedEffect(call.id, permissionsChecked, isCaller) {
        if (isCaller && permissionsChecked) {
            ActiveCallSessionManager.startCallerSignaling(
                call = call,
                enableAudio = hasAudioPerm,
                enableCamera = callIsVideoInitial && hasCameraPerm
            )
        }
    }

    // Sync remote SDP offer/answer/status updates into active session manager
    LaunchedEffect(call.offerSdp, call.answerSdp, call.status, call.participantUids) {
        ActiveCallSessionManager.onRemoteCallUpdated(call)
    }

    // Receiver signaling once accepted
    LaunchedEffect(call.id, session.receiverAccepted, permissionsChecked, call.offerSdp) {
        if (!isCaller && session.receiverAccepted) {
            onSilenceRinger()
            if (permissionsChecked && call.offerSdp.isNotBlank()) {
                ActiveCallSessionManager.acceptAsReceiver(
                    call = call,
                    enableAudio = hasAudioPerm,
                    enableCamera = callIsVideoInitial && hasCameraPerm
                )
            }
        }
    }

    // Auto-mark unanswered ringing call as Missed after 45 seconds (caller side)
    LaunchedEffect(call.id, call.status, isCaller, rtcState.iceConnected) {
        if (isCaller && call.status == "ringing" && !rtcState.iceConnected) {
            delay(45_000L)
            if (call.status == "ringing" && !rtcState.iceConnected) {
                ActiveCallSessionManager.endAndRelease(context)
                onUpdateStatus("missed", 0L)
                onDismiss()
            }
        }
    }

    // Clean, minimal user-facing call status (no SDP/ICE/STUN debug text on normal call screen)
    val effectiveConnection = if (isOffline) "disconnected" else rtcState.connectionState.ifBlank { call.connectionState }
    val statusLine = when {
        call.status == "missed" -> "No answer"
        call.status == "rejected" -> "Call declined"
        rtcState.iceConnected -> formatDuration(session.durationSeconds)
        isIncoming && !session.receiverAccepted -> if (isVideoActive) "Incoming video call" else "Incoming voice call"
        isOffline || effectiveConnection == "reconnecting" || effectiveConnection == "disconnected" -> "Reconnecting…"
        effectiveConnection == "failed" -> "Connection failed"
        isCaller && call.status == "ringing" -> if (call.offerSdp.isNotBlank() || rtcState.offerSent) "Ringing ..." else "Calling"
        !isCaller && session.receiverAccepted -> "Connecting…"
        else -> "Calling"
    }

    val isCallFailed = effectiveConnection == "failed" && !rtcState.iceConnected
    val hasRemoteVideo = rtcState.remoteVideoTrack != null && rtcState.remoteVideoTrack?.enabled() == true
    val showRemoteVideo = isVideoActive && hasRemoteVideo
    val showLocalPip = (session.isCameraOn || session.isScreenSharing) && rtcState.localVideoTrack != null

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(listOf(Color(0xFF0A1619), Color(0xFF081417), Color(0xFF050D0F)))
            )
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        val density = LocalDensity.current
        val containerW = with(density) { maxWidth.toPx() }
        val containerH = with(density) { maxHeight.toPx() }
        val pipWidthDp = if (pipExpanded) 148.dp else 104.dp
        val pipHeightDp = if (pipExpanded) 204.dp else 142.dp
        val pipW = with(density) { pipWidthDp.toPx() }
        val pipH = with(density) { pipHeightDp.toPx() }
        val marginPx = with(density) { 14.dp.toPx() }
        val topAnchorY = with(density) { 82.dp.toPx() }
        val bottomAnchorY = (containerH - pipH - with(density) { if (controlsVisible) 216.dp.toPx() else 36.dp.toPx() }).coerceAtLeast(topAnchorY)
        val leftAnchorX = marginPx
        val rightAnchorX = (containerW - pipW - marginPx).coerceAtLeast(marginPx)

        val anchorX = if (pipCorner == 0 || pipCorner == 2) leftAnchorX else rightAnchorX
        val anchorY = if (pipCorner == 0 || pipCorner == 1) topAnchorY else bottomAnchorY

        // Subtle patterned dark background (matches WhatsApp reference cleanly with Callify teal tone)
        CallBackdropPattern(modifier = Modifier.fillMaxSize())

        // Full-screen remote video feed when active (tap to show/hide controls)
        if (showRemoteVideo) {
            WebRtcVideoView(
                videoTrack = rtcState.remoteVideoTrack!!,
                eglBase = rtcController.eglBase,
                mirror = false,
                isOverlay = false,
                modifier = Modifier
                    .fillMaxSize()
                    .clickable { controlsVisible = !controlsVisible }
            )
        }

        // Draggable snap-to-corner local video PiP preview (tap toggles small/large size)
        if (showLocalPip) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.5.dp, CallifyEmerald),
                color = Color.Black,
                modifier = Modifier
                    .offset {
                        IntOffset(
                            (anchorX + pipDragOffsetX).coerceIn(marginPx, (containerW - pipW - marginPx).coerceAtLeast(marginPx)).roundToInt(),
                            (anchorY + pipDragOffsetY).coerceIn(marginPx, (containerH - pipH - marginPx).coerceAtLeast(marginPx)).roundToInt()
                        )
                    }
                    .size(width = pipWidthDp, height = pipHeightDp)
                    .pointerInput(containerW, containerH, pipW, pipH, pipCorner, controlsVisible) {
                        detectDragGestures(
                            onDragEnd = {
                                val finalX = anchorX + pipDragOffsetX + pipW / 2f
                                val finalY = anchorY + pipDragOffsetY + pipH / 2f
                                val isRight = finalX >= containerW / 2f
                                val isBottom = finalY >= containerH / 2f
                                pipCorner = when {
                                    !isRight && !isBottom -> 0
                                    isRight && !isBottom -> 1
                                    !isRight && isBottom -> 2
                                    else -> 3
                                }
                                pipDragOffsetX = 0f
                                pipDragOffsetY = 0f
                            },
                            onDragCancel = {
                                pipDragOffsetX = 0f
                                pipDragOffsetY = 0f
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                pipDragOffsetX += dragAmount.x
                                pipDragOffsetY += dragAmount.y
                            }
                        )
                    }
                    .clickable { pipExpanded = !pipExpanded }
                    .testTag("call_local_pip_preview")
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    WebRtcVideoView(
                        videoTrack = rtcState.localVideoTrack!!,
                        eglBase = rtcController.eglBase,
                        mirror = !session.isScreenSharing && rtcState.isFrontCamera,
                        isOverlay = true,
                        modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp))
                    )
                    // Non-overlapping corner action bar along the bottom edge of PiP
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .background(Color.Black.copy(alpha = 0.45f))
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (session.isMuted) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.55f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.MicOff,
                                    contentDescription = "Microphone muted",
                                    tint = Color.White,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        } else {
                            Spacer(Modifier.size(28.dp))
                        }
                        if (!session.isScreenSharing) {
                            IconButton(
                                onClick = { ActiveCallSessionManager.switchCamera() },
                                modifier = Modifier.testTag("call_pip_switch_camera")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Cameraswitch,
                                    contentDescription = "Flip camera",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top bar: Minimize (left), Name + clean status + network quality (center), Add Participant (right)
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color(0xFF1F2C30).copy(alpha = 0.85f),
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable {
                            ActiveCallSessionManager.setMinimized(true)
                            onMinimize()
                        }
                        .testTag("call_minimize_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.CloseFullscreen,
                            contentDescription = "Minimize call",
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 10.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { showMoreDialog = true }
                        .testTag("call_header_quick_options")
                ) {
                    Text(
                        text = resolvedName,
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(2.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = statusLine,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (isCallFailed) CallRed else Color(0xFFB7C4C7),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.testTag("call_status_text")
                        )
                        if (rtcState.iceConnected && session.networkStats.quality != CallNetworkQuality.UNKNOWN) {
                            val badgeColor = when (session.networkStats.quality) {
                                CallNetworkQuality.GOOD -> CallifyEmerald
                                CallNetworkQuality.FAIR -> Color(0xFFF5B041)
                                CallNetworkQuality.POOR -> CallRed
                                CallNetworkQuality.UNKNOWN -> Color(0xFF9EB1B5)
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color.Black.copy(alpha = 0.55f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.SignalCellularAlt,
                                        contentDescription = "Network quality ${session.networkStats.quality.label}",
                                        tint = badgeColor,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = if (session.networkStats.rttMs > 0) {
                                            "${session.networkStats.quality.label} • ${session.networkStats.rttMs}ms"
                                        } else {
                                            session.networkStats.quality.label
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = badgeColor,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }

                Surface(
                    shape = CircleShape,
                    color = Color(0xFF1F2C30).copy(alpha = 0.85f),
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable { showAddParticipantDialog = true }
                        .testTag("call_add_participant_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.PersonAdd,
                            contentDescription = "Add participant",
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            // Muted status pill matching reference screenshots
            if (session.isMuted && (!isIncoming || session.receiverAccepted)) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color(0xFF1F2C30).copy(alpha = 0.88f),
                    modifier = Modifier.padding(top = 6.dp)
                ) {
                    Text(
                        text = "You are muted.",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp)
                    )
                }
            }

            // Center: Large circular profile avatar (or subtle spacer when video is fullscreen)
            if (!showRemoteVideo) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    UserAvatar(
                        name = resolvedName,
                        photoUrl = peerPhotoUrl,
                        size = 186.dp,
                        ringColor = if (rtcState.iceConnected) CallifyEmerald else Color(0xFF284247)
                    )
                    if (isGroupCall) {
                        Text(
                            text = "${call.participantUids.size} participants",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color(0xFF9EB1B5)
                        )
                    }
                    if (isVideoActive && rtcState.iceConnected && !showRemoteVideo) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFF1F2C30).copy(alpha = 0.85f),
                            modifier = Modifier.padding(top = 4.dp)
                        ) {
                            Text(
                                text = "Camera is off",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                    if (!permissionsChecked) {
                        // silent while requesting permission
                    } else if (!hasAudioPerm) {
                        TextButton(onClick = { permLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO)) }) {
                            Text("Allow microphone", color = CallRed, style = MaterialTheme.typography.labelMedium)
                        }
                    } else if (isCallFailed) {
                        TextButton(
                            onClick = { ActiveCallSessionManager.reconnect() },
                            modifier = Modifier.testTag("call_retry_button")
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, tint = CallifyEmerald, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Try again", color = CallifyEmerald)
                        }
                    }
                }
            } else {
                Spacer(Modifier.height(12.dp))
            }

            // Bottom area: Incoming Accept/Decline OR WhatsApp-style 2x3 translucent rounded control card
            if (isIncoming && !session.receiverAccepted) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.padding(bottom = 18.dp)
                ) {
                    TextButton(onClick = onSilenceRinger) {
                        Text("Silence ringer", color = Color(0xFFB7C4C7))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(56.dp)) {
                        CallRoundAction(Icons.Default.CallEnd, strings.reject, CallRed) {
                            onSilenceRinger()
                            ActiveCallSessionManager.endAndRelease(context)
                            onUpdateStatus("rejected", 0L)
                            onDismiss()
                        }
                        CallRoundAction(Icons.Default.Call, strings.accept, CallifyEmerald) {
                            onSilenceRinger()
                            ActiveCallSessionManager.markReceiverAccepted()
                            onAccept()
                        }
                    }
                }
            } else {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    // Quick live filter toggle chip when camera is active
                    if (isVideoActive && session.isCameraOn && !session.isScreenSharing && controlsVisible) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = if (showFilterBar || session.filterState.enabled) CallifyEmerald.copy(alpha = 0.28f) else Color(0xFF1F2C30).copy(alpha = 0.82f),
                            border = BorderStroke(
                                1.dp,
                                if (session.filterState.enabled) CallifyEmerald else Color.White.copy(alpha = 0.14f)
                            ),
                            modifier = Modifier
                                .align(Alignment.Start)
                                .clip(RoundedCornerShape(20.dp))
                                .clickable { showFilterBar = !showFilterBar }
                                .testTag("call_filter_toggle_chip")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.FilterVintage,
                                    contentDescription = "Live camera filters",
                                    tint = if (session.filterState.enabled) CallifyEmerald else Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = if (session.filterState.enabled) session.filterState.filter.label else "Filter",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White
                                )
                            }
                        }
                    }

                    // Inline translucent live camera filter strip + brightness slider
                    AnimatedVisibility(
                        visible = showFilterBar && isVideoActive && session.isCameraOn && !session.isScreenSharing && controlsVisible,
                        enter = fadeIn() + slideInVertically { it / 2 },
                        exit = fadeOut() + slideOutVertically { it / 2 }
                    ) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = Color(0xFF141D20).copy(alpha = 0.92f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    LiveCameraFilter.entries.forEach { preset ->
                                        val selected = if (preset == LiveCameraFilter.ORIGINAL) {
                                            !session.filterState.enabled || session.filterState.filter == LiveCameraFilter.ORIGINAL
                                        } else {
                                            session.filterState.enabled && session.filterState.filter == preset
                                        }
                                        FilterChip(
                                            selected = selected,
                                            onClick = { ActiveCallSessionManager.setVideoFilter(preset) },
                                            label = { Text(preset.label, maxLines = 1) },
                                            modifier = Modifier.testTag("call_filter_${preset.id}")
                                        )
                                    }
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "Brightness",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFFB7C4C7),
                                        modifier = Modifier.width(68.dp)
                                    )
                                    Slider(
                                        value = session.filterState.brightness,
                                        onValueChange = { ActiveCallSessionManager.setFilterBrightness(it) },
                                        valueRange = -0.35f..0.35f,
                                        colors = SliderDefaults.colors(
                                            thumbColor = CallifyEmerald,
                                            activeTrackColor = CallifyEmerald
                                        ),
                                        modifier = Modifier.weight(1f).testTag("call_filter_brightness_slider")
                                    )
                                }
                            }
                        }
                    }

                    AnimatedVisibility(
                        visible = controlsVisible,
                        enter = fadeIn() + slideInVertically { it / 2 },
                        exit = fadeOut() + slideOutVertically { it / 2 }
                    ) {
                        Surface(
                            shape = RoundedCornerShape(28.dp),
                            color = Color(0xFF141D20).copy(alpha = 0.90f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.06f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp)
                        ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 22.dp),
                        verticalArrangement = Arrangement.spacedBy(20.dp)
                    ) {
                        // Row 1: Speaker • Video • Mute
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            WhatsAppCallGridButton(
                                icon = if (session.isSpeakerOn) Icons.Default.VolumeUp else Icons.Default.VolumeOff,
                                label = "Speaker",
                                active = session.isSpeakerOn,
                                testTag = "call_speaker_button",
                                onClick = { ActiveCallSessionManager.toggleSpeaker() }
                            )
                            WhatsAppCallGridButton(
                                icon = if (session.isVideo && session.isCameraOn) Icons.Default.Videocam else Icons.Default.VideocamOff,
                                label = "Video",
                                active = session.isVideo && session.isCameraOn,
                                enabled = true,
                                testTag = "call_video_button",
                                onClick = {
                                    if (!hasCameraPerm) {
                                        upgradeVideoPermLauncher.launch(Manifest.permission.CAMERA)
                                    } else {
                                        val wasVideo = session.isVideo
                                        ActiveCallSessionManager.toggleOrUpgradeVideo(hasCameraPerm = true)
                                        if (!wasVideo && isCaller) {
                                            scope.launch {
                                                repository.updateCallType(call.id, if (isGroupCall) "group_video" else "video")
                                            }
                                        }
                                    }
                                }
                            )
                            WhatsAppCallGridButton(
                                icon = if (session.isMuted) Icons.Default.MicOff else Icons.Default.Mic,
                                label = "Mute",
                                active = session.isMuted,
                                testTag = "call_mute_button",
                                onClick = { ActiveCallSessionManager.toggleMute() }
                            )
                        }
                        // Row 2: More • Share • End
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            WhatsAppCallGridButton(
                                icon = Icons.Default.MoreHoriz,
                                label = "More",
                                active = showMoreDialog,
                                testTag = "call_more_button",
                                onClick = { showMoreDialog = true }
                            )
                            WhatsAppCallGridButton(
                                icon = if (session.isScreenSharing) Icons.Default.StopScreenShare else Icons.Default.ScreenShare,
                                label = "Share",
                                active = session.isScreenSharing,
                                testTag = "call_share_button",
                                onClick = {
                                    if (session.isScreenSharing) {
                                        ActiveCallSessionManager.stopScreenShare(context)
                                    } else {
                                        try {
                                            val mpm = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                                            screenShareLauncher.launch(mpm.createScreenCaptureIntent())
                                        } catch (_: Exception) {
                                            // Graceful fallback: share invite link via Android Share Sheet
                                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                                type = "text/plain"
                                                putExtra(Intent.EXTRA_TEXT, "Join my Callify call with $resolvedName")
                                            }
                                            context.startActivity(Intent.createChooser(sendIntent, "Share call"))
                                        }
                                    }
                                }
                            )
                            WhatsAppCallGridButton(
                                icon = Icons.Default.CallEnd,
                                label = "End",
                                active = false,
                                containerColor = Color(0xFFE5394A),
                                iconTint = Color.White,
                                testTag = "call_end_button",
                                onClick = {
                                    val endStatus = if (isCaller && call.status == "ringing" && !rtcState.iceConnected) {
                                        "missed"
                                    } else {
                                        "ended"
                                    }
                                    val finalDuration = maxOf(session.durationSeconds, call.durationSeconds)
                                    ActiveCallSessionManager.endAndRelease(context)
                                    onUpdateStatus(endStatus, finalDuration)
                                    onDismiss()
                                }
                            )
                        }
                    }
                }
                }
            }
        }
    }
    }

    if (showMoreDialog) {
        AlertDialog(
            onDismissRequest = { showMoreDialog = false },
            title = { Text("Call options") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    CallMoreRow(Icons.Default.VolumeUp, if (session.isSpeakerOn) "Switch to earpiece" else "Switch to speaker") {
                        showMoreDialog = false
                        ActiveCallSessionManager.toggleSpeaker()
                    }
                    if (isVideoActive && session.isCameraOn) {
                        CallMoreRow(Icons.Default.Cameraswitch, "Switch camera") {
                            showMoreDialog = false
                            ActiveCallSessionManager.switchCamera()
                        }
                        if (!session.isScreenSharing) {
                            CallMoreRow(Icons.Default.FilterVintage, if (showFilterBar) "Hide live filters" else "Live camera filters") {
                                showMoreDialog = false
                                showFilterBar = !showFilterBar
                                controlsVisible = true
                            }
                        }
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        CallMoreRow(Icons.Default.PictureInPictureAlt, "Picture-in-Picture mode") {
                            showMoreDialog = false
                            val ok = enterAndroidPipIfSupported(context)
                            if (!ok) {
                                ActiveCallSessionManager.setMinimized(true)
                                onMinimize()
                            }
                        }
                    }
                    CallMoreRow(Icons.Default.PersonAdd, "Add participant") {
                        showMoreDialog = false
                        showAddParticipantDialog = true
                    }
                    CallMoreRow(Icons.Default.Refresh, "Reconnect audio") {
                        showMoreDialog = false
                        ActiveCallSessionManager.reconnect()
                    }
                    CallMoreRow(Icons.Default.Share, "Share call invite") {
                        showMoreDialog = false
                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, "Join my Callify call with $resolvedName")
                        }
                        try {
                            context.startActivity(Intent.createChooser(sendIntent, "Share call invite"))
                        } catch (_: Exception) {}
                    }
                    CallMoreRow(Icons.Default.Info, "Call info") {
                        showMoreDialog = false
                        showCallInfoDialog = true
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showMoreDialog = false }) { Text("Close") }
            }
        )
    }

    if (showCallInfoDialog) {
        AlertDialog(
            onDismissRequest = { showCallInfoDialog = false },
            title = { Text("Call info") },
            text = {
                Text(
                    text = ActiveCallSessionManager.diagnosticSummary(),
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = {
                TextButton(onClick = { showCallInfoDialog = false }) { Text("OK") }
            }
        )
    }

    if (showAddParticipantDialog) {
        val candidates = directory.filter {
            it.userId != currentUserId &&
                it.userId !in call.participantUids &&
                (participantQuery.isBlank() ||
                    it.displayName.contains(participantQuery, ignoreCase = true) ||
                    it.username.contains(participantQuery, ignoreCase = true))
        }
        AlertDialog(
            onDismissRequest = { showAddParticipantDialog = false },
            title = { Text("Add participant") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = participantQuery,
                        onValueChange = { participantQuery = it },
                        placeholder = { Text("Search users") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (candidates.isEmpty()) {
                        Text(
                            "No other Callify users available right now.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        candidates.take(6).forEach { entry ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        showAddParticipantDialog = false
                                        scope.launch {
                                            repository.addParticipantToCall(call, entry.userId)
                                                .onSuccess {
                                                    Toast.makeText(context, "Invited ${entry.displayName}", Toast.LENGTH_SHORT).show()
                                                }
                                                .onFailure { err ->
                                                    Toast.makeText(context, err.message ?: "Could not add participant", Toast.LENGTH_SHORT).show()
                                                }
                                        }
                                    }
                                    .padding(vertical = 8.dp, horizontal = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                UserAvatar(name = entry.displayName, photoUrl = entry.photoUrl, size = 36.dp)
                                Spacer(Modifier.width(10.dp))
                                Column {
                                    Text(entry.displayName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                    Text("@${entry.username}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAddParticipantDialog = false }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun CallBackdropPattern(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val step = 64.dp.toPx()
        val stroke = Stroke(width = 1.dp.toPx())
        val tint = Color.White.copy(alpha = 0.03f)
        var y = 0f
        var row = 0
        while (y < size.height + step) {
            var x = if (row % 2 == 0) 0f else step / 2f
            while (x < size.width + step) {
                drawCircle(color = tint, radius = 10.dp.toPx(), center = Offset(x, y), style = stroke)
                drawLine(color = tint, start = Offset(x - 16.dp.toPx(), y + 18.dp.toPx()), end = Offset(x - 4.dp.toPx(), y + 18.dp.toPx()), strokeWidth = 1.dp.toPx())
                x += step
            }
            y += step
            row++
        }
    }
}

@Composable
private fun WhatsAppCallGridButton(
    icon: ImageVector,
    label: String,
    active: Boolean,
    enabled: Boolean = true,
    containerColor: Color? = null,
    iconTint: Color? = null,
    testTag: String,
    onClick: () -> Unit
) {
    val bg = containerColor ?: if (active) Color.White else Color(0xFF232F32)
    val fg = iconTint ?: if (active) Color(0xFF0A1416) else Color.White.copy(alpha = if (enabled) 0.95f else 0.45f)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(84.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 4.dp)
            .testTag(testTag)
    ) {
        Surface(
            shape = CircleShape,
            color = bg,
            modifier = Modifier.size(58.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = fg,
                    modifier = Modifier.size(26.dp)
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = Color.White.copy(alpha = 0.92f),
            maxLines = 1
        )
    }
}

@Composable
private fun CallMoreRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = label, tint = CallifyEmerald, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(14.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun CallRoundAction(icon: ImageVector, label: String, bg: Color, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            shape = CircleShape,
            color = bg,
            modifier = Modifier.size(66.dp).clickable(onClick = onClick)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    icon,
                    contentDescription = label,
                    tint = if (bg == CallifyEmerald) CallifyOnEmerald else Color.White,
                    modifier = Modifier.size(30.dp)
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = Color.White)
    }
}
