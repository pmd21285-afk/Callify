package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Report
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import com.example.ui.components.parseHexColor
import com.example.util.CallifyMediaHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.CallifyAdminViewModel
import com.example.data.CallifyConstants
import com.example.data.PlatformSettings
import com.example.data.UiState
import com.example.ui.components.EmeraldIconBadge
import com.example.ui.components.formatShortTime
import com.example.ui.theme.AdminGold
import com.example.ui.theme.CallRed

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SuperAdminScreen(
    adminViewModel: CallifyAdminViewModel,
    platformSettings: PlatformSettings?,
    onNotify: (String) -> Unit,
    onBack: () -> Unit
) {
    // 0 = Dashboard menu (exact mockup), 1 = Users, 2 = Groups, 3 = Communities, 4 = Reports, 5 = System Settings, 6 = Audit Logs, 7 = Admins
    var section by remember { mutableIntStateOf(0) }
    BackHandler {
        if (section == 0) onBack() else section = 0
    }

    val users = (adminViewModel.usersState.collectAsStateWithLifecycle().value as? UiState.Success)?.data.orEmpty()
    val chats = (adminViewModel.chatsState.collectAsStateWithLifecycle().value as? UiState.Success)?.data.orEmpty()
    val communities = (adminViewModel.communitiesState.collectAsStateWithLifecycle().value as? UiState.Success)?.data.orEmpty()
    val calls = (adminViewModel.callsState.collectAsStateWithLifecycle().value as? UiState.Success)?.data.orEmpty()
    val reports = (adminViewModel.reportsState.collectAsStateWithLifecycle().value as? UiState.Success)?.data.orEmpty()
    val admins = (adminViewModel.adminsState.collectAsStateWithLifecycle().value as? UiState.Success)?.data.orEmpty()
    val logs = (adminViewModel.auditLogsState.collectAsStateWithLifecycle().value as? UiState.Success)?.data.orEmpty()

    val titleText = when (section) {
        1 -> "User Management"
        2 -> "Group Management"
        3 -> "Community Management"
        4 -> "Report Management"
        5 -> "System Settings"
        6 -> "Activity Logs"
        7 -> "Admin Roles"
        8 -> "Official Update Story"
        else -> "Admin Dashboard"
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                navigationIcon = {
                    IconButton(
                        onClick = { if (section == 0) onBack() else section = 0 },
                        modifier = Modifier.testTag("admin_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    Column {
                        Text(titleText, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        if (section == 0) {
                            Text(
                                text = if (adminViewModel.isSuperAdmin) "Super Admin Panel" else "Admin Panel",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                actions = {
                    if (section == 0) {
                        IconButton(onClick = { section = 5 }) {
                            Icon(Icons.Default.Settings, contentDescription = "System Settings")
                        }
                    }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            when (section) {
                0 -> LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    item {
                        AdminMenuCard(
                            icon = Icons.Default.People,
                            title = "User Management",
                            subtitle = "View, edit, manage users (${users.size})",
                            onClick = { section = 1 }
                        )
                    }
                    item {
                        AdminMenuCard(
                            icon = Icons.Default.Groups,
                            title = "Group Management",
                            subtitle = "Manage groups and members (${chats.count { it.chatType == "group" }})",
                            onClick = { section = 2 }
                        )
                    }
                    item {
                        AdminMenuCard(
                            icon = Icons.Default.Hub,
                            title = "Community Management",
                            subtitle = "Manage communities (${communities.size})",
                            onClick = { section = 3 }
                        )
                    }
                    item {
                        AdminMenuCard(
                            icon = Icons.Default.Report,
                            title = "Report Management",
                            subtitle = "View and handle reports (${reports.count { it.status == "open" }} open)",
                            onClick = { section = 4 }
                        )
                    }
                    item {
                        AdminMenuCard(
                            icon = Icons.Default.Settings,
                            title = "System Settings",
                            subtitle = "App settings and configurations",
                            onClick = { section = 5 }
                        )
                    }
                    item {
                        AdminMenuCard(
                            icon = Icons.Default.History,
                            title = "Activity Logs",
                            subtitle = "Track admin activities (${logs.size})",
                            onClick = { section = 6 }
                        )
                    }
                    item {
                        AdminMenuCard(
                            icon = Icons.Default.Assessment,
                            title = "Admin Roles",
                            subtitle = "Appoint or review moderators (${admins.size})",
                            onClick = { section = 7 }
                        )
                    }
                    if (adminViewModel.isSuperAdmin) {
                        item {
                            AdminMenuCard(
                                icon = Icons.Default.Campaign,
                                title = "Official Update Story",
                                subtitle = "Publish verified announcements to all users",
                                onClick = { section = 8 }
                            )
                        }
                    }
                    item { Spacer(Modifier.height(6.dp)) }
                    item {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.5.dp, AdminGold.copy(alpha = 0.65f)),
                            modifier = Modifier.fillMaxWidth().clickable { section = 7 }
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(AdminGold.copy(alpha = 0.2f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Default.WorkspacePremium,
                                        contentDescription = null,
                                        tint = AdminGold,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                                Spacer(Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (adminViewModel.isSuperAdmin) "Super Admin" else "Admin",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Full access to all features • ${calls.size} calls",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.primary
                                ) {
                                    Text(
                                        text = "Active",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                1 -> LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(users, key = { it.id }) { u ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(u.displayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text("@${u.username} • ${u.userId.take(16)}…", style = MaterialTheme.typography.labelSmall)
                                Text(
                                    text = "Presence: ${u.presence} • Suspended: ${u.suspended} • Banned: ${u.banned}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (u.banned || u.suspended) CallRed else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                val isTargetAdmin = admins.any { it.adminUid == u.userId }
                                if (u.userId != adminViewModel.currentUserId && (adminViewModel.isSuperAdmin || !isTargetAdmin)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                                        OutlinedButton(onClick = {
                                            adminViewModel.moderateUser(u.userId, !u.suspended, u.banned, onNotify)
                                        }) { Text(if (u.suspended) "Unsuspend" else "Suspend") }
                                        OutlinedButton(onClick = {
                                            adminViewModel.moderateUser(u.userId, u.suspended, !u.banned, onNotify)
                                        }) { Text(if (u.banned) "Unban" else "Ban") }
                                    }
                                }
                            }
                        }
                    }
                }
                2 -> {
                    val groups = chats.filter { it.chatType == "group" }
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (groups.isEmpty()) {
                            item {
                                Text("No groups created yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        items(groups, key = { "grp_${it.id}" }) { g ->
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Text(g.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    if (g.description.isNotBlank()) {
                                        Text(g.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Text(
                                        text = "Members: ${g.memberUids.size} • Admins: ${g.adminUids.size}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
                3 -> LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (communities.isEmpty()) {
                        item {
                            Text("No communities or channels yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    items(communities, key = { "comm_${it.id}" }) { c ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(c.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                if (c.description.isNotBlank()) {
                                    Text(c.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text(
                                    text = "${c.kind.uppercase()} • ${c.visibility} • Followers: ${c.followerCount}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
                4 -> LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (reports.isEmpty()) {
                        item {
                            Text("No reports submitted.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    items(reports, key = { it.id }) { r ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text("${r.targetType.uppercase()}: ${r.reason}", fontWeight = FontWeight.Bold)
                                Text(r.details, style = MaterialTheme.typography.bodySmall)
                                Text("Status: ${r.status} • ${formatShortTime(r.createdAt)}", style = MaterialTheme.typography.labelSmall)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                                    OutlinedButton(onClick = { adminViewModel.resolveReport(r.id, "resolved", onNotify) }) { Text("Resolve") }
                                    OutlinedButton(onClick = { adminViewModel.resolveReport(r.id, "dismissed", onNotify) }) { Text("Dismiss") }
                                }
                            }
                        }
                    }
                }
                5 -> AdminOverviewTab(
                    usersCount = users.size,
                    onlineCount = users.count { it.presence == "online" },
                    chatsCount = chats.size,
                    groupsCount = chats.count { it.chatType == "group" },
                    channelsCount = communities.count { it.kind == "channel" },
                    callsCount = calls.size,
                    openReports = reports.count { it.status == "open" },
                    platformSettings = platformSettings,
                    canEditSettings = adminViewModel.isSuperAdmin,
                    onSaveSettings = { ann, maint, grp, ch, mb ->
                        adminViewModel.saveSettings(ann, maint, grp, ch, mb, onNotify)
                    }
                )
                6 -> LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(logs, key = { it.id }) { log ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(log.action.uppercase(), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                Text(log.summary, style = MaterialTheme.typography.bodySmall)
                                Text("Actor: ${log.actorUid.take(14)}… • ${formatShortTime(log.createdAt)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
                7 -> {
                    var newAdminUid by remember { mutableStateOf("") }
                    var newRole by remember { mutableStateOf("Moderator") }
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = AdminGold.copy(alpha = 0.14f))
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Text("Super Admin Verified", fontWeight = FontWeight.Bold)
                                    Text(
                                        text = if (adminViewModel.isSuperAdmin) {
                                            "Verified Firebase Phone & Google Email identity"
                                        } else {
                                            "Protected Super Admin authority • Moderator actions logged"
                                        },
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                        if (adminViewModel.isSuperAdmin) {
                            item {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(newAdminUid, { newAdminUid = it }, label = { Text("User Firebase UID") }, modifier = Modifier.fillMaxWidth())
                                    OutlinedTextField(newRole, { newRole = it }, label = { Text("Role label") }, modifier = Modifier.fillMaxWidth())
                                    Button(onClick = {
                                        adminViewModel.appointAdmin(newAdminUid, newRole) { msg ->
                                            onNotify(msg); newAdminUid = ""
                                        }
                                    }) { Text("Appoint Admin") }
                                }
                            }
                        }
                        items(admins, key = { it.id }) { a ->
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.AdminPanelSettings, contentDescription = null, tint = AdminGold)
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(a.roleLabel, fontWeight = FontWeight.Bold)
                                        Text(a.adminUid, style = MaterialTheme.typography.labelSmall)
                                    }
                                    if (adminViewModel.isSuperAdmin) {
                                        IconButton(onClick = { adminViewModel.removeAdmin(a.adminUid, onNotify) }) {
                                            Icon(Icons.Default.Delete, contentDescription = "Remove admin", tint = CallRed)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                8 -> {
                    val context = LocalContext.current
                    val scope = rememberCoroutineScope()
                    var selectedCategory by remember { mutableStateOf(CallifyConstants.OFFICIAL_UPDATE_CATEGORIES.first()) }
                    var statusType by remember { mutableStateOf("text") }
                    var messageText by remember { mutableStateOf("") }
                    var selectedBg by remember { mutableStateOf("#0F172A") }
                    var previewDataUrl by remember { mutableStateOf("") }
                    var videoLabel by remember { mutableStateOf("") }
                    var processingMedia by remember { mutableStateOf(false) }
                    var mediaError by remember { mutableStateOf("") }
                    var publishing by remember { mutableStateOf(false) }

                    val previewBitmap = remember(previewDataUrl) {
                        if (previewDataUrl.isNotBlank()) CallifyMediaHelper.decodeDataUrlBitmap(previewDataUrl)?.asImageBitmap()
                        else null
                    }

                    val mediaPicker = rememberLauncherForActivityResult(
                        contract = ActivityResultContracts.PickVisualMedia()
                    ) { uri ->
                        if (uri != null) {
                            mediaError = ""
                            processingMedia = true
                            scope.launch {
                                if (statusType == "photo") {
                                    val compressed = withContext(Dispatchers.IO) {
                                        CallifyMediaHelper.compressStoryPhotoDataUrl(context, uri)
                                    }
                                    processingMedia = false
                                    if (compressed != null) previewDataUrl = compressed
                                    else mediaError = "Could not compress this image. Try another photo."
                                } else {
                                    val thumb = withContext(Dispatchers.IO) {
                                        CallifyMediaHelper.extractVideoThumbnailDataUrl(context, uri)
                                    }
                                    processingMedia = false
                                    if (thumb != null) {
                                        previewDataUrl = thumb.first
                                        val secs = thumb.second
                                        val dur = if (secs > 0L) String.format("%d:%02d", secs / 60, secs % 60) else "clip"
                                        videoLabel = "Official Video ($dur)"
                                    } else {
                                        previewDataUrl = ""
                                        videoLabel = "Official Video Notice"
                                    }
                                }
                            }
                        }
                    }

                    val cameraLauncher = rememberLauncherForActivityResult(
                        contract = ActivityResultContracts.TakePicturePreview()
                    ) { bmp ->
                        if (bmp != null) {
                            mediaError = ""
                            statusType = "photo"
                            processingMedia = true
                            scope.launch {
                                val compressed = withContext(Dispatchers.IO) {
                                    CallifyMediaHelper.compressStoryBitmapToDataUrl(bmp)
                                }
                                processingMedia = false
                                if (compressed != null) previewDataUrl = compressed
                                else mediaError = "Could not prepare camera photo."
                            }
                        }
                    }

                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = AdminGold.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, AdminGold.copy(alpha = 0.45f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(Icons.Default.Verified, contentDescription = null, tint = AdminGold)
                                    Text(
                                        "Official updates appear with a verified gold badge on every user's Chats Dashboard and Updates tab for 7 days. Restricted server-side to verified Super Admin only.",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                        item {
                            Text("Format", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                                            mediaError = ""
                                            if (key == "text") {
                                                previewDataUrl = ""
                                                videoLabel = ""
                                            }
                                        },
                                        leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                        label = { Text(label) }
                                    )
                                }
                            }
                        }
                        item {
                            // Live Official Update Preview Card
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = parseHexColor(selectedBg),
                                border = BorderStroke(1.dp, AdminGold.copy(alpha = 0.65f)),
                                modifier = Modifier.fillMaxWidth().height(176.dp)
                            ) {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    if (statusType == "photo" && previewBitmap != null) {
                                        Image(
                                            bitmap = previewBitmap,
                                            contentDescription = "Official photo preview",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                        Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.25f)))
                                    } else if (statusType == "video" && previewBitmap != null) {
                                        Image(
                                            bitmap = previewBitmap,
                                            contentDescription = "Official video preview",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                        Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)))
                                    }

                                    // Gold verified header badge inside preview
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = Color.Black.copy(alpha = 0.55f),
                                        modifier = Modifier.align(Alignment.TopStart).padding(10.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            Icon(Icons.Default.Verified, contentDescription = null, tint = AdminGold, modifier = Modifier.size(14.dp))
                                            Text(
                                                text = "Callify Official • $selectedCategory",
                                                color = AdminGold,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }

                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.padding(horizontal = 16.dp)
                                    ) {
                                        if (statusType == "video") {
                                            Icon(
                                                Icons.Default.PlayCircleOutline,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(40.dp)
                                            )
                                        }
                                        if (statusType != "photo" || previewBitmap == null) {
                                            Text(
                                                text = messageText.ifBlank {
                                                    when (statusType) {
                                                        "photo" -> "Select a photo for this Official Update"
                                                        "video" -> videoLabel.ifBlank { "Select a video or write a notice" }
                                                        else -> "Live Official Update Preview"
                                                    }
                                                },
                                                color = Color.White,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                textAlign = TextAlign.Center,
                                                maxLines = 4
                                            )
                                        }
                                    }

                                    if (statusType == "photo" && previewBitmap != null && messageText.isNotBlank()) {
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = Color.Black.copy(alpha = 0.62f),
                                            modifier = Modifier.align(Alignment.BottomCenter).padding(10.dp)
                                        ) {
                                            Text(
                                                text = messageText,
                                                color = Color.White,
                                                style = MaterialTheme.typography.bodySmall,
                                                maxLines = 2,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                            )
                                        }
                                    }

                                    if (processingMedia) {
                                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth().align(Alignment.BottomCenter))
                                    }
                                }
                            }
                        }
                        if (statusType == "photo" || statusType == "video") {
                            item {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    OutlinedButton(
                                        enabled = !processingMedia && !publishing,
                                        onClick = {
                                            val type = if (statusType == "video") ActivityResultContracts.PickVisualMedia.VideoOnly
                                            else ActivityResultContracts.PickVisualMedia.ImageOnly
                                            mediaPicker.launch(PickVisualMediaRequest(type))
                                        },
                                        modifier = Modifier.weight(1f).testTag("official_media_gallery_btn")
                                    ) {
                                        Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(if (statusType == "video") "Pick Video" else "Gallery")
                                    }
                                    if (statusType == "photo") {
                                        OutlinedButton(
                                            enabled = !processingMedia && !publishing,
                                            onClick = { cameraLauncher.launch(null) },
                                            modifier = Modifier.weight(1f).testTag("official_media_camera_btn")
                                        ) {
                                            Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Camera")
                                        }
                                    }
                                }
                                if (statusType == "video") {
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        "Zero-Budget Spark Free Plan: video preview frame, duration & caption sync to every user (no paid Firebase Storage required).",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (mediaError.isNotBlank()) {
                                    Text(mediaError, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                        item {
                            Text("Category", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CallifyConstants.OFFICIAL_UPDATE_CATEGORIES.forEach { cat ->
                                    FilterChip(
                                        selected = selectedCategory == cat,
                                        onClick = { selectedCategory = cat },
                                        label = { Text(cat) }
                                    )
                                }
                            }
                        }
                        item {
                            Text("Background Accent", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf("#0F172A", "#064E3B", "#312E81", "#7C2D12", "#4C0519", "#1E293B").forEach { hex ->
                                    Box(
                                        modifier = Modifier
                                            .size(30.dp)
                                            .clip(CircleShape)
                                            .background(parseHexColor(hex))
                                            .clickable { selectedBg = hex }
                                    )
                                }
                            }
                        }
                        item {
                            OutlinedTextField(
                                value = messageText,
                                onValueChange = { messageText = it.take(400) },
                                label = { Text(if (statusType == "photo") "Photo caption" else "Announcement message") },
                                placeholder = { Text("Write upcoming features, bug fixes, or maintenance details...") },
                                minLines = 3,
                                maxLines = 6,
                                modifier = Modifier.fillMaxWidth().testTag("official_announcement_input")
                            )
                        }
                        item {
                            val canPublish = !publishing && !processingMedia && when (statusType) {
                                "photo" -> previewDataUrl.isNotBlank()
                                "video" -> messageText.isNotBlank() || videoLabel.isNotBlank()
                                else -> messageText.isNotBlank()
                            }
                            Button(
                                enabled = canPublish,
                                onClick = {
                                    publishing = true
                                    val finalContent = when (statusType) {
                                        "photo" -> messageText.trim().ifBlank { "Official Photo Update" }
                                        "video" -> messageText.trim().ifBlank { videoLabel }
                                        else -> messageText.trim()
                                    }
                                    adminViewModel.publishOfficialStatus(
                                        content = finalContent,
                                        bgHex = selectedBg,
                                        officialCategory = selectedCategory,
                                        statusType = statusType,
                                        caption = if (statusType == "photo" || statusType == "video") messageText.trim() else "",
                                        mediaDataUrl = if (statusType == "photo" || statusType == "video") previewDataUrl else ""
                                    ) { ok, msg ->
                                        publishing = false
                                        onNotify(msg)
                                        if (ok) {
                                            messageText = ""
                                            previewDataUrl = ""
                                            videoLabel = ""
                                            section = 0
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(24.dp),
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("official_announcement_publish")
                            ) {
                                Icon(Icons.Default.Campaign, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(if (publishing) "Publishing..." else "Publish Official Story", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminMenuCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            EmeraldIconBadge(
                icon = icon,
                size = 44.dp,
                iconSize = 22.dp,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            )
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun AdminOverviewTab(
    usersCount: Int,
    onlineCount: Int,
    chatsCount: Int,
    groupsCount: Int,
    channelsCount: Int,
    callsCount: Int,
    openReports: Int,
    platformSettings: PlatformSettings?,
    canEditSettings: Boolean,
    onSaveSettings: (String, Boolean, Boolean, Boolean, Long) -> Unit
) {
    var announcement by remember(platformSettings?.announcement) { mutableStateOf(platformSettings?.announcement ?: "") }
    var maintenance by remember(platformSettings?.maintenanceMode) { mutableStateOf(platformSettings?.maintenanceMode ?: false) }
    var allowGroups by remember(platformSettings?.allowNewGroups) { mutableStateOf(platformSettings?.allowNewGroups ?: true) }
    var allowChannels by remember(platformSettings?.allowPublicChannels) { mutableStateOf(platformSettings?.allowPublicChannels ?: true) }
    var maxMb by remember(platformSettings?.maxUploadMb) { mutableStateOf((platformSettings?.maxUploadMb ?: 25L).toString()) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                KpiCard("Users", "$usersCount", Modifier.weight(1f))
                KpiCard("Online", "$onlineCount", Modifier.weight(1f))
                KpiCard("Calls", "$callsCount", Modifier.weight(1f))
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                KpiCard("Chats", "$chatsCount", Modifier.weight(1f))
                KpiCard("Groups", "$groupsCount", Modifier.weight(1f))
                KpiCard("Channels", "$channelsCount", Modifier.weight(1f))
            }
        }
        item {
            KpiCard("Open Reports", "$openReports", Modifier.fillMaxWidth())
        }
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Platform Settings", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    OutlinedTextField(
                        value = announcement,
                        onValueChange = { announcement = it },
                        label = { Text("Global Announcement") },
                        enabled = canEditSettings,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = maxMb,
                        onValueChange = { maxMb = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Max Upload Size (MB)") },
                        enabled = canEditSettings,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Maintenance mode", modifier = Modifier.weight(1f))
                        Switch(checked = maintenance, onCheckedChange = { maintenance = it }, enabled = canEditSettings)
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Allow new groups", modifier = Modifier.weight(1f))
                        Switch(checked = allowGroups, onCheckedChange = { allowGroups = it }, enabled = canEditSettings)
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Allow public channels", modifier = Modifier.weight(1f))
                        Switch(checked = allowChannels, onCheckedChange = { allowChannels = it }, enabled = canEditSettings)
                    }
                    if (canEditSettings) {
                        Spacer(Modifier.height(4.dp))
                        Button(
                            onClick = { onSaveSettings(announcement, maintenance, allowGroups, allowChannels, maxMb.toLongOrNull() ?: 25L) },
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) { Text("Save Settings", fontWeight = FontWeight.Bold) }
                    }
                }
            }
        }
    }
}

@Composable
private fun KpiCard(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
