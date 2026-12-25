package com.example

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.filled.Update
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Update
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.ActiveCallSessionManager
import com.example.data.CallifyAdminRepository
import com.example.data.CallifyAdminViewModel
import com.example.data.CallifyRepository
import com.example.data.CallifyTab
import com.example.data.CallifyViewModel
import com.example.data.UiState
import com.example.data.WebRtcMediaTransferManager
import com.example.data.signOutCallify
import com.example.i18n.LocalCallifyStrings
import com.example.i18n.stringsFor
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.offset
import com.example.ui.components.AnimatedDotBadge
import com.example.ui.components.AnimatedUnreadBadge
import com.example.ui.components.CallifyBannerAd
import com.example.ui.components.CallifySprings
import com.example.ui.components.UserAvatar
import com.example.ui.components.formatDuration
import com.example.ui.components.waterPressScale
import com.example.ui.screens.ActiveCallOverlay
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CallsScreen
import com.example.ui.screens.ChatDetailScreen
import com.example.ui.screens.ChatsScreen
import com.example.ui.screens.CommunitiesScreen
import com.example.ui.screens.CommunityDetailScreen
import com.example.ui.screens.CreateMenuBottomSheet
import com.example.ui.screens.EventsDialog
import com.example.ui.screens.EventsFullScreen
import com.example.ui.screens.LinkedDevicesDialog
import com.example.ui.screens.NewBroadcastDialog
import com.example.ui.screens.NewContactFullScreen
import com.example.ui.screens.NewGroupFullScreen
import com.example.ui.screens.QrCodeFullScreen
import com.example.data.DirectoryEntry
import com.example.ui.screens.SelectContactScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StarredMessagesDialog
import com.example.ui.screens.SuperAdminScreen
import com.example.ui.screens.UpdatesScreen
import com.example.ui.screens.UserProfileScreen
import com.example.ui.theme.CallifyTheme
import com.example.ui.theme.WarningAmber
import com.example.util.AdRewardState
import com.example.util.AdRewardsStore
import com.example.util.CallForegroundService
import com.example.util.CallNotificationPrefs
import com.example.util.CallifyAppState
import com.example.util.CallifyNotifications
import com.example.util.CallifyRingerCoordinator
import com.example.util.CallifyRingtonePlayer
import com.example.util.DeviceIdStore
import com.example.util.IncomingCallListenerService
import com.example.util.OfflineMediaQueueStore
import com.example.util.ParsedCallifyQr
import com.example.util.PinnedChatsStore
import com.example.util.QrCodeUtil
import com.example.util.RewardedAdManager
import com.example.util.UnreadTracker
import com.example.util.findActivity
import com.google.android.gms.ads.MobileAds
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private val _pendingCallAction = MutableStateFlow<Pair<String, String>?>(null)
    private val _pendingChatId = MutableStateFlow<String?>(null)
    private val _pendingDeepLink = MutableStateFlow<ParsedCallifyQr?>(null)
    private val _pendingOpenSmartUpdate = MutableStateFlow(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (com.google.firebase.FirebaseApp.getApps(this).isEmpty()) {
            runCatching { com.google.firebase.FirebaseApp.initializeApp(this) }
        }
        enableShowWhenLockedAndTurnScreenOn()
        handleIncomingCallIntent(intent)
        enableEdgeToEdge()
        setContent {
            val callAction by _pendingCallAction.asStateFlow().collectAsStateWithLifecycle()
            val chatId by _pendingChatId.asStateFlow().collectAsStateWithLifecycle()
            val deepLink by _pendingDeepLink.asStateFlow().collectAsStateWithLifecycle()
            val openSmartUpdate by _pendingOpenSmartUpdate.asStateFlow().collectAsStateWithLifecycle()
            CallifyRootApp(
                pendingCallAction = callAction,
                onConsumeCallAction = { _pendingCallAction.value = null },
                pendingChatId = chatId,
                onConsumeChatId = { _pendingChatId.value = null },
                pendingDeepLink = deepLink,
                onConsumeDeepLink = { _pendingDeepLink.value = null },
                pendingOpenSmartUpdate = openSmartUpdate,
                onConsumeOpenSmartUpdate = { _pendingOpenSmartUpdate.value = false }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingCallIntent(intent)
    }

    private fun handleIncomingCallIntent(intent: Intent?) {
        val callId = intent?.getStringExtra(CallifyNotifications.EXTRA_CALL_ID)
        if (!callId.isNullOrBlank()) {
            val action = intent.getStringExtra(CallifyNotifications.EXTRA_CALL_ACTION)
                ?: CallifyNotifications.ACTION_OPEN_CALL
            _pendingCallAction.value = callId to action
            intent.removeExtra(CallifyNotifications.EXTRA_CALL_ID)
            intent.removeExtra(CallifyNotifications.EXTRA_CALL_ACTION)
        }
        val chatId = intent?.getStringExtra(CallifyNotifications.EXTRA_CHAT_ID)
        if (!chatId.isNullOrBlank()) {
            _pendingChatId.value = chatId
            intent.removeExtra(CallifyNotifications.EXTRA_CHAT_ID)
        }
        if (intent?.getBooleanExtra(CallifyNotifications.EXTRA_OPEN_SMART_UPDATE, false) == true) {
            _pendingOpenSmartUpdate.value = true
            intent.removeExtra(CallifyNotifications.EXTRA_OPEN_SMART_UPDATE)
        }
        // Smart QR Connect: Initial (cold) & Incoming (warm) App Link / callify:// URI
        val dataUri = intent?.data
        if (dataUri != null) {
            val parsed = QrCodeUtil.parseAndValidatePayload(dataUri.toString())
            if (parsed != null) {
                _pendingDeepLink.value = parsed
            }
            intent.data = null
        }
    }

    private fun enableShowWhenLockedAndTurnScreenOn() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                setShowWhenLocked(true)
                setTurnScreenOn(true)
            } else {
                @Suppress("DEPRECATION")
                window.addFlags(
                    WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                        WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
                )
            }
        } catch (_: Exception) {}
    }
}

