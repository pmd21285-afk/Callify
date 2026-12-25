package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallMade
import androidx.compose.material.icons.filled.CallMissed
import androidx.compose.material.icons.filled.CallReceived
import androidx.compose.material.icons.filled.Lock
import androidx.compose.ui.focus.FocusRequester
import com.example.data.CallRecord
import com.example.data.CallifyIdentityResolver
import com.example.data.Chat
import com.example.data.ChatSearchFilter
import com.example.data.DirectoryEntry
import com.example.data.StatusUpdate
import com.example.data.UiState
import com.example.i18n.LocalCallifyStrings
import com.example.ui.components.AnimatedUnreadBadge
import com.example.ui.components.CallifyFilterChipPill
import com.example.ui.components.CallifyPillSearchBar
import com.example.ui.components.CallifySprings
import com.example.ui.components.DirectoryLookupCard
import com.example.ui.components.EmeraldIconBadge
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.NotOnCallifyNumberCard
import com.example.ui.components.UserAvatar
import com.example.ui.components.formatShortTime
import com.example.ui.components.looksLikePhoneQuery
import com.example.ui.components.matchesDirectoryByNumberOrId
import com.example.ui.components.waterPressScale
import com.example.ui.theme.AdminGold
import com.example.ui.theme.InfoBlue
import com.example.util.UnreadTracker

