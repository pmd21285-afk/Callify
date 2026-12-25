package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.DataUsage
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Feedback
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.data.BlockedEntry
import com.example.data.CallifyConstants
import com.example.data.ContactEntry
import com.example.data.UserProfile
import com.example.i18n.LocalCallifyStrings
import com.example.ui.components.UserAvatar
import com.example.ui.components.formatShortTime
import com.example.ui.theme.AdminGold
import com.example.ui.theme.CallRed
import com.example.util.AdRewardState
import com.example.util.CallNotificationPrefs
import com.example.util.CallifyNotifications
import com.example.util.CallifyRingtonePlayer
import com.example.util.ContactsReader
import com.example.util.DevicePhoneContact
import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.Slider
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.example.util.CallifyMediaHelper
import com.example.util.IncomingCallListenerService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private fun dirSizeBytes(dir: File?): Long {
    if (dir == null || !dir.exists()) return 0L
    return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
}

private fun formatMb(bytes: Long): String {
    val kb = bytes / 1024.0
    return if (kb < 1024) String.format("%.1f KB", kb) else String.format("%.2f MB", kb / 1024.0)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    currentUserId: String,
    profile: UserProfile?,
    blockedList: List<BlockedEntry>,
    contactsList: List<ContactEntry>,
    language: String,
    themeMode: String,
    appTheme: String,
    fontSize: String,
    chatsCount: Int,
    groupsCount: Int,
    callsCount: Int,
    isAdmin: Boolean,
    isSuperAdmin: Boolean,
    onBack: () -> Unit,
    onLanguageChange: (String) -> Unit,
    onThemeChange: (String) -> Unit,
    onAppThemeChange: (String) -> Unit,
    onFontSizeChange: (String) -> Unit,
    onUpdateProfile: (name: String, username: String, bio: String, photoUrl: String?) -> Unit,
    onUpdatePhoneNumber: (phone: String, allowPublicDirectory: Boolean) -> Unit = { _, _ -> },
    onUpdatePreferences: (Map<String, Any>) -> Unit,
    onUnblockUser: (String) -> Unit,
    onAddContact: (name: String, username: String, phone: String) -> Unit,
    onSubmitReport: (reason: String, details: String) -> Unit,
    onRecordBackup: () -> Unit,
    onOpenArchivedChats: () -> Unit,
    onOpenStarredMessages: () -> Unit,
    onOpenCallsHistory: () -> Unit,
    onOpenAdminDashboard: () -> Unit,
    onOpenQrScreen: () -> Unit = {},
    onDeleteAccount: () -> Unit,
    onSignOut: () -> Unit,
    rewardState: AdRewardState = AdRewardState(),
    isRewardedAdReady: Boolean = false,
    isRewardedAdLoading: Boolean = false,
    onWatchRewardedAd: () -> Unit = {},
    onOpenSmartUpdate: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val strings = LocalCallifyStrings.current

    var expandedSection by remember { mutableStateOf("account") }
    var showEditProfile by remember { mutableStateOf(false) }
    var showChangePhone by remember { mutableStateOf(false) }
    var showQr by remember { mutableStateOf(false) }
    var showBlocked by remember { mutableStateOf(false) }
    var showContacts by remember { mutableStateOf(false) }
    var showRingtonePicker by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var pickerConfig by remember { mutableStateOf<Triple<String, String, List<Pair<String, String>>>?>(null) }
    var supportConfig by remember { mutableStateOf<Pair<String, String>?>(null) }
    var infoDialog by remember { mutableStateOf<Triple<String, String, Boolean>?>(null) }
    var showSwitchAccountsDialog by remember { mutableStateOf(false) }
    var showGlobalWallpaperDialog by remember { mutableStateOf(false) }
    var switchTargetConfirm by remember { mutableStateOf<com.example.util.SavedAccount?>(null) }
    var removeAccountConfirm by remember { mutableStateOf<com.example.util.SavedAccount?>(null) }
    var savedAccounts by remember { mutableStateOf(com.example.util.SavedAccountsStore.getAccounts(context)) }
    var deviceContacts by remember { mutableStateOf<List<DevicePhoneContact>>(emptyList()) }
    var cacheBytes by remember { mutableLongStateOf(dirSizeBytes(context.cacheDir)) }
    var bgListenerEnabled by remember {
        mutableStateOf(CallNotificationPrefs.isBackgroundListenerEnabled(context))
    }

    val previewPlayer = remember(context) { CallifyRingtonePlayer(context) }
    DisposableEffect(previewPlayer) {
        onDispose { previewPlayer.stopRinging() }
    }

    val bgNotifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            CallNotificationPrefs.setBackgroundListenerEnabled(context, true)
            bgListenerEnabled = true
            IncomingCallListenerService.startIfPermitted(context)
        } else {
            CallNotificationPrefs.setBackgroundListenerEnabled(context, false)
            bgListenerEnabled = false
            IncomingCallListenerService.stop(context)
        }
    }

    val contactsPerm = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) deviceContacts = ContactsReader.loadDeviceContacts(context)
        showContacts = true
    }

    val updateManager = remember { com.example.util.CallifyUpdateManager(context) }
    var showUpdateCenterDialog by remember { mutableStateOf(false) }

    val scope = rememberCoroutineScope()
    var showPhotoStudio by remember { mutableStateOf(false) }
    var pendingPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var pendingPhotoBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var photoCropZoom by remember { mutableStateOf(1f) }
    var savingPhoto by remember { mutableStateOf(false) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pendingPhotoUri = uri
            pendingPhotoBitmap = null
            photoCropZoom = 1f
            showPhotoStudio = true
        }
    }

    val avatarCameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bmp ->
        if (bmp != null) {
            pendingPhotoBitmap = bmp
            pendingPhotoUri = null
            photoCropZoom = 1f
            showPhotoStudio = true
        }
    }

    fun privacyLabel(value: String): String =
        CallifyConstants.PRIVACY_OPTIONS.firstOrNull { it.first == value }?.second ?: "Everyone"

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                title = { Text("Profile", fontWeight = FontWeight.Bold) },
                actions = {
                    IconButton(onClick = onOpenQrScreen) {
                        Icon(Icons.Default.QrCode2, contentDescription = "My QR Code", tint = MaterialTheme.colorScheme.primary)
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 40.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = modifier.fillMaxSize().padding(padding)
        ) {
            // Centered Profile Header matching mockup
            item {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(96.dp)
                            .clickable {
                                showPhotoStudio = true
                            }
                            .testTag("settings_avatar_button")
                    ) {
                        UserAvatar(
                            name = profile?.displayName ?: "Callify User",
                            photoUrl = profile?.photoUrl ?: "",
                            size = 92.dp
                        )
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(30.dp).align(Alignment.BottomEnd)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Default.CameraAlt,
                                    contentDescription = "Change profile photo",
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = profile?.displayName ?: "Callify User",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "@${profile?.username ?: "user"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(14.dp))
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "Status",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 6.dp)
                        )
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.75f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showEditProfile = true }
                                .testTag("edit_profile_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = profile?.bio?.ifBlank { "Hey there! I am using Callify." } ?: "Hey there! I am using Callify.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 2,
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(
                                    Icons.Default.Edit,
                                    contentDescription = "Edit profile",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Protected Super Admin Card (ONLY when verified Super Admin / Admin)
            if (isAdmin) {
                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = AdminGold.copy(alpha = 0.16f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenAdminDashboard)
                            .testTag("open_super_admin_card")
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.AdminPanelSettings, contentDescription = "Admin", tint = AdminGold, modifier = Modifier.size(30.dp))
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isSuperAdmin) strings.superAdminDashboard else "Admin Moderation Panel",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (isSuperAdmin) {
                                        "Verified Super Admin • Users, groups, reports, analytics & logs"
                                    } else {
                                        "Authorized Moderator • Users, groups & report moderation"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // Callify Smart Update Center Card
            item {
                com.example.ui.components.SmartUpdateCard(
                    onClick = {
                        if (onOpenSmartUpdate != null) onOpenSmartUpdate()
                        else showUpdateCenterDialog = true
                    }
                )
            }

            // Rewards & Ad-Free Card (hidden while ADS_ENABLED == false)
            if (CallifyConstants.ADS_ENABLED) {
                item {
                    val isAdFree = rewardState.isAdFreeActive()
                    val minsLeft = rewardState.remainingAdFreeMinutes()
                Card(shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SettingsSectionHeader(Icons.Default.CardGiftcard, strings.rewardsSection, expanded = true, showArrow = false) {}
                        Text(strings.watchRewardedSubtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "${strings.rewardCreditsLabel}: ${rewardState.rewardCredits}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (isAdFree) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("${strings.adFreeActiveLabel} (${minsLeft}m)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                        Button(
                            onClick = onWatchRewardedAd,
                            enabled = !isRewardedAdLoading,
                            modifier = Modifier.fillMaxWidth().testTag("watch_rewarded_ad_button")
                        ) {
                            if (isRewardedAdLoading && !isRewardedAdReady) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                                Spacer(Modifier.width(8.dp))
                                Text(strings.loadingAd)
                            } else {
                                Icon(Icons.Default.CardGiftcard, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(strings.watchAdButton)
                            }
                        }
                    }
                }
            }
            }

            // 1. ACCOUNT & PRIVACY
            item {
                CollapsibleSettingsCard(
                    icon = Icons.Default.PrivacyTip,
                    title = "Account & Privacy",
                    subtitle = "Profile, OTP phone, 2FA, passkey, privacy & receipts",
                    expanded = expandedSection == "account",
                    onToggle = { expandedSection = if (expandedSection == "account") "" else "account" }
                ) {
                    SettingsClickRow(Icons.Default.AccountCircle, "Edit Profile") { showEditProfile = true }
                    SettingsClickRow(
                        Icons.Default.Phone,
                        "Change Phone Number",
                        buildString {
                            val hint = profile?.phoneHint.orEmpty()
                            if (hint.isNotBlank()) {
                                append(hint)
                                append(if (profile?.phonePublicConsent == true) " • Public" else " • Private")
                            } else {
                                append("Private (not shared)")
                            }
                        }
                    ) { showChangePhone = true }
                    ToggleSettingRow(
                        "Public Phone Search",
                        "Share phone number in public Callify directory (Off = private)",
                        profile?.phonePublicConsent ?: false
                    ) { enabled ->
                        val existingPhone = profile?.phoneHint?.trim().orEmpty()
                        if (enabled && existingPhone.isBlank()) {
                            showChangePhone = true
                        } else {
                            onUpdatePhoneNumber(existingPhone, enabled)
                        }
                    }
                    ToggleSettingRow("Two-Step Verification", "Extra verification on new logins", profile?.twoStepEnabled ?: false) {
                        onUpdatePreferences(mapOf("twoStepEnabled" to it))
                    }
                    ToggleSettingRow("Passkey Authentication", "Prefer passkey sign-in when server supports WebAuthn", profile?.passkeyEnabled ?: false) {
                        onUpdatePreferences(mapOf("passkeyEnabled" to it))
                    }
                    ToggleSettingRow("App Lock", "Protect Callify with device lock preference", profile?.appLockEnabled ?: false) {
                        onUpdatePreferences(mapOf("appLockEnabled" to it))
                    }
                    SettingsClickRow(Icons.Default.Block, "Blocked Users", "${blockedList.size}") { showBlocked = true }
                    SettingsClickRow(Icons.Default.PrivacyTip, "Last Seen Privacy", privacyLabel(profile?.lastSeenPrivacy ?: "everyone")) {
                        pickerConfig = Triple("Last Seen Privacy", "lastSeenPrivacy", CallifyConstants.PRIVACY_OPTIONS)
                    }
                    SettingsClickRow(Icons.Default.AccountCircle, "Profile Photo Privacy", privacyLabel(profile?.profilePhotoPrivacy ?: "everyone")) {
                        pickerConfig = Triple("Profile Photo Privacy", "profilePhotoPrivacy", CallifyConstants.PRIVACY_OPTIONS)
                    }
                    SettingsClickRow(Icons.Default.Info, "About Privacy", privacyLabel(profile?.aboutPrivacy ?: "everyone")) {
                        pickerConfig = Triple("About Privacy", "aboutPrivacy", CallifyConstants.PRIVACY_OPTIONS)
                    }
                    ToggleSettingRow("Read Receipts", "Show blue ticks when you read messages", profile?.readReceiptsEnabled ?: true) {
                        onUpdatePreferences(mapOf("readReceiptsEnabled" to it))
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    SettingsClickRow(Icons.Default.Contacts, "Saved Contacts & Sync", "${contactsList.size}") {
                        contactsPerm.launch(Manifest.permission.READ_CONTACTS)
                    }
                    SettingsClickRow(
                        Icons.Default.AccountCircle,
                        "Switch Account",
                        if (savedAccounts.size > 1) "${savedAccounts.size} saved accounts" else "Add or switch account"
                    ) {
                        savedAccounts = com.example.util.SavedAccountsStore.getAccounts(context)
                        showSwitchAccountsDialog = true
                    }
                    SettingsClickRow(Icons.Default.Lock, "Active Session UID", currentUserId.take(16) + "…") {}
                    SettingsClickRow(Icons.Default.DeleteForever, "Delete Account", "", tint = CallRed) { showDeleteConfirm = true }
                }
            }

            // 2. CHAT SETTINGS
            item {
                CollapsibleSettingsCard(
                    icon = Icons.Default.Chat,
                    title = "Chat Settings",
                    subtitle = "Backup, history, archived, theme & disappearing",
                    expanded = expandedSection == "chat",
                    onToggle = { expandedSection = if (expandedSection == "chat") "" else "chat" }
                ) {
                    val backupLabel = profile?.lastBackupAt?.let { formatShortTime(it) } ?: "Not backed up"
                    SettingsClickRow(Icons.Default.Backup, "Chat Backup", backupLabel) { onRecordBackup() }
                    SettingsClickRow(Icons.Default.Restore, "Restore Chat") {
                        infoDialog = Triple(
                            "Cloud Sync & Restore",
                            "Callify automatically restores all $chatsCount conversations and $groupsCount groups directly from Cloud Firestore whenever you sign in on any device. Last manual checkpoint: $backupLabel.",
                            false
                        )
                    }
                    SettingsClickRow(Icons.Default.History, "Chat History", "$chatsCount chats • $groupsCount groups") {
                        infoDialog = Triple(
                            "Chat History Summary",
                            "Active conversations: $chatsCount\nGroups: $groupsCount\nCalls logged: $callsCount\n\nOpen any chat and tap ⋮ to Clear Chat or Delete Chat.",
                            false
                        )
                    }
                    SettingsClickRow(Icons.Default.Archive, "Archived Chats") { onOpenArchivedChats() }
                    SettingsClickRow(Icons.Default.Star, "Starred Messages") { onOpenStarredMessages() }
                    SettingsClickRow(
                        Icons.Default.Palette,
                        "Chat Theme",
                        CallifyConstants.CHAT_THEMES.firstOrNull { it.first == (profile?.chatTheme ?: "gold") }?.second ?: "Callify Gold"
                    ) {
                        pickerConfig = Triple("Chat Bubble Theme", "chatTheme", CallifyConstants.CHAT_THEMES)
                    }
                    SettingsClickRow(
                        Icons.Default.Timer,
                        "Default Disappearing Timer",
                        if ((profile?.disappearingDefaultHours ?: 0L) == 0L) "Off" else "${profile?.disappearingDefaultHours}h"
                    ) {
                        pickerConfig = Triple(
                            "Default Disappearing Messages",
                            "disappearingDefaultHours",
                            listOf("0" to "Off", "24" to "24 hours", "168" to "7 days")
                        )
                    }
                    ToggleSettingRow("Enter to Send", "Send message using keyboard Enter key", profile?.enterToSend ?: false) {
                        onUpdatePreferences(mapOf("enterToSend" to it))
                    }
                    ToggleSettingRow("Media Visibility", "Show downloaded media in gallery preference", profile?.mediaVisibility ?: true) {
                        onUpdatePreferences(mapOf("mediaVisibility" to it))
                    }
                }
            }

            // 3. NOTIFICATIONS
            item {
                CollapsibleSettingsCard(
                    icon = Icons.Default.Notifications,
                    title = "Notifications",
                    subtitle = "Messages, groups, calls, sounds & vibration",
                    expanded = expandedSection == "notifications",
                    onToggle = { expandedSection = if (expandedSection == "notifications") "" else "notifications" }
                ) {
                    ToggleSettingRow("Mute All Notifications", "Silence all chat, group, and call alerts", profile?.muteAllNotifications ?: false) {
                        onUpdatePreferences(mapOf("muteAllNotifications" to it))
                    }
                    ToggleSettingRow("Message Notifications", "Alerts for direct messages", profile?.notificationsEnabled ?: true) {
                        onUpdatePreferences(mapOf("notificationsEnabled" to it))
                    }
                    ToggleSettingRow("Group Notifications", "Alerts for group chats", profile?.groupNotificationsEnabled ?: true) {
                        onUpdatePreferences(mapOf("groupNotificationsEnabled" to it))
                    }
                    ToggleSettingRow("Call Notifications", "Alerts for incoming voice & video calls", profile?.callNotificationsEnabled ?: true) {
                        onUpdatePreferences(mapOf("callNotificationsEnabled" to it))
                    }
                    ToggleSettingRow("Vibration", "Vibrate on new messages", profile?.vibrationEnabled ?: true) {
                        onUpdatePreferences(mapOf("vibrationEnabled" to it))
                    }
                    ToggleSettingRow("Popup Notifications", "Show high-priority banner alerts", profile?.popupNotificationsEnabled ?: true) {
                        onUpdatePreferences(mapOf("popupNotificationsEnabled" to it))
                    }
                    var touchSoundEnabled by remember { mutableStateOf(com.example.util.TouchSoundStore.isTouchSoundEnabled(context)) }
                    ToggleSettingRow("Touch Sound Effect", "Play soft, modern click sound on tap", touchSoundEnabled) { enabled ->
                        touchSoundEnabled = enabled
                        com.example.util.TouchSoundStore.setTouchSoundEnabled(context, enabled)
                        if (enabled) {
                            com.example.util.CallifySoundEffects.playClick(context)
                        }
                    }
                    var updateNotifsEnabled by remember {
                        mutableStateOf(com.example.util.UpdateNotificationPrefs.isUpdateNotificationsEnabled(context))
                    }
                    ToggleSettingRow(
                        "App Update Notifications",
                        "Notify once when a new verified Callify version is available",
                        updateNotifsEnabled
                    ) { enabled ->
                        updateNotifsEnabled = enabled
                        com.example.util.UpdateNotificationPrefs.setUpdateNotificationsEnabled(context, enabled)
                        if (enabled) {
                            com.example.util.CallifyUpdateCheckWorker.schedule(context)
                        } else {
                            com.example.util.CallifyUpdateCheckWorker.cancel(context)
                        }
                    }
                    ToggleSettingRow(
                        title = strings.bgCallListenerTitle,
                        subtitle = strings.bgCallListenerSubtitle,
                        checked = bgListenerEnabled
                    ) { enabled ->
                        if (enabled) {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                !IncomingCallListenerService.hasNotificationPermission(context)
                            ) {
                                bgNotifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                CallNotificationPrefs.setBackgroundListenerEnabled(context, true)
                                bgListenerEnabled = true
                                IncomingCallListenerService.startIfPermitted(context)
                            }
                        } else {
                            CallNotificationPrefs.setBackgroundListenerEnabled(context, false)
                            bgListenerEnabled = false
                            IncomingCallListenerService.stop(context)
                        }
                    }
                    SettingsClickRow(
                        Icons.Default.MusicNote,
                        "Notification Sound",
                        profile?.callRingtone?.ifBlank { "Callify Pulse" } ?: "Callify Pulse"
                    ) { showRingtonePicker = true }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val tone = profile?.callRingtone?.ifBlank { "Callify Pulse" } ?: "Callify Pulse"
                                CallifyNotifications.showMessageNotification(context, "Callify", "Test message alert", 9001, silent = tone == "Silent")
                                previewPlayer.playMessageTone(tone, vibrate = profile?.vibrationEnabled != false)
                            },
                            modifier = Modifier.weight(1f).testTag("test_message_alert_button")
                        ) {
                            Icon(Icons.Default.NotificationsActive, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(strings.testMessageAlert, maxLines = 1, style = MaterialTheme.typography.labelSmall)
                        }
                        OutlinedButton(
                            onClick = {
                                val tone = profile?.callRingtone?.ifBlank { "Callify Pulse" } ?: "Callify Pulse"
                                CallifyNotifications.showIncomingCallNotification(
                                    context = context,
                                    callerName = "Callify Test Call",
                                    callType = "voice",
                                    callId = "",
                                    notificationId = 9002,
                                    silent = tone == "Silent"
                                )
                                previewPlayer.previewTone(tone)
                            },
                            modifier = Modifier.weight(1f).testTag("test_call_alert_button")
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(strings.testCallAlert, maxLines = 1, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }

            // 4. APPEARANCE
            item {
                CollapsibleSettingsCard(
                    icon = Icons.Default.Palette,
                    title = "Appearance",
                    subtitle = "Dark/Light mode, Yellow & Red theme, font size & language",
                    expanded = expandedSection == "appearance",
                    onToggle = { expandedSection = if (expandedSection == "appearance") "" else "appearance" }
                ) {
                    Text(strings.languageLabel, style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = language == "en",
                            onClick = { onLanguageChange("en"); onUpdatePreferences(mapOf("language" to "en")) },
                            label = { Text("English") },
                            modifier = Modifier.testTag("lang_en_chip")
                        )
                        FilterChip(
                            selected = language == "bn",
                            onClick = { onLanguageChange("bn"); onUpdatePreferences(mapOf("language" to "bn")) },
                            label = { Text("বাংলা") },
                            modifier = Modifier.testTag("lang_bn_chip")
                        )
                    }
                    Text(strings.themeLabel, style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("dark" to "Dark", "light" to "Light", "system" to "System").forEach { (k, lbl) ->
                            FilterChip(
                                selected = themeMode == k,
                                onClick = {
                                    com.example.util.AppearanceStore.setThemeMode(context, k)
                                    onThemeChange(k)
                                    onUpdatePreferences(mapOf("themeMode" to k))
                                },
                                label = { Text(lbl) }
                            )
                        }
                    }
                    SettingsClickRow(
                        Icons.Default.Palette,
                        "App Theme",
                        CallifyConstants.APP_THEMES.firstOrNull { it.first == appTheme }?.second ?: "Callify Emerald"
                    ) {
                        pickerConfig = Triple("App Color Theme", "appTheme", CallifyConstants.APP_THEMES)
                    }
                    SettingsClickRow(
                        Icons.Default.CameraAlt,
                        "Global Chat Wallpaper",
                        if (com.example.util.AppearanceStore.getGlobalWallpaperPath(context) != null) "Custom Gallery Photo"
                        else CallifyConstants.WALLPAPER_PRESETS.firstOrNull {
                            it.first == com.example.util.AppearanceStore.getGlobalWallpaperKey(context)
                        }?.second ?: "Callify Emerald"
                    ) {
                        showGlobalWallpaperDialog = true
                    }
                    SettingsClickRow(
                        Icons.Default.FormatSize,
                        "Font Size",
                        CallifyConstants.FONT_SIZES.firstOrNull { it.first == fontSize }?.second ?: "Normal"
                    ) {
                        pickerConfig = Triple("Font Size", "fontSize", CallifyConstants.FONT_SIZES)
                    }
                    SettingsClickRow(Icons.Default.Translate, "App Icon", "CALLIFY Adaptive") {
                        infoDialog = Triple("Callify App Icon", "Your device is using the active adaptive Callify launcher icon.", true)
                    }
                }
            }

            // 5. STORAGE & DATA
            item {
                CollapsibleSettingsCard(
                    icon = Icons.Default.DataUsage,
                    title = "Storage & Data",
                    subtitle = "Cache size, network usage, auto-download & data saver",
                    expanded = expandedSection == "storage",
                    onToggle = { expandedSection = if (expandedSection == "storage") "" else "storage" }
                ) {
                    SettingsClickRow(Icons.Default.CleaningServices, "Storage Usage (Cache)", formatMb(cacheBytes)) {
                        try { context.cacheDir?.deleteRecursively() } catch (_: Exception) {}
                        cacheBytes = dirSizeBytes(context.cacheDir)
                        infoDialog = Triple("Cache Cleared", "Temporary cache files removed. Current cache: ${formatMb(cacheBytes)}.", false)
                    }
                    SettingsClickRow(Icons.Default.DataUsage, "Network Usage", "$chatsCount chats • $callsCount calls") {
                        infoDialog = Triple(
                            "Network Activity",
                            "Synced chats: $chatsCount\nActive groups: $groupsCount\nLogged calls: $callsCount\nCached files: ${formatMb(cacheBytes)}\n\nData Saver is currently ${if (profile?.dataSaverEnabled == true) "ON" else "OFF"}.",
                            false
                        )
                    }
                    ToggleSettingRow("Auto Download Photos", "Load photos automatically", profile?.autoDownloadPhotos ?: true) {
                        onUpdatePreferences(mapOf("autoDownloadPhotos" to it))
                    }
                    ToggleSettingRow("Auto Download Videos", "Load videos automatically", profile?.autoDownloadVideos ?: false) {
                        onUpdatePreferences(mapOf("autoDownloadVideos" to it))
                    }
                    ToggleSettingRow("Auto Download Documents", "Load PDF & documents automatically", profile?.autoDownloadDocs ?: true) {
                        onUpdatePreferences(mapOf("autoDownloadDocs" to it))
                    }
                    ToggleSettingRow("Data Saver", "Reduce background sync & media preloading", profile?.dataSaverEnabled ?: false) {
                        onUpdatePreferences(mapOf("dataSaverEnabled" to it))
                    }
                    ToggleSettingRow("Low Data Mode for Calls", "Use lower bandwidth on voice & video calls", profile?.lowDataCallsEnabled ?: false) {
                        onUpdatePreferences(mapOf("lowDataCallsEnabled" to it))
                    }
                }
            }

            // 6. CALL SETTINGS
            item {
                CollapsibleSettingsCard(
                    icon = Icons.Default.Call,
                    title = "Call Settings",
                    subtitle = "Ringtone, vibration, privacy & blocked callers",
                    expanded = expandedSection == "calls",
                    onToggle = { expandedSection = if (expandedSection == "calls") "" else "calls" }
                ) {
                    SettingsClickRow(Icons.Default.History, "Call History", "$callsCount calls") { onOpenCallsHistory() }
                    SettingsClickRow(
                        Icons.Default.MusicNote,
                        "Call Ringtone",
                        profile?.callRingtone?.ifBlank { "Callify Pulse" } ?: "Callify Pulse"
                    ) { showRingtonePicker = true }
                    ToggleSettingRow("Call Vibration", "Vibrate on incoming calls", profile?.callVibrationEnabled ?: true) {
                        onUpdatePreferences(mapOf("callVibrationEnabled" to it))
                    }
                    ToggleSettingRow("Low Data Call Mode", "Optimize audio/video bitrate", profile?.lowDataCallsEnabled ?: false) {
                        onUpdatePreferences(mapOf("lowDataCallsEnabled" to it))
                    }
                    SettingsClickRow(Icons.Default.PrivacyTip, "Call Privacy", privacyLabel(profile?.callPrivacy ?: "everyone")) {
                        pickerConfig = Triple("Who Can Call Me", "callPrivacy", CallifyConstants.PRIVACY_OPTIONS)
                    }
                    SettingsClickRow(Icons.Default.Block, "Blocked Callers", "${blockedList.size}") { showBlocked = true }
                }
            }

            // 7. HELP & SUPPORT
            item {
                CollapsibleSettingsCard(
                    icon = Icons.AutoMirrored.Filled.HelpOutline,
                    title = "Help & Support",
                    subtitle = "Support, feedback, report problem, policies & version",
                    expanded = expandedSection == "help",
                    onToggle = { expandedSection = if (expandedSection == "help") "" else "help" }
                ) {
                    SettingsClickRow(Icons.AutoMirrored.Filled.HelpOutline, "Help Center") {
                        infoDialog = Triple(
                            "Callify Help Center",
                            "• Use Phone OTP to sign in securely.\n• Tap ⋮ on the home screen for New Group, Broadcast, Linked Devices, Starred Messages, Read All, and Events.\n• Swipe or open a chat for Voice Notes, Photos, Videos, PDFs, Polls, Events, and Disappearing Messages.",
                            false
                        )
                    }
                    SettingsClickRow(Icons.Default.SupportAgent, "Contact Support") {
                        supportConfig = "Contact Support" to "Support Request"
                    }
                    SettingsClickRow(Icons.Default.BugReport, "Report a Problem") {
                        supportConfig = "Report a Problem" to "Bug / Problem"
                    }
                    SettingsClickRow(Icons.Default.Feedback, "Send Feedback") {
                        supportConfig = "Send Feedback" to "Product Feedback"
                    }
                    SettingsClickRow(Icons.Default.Share, "Invite Friends") {
                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, "Join me on CALLIFY (@${profile?.username ?: "user"}) — Chat • Voice • Video • Connect!")
                        }
                        context.startActivity(Intent.createChooser(sendIntent, "Invite to Callify"))
                    }
                    SettingsClickRow(Icons.Default.PrivacyTip, "Privacy Policy") {
                        infoDialog = Triple(
                            "Privacy Policy",
                            "Callify isolates private preferences under your authenticated account, enforces participant-only Firestore rules for messages, uses the zero-permission Android Photo Picker, and restricts Super Admin controls strictly to the verified admin phone claim.",
                            false
                        )
                    }
                    SettingsClickRow(Icons.Default.Description, "Terms & Conditions") {
                        infoDialog = Triple(
                            "Terms & Conditions",
                            "By using Callify, you agree not to send spam, abuse, or illegal content. Reports are reviewed by authorized administrators, and offending accounts may be suspended or banned.",
                            false
                        )
                    }
                    SettingsClickRow(Icons.Default.SystemUpdate, "Smart Update Center", "v${BuildConfig.VERSION_NAME}") {
                        showUpdateCenterDialog = true
                    }
                    SettingsClickRow(Icons.Default.Info, "About Callify", "v${BuildConfig.VERSION_NAME}") {
                        infoDialog = Triple(
                            "About Callify",
                            "Chat • Voice • Video • Connect\nPowered by Firebase Authentication & Cloud Firestore.",
                            true
                        )
                    }
                }
            }

            // Logout
            item {
                OutlinedButton(
                    onClick = onSignOut,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = CallRed),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("sign_out_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(strings.signOut, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }

    if (showEditProfile) {
        var name by remember { mutableStateOf(profile?.displayName ?: "") }
        var username by remember { mutableStateOf(profile?.username ?: "") }
        var bio by remember { mutableStateOf(profile?.bio ?: "") }
        AlertDialog(
            onDismissRequest = { showEditProfile = false },
            title = { Text("Edit Profile") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { showPhotoStudio = true }) {
                        Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Change Photo")
                    }
                    OutlinedTextField(name, { name = it }, label = { Text("Display Name") }, singleLine = true)
                    OutlinedTextField(username, { username = it }, label = { Text("Username") }, singleLine = true)
                    OutlinedTextField(bio, { bio = it }, label = { Text("About / Bio") }, maxLines = 3)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onUpdateProfile(name, username, bio, null)
                    showEditProfile = false
                }) { Text(strings.save) }
            },
            dismissButton = { TextButton(onClick = { showEditProfile = false }) { Text(strings.cancel) } }
        )
    }

    if (showPhotoStudio) {
        var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
        var decodingPreview by remember { mutableStateOf(false) }
        androidx.compose.runtime.LaunchedEffect(pendingPhotoUri, pendingPhotoBitmap, photoCropZoom) {
            if (pendingPhotoUri == null && pendingPhotoBitmap == null) {
                previewBitmap = null
                decodingPreview = false
                return@LaunchedEffect
            }
            decodingPreview = true
            val decoded = withContext(Dispatchers.IO) {
                when {
                    pendingPhotoBitmap != null -> runCatching {
                        CallifyMediaHelper.centerCropSquare(pendingPhotoBitmap!!, 320, photoCropZoom)
                    }.getOrNull()
                    pendingPhotoUri != null -> runCatching {
                        val raw = CallifyMediaHelper.decodeUriWithExif(context, pendingPhotoUri!!, 512)
                        raw?.let { CallifyMediaHelper.centerCropSquare(it, 320, photoCropZoom) }
                    }.getOrNull()
                    else -> null
                }
            }
            previewBitmap = decoded
            decodingPreview = false
        }
        AlertDialog(
            onDismissRequest = { if (!savingPhoto) showPhotoStudio = false },
            title = { Text("Profile Photo", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .size(164.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .border(
                                width = 2.dp,
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                                shape = CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        val bmp = previewBitmap
                        if (bmp != null) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Profile photo preview",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize().clip(CircleShape)
                            )
                        } else if (decodingPreview) {
                            CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 2.dp)
                        } else {
                            UserAvatar(
                                name = profile?.displayName ?: "Callify User",
                                photoUrl = profile?.photoUrl ?: "",
                                size = 160.dp
                            )
                        }
                    }

                    if (previewBitmap != null) {
                        Text(
                            text = "Crop Zoom: ${String.format("%.1fx", photoCropZoom)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Slider(
                            value = photoCropZoom,
                            onValueChange = { photoCropZoom = it },
                            valueRange = 1f..2.6f,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedButton(
                            enabled = !savingPhoto,
                            onClick = {
                                photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            modifier = Modifier.weight(1f).testTag("profile_photo_gallery_btn")
                        ) {
                            Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Gallery", maxLines = 1)
                        }
                        OutlinedButton(
                            enabled = !savingPhoto,
                            onClick = { avatarCameraLauncher.launch(null) },
                            modifier = Modifier.weight(1f).testTag("profile_photo_camera_btn")
                        ) {
                            Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Camera", maxLines = 1)
                        }
                    }

                    if (savingPhoto) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !savingPhoto && (pendingPhotoUri != null || pendingPhotoBitmap != null) && profile != null,
                    onClick = {
                        val p = profile ?: return@Button
                        savingPhoto = true
                        val uriSnap = pendingPhotoUri
                        val bmpSnap = pendingPhotoBitmap
                        val zoomSnap = photoCropZoom
                        scope.launch {
                            val dataUrl = withContext(Dispatchers.IO) {
                                when {
                                    bmpSnap != null -> CallifyMediaHelper.compressAvatarBitmapToDataUrl(bmpSnap, zoomSnap)
                                    uriSnap != null -> CallifyMediaHelper.compressAvatarDataUrl(context, uriSnap, zoomSnap)
                                    else -> null
                                }
                            }
                            savingPhoto = false
                            if (dataUrl != null) {
                                CallifyMediaHelper.cacheSelfAvatarDataUrl(context, dataUrl, p.userId)
                                onUpdateProfile(p.displayName, p.username, p.bio, dataUrl)
                                pendingPhotoUri = null
                                pendingPhotoBitmap = null
                                showPhotoStudio = false
                            } else {
                                Toast.makeText(context, "Could not process selected photo", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    modifier = Modifier.testTag("profile_photo_save_btn")
                ) { Text(if (savingPhoto) "Saving…" else "Save Photo") }
            },
            dismissButton = {
                TextButton(
                    enabled = !savingPhoto,
                    onClick = {
                        pendingPhotoUri = null
                        pendingPhotoBitmap = null
                        showPhotoStudio = false
                    }
                ) { Text(strings.cancel) }
            }
        )
    }

    if (showChangePhone) {
        var newPhone by remember { mutableStateOf(profile?.phoneHint ?: "") }
        var sharePublicly by remember(profile?.phonePublicConsent) {
            mutableStateOf(profile?.phonePublicConsent == true)
        }
        AlertDialog(
            onDismissRequest = { showChangePhone = false },
            title = { Text("Phone Number & Privacy") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Your phone number stays private by default. Other users can always find you via @${profile?.username ?: "username"}.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = newPhone,
                        onValueChange = { newPhone = it.filter { ch -> ch.isDigit() || ch == '+' || ch == ' ' || ch == '-' }.take(24) },
                        label = { Text("Phone number (e.g. +88017...)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("settings_phone_input")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                "Share in Public Directory",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                "Explicit consent: let people find you & see your number by phone search",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = sharePublicly,
                            onCheckedChange = { sharePublicly = it },
                            modifier = Modifier.testTag("settings_phone_public_consent_switch")
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onUpdatePhoneNumber(newPhone.trim().take(40), sharePublicly)
                        showChangePhone = false
                    },
                    modifier = Modifier.testTag("settings_phone_save_btn")
                ) { Text(strings.save) }
            },
            dismissButton = { TextButton(onClick = { showChangePhone = false }) { Text(strings.cancel) } }
        )
    }

    pickerConfig?.let { (title, prefKey, options) ->
        val currentVal = when (prefKey) {
            "lastSeenPrivacy" -> profile?.lastSeenPrivacy ?: "everyone"
            "profilePhotoPrivacy" -> profile?.profilePhotoPrivacy ?: "everyone"
            "aboutPrivacy" -> profile?.aboutPrivacy ?: "everyone"
            "callPrivacy" -> profile?.callPrivacy ?: "everyone"
            "chatTheme" -> profile?.chatTheme ?: "gold"
            "appTheme" -> appTheme
            "fontSize" -> fontSize
            "disappearingDefaultHours" -> (profile?.disappearingDefaultHours ?: 0L).toString()
            else -> ""
        }
        OptionPickerDialog(
            title = title,
            options = options,
            selectedKey = currentVal,
            onSelect = { selected ->
                when (prefKey) {
                    "appTheme" -> { onAppThemeChange(selected); onUpdatePreferences(mapOf(prefKey to selected)) }
                    "fontSize" -> { onFontSizeChange(selected); onUpdatePreferences(mapOf(prefKey to selected)) }
                    "disappearingDefaultHours" -> onUpdatePreferences(mapOf(prefKey to (selected.toLongOrNull() ?: 0L)))
                    else -> onUpdatePreferences(mapOf(prefKey to selected))
                }
            },
            onDismiss = { pickerConfig = null }
        )
    }

    if (showRingtonePicker) {
        RingtonePickerDialog(
            initialTone = profile?.callRingtone?.ifBlank { "Callify Pulse" } ?: "Callify Pulse",
            previewPlayer = previewPlayer,
            onSave = { onUpdatePreferences(mapOf("callRingtone" to it)) },
            onDismiss = { showRingtonePicker = false }
        )
    }

    if (showQr) QrDialog(profile?.username ?: "", currentUserId) { showQr = false }
    if (showBlocked) BlockedUsersDialog(blockedList, onUnblockUser) { showBlocked = false }
    if (showContacts) ContactsSyncDialog(contactsList, deviceContacts, onAddContact) { showContacts = false }
    if (showDeleteConfirm) DeleteAccountDialog(onConfirm = onDeleteAccount) { showDeleteConfirm = false }

    if (showSwitchAccountsDialog) {
        AlertDialog(
            onDismissRequest = { showSwitchAccountsDialog = false },
            title = { Text("Switch Account") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Manage your Callify accounts on this device. Switching requires secure sign-in so you never log out accidentally.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    savedAccounts.forEach { acc ->
                        val isCurrent = acc.uid == currentUserId
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isCurrent) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            border = if (isCurrent) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !isCurrent) { switchTargetConfirm = acc }
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                UserAvatar(
                                    name = acc.displayName.ifBlank { acc.email.ifBlank { "Account" } },
                                    photoUrl = acc.photoUrl,
                                    size = 40.dp
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = acc.displayName.ifBlank { "Callify User" },
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = acc.email.ifBlank { acc.phone.ifBlank { acc.uid.take(12) } },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (isCurrent) {
                                    Text("Active", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                                } else {
                                    IconButton(onClick = { removeAccountConfirm = acc }) {
                                        Icon(Icons.Default.DeleteForever, contentDescription = "Remove saved account", tint = CallRed)
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Button(
                        onClick = {
                            showSwitchAccountsDialog = false
                            onSignOut()
                        },
                        modifier = Modifier.fillMaxWidth().testTag("add_or_switch_account_btn")
                    ) {
                        Icon(Icons.Default.AccountCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Add / Sign in to another account")
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showSwitchAccountsDialog = false }) { Text("Close") }
            }
        )
    }

    switchTargetConfirm?.let { target ->
        AlertDialog(
            onDismissRequest = { switchTargetConfirm = null },
            title = { Text("Switch to ${target.displayName.ifBlank { "account" }}?") },
            text = { Text("You will be asked to confirm sign-in securely with Google for ${target.email.ifBlank { "this account" }}.") },
            confirmButton = {
                Button(onClick = {
                    switchTargetConfirm = null
                    showSwitchAccountsDialog = false
                    onSignOut()
                }) { Text("Continue") }
            },
            dismissButton = {
                TextButton(onClick = { switchTargetConfirm = null }) { Text("Cancel") }
            }
        )
    }

    removeAccountConfirm?.let { target ->
        AlertDialog(
            onDismissRequest = { removeAccountConfirm = null },
            title = { Text("Remove account?") },
            text = { Text("Remove ${target.displayName.ifBlank { target.email }} from this device's quick switch list?") },
            confirmButton = {
                TextButton(onClick = {
                    com.example.util.SavedAccountsStore.removeAccount(context, target.uid)
                    savedAccounts = com.example.util.SavedAccountsStore.getAccounts(context)
                    removeAccountConfirm = null
                }) { Text("Remove", color = CallRed) }
            },
            dismissButton = {
                TextButton(onClick = { removeAccountConfirm = null }) { Text("Cancel") }
            }
        )
    }

    if (showGlobalWallpaperDialog) {
        val globalWallpaperPicker = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.PickVisualMedia()
        ) { uri ->
            if (uri != null) {
                com.example.util.AppearanceStore.setGlobalWallpaperImage(context, uri)
                showGlobalWallpaperDialog = false
            }
        }
        AlertDialog(
            onDismissRequest = { showGlobalWallpaperDialog = false },
            title = { Text("Global Chat Wallpaper") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Button(
                        onClick = {
                            globalWallpaperPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier.fillMaxWidth().testTag("global_gallery_wallpaper_btn")
                    ) {
                        Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Pick from Phone Gallery")
                    }
                    Spacer(Modifier.height(4.dp))
                    CallifyConstants.WALLPAPER_PRESETS.forEach { (key, label) ->
                        TextButton(
                            onClick = {
                                com.example.util.AppearanceStore.setGlobalWallpaperKey(context, key)
                                showGlobalWallpaperDialog = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(label, modifier = Modifier.fillMaxWidth()) }
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    TextButton(
                        onClick = {
                            com.example.util.AppearanceStore.resetGlobalWallpaper(context)
                            showGlobalWallpaperDialog = false
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Reset to Default Wallpaper", color = CallRed, modifier = Modifier.fillMaxWidth()) }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { showGlobalWallpaperDialog = false }) { Text("Close") } }
        )
    }
    supportConfig?.let { (title, defaultReason) ->
        SupportSubmissionDialog(title, defaultReason, onSubmitReport) { supportConfig = null }
    }
    infoDialog?.let { (title, body, showLogo) ->
        InfoMessageDialog(title, body, showLogo) { infoDialog = null }
    }
    if (showUpdateCenterDialog) {
        com.example.ui.components.SmartUpdateCenterDialog(
            updateManager = updateManager,
            onDismiss = { showUpdateCenterDialog = false }
        )
    }
}

@Composable
private fun CollapsibleSettingsCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            SettingsSectionHeader(icon = icon, label = title, subtitle = subtitle, expanded = expanded, showArrow = true, onClick = onToggle)
            AnimatedVisibility(visible = expanded) {
                Column(modifier = Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    HorizontalDivider(modifier = Modifier.padding(bottom = 4.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                    content()
                }
            }
        }
    }
}

@Composable
private fun SettingsSectionHeader(
    icon: ImageVector,
    label: String,
    subtitle: String = "",
    expanded: Boolean,
    showArrow: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = showArrow, onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
            if (subtitle.isNotBlank()) {
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        }
        if (showArrow) {
            Icon(
                if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = if (expanded) "Collapse" else "Expand",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ToggleSettingRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun SettingsClickRow(
    icon: ImageVector,
    title: String,
    trailing: String = "",
    tint: Color? = null,
    onClick: () -> Unit
) {
    val labelColor = tint ?: MaterialTheme.colorScheme.onSurface
    Surface(
        color = Color.Transparent,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = title, tint = tint ?: MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(12.dp))
            Text(title, style = MaterialTheme.typography.bodyMedium, color = labelColor, modifier = Modifier.weight(1f))
            if (trailing.isNotBlank()) {
                Text(trailing, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