@Composable
fun CallifyRootApp(
    pendingCallAction: Pair<String, String>? = null,
    onConsumeCallAction: () -> Unit = {},
    pendingChatId: String? = null,
    onConsumeChatId: () -> Unit = {},
    pendingDeepLink: ParsedCallifyQr? = null,
    onConsumeDeepLink: () -> Unit = {},
    pendingOpenSmartUpdate: Boolean = false,
    onConsumeOpenSmartUpdate: () -> Unit = {}
) {
    val rootCtx = LocalContext.current
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    var language by remember { mutableStateOf("en") }
    var themeMode by remember { mutableStateOf(com.example.util.AppearanceStore.getThemeMode(rootCtx)) }
    var appTheme by remember { mutableStateOf("emerald") }
    var fontSize by remember { mutableStateOf("normal") }
    var showSplash by remember { mutableStateOf(pendingCallAction == null && pendingChatId == null && pendingDeepLink == null && !pendingOpenSmartUpdate) }

    LaunchedEffect(Unit) {
        if (showSplash) {
            delay(1050L)
            showSplash = false
        }
    }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val localized = remember(language) { stringsFor(language) }

    CompositionLocalProvider(LocalCallifyStrings provides localized) {
        CallifyTheme(
            themeMode = themeMode,
            appTheme = appTheme,
            fontSize = fontSize,
            language = language
        ) {
            val user = currentUser
            val rootContext = LocalContext.current
            if (user == null) {
                LaunchedEffect(Unit) {
                    IncomingCallListenerService.stop(rootContext)
                    CallForegroundService.stop(rootContext)
                    CallifyRingerCoordinator.stop()
                    CallifyAppState.resetSession()
                }
                AuthScreen(
                    language = language,
                    onLanguageChange = { language = it },
                    onAuthSuccess = { currentUser = Firebase.auth.currentUser }
                )
            } else {
                key(user.uid) {
                    val vm: CallifyViewModel = viewModel(
                        key = user.uid,
                        factory = viewModelFactory {
                            initializer {
                                val app = checkNotNull(this[APPLICATION_KEY])
                                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id)).apply {
                                    runCatching {
                                        firestoreSettings = com.google.firebase.firestore.firestoreSettings {
                                            setLocalCacheSettings(
                                                com.google.firebase.firestore.persistentCacheSettings {
                                                    setSizeBytes(100L * 1024L * 1024L)
                                                }
                                            )
                                        }
                                    }
                                }
                                CallifyViewModel(
                                    repository = CallifyRepository(db),
                                    adminRepository = CallifyAdminRepository(db),
                                    currentUserId = user.uid,
                                    deviceId = DeviceIdStore.getOrCreateDeviceId(app)
                                )
                            }
                        }
                    )
                    CallifyAuthenticatedShell(
                        viewModel = vm,
                        language = language,
                        themeMode = themeMode,
                        appTheme = appTheme,
                        fontSize = fontSize,
                        pendingCallAction = pendingCallAction,
                        onConsumeCallAction = onConsumeCallAction,
                        pendingChatId = pendingChatId,
                        onConsumeChatId = onConsumeChatId,
                        pendingDeepLink = pendingDeepLink,
                        onConsumeDeepLink = onConsumeDeepLink,
                        pendingOpenSmartUpdate = pendingOpenSmartUpdate,
                        onConsumeOpenSmartUpdate = onConsumeOpenSmartUpdate,
                        onLanguageChange = { language = it },
                        onThemeChange = { themeMode = it },
                        onAppThemeChange = { appTheme = it },
                        onFontSizeChange = { fontSize = it }
                    )
                }
            }
            AnimatedVisibility(
                visible = showSplash && pendingCallAction == null && pendingChatId == null && pendingDeepLink == null && !pendingOpenSmartUpdate,
                enter = fadeIn(tween(150)),
                exit = fadeOut(tween(420, easing = FastOutSlowInEasing))
            ) {
                com.example.ui.components.CallifySplashOverlay()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CallifyAuthenticatedShell(
    viewModel: CallifyViewModel,
    language: String,
    themeMode: String,
    appTheme: String,
    fontSize: String,
    pendingCallAction: Pair<String, String>? = null,
    onConsumeCallAction: () -> Unit = {},
    pendingChatId: String? = null,
    onConsumeChatId: () -> Unit = {},
    pendingDeepLink: ParsedCallifyQr? = null,
    onConsumeDeepLink: () -> Unit = {},
    pendingOpenSmartUpdate: Boolean = false,
    onConsumeOpenSmartUpdate: () -> Unit = {},
    onLanguageChange: (String) -> Unit,
    onThemeChange: (String) -> Unit,
    onAppThemeChange: (String) -> Unit,
    onFontSizeChange: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val strings = LocalCallifyStrings.current
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val snackbarHostState = remember { SnackbarHostState() }
    val updateManager = remember(context) { com.example.util.CallifyUpdateManager(context) }
    var showSmartUpdateDialog by remember { mutableStateOf(false) }

    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val activeChatId by viewModel.activeChatId.collectAsStateWithLifecycle()
    val activeCommunityId by viewModel.activeCommunityId.collectAsStateWithLifecycle()
    val activeProfileUserId by viewModel.activeProfileUserId.collectAsStateWithLifecycle()
    val showAdmin by viewModel.showAdminDashboard.collectAsStateWithLifecycle()
    val activeCallId by viewModel.activeCallId.collectAsStateWithLifecycle()
    val isAdmin by viewModel.isAdmin.collectAsStateWithLifecycle()
    val isOffline by viewModel.isOffline.collectAsStateWithLifecycle()

    var showSettings by remember { mutableStateOf(false) }
    var showMainMenu by remember { mutableStateOf(false) }
    var showCreateSheet by remember { mutableStateOf(false) }
    var showSelectContactScreen by remember { mutableStateOf(false) }
    var showNewGroupScreen by remember { mutableStateOf(false) }
    var showNewContactScreen by remember { mutableStateOf(false) }
    var showQrScreen by remember { mutableStateOf(false) }
    var showEventsScreen by remember { mutableStateOf(false) }
    var showBroadcastDialog by remember { mutableStateOf(false) }
    var showLinkedDevicesDialog by remember { mutableStateOf(false) }
    var showStarredDialog by remember { mutableStateOf(false) }
    var showEventsDialog by remember { mutableStateOf(false) }
    var openNewGroupSignal by remember { mutableIntStateOf(0) }
    var archivedFilterSignal by remember { mutableIntStateOf(0) }
    var searchToggleSignal by remember { mutableIntStateOf(0) }
    var selectedChatIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showSelectionMenu by remember { mutableStateOf(false) }
    var showDeleteSelectedDialog by remember { mutableStateOf(false) }

    val pinnedChatsStore = remember(context) { PinnedChatsStore(context) }
    val pinnedChatIds by pinnedChatsStore.observePinnedIds(viewModel.currentUserId)
        .collectAsStateWithLifecycle(initialValue = emptySet())

    val unreadTracker = remember(context) { UnreadTracker(context) }
    LaunchedEffect(viewModel.currentUserId) {
        unreadTracker.loadForUser(viewModel.currentUserId)
    }
    val lastReadByChat by unreadTracker.lastReadByChat.collectAsStateWithLifecycle()

    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val directoryState by viewModel.directoryState.collectAsStateWithLifecycle()
    val chatsState by viewModel.chatsState.collectAsStateWithLifecycle()
    val statusesState by viewModel.statusesState.collectAsStateWithLifecycle()
    val communitiesState by viewModel.communitiesState.collectAsStateWithLifecycle()
    val callsState by viewModel.callsState.collectAsStateWithLifecycle()
    val contactsState by viewModel.contactsState.collectAsStateWithLifecycle()
    val blockedState by viewModel.blockedState.collectAsStateWithLifecycle()
    val friendRequestsState by viewModel.friendRequestsState.collectAsStateWithLifecycle()
    val settingsState by viewModel.platformSettingsState.collectAsStateWithLifecycle()

    val profile = (profileState as? UiState.Success)?.data
    val platformSettings = (settingsState as? UiState.Success)?.data
    val chats = (chatsState as? UiState.Success)?.data.orEmpty()
    val statuses = (statusesState as? UiState.Success)?.data.orEmpty()
    val communities = (communitiesState as? UiState.Success)?.data.orEmpty()
    val calls = (callsState as? UiState.Success)?.data.orEmpty()
    val contacts = (contactsState as? UiState.Success)?.data.orEmpty()
    val blocked = (blockedState as? UiState.Success)?.data.orEmpty()
    val friendRequests = (friendRequestsState as? UiState.Success)?.data.orEmpty()
    val officialUpdates = remember(statuses) {
        statuses.filter { it.isOfficial }
            .distinctBy { it.id }
            .sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE }
    }
    var seenOfficialIds by remember(viewModel.currentUserId) {
        mutableStateOf(com.example.util.OfficialUpdatesStore.getSeenIds(context, viewModel.currentUserId))
    }
    var officialViewerState by remember { mutableStateOf<Pair<List<com.example.data.StatusUpdate>, Int>?>(null) }

    var activeProfileQrStatus by remember { mutableStateOf("") }
    var activeProfileQrToken by remember { mutableStateOf("") }

    // Keep user's rotatable SHA-256 QR token hash synced quietly to public directory
    LaunchedEffect(viewModel.currentUserId, profile?.userId) {
        if (profile != null) {
            val rawToken = QrCodeUtil.getOrCreateToken(context, viewModel.currentUserId)
            viewModel.repository.syncQrTokenHash(rawToken)
        }
    }

    // Resolve Smart QR Connect deep links (both cold start & warm intent, preserved across sign-in)
    LaunchedEffect(pendingDeepLink, viewModel.currentUserId) {
        val link = pendingDeepLink ?: return@LaunchedEffect
        val isBnNow = language == "bn"
        val cached = (directoryState as? UiState.Success)?.data.orEmpty()
        val resolved = cached.firstOrNull {
            it.username.equals(link.handle, ignoreCase = true) ||
                it.userId.startsWith(link.handle, ignoreCase = true)
        } ?: viewModel.repository.getDirectoryEntryByUsername(link.handle)
            ?: viewModel.repository.getDirectoryEntry(link.handle)

        onConsumeDeepLink()
        if (resolved == null) {
            viewModel.notify(
                if (isBnNow) "প্রোফাইল খুঁজে পাওয়া যায়নি: @${link.handle}"
                else "Profile not found: @${link.handle}"
            )
            return@LaunchedEffect
        }
        val verificationStatus = when {
            link.token.isBlank() -> ""
            QrCodeUtil.verifyTokenAgainstHash(link.token, resolved.qrTokenHash) -> "verified"
            else -> "invalid_token"
        }
        activeProfileQrStatus = verificationStatus
        activeProfileQrToken = if (verificationStatus == "verified") link.token else ""
        showQrScreen = false
        viewModel.openUserProfile(resolved.userId)
    }

    // Open Smart Update Center directly when tapping an Update Available notification
    LaunchedEffect(pendingOpenSmartUpdate) {
        if (!pendingOpenSmartUpdate) return@LaunchedEffect
        showSmartUpdateDialog = true
        updateManager.checkForUpdates()
        onConsumeOpenSmartUpdate()
    }

    // Zero-Budget Spark real-time manifest listener + WorkManager periodic background check
    DisposableEffect(viewModel.currentUserId) {
        if (com.example.util.UpdateNotificationPrefs.isUpdateNotificationsEnabled(context)) {
            com.example.util.CallifyUpdateCheckWorker.schedule(context)
        }
        val reg = updateManager.startManifestListener { manifest ->
            CallifyNotifications.showUpdateAvailableNotification(
                context = context,
                manifest = manifest,
                installedVersionCode = updateManager.currentVersionCode
            )
        }
        onDispose { reg?.remove() }
    }

    val totalUnreadChats = remember(chats, viewModel.currentUserId, lastReadByChat) {
        UnreadTracker.countUnreadChats(chats, viewModel.currentUserId, lastReadByChat)
    }
    val hasUnseenStatus = remember(statuses, viewModel.currentUserId, profile?.mutedStatusOwners) {
        val nowMs = System.currentTimeMillis()
        val mutedOwners = profile?.mutedStatusOwners.orEmpty().toSet()
        statuses.any { st ->
            val expMs = st.expiresAt?.toDate()?.time ?: Long.MAX_VALUE
            st.ownerId != viewModel.currentUserId &&
                st.ownerId !in mutedOwners &&
                expMs > nowMs &&
                viewModel.currentUserId !in st.viewerUids
        }
    }

    LaunchedEffect(activeChatId, chats) {
        val openId = activeChatId ?: return@LaunchedEffect
        val openChatObj = chats.firstOrNull { it.id == openId }
        val latestMs = (openChatObj?.lastMessageAt ?: openChatObj?.updatedAt)?.toDate()?.time ?: 0L
        unreadTracker.markChatRead(
            uid = viewModel.currentUserId,
            chatId = openId,
            timestampMs = maxOf(System.currentTimeMillis(), latestMs)
        )
    }

    // Ensure selectedTab is always one of the 4 main bottom tabs and clear selection on tab switch
    LaunchedEffect(selectedTab) {
        if (selectedTab != CallifyTab.CHATS) {
            selectedChatIds = emptySet()
            showSelectionMenu = false
        }
        if (selectedTab == CallifyTab.SETTINGS) {
            showSettings = true
            viewModel.selectTab(CallifyTab.CHATS)
        }
    }
    LaunchedEffect(chats) {
        val validIds = chats.mapTo(mutableSetOf()) { it.id }
        val filteredSel = selectedChatIds.intersect(validIds)
        if (filteredSel != selectedChatIds) {
            selectedChatIds = filteredSel
        }
    }

    // Sync saved language, theme, color palette & font size preferences from Firestore
    LaunchedEffect(profile?.language, profile?.themeMode, profile?.appTheme, profile?.fontSize) {
        profile?.language?.takeIf { it == "en" || it == "bn" }?.let(onLanguageChange)
        profile?.themeMode?.takeIf { it in listOf("system", "light", "dark") }?.let(onThemeChange)
        profile?.appTheme?.takeIf { it in listOf("gold", "crimson", "emerald") }?.let(onAppThemeChange)
        profile?.fontSize?.takeIf { it in listOf("small", "normal", "large") }?.let(onFontSizeChange)
    }

    // Monitor live network status
    DisposableEffect(context) {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        fun updateConnectivity() {
            val net = cm.activeNetwork
            val caps = cm.getNetworkCapabilities(net)
            val online = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
            viewModel.setOffline(!online)
        }
        updateConnectivity()
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { viewModel.setOffline(false) }
            override fun onLost(network: Network) { viewModel.setOffline(true) }
        }
        try { cm.registerDefaultNetworkCallback(cb) } catch (_: Exception) {}
        onDispose { try { cm.unregisterNetworkCallback(cb) } catch (_: Exception) {} }
    }

    LaunchedEffect(Unit) {
        viewModel.snackbarMessage.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            IncomingCallListenerService.startIfPermitted(context)
        }
    }

    val rewardsStore = remember(context) { AdRewardsStore(context) }
    val rewardedAdManager = remember(context) { RewardedAdManager(context) }
    val rewardState by rewardsStore.rewardState.collectAsStateWithLifecycle(initialValue = AdRewardState())
    val isRewardedReady by rewardedAdManager.isReady.collectAsStateWithLifecycle()
    val isRewardedLoading by rewardedAdManager.isLoading.collectAsStateWithLifecycle()
    var nowMillis by remember { mutableStateOf(System.currentTimeMillis()) }

    LaunchedEffect(rewardState.adFreeUntilMillis) {
        nowMillis = System.currentTimeMillis()
        while (rewardState.isAdFreeActive(nowMillis)) {
            delay(30_000L)
            nowMillis = System.currentTimeMillis()
        }
    }

    val showAds = com.example.data.CallifyConstants.ADS_ENABLED && !rewardState.isAdFreeActive(nowMillis)

    LaunchedEffect(
        profile?.callNotificationsEnabled,
        profile?.muteAllNotifications,
        profile?.callVibrationEnabled,
        profile?.callRingtone
    ) {
        CallNotificationPrefs.syncFromProfile(
            context = context,
            callNotificationsEnabled = profile?.callNotificationsEnabled != false,
            muteAllNotifications = profile?.muteAllNotifications == true,
            callVibrationEnabled = profile?.callVibrationEnabled != false,
            callRingtone = profile?.callRingtone?.ifBlank { "Callify Pulse" } ?: "Callify Pulse"
        )
    }

    LaunchedEffect(profile?.displayName, profile?.photoUrl, profile?.phoneHint, viewModel.currentUserId) {
        val fbUser = Firebase.auth.currentUser
        com.example.util.SavedAccountsStore.upsertAccount(
            context,
            com.example.util.SavedAccount(
                uid = viewModel.currentUserId,
                email = fbUser?.email.orEmpty(),
                displayName = profile?.displayName?.ifBlank { fbUser?.displayName.orEmpty() } ?: "Callify User",
                photoUrl = profile?.photoUrl?.ifBlank { fbUser?.photoUrl?.toString().orEmpty() }.orEmpty(),
                phone = profile?.phoneHint?.ifBlank { fbUser?.phoneNumber.orEmpty() }.orEmpty(),
                lastUsedAt = System.currentTimeMillis()
            )
        )
    }

    LaunchedEffect(Unit) {
        if (com.example.data.CallifyConstants.ADS_ENABLED) {
            withContext(Dispatchers.IO) {
                try {
                    MobileAds.initialize(context.applicationContext) {}
                } catch (_: Exception) {
                    // Keep app running gracefully if WebView or Play Services is unavailable
                }
            }
            rewardedAdManager.loadAd()
        }
        CallifyNotifications.ensureChannels(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                IncomingCallListenerService.startIfPermitted(context)
            }
        } else {
            IncomingCallListenerService.startIfPermitted(context)
        }
    }

    val ringtonePlayer = remember(context) { CallifyRingtonePlayer(context) }
    DisposableEffect(ringtonePlayer) {
        onDispose {
            ringtonePlayer.stopRinging()
            CallifyRingerCoordinator.stop()
        }
    }

    val transferManager = remember(viewModel.currentUserId) {
        WebRtcMediaTransferManager(
            context = context.applicationContext,
            repository = viewModel.repository,
            currentUserId = viewModel.currentUserId
        )
    }
    LaunchedEffect(transferManager) {
        transferManager.startListeningForIncoming()
        transferManager.events.collect { msg ->
            viewModel.notify(msg)
        }
    }
    DisposableEffect(transferManager) {
        onDispose {
            transferManager.release()
        }
    }

    // Automatically flush queued offline media messages whenever peers come online or network returns
    val directorySnapshot = (directoryState as? UiState.Success)?.data.orEmpty()
    val onlinePeerUids = remember(directorySnapshot) {
        directorySnapshot.filter { it.presence == "online" }.map { it.userId }.toSet()
    }
    LaunchedEffect(onlinePeerUids, chats, isOffline) {
        if (isOffline || onlinePeerUids.isEmpty() || chats.isEmpty()) return@LaunchedEffect
        transferManager.syncPendingOutgoingMedia(onlinePeerUids, chats)
        while (OfflineMediaQueueStore.getAll(context).isNotEmpty()) {
            delay(15_000L)
            transferManager.syncPendingOutgoingMedia(onlinePeerUids, chats)
        }
    }

    val performSignOut: () -> Unit = {
        scope.launch {
            transferManager.release()
            ActiveCallSessionManager.endAndRelease(context)
            IncomingCallListenerService.stop(context)
            CallForegroundService.stop(context)
            CallifyRingerCoordinator.stop()
            CallifyAppState.resetSession()
            unreadTracker.clear()
            kotlinx.coroutines.withTimeoutOrNull(3000L) {
                viewModel.repository.setPresenceOffline(viewModel.currentUserId)
                viewModel.clearCurrentDeviceToken()
            }
            signOutCallify(credentialManager, scope)
        }
    }

    LaunchedEffect(pendingChatId) {
        val targetChat = pendingChatId?.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
        viewModel.openChat(targetChat)
        onConsumeChatId()
    }

    // Track last seen chat message timestamps so only newly arriving messages trigger alerts
    val lastSeenChatMillis = remember { mutableStateMapOf<String, Long>() }
    var chatsBaselineReady by remember { mutableStateOf(false) }
    LaunchedEffect(
        chats,
        activeChatId,
        profile?.notificationsEnabled,
        profile?.groupNotificationsEnabled,
        profile?.muteAllNotifications,
        profile?.vibrationEnabled,
        profile?.callRingtone
    ) {
        val currentUid = viewModel.currentUserId
        val activeRingtone = profile?.callRingtone?.ifBlank { "Callify Pulse" } ?: "Callify Pulse"
        val isSilent = activeRingtone == "Silent"
        val muteAll = profile?.muteAllNotifications == true
        val vibrateMsg = profile?.vibrationEnabled != false

        if (!chatsBaselineReady) {
            if (chatsState is UiState.Success) {
                chats.forEach { c ->
                    lastSeenChatMillis[c.id] = c.lastMessageAt?.toDate()?.time ?: 0L
                    if (c.lastMessageSenderId.isNotBlank() && c.lastMessageSenderId != currentUid) {
                        scope.launch { viewModel.repository.markLatestIncomingMessagesDelivered(c.id) }
                    }
                }
                chatsBaselineReady = true
            }
            return@LaunchedEffect
        }

        chats.forEach { c ->
            val msgMs = c.lastMessageAt?.toDate()?.time ?: 0L
            val prevMs = lastSeenChatMillis[c.id]
            val typeAllowed = if (c.chatType == "group") {
                profile?.groupNotificationsEnabled != false
            } else {
                profile?.notificationsEnabled != false
            }
            val shouldAlert = !muteAll &&
                typeAllowed &&
                c.lastMessageSenderId.isNotBlank() &&
                c.lastMessageSenderId != currentUid &&
                currentUid !in c.mutedBy &&
                activeChatId != c.id

            if (prevMs == null) {
                lastSeenChatMillis[c.id] = msgMs
                if (msgMs > 0L && shouldAlert && CallifyAppState.markMessageNotifiedIfNew("${c.id}_$msgMs")) {
                    CallifyNotifications.showMessageNotification(
                        context = context,
                        title = c.title.ifBlank { "New Message" },
                        body = c.lastMessageText.ifBlank { "Sent a message" },
                        notificationId = c.id.hashCode(),
                        silent = isSilent,
                        chatId = c.id
                    )
                    ringtonePlayer.playMessageTone(activeRingtone, vibrate = vibrateMsg)
                }
                // Send delivery receipt immediately for messages that arrived while receiver was offline
                if (c.lastMessageSenderId.isNotBlank() && c.lastMessageSenderId != currentUid) {
                    scope.launch { viewModel.repository.markLatestIncomingMessagesDelivered(c.id) }
                }
            } else if (msgMs > prevMs) {
                lastSeenChatMillis[c.id] = msgMs
                if (shouldAlert && CallifyAppState.markMessageNotifiedIfNew("${c.id}_$msgMs")) {
                    CallifyNotifications.showMessageNotification(
                        context = context,
                        title = c.title.ifBlank { "New Message" },
                        body = c.lastMessageText.ifBlank { "Sent a message" },
                        notificationId = c.id.hashCode(),
                        silent = isSilent,
                        chatId = c.id
                    )
                    ringtonePlayer.playMessageTone(activeRingtone, vibrate = vibrateMsg)
                }
                if (c.lastMessageSenderId.isNotBlank() && c.lastMessageSenderId != currentUid) {
                    scope.launch { viewModel.repository.markLatestIncomingMessagesDelivered(c.id) }
                }
            }
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    var appInForeground by remember { mutableStateOf(true) }
    LaunchedEffect(appInForeground, activeChatId, activeCallId) {
        CallifyAppState.isForeground = appInForeground
        CallifyAppState.activeChatId = activeChatId
        CallifyAppState.activeCallId = activeCallId
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    appInForeground = true
                    CallifyAppState.isForeground = true
                    IncomingCallListenerService.startIfPermitted(context)
                }
                Lifecycle.Event.ON_STOP -> {
                    appInForeground = false
                    CallifyAppState.isForeground = false
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            CallifyAppState.isForeground = false
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    var autoAcceptCallId by remember { mutableStateOf<String?>(null) }
    var lastIncomingNotifId by remember { mutableStateOf<Int?>(null) }

    // Handle full-screen notification Open / Accept / Decline actions
    LaunchedEffect(pendingCallAction, calls) {
        val (callId, action) = pendingCallAction ?: return@LaunchedEffect
        val targetCall = calls.firstOrNull { it.id == callId }
        if (action == CallifyNotifications.ACTION_DECLINE_CALL) {
            CallifyRingerCoordinator.stop(callId)
            CallifyNotifications.cancelNotification(context, callId.hashCode())
            CallifyAppState.clearCallNotified(callId)
            CallForegroundService.stop(context)
            autoAcceptCallId = null
            viewModel.setActiveCall(null)
            viewModel.runAction { viewModel.repository.endOrRejectCall(callId, "rejected", 0L) }
            onConsumeCallAction()
        } else if (targetCall == null || targetCall.status == "ringing" || targetCall.status == "active") {
            if (action == CallifyNotifications.ACTION_ACCEPT_CALL) {
                CallifyRingerCoordinator.stop(callId)
                CallifyNotifications.cancelNotification(context, callId.hashCode())
                CallifyAppState.clearCallNotified(callId)
                autoAcceptCallId = callId
            }
            viewModel.setActiveCall(callId)
            onConsumeCallAction()
        } else {
            onConsumeCallAction()
        }
    }

    val callSession by ActiveCallSessionManager.state.collectAsStateWithLifecycle()

    // Clear stale activeCallId & stop foreground service once a call ends/rejects/misses
    LaunchedEffect(activeCallId, calls) {
        val cid = activeCallId ?: return@LaunchedEffect
        val matched = calls.firstOrNull { it.id == cid } ?: return@LaunchedEffect
        if (matched.status in setOf("ended", "rejected", "missed")) {
            CallifyRingerCoordinator.stop(cid)
            CallifyNotifications.cancelNotification(context, cid.hashCode())
            CallifyAppState.clearCallNotified(cid)
            ActiveCallSessionManager.releaseIfMatching(context, cid)
            CallForegroundService.stop(context)
            if (autoAcceptCallId == cid) autoAcceptCallId = null
            viewModel.setActiveCall(null)
        }
    }

    // Auto-show incoming ringing call + play real ringtone & vibration + full-screen notification
    val incomingCall = calls.firstOrNull {
        it.callerId != viewModel.currentUserId && it.status == "ringing" && it.id != activeCallId
    }
    LaunchedEffect(
        incomingCall?.id,
        appInForeground,
        profile?.callNotificationsEnabled,
        profile?.muteAllNotifications,
        profile?.callVibrationEnabled,
        profile?.callRingtone
    ) {
        val call = incomingCall
        val prevNotifId = lastIncomingNotifId
        if (prevNotifId != null && (call == null || call.id.hashCode() != prevNotifId)) {
            CallifyNotifications.cancelNotification(context, prevNotifId)
            lastIncomingNotifId = null
        }

        val activeRingtone = profile?.callRingtone?.ifBlank { "Callify Pulse" } ?: "Callify Pulse"
        val muteAll = profile?.muteAllNotifications == true
        val allowCallNotif = !muteAll && profile?.callNotificationsEnabled != false
        val vibrateCall = profile?.callVibrationEnabled != false
        if (call != null && allowCallNotif) {
            val notifId = call.id.hashCode()
            lastIncomingNotifId = notifId
            CallifyAppState.markCallNotifiedIfNew(call.id)
            if (appInForeground) {
                CallifyNotifications.cancelNotification(context, notifId)
            }
            val notifSilent = activeRingtone == "Silent" || appInForeground
            CallifyNotifications.showIncomingCallNotification(
                context = context,
                callerName = call.callerName.ifBlank { "Callify User" },
                callType = call.callType,
                callId = call.id,
                notificationId = notifId,
                silent = notifSilent
            )
            if (appInForeground) {
                CallifyRingerCoordinator.startRingingIfNew(context, call.id, activeRingtone, vibrateCall)
            } else {
                CallifyRingerCoordinator.stop(call.id)
            }
        } else {
            CallifyRingerCoordinator.stop()
        }
    }
    val overlayCall = calls.firstOrNull { it.id == activeCallId } ?: incomingCall

    // Keep signaling synchronized even while call overlay is minimized
    LaunchedEffect(overlayCall?.id, overlayCall?.offerSdp, overlayCall?.answerSdp, overlayCall?.status) {
        if (overlayCall != null) {
            ActiveCallSessionManager.onRemoteCallUpdated(overlayCall)
        }
    }

    val isIncomingUnanswered = overlayCall != null &&
        overlayCall.callerId != viewModel.currentUserId &&
        overlayCall.status == "ringing" &&
        !callSession.receiverAccepted &&
        autoAcceptCallId != overlayCall.id

    // Route priority: Active Call Overlay (unless minimized) -> Admin Console -> Settings -> Chat Detail -> Community Detail -> 4 Main Tabs
    if (overlayCall != null && (overlayCall.status == "ringing" || overlayCall.status == "active") && (!callSession.isMinimized || isIncomingUnanswered)) {
        val dirEntries = (directoryState as? UiState.Success)?.data.orEmpty()
        val isCallerSelf = overlayCall.callerId == viewModel.currentUserId
        val peerUid = overlayCall.participantUids.firstOrNull { it != viewModel.currentUserId }
        val peerEntry = if (peerUid != null) dirEntries.firstOrNull { it.userId == peerUid } else null
        val peerName = when {
            isCallerSelf && peerEntry != null -> peerEntry.displayName.ifBlank { "@${peerEntry.username}" }
            isCallerSelf && overlayCall.participantUids.size > 2 -> "Group Call"
            isCallerSelf -> "Callify User"
            else -> overlayCall.callerName.ifBlank { peerEntry?.displayName ?: "Incoming Call" }
        }
        ActiveCallOverlay(
            call = overlayCall,
            currentUserId = viewModel.currentUserId,
            repository = viewModel.repository,
            directory = dirEntries,
            peerDisplayName = peerName,
            peerPhotoUrl = peerEntry?.photoUrl ?: "",
            isOffline = isOffline,
            ringtoneName = profile?.callRingtone?.ifBlank { "Callify Pulse" } ?: "Callify Pulse",
            autoAccept = autoAcceptCallId == overlayCall.id,
            onAccept = {
                CallifyRingerCoordinator.stop(overlayCall.id)
                CallifyNotifications.cancelNotification(context, overlayCall.id.hashCode())
                lastIncomingNotifId = null
                ActiveCallSessionManager.setMinimized(false)
                viewModel.setActiveCall(overlayCall.id)
            },
            onMinimize = {
                viewModel.setActiveCall(overlayCall.id)
                ActiveCallSessionManager.setMinimized(true)
            },
            onSilenceRinger = { CallifyRingerCoordinator.stop(overlayCall.id) },
            onUpdateStatus = { st, dur ->
                CallifyRingerCoordinator.stop(overlayCall.id)
                CallifyNotifications.cancelNotification(context, overlayCall.id.hashCode())
                CallifyAppState.clearCallNotified(overlayCall.id)
                ActiveCallSessionManager.releaseIfMatching(context, overlayCall.id)
                CallForegroundService.stop(context)
                lastIncomingNotifId = null
                if (autoAcceptCallId == overlayCall.id) autoAcceptCallId = null
                if (st == "ended" || st == "rejected" || st == "missed") {
                    viewModel.runAction { viewModel.repository.endOrRejectCall(overlayCall.id, st, dur) }
                    if (overlayCall.participantUids.size == 2 && !peerUid.isNullOrBlank()) {
                        scope.launch {
                            viewModel.repository.logCallEventMessage(
                                peerUid = peerUid,
                                selfName = profile?.displayName ?: "Callify User",
                                callType = overlayCall.callType,
                                status = st,
                                durationSeconds = dur
                            )
                        }
                    }
                } else {
                    viewModel.runAction { viewModel.repository.updateCallStatus(overlayCall.id, st, dur) }
                }
            },
            onDismiss = {
                CallifyRingerCoordinator.stop(overlayCall.id)
                CallifyNotifications.cancelNotification(context, overlayCall.id.hashCode())
                CallifyAppState.clearCallNotified(overlayCall.id)
                ActiveCallSessionManager.releaseIfMatching(context, overlayCall.id)
                CallForegroundService.stop(context)
                lastIncomingNotifId = null
                if (autoAcceptCallId == overlayCall.id) autoAcceptCallId = null
                viewModel.setActiveCall(null)
            }
        )
        return
    }

    if (showAdmin && isAdmin) {
        val adminVm: CallifyAdminViewModel = viewModel(
            key = "admin_${viewModel.currentUserId}",
            factory = viewModelFactory {
                initializer {
                    CallifyAdminViewModel(viewModel.adminRepository, viewModel.currentUserId)
                }
            }
        )
        SuperAdminScreen(
            adminViewModel = adminVm,
            platformSettings = platformSettings,
            onNotify = viewModel::notify,
            onBack = { viewModel.openAdminDashboard(false) }
        )
        return
    }

    val isBn = language == "bn"
    val directory = (directoryState as? UiState.Success)?.data.orEmpty()

    if (showQrScreen) {
        QrCodeFullScreen(
            displayName = profile?.displayName ?: "Callify User",
            username = profile?.username ?: "",
            currentUserId = viewModel.currentUserId,
            isBn = isBn,
            directory = directory,
            friendRequests = friendRequests,
            onOpenProfile = { uid ->
                activeProfileQrStatus = ""
                activeProfileQrToken = ""
                viewModel.openUserProfile(uid)
            },
            onAddContact = { entry ->
                viewModel.runAction("Contact added") {
                    viewModel.repository.addContact(
                        entry.displayName.ifBlank { "@${entry.username}" },
                        entry.username,
                        entry.phone,
                        entry.userId
                    )
                }
            },
            onSendFriendRequest = { entry, scannedToken ->
                viewModel.runAction(
                    if (isBn) "বন্ধু অনুরোধ পাঠানো হয়েছে" else "Friend request sent"
                ) {
                    viewModel.repository.sendFriendRequest(entry, profile, scannedToken)
                }
            },
            onAcceptFriendRequest = { req ->
                viewModel.runAction(
                    if (isBn) "বন্ধু অনুরোধ গ্রহণ করা হয়েছে" else "Friend request accepted"
                ) {
                    viewModel.repository.respondToFriendRequest(req, accept = true)
                }
            },
            onRejectFriendRequest = { req ->
                viewModel.runAction(
                    if (isBn) "অনুরোধ প্রত্যাখ্যান করা হয়েছে" else "Request declined"
                ) {
                    viewModel.repository.respondToFriendRequest(req, accept = false)
                }
            },
            onCancelFriendRequest = { req ->
                viewModel.runAction(
                    if (isBn) "অনুরোধ বাতিল করা হয়েছে" else "Request cancelled"
                ) {
                    viewModel.repository.cancelFriendRequest(req.requestId.ifBlank { req.id })
                }
            },
            onSyncQrTokenHash = { newToken ->
                scope.launch { viewModel.repository.syncQrTokenHash(newToken) }
            },
            onBack = { showQrScreen = false }
        )
        return
    }

    if (showSelectContactScreen) {
        val selfNameVal = profile?.displayName?.ifBlank { "Callify User" } ?: "Callify User"
        val selfPhoneVal = profile?.phoneHint ?: ""
        SelectContactScreen(
            currentUserId = viewModel.currentUserId,
            selfName = selfNameVal,
            selfPhone = selfPhoneVal,
            selfPhotoUrl = profile?.photoUrl ?: "",
            selfUsername = profile?.username ?: "",
            directory = directory,
            savedContacts = contacts,
            allowNewGroups = platformSettings?.allowNewGroups ?: true,
            isBn = isBn,
            onBack = { showSelectContactScreen = false },
            onNewGroup = {
                showSelectContactScreen = false
                showNewGroupScreen = true
            },
            onNewContact = {
                showSelectContactScreen = false
                showNewContactScreen = true
            },
            onOpenQr = {
                showSelectContactScreen = false
                showQrScreen = true
            },
            onNewCommunity = {
                showSelectContactScreen = false
                viewModel.selectTab(CallifyTab.COMMUNITIES)
            },
            onNewEvent = {
                showSelectContactScreen = false
                showEventsScreen = true
            },
            onSelectPeer = { peer ->
                scope.launch {
                    viewModel.repository.getOrCreateDirectChat(peer, selfNameVal)
                        .onSuccess {
                            showSelectContactScreen = false
                            viewModel.openChat(it)
                        }
                        .onFailure { viewModel.notify(it.message ?: "Failed to start chat") }
                }
            },
            onMessageYourself = {
                val selfEntry = DirectoryEntry(
                    id = viewModel.currentUserId,
                    userId = viewModel.currentUserId,
                    displayName = "$selfNameVal (You)",
                    username = profile?.username ?: "",
                    bio = "Message yourself",
                    photoUrl = profile?.photoUrl ?: "",
                    phone = selfPhoneVal
                )
                scope.launch {
                    viewModel.repository.getOrCreateDirectChat(selfEntry, selfNameVal)
                        .onSuccess {
                            showSelectContactScreen = false
                            viewModel.openChat(it)
                        }
                        .onFailure { viewModel.notify(it.message ?: "Could not open notes chat") }
                }
            },
            onSaveNumber = { phone ->
                viewModel.runAction("Saved to contacts") {
                    viewModel.repository.addContact(phone, "", phone, null)
                }
            }
        )
        return
    }

    if (showNewGroupScreen) {
        NewGroupFullScreen(
            directory = directory.filter { it.userId != viewModel.currentUserId },
            isBn = isBn,
            onBack = { showNewGroupScreen = false },
            onCreate = { title, desc, members ->
                scope.launch {
                    viewModel.repository.createGroupChat(title, desc, members)
                        .onSuccess {
                            showNewGroupScreen = false
                            viewModel.openChat(it)
                        }
                        .onFailure { viewModel.notify(it.message ?: "Failed to create group") }
                }
            }
        )
        return
    }

    if (showNewContactScreen) {
        NewContactFullScreen(
            peers = directory.filter { it.userId != viewModel.currentUserId },
            isBn = isBn,
            onBack = { showNewContactScreen = false },
            onSave = { name, username, phone, contactUid ->
                viewModel.runAction("Saved to contacts") {
                    viewModel.repository.addContact(name, username, phone, contactUid)
                }
                showNewContactScreen = false
            }
        )
        return
    }

    if (showEventsScreen) {
        EventsFullScreen(
            repository = viewModel.repository,
            chats = chats,
            selfName = profile?.displayName ?: "Callify User",
            currentUserId = viewModel.currentUserId,
            isBn = isBn,
            onOpenChat = { chatId ->
                showEventsScreen = false
                viewModel.openChat(chatId)
            },
            onNotify = viewModel::notify,
            onBack = { showEventsScreen = false }
        )
        return
    }

    if (showSettings) {
        SettingsScreen(
            currentUserId = viewModel.currentUserId,
            profile = profile,
            blockedList = blocked,
            contactsList = contacts,
            language = language,
            themeMode = themeMode,
            appTheme = appTheme,
            fontSize = fontSize,
            chatsCount = chats.size,
            groupsCount = chats.count { it.chatType == "group" },
            callsCount = calls.size,
            isAdmin = isAdmin,
            isSuperAdmin = viewModel.isSuperAdmin,
            onBack = { showSettings = false },
            onOpenQrScreen = { showQrScreen = true },
            onLanguageChange = onLanguageChange,
            onThemeChange = onThemeChange,
            onAppThemeChange = onAppThemeChange,
            onFontSizeChange = onFontSizeChange,
            onUpdateProfile = { name, username, bio, photo ->
                viewModel.runAction("Profile updated") {
                    viewModel.repository.updateProfile(name, username, bio, photo)
                }
            },
            onUpdatePhoneNumber = { phone, allowPublicDirectory ->
                val message = if (allowPublicDirectory && phone.isNotBlank()) {
                    "Phone number saved & shared in directory"
                } else {
                    "Phone number saved privately (hidden from directory)"
                }
                viewModel.runAction(message) {
                    viewModel.repository.updatePhoneNumber(phone, allowPublicDirectory)
                }
            },
            onUpdatePreferences = { prefs ->
                viewModel.runAction { viewModel.repository.updatePreferences(prefs) }
            },
            onUnblockUser = { blockedUid ->
                viewModel.runAction("User unblocked") { viewModel.repository.unblockUser(blockedUid) }
            },
            onAddContact = { name, user, phone ->
                viewModel.runAction("Contact added") {
                    viewModel.repository.addContact(name, user, phone, null)
                }
            },
            onSubmitReport = { reason, details ->
                viewModel.runAction("Submitted to Callify support") {
                    viewModel.repository.submitReport("platform", "user", reason, details)
                }
            },
            onRecordBackup = {
                viewModel.runAction("Chat backup saved to Firebase") {
                    viewModel.repository.recordBackup()
                }
            },
            onOpenArchivedChats = {
                showSettings = false
                viewModel.selectTab(CallifyTab.CHATS)
                archivedFilterSignal += 1
            },
            onOpenStarredMessages = {
                showSettings = false
                showStarredDialog = true
            },
            onOpenCallsHistory = {
                showSettings = false
                viewModel.selectTab(CallifyTab.CALLS)
            },
            onOpenAdminDashboard = { viewModel.openAdminDashboard(true) },
            onDeleteAccount = {
                scope.launch {
                    viewModel.repository.deleteOwnAccount(viewModel.currentUserId)
                        .onSuccess {
                            viewModel.notify("Account deleted")
                            showSettings = false
                        }
                        .onFailure { viewModel.notify(it.message ?: "Could not delete account") }
                }
            },
            onSignOut = performSignOut,
            rewardState = rewardState,
            isRewardedAdReady = isRewardedReady,
            isRewardedAdLoading = isRewardedLoading,
            onWatchRewardedAd = {
                val activity = context.findActivity()
                if (activity == null) {
                    viewModel.notify("Unable to open ad from this context.")
                } else {
                    rewardedAdManager.showAd(
                        activity = activity,
                        onRewardEarned = { _, _ ->
                            scope.launch {
                                rewardsStore.grantReward(creditsToAdd = 10, adFreeMinutes = 30L)
                                nowMillis = System.currentTimeMillis()
                                viewModel.notify(strings.rewardEarnedMessage)
                            }
                        },
                        onUnavailable = { msg -> viewModel.notify(msg) }
                    )
                }
            },
            onOpenSmartUpdate = {
                showSmartUpdateDialog = true
                updateManager.checkForUpdates()
            }
        )
        if (showSmartUpdateDialog) {
            com.example.ui.components.SmartUpdateCenterDialog(
                updateManager = updateManager,
                onDismiss = { showSmartUpdateDialog = false }
            )
        }
        return
    }

    val targetProfileUid = activeProfileUserId
    if (targetProfileUid != null) {
        val cachedPeer = directory.firstOrNull { it.userId == targetProfileUid }
        val isSaved = contacts.any {
            it.contactUid == targetProfileUid ||
                (cachedPeer != null && cachedPeer.username.isNotBlank() && it.username.equals(cachedPeer.username, ignoreCase = true))
        }
        val isBlockedPeer = blocked.any { it.blockedUid == targetProfileUid }
        val peerFriendRequest = friendRequests.firstOrNull { targetProfileUid in it.participantUids }
        UserProfileScreen(
            targetUserId = targetProfileUid,
            cachedEntry = cachedPeer,
            currentUserId = viewModel.currentUserId,
            isSavedContact = isSaved,
            isBlocked = isBlockedPeer,
            isBn = isBn,
            onLoadEntry = { uid -> viewModel.repository.getDirectoryEntry(uid) },
            onBack = {
                activeProfileQrStatus = ""
                activeProfileQrToken = ""
                viewModel.openUserProfile(null)
            },
            onMessage = { peer ->
                scope.launch {
                    viewModel.repository.getOrCreateDirectChat(peer, profile?.displayName ?: "Callify")
                        .onSuccess { chatId ->
                            activeProfileQrStatus = ""
                            activeProfileQrToken = ""
                            viewModel.openUserProfile(null)
                            viewModel.openChat(chatId)
                        }
                        .onFailure { viewModel.notify(it.message ?: "Failed to start chat") }
                }
            },
            onAudioCall = { peer ->
                activeProfileQrStatus = ""
                activeProfileQrToken = ""
                viewModel.openUserProfile(null)
                viewModel.startVoiceOrVideoCall(listOf(peer.userId), "voice")
            },
            onVideoCall = { peer ->
                activeProfileQrStatus = ""
                activeProfileQrToken = ""
                viewModel.openUserProfile(null)
                viewModel.startVoiceOrVideoCall(listOf(peer.userId), "video")
            },
            onSaveContact = { peer ->
                viewModel.runAction(if (isBn) "কনট্যাক্টে সেভ হয়েছে" else "Saved to contacts") {
                    viewModel.repository.addContact(peer.displayName, peer.username, peer.phone, peer.userId)
                }
            },
            onToggleBlock = { peer, currentlyBlocked ->
                if (currentlyBlocked) {
                    viewModel.runAction(if (isBn) "আনব্লক করা হয়েছে" else "User unblocked") {
                        viewModel.repository.unblockUser(peer.userId)
                    }
                } else {
                    viewModel.runAction(if (isBn) "ব্লক করা হয়েছে" else "User blocked") {
                        viewModel.repository.blockUser(peer.userId, peer.displayName)
                    }
                }
            },
            onReportUser = { uid, reason, details ->
                viewModel.runAction(if (isBn) "রিপোর্ট পাঠানো হয়েছে" else "Report submitted") {
                    viewModel.repository.submitReport(uid, "user", reason, details)
                }
            },
            onNotify = viewModel::notify,
            friendRequest = peerFriendRequest,
            qrVerifiedStatus = activeProfileQrStatus,
            onSendFriendRequest = { peer ->
                viewModel.runAction(if (isBn) "বন্ধু অনুরোধ পাঠানো হয়েছে" else "Friend request sent") {
                    viewModel.repository.sendFriendRequest(peer, profile, activeProfileQrToken)
                }
            },
            onAcceptFriendRequest = { req ->
                viewModel.runAction(if (isBn) "বন্ধু অনুরোধ গ্রহণ করা হয়েছে" else "Friend request accepted") {
                    viewModel.repository.respondToFriendRequest(req, accept = true)
                }
            },
            onRejectFriendRequest = { req ->
                viewModel.runAction(if (isBn) "অনুরোধ প্রত্যাখ্যান করা হয়েছে" else "Request declined") {
                    viewModel.repository.respondToFriendRequest(req, accept = false)
                }
            },
            onCancelFriendRequest = { req ->
                viewModel.runAction(if (isBn) "অনুরোধ বাতিল করা হয়েছে" else "Request cancelled") {
                    viewModel.repository.cancelFriendRequest(req.requestId.ifBlank { req.id })
                }
            }
        )
        return
    }

    val activeChat = chats.firstOrNull { it.id == activeChatId }
    if (activeChat != null) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (callSession.isMinimized && overlayCall != null) {
                Surface(
                    color = com.example.ui.theme.CallifyEmerald,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { ActiveCallSessionManager.setMinimized(false) }
                        .testTag("minimized_call_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Tap to return to call • ${callSession.peerName.ifBlank { "Callify" }}",
                            style = MaterialTheme.typography.labelLarge,
                            color = com.example.ui.theme.CallifyOnEmerald,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = if (callSession.rtcState.iceConnected) formatDuration(callSession.durationSeconds) else "Calling",
                            style = MaterialTheme.typography.labelMedium,
                            color = com.example.ui.theme.CallifyOnEmerald
                        )
                    }
                }
            }
            Box(modifier = Modifier.weight(1f)) {
                ChatDetailScreen(
                    chat = activeChat,
                    allChats = chats,
                    selfName = profile?.displayName ?: "Callify User",
                    viewModel = viewModel,
                    transferManager = transferManager,
                    onOpenProfile = { viewModel.openUserProfile(it) },
                    onBack = { viewModel.openChat(null) }
                )
            }
        }
        return
    }

    val activeCommunity = communities.firstOrNull { it.id == activeCommunityId }
    if (activeCommunity != null) {
        CommunityDetailScreen(
            community = activeCommunity,
            selfName = profile?.displayName ?: "Callify User",
            viewModel = viewModel,
            onOpenProfile = { viewModel.openUserProfile(it) },
            onBack = { viewModel.openCommunity(null) }
        )
        return
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 680.dp

        // Exactly 4 bottom navigation tabs: Chats, Updates, Communities, Calls
        val navItems = listOf(
            Triple(CallifyTab.CHATS, strings.tabChats, Icons.Filled.ChatBubble to Icons.Outlined.ChatBubbleOutline),
            Triple(CallifyTab.UPDATES, strings.tabUpdates, Icons.Filled.Update to Icons.Outlined.Update),
            Triple(CallifyTab.COMMUNITIES, strings.tabCommunities, Icons.Filled.Groups to Icons.Outlined.Groups),
            Triple(CallifyTab.CALLS, strings.tabCalls, Icons.Filled.Call to Icons.Outlined.Call)
        )

        val isChatSelectionActive = selectedTab == CallifyTab.CHATS && selectedChatIds.isNotEmpty()
        val selectedChats = if (isChatSelectionActive) chats.filter { it.id in selectedChatIds } else emptyList()
        val allSelectedMuted = selectedChats.isNotEmpty() && selectedChats.all { viewModel.currentUserId in it.mutedBy }
        val allSelectedArchived = selectedChats.isNotEmpty() && selectedChats.all { viewModel.currentUserId in it.archivedBy }
        val allSelectedPinned = selectedChats.isNotEmpty() && selectedChats.all { it.id in pinnedChatIds }

        BackHandler(enabled = isChatSelectionActive) {
            selectedChatIds = emptySet()
            showSelectionMenu = false
        }

        Column(modifier = Modifier.fillMaxSize()) {
            if (callSession.isMinimized && overlayCall != null) {
                Surface(
                    color = com.example.ui.theme.CallifyEmerald,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { ActiveCallSessionManager.setMinimized(false) }
                        .testTag("minimized_call_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Tap to return to call • ${callSession.peerName.ifBlank { "Callify" }}",
                            style = MaterialTheme.typography.labelLarge,
                            color = com.example.ui.theme.CallifyOnEmerald,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = if (callSession.rtcState.iceConnected) formatDuration(callSession.durationSeconds) else "Calling",
                            style = MaterialTheme.typography.labelMedium,
                            color = com.example.ui.theme.CallifyOnEmerald
                        )
                    }
                }
            }
            Scaffold(
                modifier = Modifier.weight(1f),
                contentWindowInsets = WindowInsets.safeDrawing,
                containerColor = MaterialTheme.colorScheme.background,
                snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                if (isChatSelectionActive) {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                            titleContentColor = MaterialTheme.colorScheme.onSurface,
                            navigationIconContentColor = MaterialTheme.colorScheme.onSurface,
                            actionIconContentColor = MaterialTheme.colorScheme.onSurface
                        ),
                        navigationIcon = {
                            IconButton(
                                onClick = {
                                    selectedChatIds = emptySet()
                                    showSelectionMenu = false
                                },
                                modifier = Modifier.testTag("selection_back_button")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Cancel selection")
                            }
                        },
                        title = {
                            AnimatedContent(
                                targetState = selectedChats.size,
                                transitionSpec = {
                                    (scaleIn(initialScale = 0.6f, animationSpec = CallifySprings.waterFloat) + fadeIn(tween(120))) togetherWith
                                        (scaleOut(targetScale = 0.6f, animationSpec = CallifySprings.waterFloat) + fadeOut(tween(100)))
                                },
                                label = "selection_count_anim"
                            ) { count ->
                                Text(
                                    text = "$count",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.testTag("selection_count_text")
                                )
                            }
                        },
                        actions = {
                            IconButton(
                                onClick = {
                                    val ids = selectedChatIds
                                    selectedChatIds = emptySet()
                                    scope.launch {
                                        val nowPinned = pinnedChatsStore.togglePinForChats(viewModel.currentUserId, ids)
                                        viewModel.notify(
                                            when {
                                                nowPinned && isBn -> "চ্যাট পিন করা হয়েছে"
                                                nowPinned -> "Chat pinned"
                                                isBn -> "চ্যাট আনপিন করা হয়েছে"
                                                else -> "Chat unpinned"
                                            }
                                        )
                                    }
                                },
                                modifier = Modifier.testTag("selection_pin_button")
                            ) {
                                Icon(
                                    Icons.Default.PushPin,
                                    contentDescription = if (allSelectedPinned) "Unpin" else "Pin",
                                    tint = if (allSelectedPinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                )
                            }
                            IconButton(
                                onClick = { showDeleteSelectedDialog = true },
                                modifier = Modifier.testTag("selection_delete_button")
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete")
                            }
                            IconButton(
                                onClick = {
                                    val targets = selectedChats
                                    val mute = !allSelectedMuted
                                    selectedChatIds = emptySet()
                                    scope.launch {
                                        targets.forEach { c ->
                                            val updated = if (mute) (c.mutedBy + viewModel.currentUserId).distinct()
                                            else c.mutedBy - viewModel.currentUserId
                                            viewModel.repository.updateChat(c.id, mapOf("mutedBy" to updated))
                                        }
                                        viewModel.notify(
                                            when {
                                                mute && isBn -> "চ্যাট মিউট করা হয়েছে"
                                                mute -> "Muted ${targets.size} chat(s)"
                                                isBn -> "চ্যাট আনমিউট করা হয়েছে"
                                                else -> "Unmuted ${targets.size} chat(s)"
                                            }
                                        )
                                    }
                                },
                                modifier = Modifier.testTag("selection_mute_button")
                            ) {
                                Icon(
                                    if (allSelectedMuted) Icons.Default.Notifications else Icons.Default.NotificationsOff,
                                    contentDescription = if (allSelectedMuted) "Unmute" else "Mute"
                                )
                            }
                            val archiveInt = remember { MutableInteractionSource() }
                            IconButton(
                                onClick = {
                                    val targets = selectedChats
                                    val archive = !allSelectedArchived
                                    selectedChatIds = emptySet()
                                    scope.launch {
                                        targets.forEach { c ->
                                            val updated = if (archive) (c.archivedBy + viewModel.currentUserId).distinct()
                                            else c.archivedBy - viewModel.currentUserId
                                            viewModel.repository.updateChat(c.id, mapOf("archivedBy" to updated))
                                        }
                                        viewModel.notify(
                                            when {
                                                archive && isBn -> "চ্যাট আর্কাইভ করা হয়েছে"
                                                archive -> "Archived ${targets.size} chat(s)"
                                                isBn -> "চ্যাট আনআর্কাইভ করা হয়েছে"
                                                else -> "Unarchived ${targets.size} chat(s)"
                                            }
                                        )
                                    }
                                },
                                interactionSource = archiveInt,
                                modifier = Modifier
                                    .waterPressScale(archiveInt, pressedScale = 0.84f)
                                    .testTag("selection_archive_button")
                            ) {
                                Icon(
                                    if (allSelectedArchived) Icons.Default.Unarchive else Icons.Default.Archive,
                                    contentDescription = if (allSelectedArchived) "Unarchive" else "Archive"
                                )
                            }
                            Box {
                                IconButton(
                                    onClick = { showSelectionMenu = true },
                                    modifier = Modifier.testTag("selection_overflow_button")
                                ) {
                                    Icon(Icons.Default.MoreVert, contentDescription = "More options")
                                }
                                DropdownMenu(
                                    expanded = showSelectionMenu,
                                    onDismissRequest = { showSelectionMenu = false }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text(if (isBn) "সব সিলেক্ট করুন" else "Select all") },
                                        leadingIcon = { Icon(Icons.Default.SelectAll, contentDescription = null) },
                                        onClick = {
                                            showSelectionMenu = false
                                            selectedChatIds = chats.mapTo(mutableSetOf()) { it.id }
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(if (isBn) "পড়া চিহ্নিত করুন" else "Mark as read") },
                                        leadingIcon = { Icon(Icons.Default.DoneAll, contentDescription = null) },
                                        onClick = {
                                            val targets = selectedChats
                                            showSelectionMenu = false
                                            selectedChatIds = emptySet()
                                            scope.launch {
                                                unreadTracker.markAllRead(viewModel.currentUserId, targets)
                                                viewModel.repository.markAllChatsRead(targets, viewModel.currentUserId)
                                                    .onSuccess { count ->
                                                        viewModel.notify(if (count > 0) "Marked $count messages as read" else "Already read")
                                                    }
                                                    .onFailure { viewModel.notify(it.message ?: "Failed to mark read") }
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    )
                } else {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        titleContentColor = MaterialTheme.colorScheme.onBackground,
                        actionIconContentColor = MaterialTheme.colorScheme.onBackground
                    ),
                    title = {
                        if (selectedTab == CallifyTab.CHATS) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Image(
                                    painter = painterResource(id = R.drawable.ic_callify_logo),
                                    contentDescription = "Callify logo",
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                )
                                Spacer(Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = "CALLIFY",
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = 0.6.sp,
                                        color = MaterialTheme.colorScheme.onBackground
                                    )
                                    Text(
                                        text = if (isBn) "সংযুক্ত • চ্যাট • এগিয়ে যাও" else "Connect • Chat • Grow",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        } else {
                            Text(
                                text = when (selectedTab) {
                                    CallifyTab.UPDATES -> strings.tabUpdates
                                    CallifyTab.COMMUNITIES -> strings.tabCommunities
                                    CallifyTab.CALLS -> strings.tabCalls
                                    else -> "CALLIFY"
                                },
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = {
                                if (selectedTab != CallifyTab.CHATS) {
                                    viewModel.selectTab(CallifyTab.CHATS)
                                }
                                searchToggleSignal += 1
                            },
                            modifier = Modifier.testTag("topbar_search_button")
                        ) {
                            Icon(Icons.Default.Search, contentDescription = "Search")
                        }
                        IconButton(
                            onClick = { showQrScreen = true },
                            modifier = Modifier.testTag("topbar_qr_button")
                        ) {
                            Icon(Icons.Default.QrCode2, contentDescription = "My QR Code")
                        }
                        Box {
                            IconButton(
                                onClick = { showMainMenu = true },
                                modifier = Modifier.testTag("main_overflow_menu_button")
                            ) {
                                Icon(Icons.Default.MoreVert, contentDescription = "Main menu")
                            }
                            DropdownMenu(
                                expanded = showMainMenu,
                                onDismissRequest = { showMainMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text(if (isBn) "নতুন গ্রুপ" else "New Group") },
                                    leadingIcon = { Icon(Icons.Default.GroupAdd, contentDescription = null) },
                                    onClick = {
                                        showMainMenu = false
                                        showNewGroupScreen = true
                                    },
                                    modifier = Modifier.testTag("menu_new_group")
                                )
                                DropdownMenuItem(
                                    text = { Text(if (isBn) "নতুন ব্রডকাস্ট" else "New Broadcast") },
                                    leadingIcon = { Icon(Icons.Default.Campaign, contentDescription = null) },
                                    onClick = { showMainMenu = false; showBroadcastDialog = true },
                                    modifier = Modifier.testTag("menu_new_broadcast")
                                )
                                DropdownMenuItem(
                                    text = { Text(if (isBn) "লিঙ্কড ডিভাইস" else "Linked Devices") },
                                    leadingIcon = { Icon(Icons.Default.Devices, contentDescription = null) },
                                    onClick = { showMainMenu = false; showLinkedDevicesDialog = true },
                                    modifier = Modifier.testTag("menu_linked_devices")
                                )
                                DropdownMenuItem(
                                    text = { Text(if (isBn) "স্টার মেসেজ" else "Starred Messages") },
                                    leadingIcon = { Icon(Icons.Default.Star, contentDescription = null) },
                                    onClick = { showMainMenu = false; showStarredDialog = true },
                                    modifier = Modifier.testTag("menu_starred_messages")
                                )
                                DropdownMenuItem(
                                    text = { Text(if (isBn) "সব পড়া চিহ্নিত করুন" else "Read All") },
                                    leadingIcon = { Icon(Icons.Default.DoneAll, contentDescription = null) },
                                    onClick = {
                                        showMainMenu = false
                                        scope.launch {
                                            unreadTracker.markAllRead(viewModel.currentUserId, chats)
                                            viewModel.repository.markAllChatsRead(chats, viewModel.currentUserId)
                                                .onSuccess { count ->
                                                    viewModel.notify(if (count > 0) "Marked $count messages as read" else "All chats already read")
                                                }
                                                .onFailure { viewModel.notify(it.message ?: "Failed to mark read") }
                                        }
                                    },
                                    modifier = Modifier.testTag("menu_read_all")
                                )
                                DropdownMenuItem(
                                    text = { Text(if (isBn) "ইভেন্টস" else "Events") },
                                    leadingIcon = { Icon(Icons.Default.Event, contentDescription = null) },
                                    onClick = { showMainMenu = false; showEventsScreen = true },
                                    modifier = Modifier.testTag("menu_events")
                                )
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            UserAvatar(
                                                name = profile?.displayName ?: "Callify User",
                                                photoUrl = profile?.photoUrl ?: "",
                                                size = 24.dp,
                                                online = !isOffline
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Text(if (isBn) "প্রোফাইল ও সেটিংস" else "Profile & Settings")
                                        }
                                    },
                                    onClick = { showMainMenu = false; showSettings = true },
                                    modifier = Modifier.testTag("menu_settings")
                                )
                                DropdownMenuItem(
                                    text = { Text(if (isBn) "অ্যাকাউন্ট বদলান" else "Switch Account", color = MaterialTheme.colorScheme.secondary) },
                                    leadingIcon = {
                                        Icon(
                                            Icons.AutoMirrored.Filled.Logout,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.secondary
                                        )
                                    },
                                    onClick = { showMainMenu = false; performSignOut() },
                                    modifier = Modifier.testTag("menu_switch_account")
                                )
                            }
                        }
                    }
                )
                }
            },
            bottomBar = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    if (showAds && !useRail) {
                        CallifyBannerAd()
                    }
                    if (!useRail) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 0.dp
                        ) {
                            navItems.forEach { (tab, label, icons) ->
                                val selected = selectedTab == tab
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = {
                                        com.example.util.CallifySoundEffects.playClick(context)
                                        viewModel.selectTab(tab)
                                    },
                                    icon = {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                if (selected) icons.first else icons.second,
                                                contentDescription = label
                                            )
                                            if (tab == CallifyTab.CHATS) {
                                                AnimatedUnreadBadge(
                                                    count = totalUnreadChats,
                                                    compact = true,
                                                    borderColor = MaterialTheme.colorScheme.surface,
                                                    modifier = Modifier
                                                        .align(Alignment.TopEnd)
                                                        .offset(x = 10.dp, y = (-6).dp)
                                                        .testTag("nav_chats_unread_badge")
                                                )
                                            } else if (tab == CallifyTab.UPDATES) {
                                                AnimatedDotBadge(
                                                    visible = hasUnseenStatus,
                                                    borderColor = MaterialTheme.colorScheme.surface,
                                                    modifier = Modifier
                                                        .align(Alignment.TopEnd)
                                                        .offset(x = 6.dp, y = (-3).dp)
                                                        .testTag("nav_updates_dot_badge")
                                                )
                                            }
                                        }
                                    },
                                    label = { Text(label, maxLines = 1) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    ),
                                    modifier = Modifier.testTag("nav_${tab.name.lowercase()}")
                                )
                            }
                        }
                    }
                }
            }
        ) { padding ->
            Row(modifier = Modifier.fillMaxSize().padding(padding)) {
                if (useRail) {
                    NavigationRail(modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing)) {
                        navItems.forEach { (tab, label, icons) ->
                            val selected = selectedTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    com.example.util.CallifySoundEffects.playClick(context)
                                    viewModel.selectTab(tab)
                                },
                                icon = {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(if (selected) icons.first else icons.second, contentDescription = label)
                                        if (tab == CallifyTab.CHATS) {
                                            AnimatedUnreadBadge(
                                                count = totalUnreadChats,
                                                compact = true,
                                                borderColor = MaterialTheme.colorScheme.surface,
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .offset(x = 10.dp, y = (-6).dp)
                                            )
                                        } else if (tab == CallifyTab.UPDATES) {
                                            AnimatedDotBadge(
                                                visible = hasUnseenStatus,
                                                borderColor = MaterialTheme.colorScheme.surface,
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .offset(x = 6.dp, y = (-3).dp)
                                            )
                                        }
                                    }
                                },
                                label = { Text(label) }
                            )
                        }
                        NavigationRailItem(
                            selected = showSettings,
                            onClick = { showSettings = true },
                            icon = { Icon(Icons.Filled.Settings, contentDescription = strings.tabSettings) },
                            label = { Text(strings.tabSettings) }
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f).fillMaxSize()) {
                    AnimatedVisibility(
                        visible = isOffline,
                        enter = expandVertically(tween(200, easing = FastOutSlowInEasing)) + fadeIn(tween(180)),
                        exit = shrinkVertically(tween(160)) + fadeOut(tween(140))
                    ) {
                        Surface(color = WarningAmber.copy(alpha = 0.2f), modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = strings.offlineBanner,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                            )
                        }
                    }
                    AnimatedVisibility(
                        visible = !platformSettings?.announcement.isNullOrBlank(),
                        enter = expandVertically(tween(200, easing = FastOutSlowInEasing)) + fadeIn(tween(180)),
                        exit = shrinkVertically(tween(160)) + fadeOut(tween(140))
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = platformSettings?.announcement ?: "",
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                            )
                        }
                    }
                    AnimatedVisibility(
                        visible = platformSettings?.maintenanceMode == true && !isAdmin,
                        enter = expandVertically(tween(200, easing = FastOutSlowInEasing)) + fadeIn(tween(180)),
                        exit = shrinkVertically(tween(160)) + fadeOut(tween(140))
                    ) {
                        Surface(color = MaterialTheme.colorScheme.errorContainer, modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = strings.maintenanceNotice,
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                            )
                        }
                    }

                    AnimatedContent(
                        targetState = selectedTab,
                        transitionSpec = {
                            val forward = targetState.ordinal >= initialState.ordinal
                            val inOffset = if (forward) { { w: Int -> w / 8 } } else { { w: Int -> -w / 8 } }
                            val outOffset = if (forward) { { w: Int -> -w / 10 } } else { { w: Int -> w / 10 } }
                            (fadeIn(tween(190, easing = FastOutSlowInEasing)) +
                                slideInHorizontally(CallifySprings.waterSlide, inOffset)) togetherWith
                                (fadeOut(tween(140)) +
                                    slideOutHorizontally(CallifySprings.waterSlide, outOffset))
                        },
                        label = "main_tab_transition",
                        modifier = Modifier.weight(1f).fillMaxWidth()
                    ) { activeTab ->
                    when (activeTab) {
                        CallifyTab.CHATS, CallifyTab.SETTINGS -> ChatsScreen(
                            currentUserId = viewModel.currentUserId,
                            selfName = profile?.displayName ?: "Callify User",
                            chatsState = chatsState,
                            directoryState = directoryState,
                            allowNewGroups = platformSettings?.allowNewGroups ?: true,
                            onOpenChat = { viewModel.openChat(it) },
                            onStartDirectChat = { peer ->
                                scope.launch {
                                    viewModel.repository.getOrCreateDirectChat(peer, profile?.displayName ?: "Callify")
                                        .onSuccess { viewModel.openChat(it) }
                                        .onFailure { viewModel.notify(it.message ?: "Failed to start chat") }
                                }
                            },
                            onOpenProfile = { viewModel.openUserProfile(it) },
                            onCreateGroup = { title, desc, members ->
                                scope.launch {
                                    viewModel.repository.createGroupChat(title, desc, members)
                                        .onSuccess { viewModel.openChat(it) }
                                        .onFailure { viewModel.notify(it.message ?: "Failed to create group") }
                                }
                            },
                            onStartCall = { callees, type -> viewModel.startVoiceOrVideoCall(callees, type) },
                            onSaveContact = { name, username, phone, contactUid ->
                                viewModel.runAction("Saved to contacts") {
                                    viewModel.repository.addContact(name, username, phone, contactUid)
                                }
                            },
                            openNewGroupSignal = openNewGroupSignal,
                            archivedFilterSignal = archivedFilterSignal,
                            onOpenCreateMenu = { showSelectContactScreen = true },
                            onOpenCommunitiesTab = { viewModel.selectTab(CallifyTab.COMMUNITIES) },
                            onOpenEventsScreen = { showEventsScreen = true },
                            pinnedChatIds = pinnedChatIds,
                            selectedChatIds = selectedChatIds,
                            lastReadByChat = lastReadByChat,
                            onToggleSelectChat = { chatId ->
                                selectedChatIds = if (chatId in selectedChatIds) {
                                    selectedChatIds - chatId
                                } else {
                                    selectedChatIds + chatId
                                }
                            },
                            onStartSelection = { chatId ->
                                selectedChatIds = setOf(chatId)
                            },
                            searchToggleSignal = searchToggleSignal,
                            officialUpdates = officialUpdates,
                            seenOfficialIds = seenOfficialIds,
                            onOpenOfficialUpdates = { list, idx ->
                                officialViewerState = list to idx
                            },
                            onMarkOfficialSeen = { updateId ->
                                com.example.util.OfficialUpdatesStore.markSeen(context, viewModel.currentUserId, updateId)
                                seenOfficialIds = com.example.util.OfficialUpdatesStore.getSeenIds(context, viewModel.currentUserId)
                            },
                            callsState = callsState,
                            onOpenCallsTab = { viewModel.selectTab(CallifyTab.CALLS) }
                        )
                        CallifyTab.UPDATES -> UpdatesScreen(
                            currentUserId = viewModel.currentUserId,
                            selfName = profile?.displayName ?: "Callify User",
                            selfPhotoUrl = profile?.photoUrl ?: "",
                            statusesState = statusesState,
                            mutedStatusOwners = profile?.mutedStatusOwners.orEmpty(),
                            onCreateStatus = { type, content, bg, privacy, caption, mediaDataUrl ->
                                viewModel.runAction("Story shared") {
                                    viewModel.repository.createStatus(
                                        ownerName = profile?.displayName ?: "Callify User",
                                        ownerAvatarUrl = profile?.photoUrl ?: "",
                                        statusType = type,
                                        content = content,
                                        bgHex = bg,
                                        privacy = privacy,
                                        caption = caption,
                                        mediaDataUrl = mediaDataUrl
                                    )
                                }
                            },
                            onCreateStatusWithMusic = { type, content, bg, privacy, caption, mediaDataUrl, music ->
                                viewModel.runAction(if (music != null) "Story shared with music" else "Story shared") {
                                    viewModel.repository.createStatus(
                                        ownerName = profile?.displayName ?: "Callify User",
                                        ownerAvatarUrl = profile?.photoUrl ?: "",
                                        statusType = type,
                                        content = content,
                                        bgHex = bg,
                                        privacy = privacy,
                                        caption = caption,
                                        mediaDataUrl = mediaDataUrl,
                                        musicTitle = music?.track?.title ?: "",
                                        musicArtist = music?.track?.artist ?: "",
                                        musicUrl = music?.track?.streamUrl ?: "",
                                        musicLicense = music?.track?.licenseLabel ?: "",
                                        musicStartMs = music?.startMs ?: 0L,
                                        musicEndMs = music?.endMs ?: 0L,
                                        musicVolumePct = music?.volumePct ?: 80L
                                    )
                                }
                            },
                            onViewOrReact = { st, react ->
                                viewModel.runAction { viewModel.repository.markStatusViewedOrReact(st, react) }
                            },
                            onToggleMuteOwner = { ownerId ->
                                val current = profile?.mutedStatusOwners.orEmpty()
                                val updated = if (ownerId in current) current - ownerId else (current + ownerId).distinct().take(50)
                                viewModel.runAction(if (ownerId in current) "Status unmuted" else "Status muted") {
                                    viewModel.repository.updatePreferences(mapOf("mutedStatusOwners" to updated))
                                }
                            },
                            onDeleteStatus = { statusId ->
                                viewModel.runAction("Status deleted") {
                                    viewModel.repository.deleteStatus(statusId)
                                }
                            },
                            onOpenProfile = { viewModel.openUserProfile(it) },
                            directory = directory,
                            onReplyToStory = { story, replyText ->
                                scope.launch {
                                    val targetPeer = directory.firstOrNull { it.userId == story.ownerId }
                                        ?: DirectoryEntry(
                                            userId = story.ownerId,
                                            displayName = story.ownerName.ifBlank { "Callify User" },
                                            photoUrl = story.ownerAvatarUrl
                                        )
                                    val res = viewModel.repository.getOrCreateDirectChat(
                                        peer = targetPeer,
                                        selfName = profile?.displayName ?: "Callify User"
                                    )
                                    val chatId = res.getOrNull()
                                    if (chatId != null) {
                                        val targetChat = chats.firstOrNull { it.id == chatId }
                                            ?: com.example.data.Chat(
                                                id = chatId,
                                                chatType = "direct",
                                                title = story.ownerName,
                                                memberUids = listOf(viewModel.currentUserId, story.ownerId)
                                            )
                                        viewModel.repository.sendMessage(
                                            chat = targetChat,
                                            senderName = profile?.displayName ?: "Callify User",
                                            text = "Replied to story: $replyText"
                                        )
                                        viewModel.notify("Reply sent")
                                    }
                                }
                            },
                            showNativeAds = showAds,
                            onOpenSmartUpdate = {
                                showSmartUpdateDialog = true
                                updateManager.checkForUpdates()
                            }
                        )
                        CallifyTab.COMMUNITIES -> CommunitiesScreen(
                            currentUserId = viewModel.currentUserId,
                            communitiesState = communitiesState,
                            allowPublicChannels = platformSettings?.allowPublicChannels ?: true,
                            onOpenCommunity = { viewModel.openCommunity(it) },
                            onToggleFollow = { comm ->
                                viewModel.runAction { viewModel.repository.toggleFollowCommunity(comm) }
                            },
                            onCreateCommunity = { kind, name, desc, vis ->
                                viewModel.runAction("Created $name") {
                                    viewModel.repository.createCommunity(kind, name, desc, vis)
                                }
                            },
                            showNativeAds = showAds
                        )
                        CallifyTab.CALLS -> CallsScreen(
                            currentUserId = viewModel.currentUserId,
                            callsState = callsState,
                            directoryState = directoryState,
                            contactsState = contactsState,
                            onStartCall = { callees, type -> viewModel.startVoiceOrVideoCall(callees, type) },
                            onOpenCall = { viewModel.setActiveCall(it) },
                            onStartDirectChat = { peer ->
                                scope.launch {
                                    viewModel.repository.getOrCreateDirectChat(peer, profile?.displayName ?: "Callify")
                                        .onSuccess { viewModel.openChat(it) }
                                        .onFailure { viewModel.notify(it.message ?: "Failed to start chat") }
                                }
                            },
                            onOpenProfile = { viewModel.openUserProfile(it) },
                            onAddContact = { name, username, phone, contactUid ->
                                viewModel.runAction("Saved to contacts") {
                                    viewModel.repository.addContact(name, username, phone, contactUid)
                                }
                            },
                            onDeleteContact = { contactId ->
                                viewModel.runAction("Contact removed") {
                                    viewModel.repository.deleteContact(contactId)
                                }
                            },
                            onDeleteCall = { callId -> viewModel.deleteCallHistory(callId) },
                            onDeleteMultipleCalls = { callIds -> viewModel.deleteMultipleCallHistories(callIds) }
                        )
                    }
                    }
                    if (showAds && useRail) {
                        CallifyBannerAd()
                    }
                }
            }
        }
        }
    }

    if (showBroadcastDialog) {
        NewBroadcastDialog(
            chats = chats,
            onDismiss = { showBroadcastDialog = false },
            onSendBroadcast = { targets, message ->
                scope.launch {
                    viewModel.repository.broadcastMessage(targets, profile?.displayName ?: "Callify User", message)
                        .onSuccess { count -> viewModel.notify("Broadcast sent to $count chats") }
                        .onFailure { viewModel.notify(it.message ?: "Broadcast failed") }
                }
            }
        )
    }

    if (showLinkedDevicesDialog) {
        LinkedDevicesDialog(
            currentUserId = viewModel.currentUserId,
            isOnline = !isOffline,
            onSwitchAccount = performSignOut,
            onDismiss = { showLinkedDevicesDialog = false }
        )
    }

    if (showStarredDialog) {
        StarredMessagesDialog(
            repository = viewModel.repository,
            chats = chats,
            currentUserId = viewModel.currentUserId,
            onOpenChat = { viewModel.openChat(it) },
            onDismiss = { showStarredDialog = false }
        )
    }

    if (showEventsDialog) {
        EventsDialog(
            repository = viewModel.repository,
            chats = chats,
            currentUserId = viewModel.currentUserId,
            onOpenChat = { viewModel.openChat(it) },
            onDismiss = { showEventsDialog = false }
        )
    }

    if (showCreateSheet) {
        CreateMenuBottomSheet(
            isBn = isBn,
            allowNewGroups = platformSettings?.allowNewGroups ?: true,
            onDismiss = { showCreateSheet = false },
            onNewGroup = { showNewGroupScreen = true },
            onNewContact = { showNewContactScreen = true },
            onNewCommunity = { viewModel.selectTab(CallifyTab.COMMUNITIES) },
            onNewEvent = { showEventsScreen = true }
        )
    }

    if (showDeleteSelectedDialog) {
        val targets = chats.filter { it.id in selectedChatIds }
        AlertDialog(
            onDismissRequest = { showDeleteSelectedDialog = false },
            title = {
                Text(
                    if (isBn) "${targets.size}টি চ্যাট মুছবেন?"
                    else "Delete ${targets.size} selected chat(s)?"
                )
            },
            text = {
                Text(
                    if (isBn) "আপনার তৈরি চ্যাট মুছে যাবে; অন্য চ্যাটগুলো নিরাপদে আর্কাইভ হয়ে যাবে।"
                    else "Chats you created will be deleted. Other chats will be safely archived."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteSelectedDialog = false
                        val idsToClear = targets.mapTo(mutableSetOf()) { it.id }
                        selectedChatIds = emptySet()
                        scope.launch {
                            var deletedCount = 0
                            var archivedCount = 0
                            targets.forEach { c ->
                                viewModel.repository.deleteChat(c, viewModel.currentUserId)
                                    .onSuccess { hardDeleted ->
                                        if (hardDeleted) deletedCount++ else archivedCount++
                                    }
                            }
                            pinnedChatsStore.removePins(viewModel.currentUserId, idsToClear)
                            val msg = buildList {
                                if (deletedCount > 0) add(if (isBn) "${deletedCount}টি মুছে ফেলা হয়েছে" else "Deleted $deletedCount")
                                if (archivedCount > 0) add(if (isBn) "${archivedCount}টি আর্কাইভ হয়েছে" else "Archived $archivedCount")
                            }.joinToString(" • ").ifBlank { if (isBn) "সম্পন্ন" else "Done" }
                            viewModel.notify(msg)
                        }
                    },
                    modifier = Modifier.testTag("confirm_delete_selected_chats")
                ) {
                    Text(if (isBn) "মুছুন" else "Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteSelectedDialog = false }) {
                    Text(if (isBn) "বাতিল" else "Cancel")
                }
            }
        )
    }

    officialViewerState?.let { (list, startIdx) ->
        com.example.ui.components.StoryViewerOverlay(
            stories = list,
            initialIndex = startIdx,
            currentUserId = viewModel.currentUserId,
            directory = directory,
            mutedStatusOwners = profile?.mutedStatusOwners.orEmpty(),
            defaultPrivacy = com.example.util.AppearanceStore.getStoryPrivacyDefault(context),
            onMarkViewed = { st ->
                com.example.util.OfficialUpdatesStore.markSeen(context, viewModel.currentUserId, st.id)
                seenOfficialIds = com.example.util.OfficialUpdatesStore.getSeenIds(context, viewModel.currentUserId)
                viewModel.runAction { viewModel.repository.markStatusViewedOrReact(st, false) }
            },
            onToggleReact = { st ->
                viewModel.runAction { viewModel.repository.markStatusViewedOrReact(st, true) }
            },
            onSendReply = { st, replyText ->
                viewModel.notify("Official announcements do not accept direct replies.")
            },
            onDeleteStory = { id ->
                if (isAdmin) {
                    viewModel.runAction("Official update deleted") { viewModel.repository.deleteStatus(id) }
                }
            },
            onToggleMuteOwner = {},
            onChangePrivacy = {},
            onOpenProfile = { uid -> viewModel.openUserProfile(uid) },
            onDismiss = { officialViewerState = null }
        )
    }

    if (showSmartUpdateDialog) {
        com.example.ui.components.SmartUpdateCenterDialog(
            updateManager = updateManager,
            onDismiss = { showSmartUpdateDialog = false }
        )
    }
}