@Composable
fun ChatsScreen(
    currentUserId: String,
    selfName: String,
    chatsState: UiState<List<Chat>>,
    directoryState: UiState<List<DirectoryEntry>>,
    allowNewGroups: Boolean,
    onOpenChat: (String) -> Unit,
    onStartDirectChat: (DirectoryEntry) -> Unit,
    onOpenProfile: (String) -> Unit = {},
    onCreateGroup: (title: String, description: String, memberUids: List<String>) -> Unit,
    onStartCall: (calleeIds: List<String>, callType: String) -> Unit = { _, _ -> },
    onSaveContact: (name: String, username: String, phone: String, contactUid: String?) -> Unit = { _, _, _, _ -> },
    onOpenCreateMenu: () -> Unit = {},
    onOpenCommunitiesTab: () -> Unit = {},
    onOpenEventsScreen: () -> Unit = {},
    pinnedChatIds: Set<String> = emptySet(),
    selectedChatIds: Set<String> = emptySet(),
    lastReadByChat: Map<String, Long> = emptyMap(),
    onToggleSelectChat: (String) -> Unit = {},
    onStartSelection: (String) -> Unit = {},
    openNewGroupSignal: Int = 0,
    archivedFilterSignal: Int = 0,
    searchToggleSignal: Int = 0,
    officialUpdates: List<StatusUpdate> = emptyList(),
    seenOfficialIds: Set<String> = emptySet(),
    onOpenOfficialUpdates: (List<StatusUpdate>, Int) -> Unit = { _, _ -> },
    onMarkOfficialSeen: (String) -> Unit = {},
    callsState: UiState<List<CallRecord>> = UiState.Success(emptyList()),
    onOpenCallsTab: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val strings = LocalCallifyStrings.current
    val isBn = strings.tabCalls == "কল"
    var searchQuery by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("all") }
    var showNewChatDialog by remember { mutableStateOf(false) }
    var showNewGroupDialog by remember { mutableStateOf(false) }
    var showOfficialHistoryDialog by remember { mutableStateOf(false) }

    LaunchedEffect(openNewGroupSignal) {
        if (openNewGroupSignal > 0 && allowNewGroups) showNewGroupDialog = true
    }
    LaunchedEffect(archivedFilterSignal) {
        if (archivedFilterSignal > 0) filter = "archived"
    }
    val searchFocusRequester = remember { FocusRequester() }
    LaunchedEffect(searchToggleSignal) {
        if (searchToggleSignal > 0) {
            runCatching { searchFocusRequester.requestFocus() }
        }
    }
    BackHandler(enabled = filter == ChatSearchFilter.FILTER_ARCHIVED || filter == ChatSearchFilter.FILTER_CALLS) {
        filter = ChatSearchFilter.FILTER_ALL
    }

    val allDirectory = remember(directoryState) {
        (directoryState as? UiState.Success)?.data
            .orEmpty()
            .map { CallifyIdentityResolver.sanitizePublicDirectoryEntry(it) }
    }
    val directoryByUid = remember(allDirectory) { allDirectory.associateBy { it.userId } }
    val directory = remember(allDirectory, currentUserId) {
        allDirectory.filter { it.userId != currentUserId }
    }
    val allCallsList = (callsState as? UiState.Success)?.data.orEmpty()
    val dedupOfficialUpdates = remember(officialUpdates) {
        officialUpdates.distinctBy { it.id }
            .sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE }
    }
    val unseenOfficialCount = remember(dedupOfficialUpdates, seenOfficialIds) {
        dedupOfficialUpdates.count { it.id !in seenOfficialIds }
    }
    val allChatsList = (chatsState as? UiState.Success)?.data.orEmpty()
    val unreadChatsCount = remember(allChatsList, currentUserId, lastReadByChat) {
        UnreadTracker.countUnreadChats(allChatsList, currentUserId, lastReadByChat)
    }
    val archivedChatsList = remember(allChatsList, currentUserId) {
        allChatsList.filter { currentUserId in it.archivedBy }
    }
    val archivedCount = archivedChatsList.size
    val hasUnreadArchived = remember(archivedChatsList, currentUserId, lastReadByChat) {
        archivedChatsList.any { chat ->
            if (chat.lastMessageSenderId.isBlank() || chat.lastMessageSenderId == currentUserId) false
            else {
                val msgMs = (chat.lastMessageAt ?: chat.updatedAt)?.toDate()?.time ?: 0L
                msgMs > (lastReadByChat[chat.id] ?: 0L)
            }
        }
    }

    Box(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Modern Pill Search Bar matching screenshot with smooth focus ring and clear control
            CallifyPillSearchBar(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = if (isBn) "কনট্যাক্ট, চ্যাট, গ্রুপ বা @ইউজারনেম..." else "Search contacts, chats, groups, @username...",
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                testTag = "chats_search_input",
                focusRequester = searchFocusRequester
            )

            // Crisp scrollable filter chips: All, Unread, Chats, Groups, Calls, Communities, Events, Archived
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CallifyFilterChipPill(
                    label = if (isBn) "সব" else "All",
                    selected = filter == ChatSearchFilter.FILTER_ALL,
                    onClick = { filter = ChatSearchFilter.FILTER_ALL },
                    modifier = Modifier.testTag("filter_chip_all")
                )
                CallifyFilterChipPill(
                    label = when {
                        isBn && unreadChatsCount > 0 -> "অপঠিত $unreadChatsCount"
                        isBn -> "অপঠিত"
                        unreadChatsCount > 0 -> "Unread $unreadChatsCount"
                        else -> "Unread"
                    },
                    selected = filter == ChatSearchFilter.FILTER_UNREAD,
                    onClick = { filter = ChatSearchFilter.FILTER_UNREAD },
                    modifier = Modifier.testTag("filter_chip_unread")
                )
                CallifyFilterChipPill(
                    label = if (isBn) "চ্যাট" else "Chats",
                    selected = filter == ChatSearchFilter.FILTER_CHATS,
                    onClick = { filter = ChatSearchFilter.FILTER_CHATS },
                    modifier = Modifier.testTag("filter_chip_chats")
                )
                CallifyFilterChipPill(
                    label = if (isBn) "গ্রুপ" else "Groups",
                    selected = filter == ChatSearchFilter.FILTER_GROUPS,
                    onClick = { filter = ChatSearchFilter.FILTER_GROUPS },
                    modifier = Modifier.testTag("filter_chip_groups")
                )
                CallifyFilterChipPill(
                    label = if (isBn) "কল" else "Calls",
                    selected = filter == ChatSearchFilter.FILTER_CALLS,
                    onClick = { filter = ChatSearchFilter.FILTER_CALLS },
                    modifier = Modifier.testTag("filter_chip_calls")
                )
                CallifyFilterChipPill(
                    label = if (isBn) "কমিউনিটি" else "Communities",
                    selected = false,
                    onClick = onOpenCommunitiesTab,
                    modifier = Modifier.testTag("filter_chip_communities")
                )
                CallifyFilterChipPill(
                    label = if (isBn) "ইভেন্ট" else "Events",
                    selected = false,
                    onClick = onOpenEventsScreen,
                    modifier = Modifier.testTag("filter_chip_events")
                )
                CallifyFilterChipPill(
                    label = strings.filterArchived,
                    selected = filter == ChatSearchFilter.FILTER_ARCHIVED,
                    onClick = { filter = ChatSearchFilter.FILTER_ARCHIVED },
                    modifier = Modifier.testTag("filter_chip_archived")
                )
            }

            when (chatsState) {
                UiState.Loading -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                is UiState.Error -> {
                    EmptyStatePanel(
                        icon = Icons.Default.ChatBubbleOutline,
                        title = "Unable to load chats",
                        subtitle = chatsState.message
                    )
                }
                is UiState.Success -> {
                    val isEmailSearchBlocked = remember(searchQuery) {
                        CallifyIdentityResolver.looksLikeEmailQuery(searchQuery)
                    }
                    val filtered = remember(chatsState.data, filter, searchQuery, currentUserId, directoryByUid, lastReadByChat, pinnedChatIds) {
                        ChatSearchFilter.filterChats(
                            chats = chatsState.data,
                            filterKey = filter,
                            searchQuery = searchQuery,
                            currentUserId = currentUserId,
                            directoryByUid = directoryByUid,
                            lastReadByChat = lastReadByChat,
                            pinnedChatIds = pinnedChatIds
                        )
                    }
                    val matchingContacts = remember(directory, currentUserId, searchQuery, filter) {
                        ChatSearchFilter.filterDirectoryUsers(
                            directory = directory,
                            currentUserId = currentUserId,
                            searchQuery = searchQuery,
                            filterKey = filter
                        )
                    }
                    val filteredCalls = remember(allCallsList, filter, searchQuery, currentUserId, directoryByUid) {
                        if (filter == ChatSearchFilter.FILTER_CALLS) {
                            ChatSearchFilter.filterCallRecords(
                                calls = allCallsList,
                                currentUserId = currentUserId,
                                directoryByUid = directoryByUid,
                                searchQuery = searchQuery
                            )
                        } else emptyList()
                    }
                    val showNotOnCallify = !isEmailSearchBlocked &&
                        (filter == ChatSearchFilter.FILTER_ALL || filter == ChatSearchFilter.FILTER_CHATS) &&
                        searchQuery.isNotBlank() &&
                        matchingContacts.isEmpty() &&
                        looksLikePhoneQuery(searchQuery)

                    val showArchivedEntryRow = archivedCount > 0 &&
                        filter == ChatSearchFilter.FILTER_ALL &&
                        searchQuery.isBlank()

                    if (filter == ChatSearchFilter.FILTER_ARCHIVED) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { filter = ChatSearchFilter.FILTER_ALL }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                                .testTag("archived_back_header"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = if (isBn) "সব চ্যাটে ফিরুন" else "Back to chats",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = if (isBn) "আর্কাইভড ($archivedCount)" else "Archived ($archivedCount)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(Modifier.weight(1f))
                            Text(
                                text = if (isBn) "আনআর্কাইভ করতে চেপে ধরুন" else "Hold chat to unarchive",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    val showOfficialBanner = dedupOfficialUpdates.isNotEmpty() &&
                        filter == ChatSearchFilter.FILTER_ALL &&
                        searchQuery.isBlank()

                    if (isEmailSearchBlocked) {
                        EmptyStatePanel(
                            icon = Icons.Default.Lock,
                            title = if (isBn) "গোপনীয়তার কারণে ইমেইল সার্চ বন্ধ" else "Email search disabled for privacy",
                            subtitle = if (isBn) {
                                "অন্য ব্যবহারকারীর Gmail/ইমেইল প্রকাশ করা হয় না। @username, নাম বা ফোন নাম্বার দিয়ে খুঁজুন।"
                            } else {
                                "Personal Gmail/email addresses are private and never shown. Search by @username, name, or phone number."
                            },
                            modifier = Modifier.padding(top = 36.dp).testTag("email_search_blocked_notice")
                        )
                    } else if (filter == ChatSearchFilter.FILTER_CALLS) {
                        if (filteredCalls.isEmpty()) {
                            EmptyStatePanel(
                                icon = Icons.Default.Call,
                                title = if (isBn) "কোনো কল পাওয়া যায়নি" else "No matching calls",
                                subtitle = if (isBn) "অডিও বা ভিডিও কল করলে এখানে দেখাবে" else "Recent voice and video calls will appear here",
                                modifier = Modifier.padding(top = 40.dp)
                            )
                        } else {
                            LazyColumn(
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxSize().testTag("chats_calls_filter_list")
                            ) {
                                items(filteredCalls, key = { "call_filter_${it.id}" }) { call ->
                                    val isOutgoing = call.callerId == currentUserId
                                    val isMissed = call.status == "missed" || call.status == "rejected"
                                    val peerUid = CallifyIdentityResolver.resolveCallPeerUid(call, currentUserId)
                                    val displayName = CallifyIdentityResolver.resolveCallDisplayName(call, currentUserId, directoryByUid)
                                    val displayPhoto = CallifyIdentityResolver.resolveCallAvatarUrl(call, currentUserId, directoryByUid)
                                    val isVideo = call.callType.contains("video", ignoreCase = true)
                                    val peerHandle = peerUid?.let { directoryByUid[it]?.username }.orEmpty()

                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = MaterialTheme.colorScheme.surface,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                if (peerUid != null) onOpenProfile(peerUid) else onOpenCallsTab()
                                            }
                                            .testTag("filtered_call_row_${call.id}")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            UserAvatar(
                                                name = displayName,
                                                photoUrl = displayPhoto,
                                                size = 46.dp
                                            )
                                            Spacer(Modifier.width(12.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = displayName,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Icon(
                                                        imageVector = when {
                                                            isMissed -> Icons.Default.CallMissed
                                                            isOutgoing -> Icons.Default.CallMade
                                                            else -> Icons.Default.CallReceived
                                                        },
                                                        contentDescription = null,
                                                        tint = if (isMissed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(14.dp)
                                                    )
                                                    Spacer(Modifier.width(4.dp))
                                                    Text(
                                                        text = buildString {
                                                            if (peerHandle.isNotBlank()) append("@$peerHandle • ")
                                                            append(if (isVideo) "Video" else "Voice")
                                                            val timeStr = formatShortTime(call.createdAt)
                                                            if (timeStr.isNotBlank()) append(" • $timeStr")
                                                        },
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                            if (peerUid != null) {
                                                androidx.compose.material3.IconButton(
                                                    onClick = {
                                                        onStartCall(listOf(peerUid), if (isVideo) "video" else "voice")
                                                    }
                                                ) {
                                                    Icon(
                                                        imageVector = if (isVideo) Icons.Default.Videocam else Icons.Default.Call,
                                                        contentDescription = if (isVideo) "Video call" else "Voice call",
                                                        tint = MaterialTheme.colorScheme.primary
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                                item {
                                    TextButton(
                                        onClick = onOpenCallsTab,
                                        modifier = Modifier.fillMaxWidth().padding(bottom = 84.dp)
                                    ) {
                                        Text(if (isBn) "সব কল হিস্ট্রি দেখুন" else "View full call history")
                                    }
                                }
                            }
                        }
                    } else if (filtered.isEmpty() && matchingContacts.isEmpty() && !showNotOnCallify && !showArchivedEntryRow && !showOfficialBanner) {
                        EmptyStatePanel(
                            icon = Icons.Default.ChatBubbleOutline,
                            title = when (filter) {
                                ChatSearchFilter.FILTER_UNREAD -> if (isBn) "কোনো অপঠিত চ্যাট নেই" else "No unread chats"
                                ChatSearchFilter.FILTER_GROUPS -> if (isBn) "কোনো গ্রুপ চ্যাট নেই" else "No group chats"
                                ChatSearchFilter.FILTER_CHATS -> if (isBn) "কোনো ব্যক্তিগত চ্যাট নেই" else "No direct chats"
                                ChatSearchFilter.FILTER_ARCHIVED -> if (isBn) "কোনো আর্কাইভড চ্যাট নেই" else "No archived chats"
                                else -> strings.noChatsYet
                            },
                            subtitle = when (filter) {
                                ChatSearchFilter.FILTER_UNREAD -> if (isBn) "সব মেসেজ পড়া হয়ে গেছে" else "You are all caught up"
                                ChatSearchFilter.FILTER_GROUPS -> if (isBn) "গ্রুপ তৈরি করুন বা অন্য ফিল্টারে দেখুন" else "Create a group or switch filters"
                                ChatSearchFilter.FILTER_ARCHIVED -> if (isBn) "কোনো চ্যাট চেপে ধরে আর্কাইভ করুন" else "Long-press any chat and tap Archive"
                                else -> strings.noChatsHint
                            },
                            modifier = Modifier.padding(top = 40.dp)
                        )
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(bottom = 100.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            if (showOfficialBanner) {
                                item(key = "official_updates_dashboard_card") {
                                    OfficialUpdatesDashboardCard(
                                        updates = dedupOfficialUpdates,
                                        unseenCount = unseenOfficialCount,
                                        isBn = isBn,
                                        onOpenLatest = {
                                            val startIdx = dedupOfficialUpdates.indexOfFirst { it.id !in seenOfficialIds }.coerceAtLeast(0)
                                            onMarkOfficialSeen(dedupOfficialUpdates[startIdx].id)
                                            onOpenOfficialUpdates(dedupOfficialUpdates, startIdx)
                                        },
                                        onOpenHistory = { showOfficialHistoryDialog = true },
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                                    )
                                }
                            }
                            if (showArchivedEntryRow) {
                                item(key = "archived_entry_row") {
                                    val archInt = remember { MutableInteractionSource() }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .animateItem(
                                                fadeInSpec = CallifySprings.waterFloat,
                                                placementSpec = CallifySprings.waterSlide,
                                                fadeOutSpec = CallifySprings.waterFloat
                                            )
                                            .waterPressScale(archInt, pressedScale = 0.96f)
                                            .clickable(
                                                interactionSource = archInt,
                                                indication = ripple(),
                                                onClick = { filter = "archived" }
                                            )
                                            .padding(horizontal = 24.dp, vertical = 14.dp)
                                            .testTag("chats_archived_row"),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Archive,
                                            contentDescription = if (isBn) "আর্কাইভড" else "Archived",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(22.dp)
                                        )
                                        Spacer(Modifier.width(24.dp))
                                        Text(
                                            text = if (isBn) "আর্কাইভড" else "Archived",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text = archivedCount.toString(),
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = if (hasUnreadArchived) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.testTag("chats_archived_count")
                                        )
                                    }
                                    HorizontalDivider(
                                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.22f),
                                        modifier = Modifier.padding(horizontal = 16.dp)
                                    )
                                }
                            }
                            items(filtered, key = { it.id }) { chat ->
                                val isSelected = chat.id in selectedChatIds
                                val isSelectionMode = selectedChatIds.isNotEmpty()
                                val isUnread = UnreadTracker.isChatUnread(
                                    chat = chat,
                                    currentUserId = currentUserId,
                                    lastReadMs = lastReadByChat[chat.id] ?: 0L
                                )
                                Column(
                                    modifier = Modifier.animateItem(
                                        fadeInSpec = CallifySprings.waterFloat,
                                        placementSpec = CallifySprings.waterSlide,
                                        fadeOutSpec = CallifySprings.waterFloat
                                    )
                                ) {
                                    ChatRowItem(
                                        chat = chat,
                                        currentUserId = currentUserId,
                                        resolvedName = CallifyIdentityResolver.resolveChatDisplayName(chat, currentUserId, directoryByUid),
                                        resolvedAvatarUrl = CallifyIdentityResolver.resolveChatAvatarUrl(chat, currentUserId, directoryByUid),
                                        isPinned = chat.id in pinnedChatIds,
                                        isSelected = isSelected,
                                        isUnread = isUnread,
                                        onClick = {
                                            if (isSelectionMode) onToggleSelectChat(chat.id)
                                            else onOpenChat(chat.id)
                                        },
                                        onLongClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            if (isSelectionMode) onToggleSelectChat(chat.id)
                                            else onStartSelection(chat.id)
                                        }
                                    )
                                    HorizontalDivider(
                                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
                                        modifier = Modifier.padding(start = 80.dp, end = 16.dp)
                                    )
                                }
                            }
                            if (matchingContacts.isNotEmpty()) {
                                item {
                                    Text(
                                        text = if (isBn) "Callify একাউন্ট পাওয়া গেছে" else "Accounts on Callify",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                                    )
                                }
                                items(matchingContacts, key = { "contact_${it.userId}" }) { contact ->
                                    DirectoryLookupCard(
                                        entry = contact,
                                        isBn = isBn,
                                        onCardClick = { onOpenProfile(contact.userId) },
                                        onChat = { onStartDirectChat(contact) },
                                        onAudioCall = { onStartCall(listOf(contact.userId), "voice") },
                                        onVideoCall = { onStartCall(listOf(contact.userId), "video") },
                                        onSave = {
                                            onSaveContact(contact.displayName, contact.username, contact.phone, contact.userId)
                                        },
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            if (showNotOnCallify) {
                                item {
                                    NotOnCallifyNumberCard(
                                        phoneQuery = searchQuery,
                                        isBn = isBn,
                                        onDial = {
                                            val cleaned = searchQuery.filter { it.isDigit() || it == '+' }
                                            try {
                                                context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$cleaned")))
                                            } catch (_: Exception) {
                                                Toast.makeText(context, "No dialer app available", Toast.LENGTH_SHORT).show()
                                            }
                                        },
                                        onSave = {
                                            val cleaned = searchQuery.trim()
                                            onSaveContact(cleaned, "", cleaned, null)
                                        },
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Single signature circular bright emerald '+' FAB with fluid press bounce
        val fabInteraction = remember { MutableInteractionSource() }
        FloatingActionButton(
            onClick = { onOpenCreateMenu() },
            shape = CircleShape,
            interactionSource = fabInteraction,
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 4.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 18.dp, bottom = 18.dp)
                .size(56.dp)
                .waterPressScale(fabInteraction, pressedScale = 0.88f)
                .testTag("new_chat_fab")
        ) {
            Icon(Icons.Default.Add, contentDescription = strings.newChat, modifier = Modifier.size(28.dp))
        }
    }

    if (showNewChatDialog) {
        NewChatDialog(
            directory = directory,
            isBn = isBn,
            onDismiss = { showNewChatDialog = false },
            onSelectUser = { entry ->
                showNewChatDialog = false
                onStartDirectChat(entry)
            },
            onOpenProfile = { entry ->
                showNewChatDialog = false
                onOpenProfile(entry.userId)
            },
            onAudioCall = { entry ->
                showNewChatDialog = false
                onStartCall(listOf(entry.userId), "voice")
            },
            onVideoCall = { entry ->
                showNewChatDialog = false
                onStartCall(listOf(entry.userId), "video")
            },
            onSaveNumber = { phone ->
                onSaveContact(phone, "", phone, null)
            }
        )
    }

    if (showNewGroupDialog) {
        NewGroupDialog(
            directory = directory,
            selfName = selfName,
            onDismiss = { showNewGroupDialog = false },
            onCreate = { title, desc, members ->
                showNewGroupDialog = false
                onCreateGroup(title, desc, members)
            }
        )
    }

    if (showOfficialHistoryDialog) {
        OfficialUpdatesHistoryDialog(
            updates = dedupOfficialUpdates,
            seenIds = seenOfficialIds,
            isBn = isBn,
            onOpenItem = { idx ->
                showOfficialHistoryDialog = false
                dedupOfficialUpdates.getOrNull(idx)?.let { onMarkOfficialSeen(it.id) }
                onOpenOfficialUpdates(dedupOfficialUpdates, idx)
            },
            onDismiss = { showOfficialHistoryDialog = false }
        )
    }
}

@Composable
private fun OfficialUpdatesDashboardCard(
    updates: List<StatusUpdate>,
    unseenCount: Int,
    isBn: Boolean,
    onOpenLatest: () -> Unit,
    onOpenHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    val latest = updates.firstOrNull() ?: return
    val typeBadge = when (latest.statusType) {
        "photo" -> if (isBn) "ছবি" else "PHOTO"
        "video" -> if (isBn) "ভিডিও" else "VIDEO"
        else -> if (isBn) "আপডেট" else "TEXT"
    }
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = AdminGold.copy(alpha = 0.11f),
        border = BorderStroke(
            width = 1.dp,
            color = if (unseenCount > 0) AdminGold.copy(alpha = 0.78f) else AdminGold.copy(alpha = 0.35f)
        ),
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenLatest)
            .testTag("official_updates_dashboard_card")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(AdminGold.copy(alpha = 0.22f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Campaign,
                    contentDescription = "Official Callify Updates",
                    tint = AdminGold,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = if (isBn) "Callify অফিসিয়াল" else "Callify Official",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                    Icon(
                        imageVector = Icons.Default.Verified,
                        contentDescription = "Verified Official",
                        tint = AdminGold,
                        modifier = Modifier.size(15.dp)
                    )
                    if (unseenCount > 0) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = AdminGold
                        ) {
                            Text(
                                text = if (unseenCount > 1) "NEW ($unseenCount)" else "NEW",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF1B1400),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                            )
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = formatShortTime(latest.createdAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (unseenCount > 0) AdminGold else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
                Spacer(Modifier.height(2.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    if (latest.musicUrl.isNotBlank()) {
                        Icon(
                            imageVector = Icons.Default.MusicNote,
                            contentDescription = "Has music",
                            tint = AdminGold,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                    Text(
                        text = buildString {
                            if (unseenCount > 0) append(if (isBn) "নতুন: " else "New: ")
                            append("$typeBadge • ${latest.content.ifBlank { latest.caption }}")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            TextButton(
                onClick = onOpenHistory,
                modifier = Modifier.testTag("official_updates_history_btn")
            ) {
                Icon(
                    imageVector = Icons.Default.History,
                    contentDescription = null,
                    tint = AdminGold,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = if (isBn) "সব (${updates.size})" else "History (${updates.size})",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = AdminGold,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun OfficialUpdatesHistoryDialog(
    updates: List<StatusUpdate>,
    seenIds: Set<String>,
    isBn: Boolean,
    onOpenItem: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Default.Verified, contentDescription = null, tint = AdminGold, modifier = Modifier.size(20.dp))
                Text(
                    text = if (isBn) "অফিসিয়াল আপডেট হিস্ট্রি" else "Official Updates History",
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().height(340.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(updates.indices.toList(), key = { updates[it].id }) { idx ->
                    val item = updates[idx]
                    val isUnseen = item.id !in seenIds
                    val typeLabel = when (item.statusType) {
                        "photo" -> if (isBn) "ছবি" else "Photo"
                        "video" -> if (isBn) "ভিডিও" else "Video"
                        else -> if (isBn) "টেক্সট" else "Text"
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isUnseen) AdminGold.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        border = if (isUnseen) BorderStroke(1.dp, AdminGold.copy(alpha = 0.65f)) else null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenItem(idx) }
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = when (item.statusType) {
                                    "photo" -> Icons.Default.Image
                                    "video" -> Icons.Default.Videocam
                                    else -> Icons.Default.Campaign
                                },
                                contentDescription = typeLabel,
                                tint = AdminGold,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = item.officialCategory.ifBlank { typeLabel },
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = AdminGold
                                    )
                                    if (isUnseen) {
                                        Text(
                                            text = "• NEW",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Spacer(Modifier.weight(1f))
                                    Text(
                                        text = formatShortTime(item.createdAt),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = item.content.ifBlank { item.caption },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(if (isBn) "বন্ধ করুন" else "Close") }
        }
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatRowItem(
    chat: Chat,
    currentUserId: String,
    resolvedName: String,
    resolvedAvatarUrl: String,
    isPinned: Boolean,
    isSelected: Boolean,
    isUnread: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val isMuted = currentUserId in chat.mutedBy
    val isArchived = currentUserId in chat.archivedBy
    val isGroup = chat.chatType == "group"
    val isMineLast = chat.lastMessageSenderId.isNotBlank() && chat.lastMessageSenderId == currentUserId
    val showUnreadBadge = isUnread && !isArchived
    val rowInteraction = remember { MutableInteractionSource() }

    val rowBg = if (isSelected) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
    } else {
        Color.Transparent
    }

    val previewText = chat.lastMessageText.ifBlank { "No messages yet" }
    val previewMediaIcon = when {
        previewText.contains("Voice", ignoreCase = true) || previewText.contains("Audio", ignoreCase = true) -> Icons.Default.Mic
        previewText.contains("Photo", ignoreCase = true) || previewText.contains("Image", ignoreCase = true) -> Icons.Default.Image
        previewText.contains("Video", ignoreCase = true) -> Icons.Default.Videocam
        previewText.contains("Document", ignoreCase = true) || previewText.contains("PDF", ignoreCase = true) -> Icons.Default.Description
        else -> null
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .waterPressScale(rowInteraction, pressedScale = 0.97f)
            .background(rowBg)
            .combinedClickable(
                interactionSource = rowInteraction,
                indication = ripple(),
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("chat_row_${chat.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.size(54.dp), contentAlignment = Alignment.CenterStart) {
            if (isGroup && resolvedAvatarUrl.isBlank()) {
                EmeraldIconBadge(
                    icon = Icons.Default.Groups,
                    contentDescription = "Group",
                    size = 52.dp,
                    iconSize = 26.dp,
                    containerColor = MaterialTheme.colorScheme.secondary,
                    contentColor = MaterialTheme.colorScheme.onSecondary
                )
            } else {
                UserAvatar(
                    name = resolvedName,
                    photoUrl = resolvedAvatarUrl,
                    size = 52.dp
                )
            }
            if (isSelected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                        .border(2.dp, MaterialTheme.colorScheme.background, CircleShape)
                        .testTag("chat_selected_badge_${chat.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "Selected",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = resolvedName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = if (showUnreadBadge) FontWeight.ExtraBold else FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = formatShortTime(chat.lastMessageAt ?: chat.updatedAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (showUnreadBadge && !isMuted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (showUnreadBadge && !isMuted) FontWeight.Bold else FontWeight.Normal
                )
            }
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isMineLast && chat.lastMessageText.isNotBlank()) {
                    Icon(
                        imageVector = Icons.Default.DoneAll,
                        contentDescription = "Sent",
                        tint = InfoBlue,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                }
                if (previewMediaIcon != null) {
                    Icon(
                        imageVector = previewMediaIcon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                }
                Text(
                    text = previewText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (showUnreadBadge) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f) else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (showUnreadBadge) FontWeight.Medium else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                if (isPinned || chat.pinnedMessageId.isNotBlank()) {
                    Icon(
                        Icons.Default.PushPin,
                        contentDescription = "Pinned",
                        tint = if (isPinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(15.dp).padding(end = 4.dp)
                    )
                }
                if (isMuted) {
                    Icon(
                        Icons.Default.NotificationsOff,
                        contentDescription = "Muted",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(15.dp).padding(end = 4.dp)
                    )
                }
                if (isArchived) {
                    Icon(
                        Icons.Default.Archive,
                        contentDescription = "Archived",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(15.dp).padding(end = 4.dp)
                    )
                }
                AnimatedUnreadBadge(
                    count = if (showUnreadBadge) 1 else 0,
                    containerColor = if (isMuted) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f) else MaterialTheme.colorScheme.primary,
                    contentColor = if (isMuted) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.testTag("chat_unread_badge_${chat.id}")
                )
            }
        }
    }
}

@Composable
private fun NewChatDialog(
    directory: List<DirectoryEntry>,
    isBn: Boolean,
    onDismiss: () -> Unit,
    onSelectUser: (DirectoryEntry) -> Unit,
    onOpenProfile: (DirectoryEntry) -> Unit = {},
    onAudioCall: (DirectoryEntry) -> Unit,
    onVideoCall: (DirectoryEntry) -> Unit,
    onSaveNumber: (String) -> Unit
) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    val isEmailQuery = CallifyIdentityResolver.looksLikeEmailQuery(query)
    val sanitizedDirectory = remember(directory) {
        directory.map { CallifyIdentityResolver.sanitizePublicDirectoryEntry(it) }
    }
    val filtered = when {
        query.isBlank() -> sanitizedDirectory
        isEmailQuery -> emptyList()
        else -> sanitizedDirectory.filter { matchesDirectoryByNumberOrId(it, query) }
    }
    val showNotFoundPhone = query.isNotBlank() && !isEmailQuery && filtered.isEmpty() && looksLikePhoneQuery(query)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isBn) "নাম্বার বা @ID দিয়ে খুঁজুন" else "Search by Number or @ID") },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(if (isBn) "নাম, @username বা ফোন নাম্বার" else "Name, @username or phone number") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("new_chat_lookup_input")
                )
                Spacer(Modifier.height(10.dp))
                if (isEmailQuery) {
                    Text(
                        if (isBn) "গোপনীয়তার জন্য ইমেইল বা Gmail দিয়ে খোঁজা যায় না। @username, নাম বা User ID দিয়ে খুঁজুন।"
                        else "For privacy, email/Gmail search is disabled. Search by @username, name, or User ID.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("new_chat_email_blocked_notice")
                    )
                } else if (showNotFoundPhone) {
                    NotOnCallifyNumberCard(
                        phoneQuery = query,
                        isBn = isBn,
                        onDial = {
                            val cleaned = query.filter { it.isDigit() || it == '+' }
                            try {
                                context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$cleaned")))
                            } catch (_: Exception) {
                                Toast.makeText(context, "No dialer app available", Toast.LENGTH_SHORT).show()
                            }
                        },
                        onSave = {
                            onSaveNumber(query.trim())
                            onDismiss()
                        }
                    )
                } else if (filtered.isEmpty()) {
                    Text(
                        if (isBn) "কোনো Callify একাউন্ট পাওয়া যায়নি। নাম্বার সার্চ করতে প্রোফাইলে ফোন নাম্বার সেট থাকা জরুরি।"
                        else "No matching Callify accounts found yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        filtered.take(6).forEach { entry ->
                            DirectoryLookupCard(
                                entry = entry,
                                isBn = isBn,
                                onCardClick = { onOpenProfile(entry) },
                                onChat = { onSelectUser(entry) },
                                onAudioCall = { onAudioCall(entry) },
                                onVideoCall = { onVideoCall(entry) }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(if (isBn) "বন্ধ করুন" else "Close") } }
    )
}

@Composable
private fun NewGroupDialog(
    directory: List<DirectoryEntry>,
    selfName: String,
    onDismiss: () -> Unit,
    onCreate: (title: String, description: String, members: List<String>) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    val selectedIds = remember { mutableStateListOf<String>() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create Group") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Group name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description / announcement") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "Add members (you, $selfName, are group admin):",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                directory.take(6).forEach { entry ->
                    val checked = entry.userId in selectedIds
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (checked) selectedIds.remove(entry.userId) else selectedIds.add(entry.userId)
                            },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = {
                                if (it) selectedIds.add(entry.userId) else selectedIds.remove(entry.userId)
                            }
                        )
                        Text("${entry.displayName} (@${entry.username})", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { if (title.isNotBlank()) onCreate(title, description, selectedIds.toList()) },
                enabled = title.isNotBlank()
            ) {
                Text("Create")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
