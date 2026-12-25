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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.CallifyViewModel
import com.example.data.Community
import com.example.data.UiState
import com.example.i18n.LocalCallifyStrings
import com.example.ui.components.CallifyFilterChipPill
import com.example.ui.components.CallifyNativeAdCard
import com.example.ui.components.CallifyPillSearchBar
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.UserAvatar
import com.example.ui.components.formatShortTime

@Composable
fun CommunitiesScreen(
    currentUserId: String,
    communitiesState: UiState<List<Community>>,
    allowPublicChannels: Boolean,
    onOpenCommunity: (String) -> Unit,
    onToggleFollow: (Community) -> Unit,
    onCreateCommunity: (kind: String, name: String, desc: String, visibility: String) -> Unit,
    showNativeAds: Boolean = true,
    modifier: Modifier = Modifier
) {
    val strings = LocalCallifyStrings.current
    var kindFilter by remember { mutableStateOf("all") }
    var searchQuery by remember { mutableStateOf("") }
    var showCreate by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(modifier = Modifier.fillMaxSize()) {
            CallifyPillSearchBar(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = "Search communities...",
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                testTag = "communities_search_input"
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CallifyFilterChipPill(label = "All", selected = kindFilter == "all", onClick = { kindFilter = "all" })
                CallifyFilterChipPill(label = strings.communitiesTitle, selected = kindFilter == "community", onClick = { kindFilter = "community" })
                CallifyFilterChipPill(label = strings.channelsTitle, selected = kindFilter == "channel", onClick = { kindFilter = "channel" })
            }

            when (communitiesState) {
                UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                is UiState.Error -> EmptyStatePanel(Icons.Default.Groups, "Unable to load", communitiesState.message)
                is UiState.Success -> {
                    val items = communitiesState.data.filter { comm ->
                        val matchesKind = kindFilter == "all" || comm.kind == kindFilter
                        val matchesSearch = searchQuery.isBlank() ||
                            comm.name.contains(searchQuery, ignoreCase = true) ||
                            comm.description.contains(searchQuery, ignoreCase = true)
                        matchesKind && matchesSearch
                    }
                    if (items.isEmpty()) {
                        EmptyStatePanel(
                            icon = Icons.Default.Campaign,
                            title = "No communities or channels yet",
                            subtitle = "Create a public broadcast channel or private community hub."
                        )
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp, 6.dp, 16.dp, 100.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(items, key = { it.id }) { comm ->
                                val isFollowing = currentUserId in comm.memberUids
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
                                    modifier = Modifier.fillMaxWidth().clickable { onOpenCommunity(comm.id) }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        UserAvatar(name = comm.name, size = 48.dp)
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(comm.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                                Spacer(Modifier.width(6.dp))
                                                Icon(
                                                    if (comm.visibility == "public") Icons.Default.Public else Icons.Default.Lock,
                                                    contentDescription = comm.visibility,
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                            Text(
                                                text = "${comm.followerCount} members",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        if (isFollowing) {
                                            OutlinedButton(
                                                onClick = { onToggleFollow(comm) },
                                                shape = RoundedCornerShape(20.dp),
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                            ) {
                                                Text(if (comm.kind == "channel") strings.following else strings.joined, style = MaterialTheme.typography.labelMedium)
                                            }
                                        } else {
                                            Button(
                                                onClick = { onToggleFollow(comm) },
                                                shape = RoundedCornerShape(20.dp),
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                            ) {
                                                Text(if (comm.kind == "channel") strings.follow else strings.join, style = MaterialTheme.typography.labelMedium)
                                            }
                                        }
                                        Icon(
                                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                            if (com.example.data.CallifyConstants.ADS_ENABLED && showNativeAds) {
                                item(key = "communities_native_ad") {
                                    Spacer(Modifier.height(4.dp))
                                    CallifyNativeAdCard()
                                }
                            }
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = { showCreate = true },
            shape = CircleShape,
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.align(Alignment.BottomEnd).padding(18.dp).size(56.dp).testTag("create_community_fab")
        ) {
            Icon(Icons.Default.Add, contentDescription = strings.createCommunity, modifier = Modifier.size(28.dp))
        }
    }

    if (showCreate) {
        var name by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        var kind by remember { mutableStateOf("channel") }
        var visibility by remember { mutableStateOf(if (allowPublicChannels) "public" else "private") }

        AlertDialog(
            onDismissRequest = { showCreate = false },
            title = { Text("Create Community or Channel") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = kind == "channel", onClick = { kind = "channel" }, label = { Text("Channel") })
                        FilterChip(selected = kind == "community", onClick = { kind = "community" }, label = { Text("Community") })
                    }
                    OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(desc, { desc = it }, label = { Text("Description") }, maxLines = 2, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = visibility == "public",
                            enabled = allowPublicChannels,
                            onClick = { visibility = "public" },
                            label = { Text("Public") }
                        )
                        FilterChip(
                            selected = visibility == "private",
                            onClick = { visibility = "private" },
                            label = { Text("Private") }
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = name.isNotBlank(),
                    onClick = {
                        onCreateCommunity(kind, name, desc, visibility)
                        showCreate = false
                    }
                ) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showCreate = false }) { Text("Cancel") } }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommunityDetailScreen(
    community: Community,
    selfName: String,
    viewModel: CallifyViewModel,
    onOpenProfile: (String) -> Unit = {},
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val postsState by remember(community.id) { viewModel.observeCommunityPosts(community) }
        .collectAsStateWithLifecycle(initialValue = UiState.Loading)
    var postDraft by remember { mutableStateOf("") }
    val uid = viewModel.currentUserId

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    Column {
                        Text(community.name, style = MaterialTheme.typography.titleMedium)
                        Text(
                            "${community.kind.uppercase()} • ${community.followerCount} followers • ${community.visibility}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            // Analytics Banner
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().padding(14.dp)
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceAround
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("${community.followerCount}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text("Followers", style = MaterialTheme.typography.labelSmall)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("${community.adminUids.size}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text("Admins", style = MaterialTheme.typography.labelSmall)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        val totalPosts = (postsState as? UiState.Success)?.data?.size ?: 0
                        Text("$totalPosts", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text("Posts", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            LazyColumn(
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                when (val st = postsState) {
                    UiState.Loading -> item { CircularProgressIndicator() }
                    is UiState.Error -> item { Text(st.message, color = MaterialTheme.colorScheme.error) }
                    is UiState.Success -> {
                        if (st.data.isEmpty()) {
                            item {
                                EmptyStatePanel(Icons.Default.Campaign, "No posts yet", "Publish an update or announcement below.")
                            }
                        } else {
                            items(st.data, key = { it.id }) { post ->
                                val liked = uid in post.reactedBy
                                Card(shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                                    Column(modifier = Modifier.padding(14.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = post.authorName,
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clickable { onOpenProfile(post.authorId) }
                                            )
                                            Text(formatShortTime(post.createdAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Spacer(Modifier.height(6.dp))
                                        Text(post.content, style = MaterialTheme.typography.bodyMedium)
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            IconButton(onClick = {
                                                viewModel.runAction { viewModel.repository.togglePostReaction(post) }
                                            }) {
                                                Icon(
                                                    if (liked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                                    contentDescription = "React",
                                                    tint = if (liked) Color(0xFFE53935) else MaterialTheme.colorScheme.primary
                                                )
                                            }
                                            Text("${post.reactionCount}", style = MaterialTheme.typography.labelMedium)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Post Composer
            Row(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = postDraft,
                    onValueChange = { postDraft = it },
                    placeholder = { Text("Publish a post or announcement…") },
                    modifier = Modifier.weight(1f),
                    maxLines = 3
                )
                Spacer(Modifier.width(8.dp))
                IconButton(
                    onClick = {
                        if (postDraft.isBlank()) return@IconButton
                        val txt = postDraft
                        postDraft = ""
                        viewModel.runAction("Post published") {
                            viewModel.repository.createCommunityPost(community, selfName, txt)
                        }
                    }
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Publish", tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}
