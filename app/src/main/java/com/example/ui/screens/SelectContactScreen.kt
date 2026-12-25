package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.CallifyIdentityResolver
import com.example.data.DirectoryEntry
import com.example.data.ContactEntry
import com.example.ui.components.CallifyPillSearchBar
import com.example.ui.components.CallifySprings
import com.example.ui.components.NotOnCallifyNumberCard
import com.example.ui.components.UserAvatar
import com.example.ui.components.looksLikePhoneQuery
import com.example.ui.components.matchesDirectoryByNumberOrId
import com.example.ui.components.waterPressScale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SelectContactScreen(
    currentUserId: String,
    selfName: String,
    selfPhone: String,
    selfPhotoUrl: String,
    selfUsername: String,
    directory: List<DirectoryEntry>,
    savedContacts: List<ContactEntry>,
    allowNewGroups: Boolean = true,
    isBn: Boolean = false,
    onBack: () -> Unit,
    onNewGroup: () -> Unit,
    onNewContact: () -> Unit,
    onOpenQr: () -> Unit,
    onNewCommunity: () -> Unit,
    onNewEvent: () -> Unit,
    onSelectPeer: (DirectoryEntry) -> Unit,
    onMessageYourself: () -> Unit,
    onSaveNumber: (String) -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var showMenu by remember { mutableStateOf(false) }

    val onCallifyContacts = remember(directory, currentUserId) {
        directory
            .filter { it.userId.isNotBlank() && it.userId != currentUserId }
            .map { CallifyIdentityResolver.sanitizePublicDirectoryEntry(it) }
            .distinctBy { it.userId }
            .sortedBy { it.displayName.ifBlank { it.username }.lowercase() }
    }

    val onCallifyUids = remember(onCallifyContacts) {
        onCallifyContacts.mapTo(mutableSetOf()) { it.userId }
    }

    val extraSavedContacts = remember(savedContacts, onCallifyUids) {
        savedContacts
            .filter { it.contactUid.isBlank() || it.contactUid !in onCallifyUids }
            .map { sc ->
                sc.copy(
                    displayName = CallifyIdentityResolver.sanitizePublicText(sc.displayName, "Saved Contact"),
                    username = CallifyIdentityResolver.sanitizePublicUsername(sc.username),
                    phone = if (CallifyIdentityResolver.containsEmail(sc.phone)) "" else sc.phone
                )
            }
            .sortedBy { it.displayName.lowercase() }
    }

    val totalContactsCount = 1 + onCallifyContacts.size + extraSavedContacts.size
    val isEmailSearchQuery = remember(searchQuery) {
        CallifyIdentityResolver.looksLikeEmailQuery(searchQuery)
    }

    val filteredPeers = remember(onCallifyContacts, searchQuery, isEmailSearchQuery) {
        when {
            searchQuery.isBlank() -> onCallifyContacts
            isEmailSearchQuery -> emptyList()
            else -> onCallifyContacts.filter { matchesDirectoryByNumberOrId(it, searchQuery) }
        }
    }

    val filteredSaved = remember(extraSavedContacts, searchQuery, isEmailSearchQuery) {
        when {
            searchQuery.isBlank() -> extraSavedContacts
            isEmailSearchQuery -> emptyList()
            else -> extraSavedContacts.filter { sc ->
                sc.displayName.contains(searchQuery, ignoreCase = true) ||
                    sc.username.contains(searchQuery, ignoreCase = true) ||
                    sc.phone.contains(searchQuery, ignoreCase = true)
            }
        }
    }

    val selfLabel = selfPhone.ifBlank { selfName.ifBlank { "Callify User" } }
    val showSelfRow = searchQuery.isBlank() || (!isEmailSearchQuery && (
        selfLabel.contains(searchQuery, ignoreCase = true) ||
            selfName.contains(searchQuery, ignoreCase = true) ||
            selfUsername.contains(searchQuery, ignoreCase = true) ||
            "you".contains(searchQuery, ignoreCase = true)
        ))

    val showNotOnCallify = searchQuery.isNotBlank() &&
        !isEmailSearchQuery &&
        filteredPeers.isEmpty() &&
        filteredSaved.isEmpty() &&
        looksLikePhoneQuery(searchQuery)

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                    navigationIconContentColor = MaterialTheme.colorScheme.onBackground,
                    actionIconContentColor = MaterialTheme.colorScheme.onBackground
                ),
                navigationIcon = {
                    val backInt = remember { MutableInteractionSource() }
                    IconButton(
                        onClick = onBack,
                        interactionSource = backInt,
                        modifier = Modifier
                            .waterPressScale(backInt, pressedScale = 0.86f)
                            .testTag("select_contact_back")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = if (isBn) "ফিরে যান" else "Back"
                        )
                    }
                },
                title = {
                    Column {
                        Text(
                            text = if (isBn) "কনট্যাক্ট নির্বাচন করুন" else "Select contact",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (isBn) "$totalContactsCount টি কনট্যাক্ট" else "$totalContactsCount contacts",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    val searchInt = remember { MutableInteractionSource() }
                    IconButton(
                        onClick = {
                            if (showSearch && searchQuery.isNotEmpty()) {
                                searchQuery = ""
                            } else {
                                showSearch = !showSearch
                            }
                        },
                        interactionSource = searchInt,
                        modifier = Modifier
                            .waterPressScale(searchInt, pressedScale = 0.86f)
                            .testTag("select_contact_search_toggle")
                    ) {
                        Icon(
                            imageVector = if (showSearch) Icons.Default.Close else Icons.Default.Search,
                            contentDescription = if (isBn) "খুঁজুন" else "Search contacts"
                        )
                    }
                    Box {
                        val moreInt = remember { MutableInteractionSource() }
                        IconButton(
                            onClick = { showMenu = true },
                            interactionSource = moreInt,
                            modifier = Modifier
                                .waterPressScale(moreInt, pressedScale = 0.86f)
                                .testTag("select_contact_more")
                        ) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = if (isBn) "আরও অপশন" else "More options"
                            )
                        }
                        DropdownMenu(
                            expanded = showMenu,
                            onDismissRequest = { showMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(if (isBn) "আমার QR কোড" else "My QR code") },
                                leadingIcon = { Icon(Icons.Default.QrCode2, contentDescription = null) },
                                onClick = { showMenu = false; onOpenQr() }
                            )
                            DropdownMenuItem(
                                text = { Text(if (isBn) "নতুন কনট্যাক্ট" else "New contact") },
                                leadingIcon = { Icon(Icons.Default.PersonAdd, contentDescription = null) },
                                onClick = { showMenu = false; onNewContact() }
                            )
                            if (allowNewGroups) {
                                DropdownMenuItem(
                                    text = { Text(if (isBn) "নতুন গ্রুপ" else "New group") },
                                    leadingIcon = { Icon(Icons.Default.GroupAdd, contentDescription = null) },
                                    onClick = { showMenu = false; onNewGroup() }
                                )
                            }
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
        ) {
            AnimatedVisibility(
                visible = showSearch,
                enter = expandVertically(CallifySprings.waterSize) + fadeIn(tween(180)),
                exit = shrinkVertically(CallifySprings.waterSize) + fadeOut(tween(140))
            ) {
                CallifyPillSearchBar(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = if (isBn) "নাম, @username বা ফোন নাম্বার..." else "Search name, @username or phone...",
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    testTag = "select_contact_search_input"
                )
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 28.dp)
            ) {
                // Quick action rows matching screenshot
                if (searchQuery.isBlank()) {
                    item(key = "quick_actions") {
                        Column(modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                            if (allowNewGroups) {
                                SelectContactActionRow(
                                    icon = Icons.Default.GroupAdd,
                                    label = if (isBn) "নতুন গ্রুপ" else "New group",
                                    onClick = onNewGroup,
                                    testTag = "select_contact_new_group"
                                )
                            }
                            SelectContactActionRow(
                                icon = Icons.Default.PersonAdd,
                                label = if (isBn) "নতুন কনট্যাক্ট" else "New contact",
                                onClick = onNewContact,
                                trailingContent = {
                                    val qrInt = remember { MutableInteractionSource() }
                                    IconButton(
                                        onClick = onOpenQr,
                                        interactionSource = qrInt,
                                        modifier = Modifier
                                            .waterPressScale(qrInt, pressedScale = 0.85f)
                                            .testTag("select_contact_qr_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.QrCode2,
                                            contentDescription = if (isBn) "QR কোড" else "QR code",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                },
                                testTag = "select_contact_new_contact"
                            )
                            SelectContactActionRow(
                                icon = Icons.Default.Groups,
                                label = if (isBn) "নতুন কমিউনিটি" else "New community",
                                onClick = onNewCommunity,
                                testTag = "select_contact_new_community"
                            )
                            SelectContactActionRow(
                                icon = Icons.Default.Event,
                                label = if (isBn) "নতুন ইভেন্ট" else "New event",
                                showNewBadge = true,
                                onClick = onNewEvent,
                                testTag = "select_contact_new_event"
                            )
                        }
                    }
                }

                // Section header: Contacts on Callify
                item(key = "header_on_callify") {
                    Text(
                        text = if (isBn) "Callify-তে থাকা কনট্যাক্ট" else "Contacts on Callify",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
                    )
                }

                // Message yourself (You) row
                if (showSelfRow) {
                    item(key = "self_contact_row") {
                        val selfInt = remember { MutableInteractionSource() }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateItem(
                                    fadeInSpec = CallifySprings.waterFloat,
                                    placementSpec = CallifySprings.waterSlide,
                                    fadeOutSpec = CallifySprings.waterFloat
                                )
                                .waterPressScale(selfInt, pressedScale = 0.97f)
                                .clickable(
                                    interactionSource = selfInt,
                                    indication = ripple(),
                                    onClick = onMessageYourself
                                )
                                .padding(horizontal = 16.dp, vertical = 11.dp)
                                .testTag("select_contact_self_row"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            UserAvatar(
                                name = selfName.ifBlank { "You" },
                                photoUrl = selfPhotoUrl,
                                size = 48.dp
                            )
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "$selfLabel (${if (isBn) "আপনি" else "You"})",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (isBn) "নিজেকে মেসেজ পাঠান" else "Message yourself",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // Directory users on Callify
                items(filteredPeers, key = { "peer_${it.userId}" }) { peer ->
                    val peerInt = remember { MutableInteractionSource() }
                    val subtitle = when {
                        peer.bio.isNotBlank() -> peer.bio
                        peer.phone.isNotBlank() -> peer.phone
                        peer.username.isNotBlank() -> "@${peer.username}"
                        else -> if (isBn) "Callify-তে আছেন" else "Hey there! I am using Callify."
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateItem(
                                fadeInSpec = CallifySprings.waterFloat,
                                placementSpec = CallifySprings.waterSlide,
                                fadeOutSpec = CallifySprings.waterFloat
                            )
                            .waterPressScale(peerInt, pressedScale = 0.97f)
                            .clickable(
                                interactionSource = peerInt,
                                indication = ripple(),
                                onClick = { onSelectPeer(peer) }
                            )
                            .padding(horizontal = 16.dp, vertical = 11.dp)
                            .testTag("select_contact_peer_${peer.userId}"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        UserAvatar(
                            name = peer.displayName.ifBlank { peer.username },
                            photoUrl = peer.photoUrl,
                            size = 48.dp,
                            online = peer.presence == "online"
                        )
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = peer.displayName.ifBlank { "@${peer.username}" },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Saved contacts not yet linked to directory
                if (filteredSaved.isNotEmpty()) {
                    item(key = "header_saved_contacts") {
                        Text(
                            text = if (isBn) "সেভ করা কনট্যাক্ট" else "Saved contacts",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
                        )
                    }
                    items(filteredSaved, key = { "saved_${it.id}" }) { sc ->
                        val savedInt = remember { MutableInteractionSource() }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateItem(
                                    fadeInSpec = CallifySprings.waterFloat,
                                    placementSpec = CallifySprings.waterSlide,
                                    fadeOutSpec = CallifySprings.waterFloat
                                )
                                .waterPressScale(savedInt, pressedScale = 0.97f)
                                .clickable(
                                    interactionSource = savedInt,
                                    indication = ripple()
                                ) {
                                    val cleaned = sc.phone.filter { it.isDigit() || it == '+' }
                                    if (cleaned.isNotBlank()) {
                                        try {
                                            context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$cleaned")))
                                        } catch (_: Exception) {
                                            Toast.makeText(context, "No dialer app available", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                                .padding(horizontal = 16.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            UserAvatar(name = sc.displayName, size = 48.dp)
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = sc.displayName,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = sc.phone.ifBlank { if (sc.username.isNotBlank()) "@${sc.username}" else "" },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (sc.phone.isNotBlank()) {
                                IconButton(
                                    onClick = {
                                        val cleaned = sc.phone.filter { it.isDigit() || it == '+' }
                                        try {
                                            context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$cleaned")))
                                        } catch (_: Exception) {
                                            Toast.makeText(context, "No dialer app available", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Call,
                                        contentDescription = "Dial ${sc.displayName}",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }

                // Phone number not found on Callify fallback card
                if (showNotOnCallify) {
                    item(key = "not_on_callify") {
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
                            onSave = { onSaveNumber(searchQuery.trim()) },
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                        )
                    }
                }

                if (isEmailSearchQuery) {
                    item(key = "email_privacy_blocked") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 36.dp, horizontal = 24.dp)
                                .testTag("select_contact_email_blocked_notice"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (isBn) {
                                    "গোপনীয়তার জন্য ইমেইল বা Gmail দিয়ে ইউজার খোঁজা যায় না। @username, নাম বা User ID দিয়ে খুঁজুন।"
                                } else {
                                    "For privacy, searching by email or Gmail is disabled. Search by @username, name, or User ID."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else if (filteredPeers.isEmpty() && filteredSaved.isEmpty() && !showSelfRow && !showNotOnCallify) {
                    item(key = "empty_search") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 42.dp, horizontal = 24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (isBn) "কোনো কনট্যাক্ট পাওয়া যায়নি" else "No matching contacts found",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectContactActionRow(
    icon: ImageVector,
    label: String,
    showNewBadge: Boolean = false,
    trailingContent: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
    testTag: String
) {
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .waterPressScale(interactionSource, pressedScale = 0.96f)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                onClick = onClick
            )
            .padding(horizontal = 16.dp, vertical = 11.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(24.dp)
            )
        }
        Spacer(Modifier.width(16.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
        if (showNewBadge) {
            Spacer(Modifier.width(10.dp))
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
            ) {
                Text(
                    text = "New",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                )
            }
        }
        Spacer(Modifier.weight(1f))
        if (trailingContent != null) {
            trailingContent()
        }
    }
}
