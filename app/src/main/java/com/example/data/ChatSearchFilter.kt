package com.example.data

import com.example.util.UnreadTracker

/**
 * Pure, zero-latency local filtering helpers for the Home / Chats Search Bar
 * and Filter Chips (All, Unread, Chats, Groups, Calls, Archived).
 * Enforces Gmail/email privacy protection across all search paths.
 */
object ChatSearchFilter {

    const val FILTER_ALL = "all"
    const val FILTER_UNREAD = "unread"
    const val FILTER_CHATS = "chats"
    const val FILTER_GROUPS = "groups"
    const val FILTER_CALLS = "calls"
    const val FILTER_ARCHIVED = "archived"

    fun isGroupChat(chat: Chat): Boolean = chat.chatType.equals("group", ignoreCase = true)

    fun isPersonalChat(chat: Chat): Boolean = !isGroupChat(chat)

    fun matchesDirectoryEntryPrivate(entry: DirectoryEntry, rawQuery: String): Boolean {
        val query = rawQuery.trim()
        if (query.isEmpty()) return false
        // Strictly block Gmail/email enumeration queries
        if (CallifyIdentityResolver.looksLikeEmailQuery(query)) return false

        val safeEntry = CallifyIdentityResolver.sanitizePublicDirectoryEntry(entry)
        val cleanHandle = query.removePrefix("@").trim()
        if (cleanHandle.isEmpty()) return false

        if (safeEntry.displayName.contains(query, ignoreCase = true)) return true
        if (safeEntry.username.isNotBlank() && safeEntry.username.contains(cleanHandle, ignoreCase = true)) return true
        if (safeEntry.userId.equals(cleanHandle, ignoreCase = true)) return true

        val qDigits = query.filter { it.isDigit() }.take(24)
        if (qDigits.length >= 4) {
            val eDigits = safeEntry.phoneDigits.ifBlank { safeEntry.phone.filter { it.isDigit() }.take(24) }
            if (eDigits.isNotEmpty()) {
                if (eDigits.contains(qDigits) || qDigits.contains(eDigits)) return true
                val qCore = qDigits.trimStart('0')
                val eCore = eDigits.trimStart('0')
                if (qCore.length >= 6 && (eCore.endsWith(qCore) || qCore.endsWith(eCore))) return true
            }
        }
        return false
    }

    fun filterChats(
        chats: List<Chat>,
        filterKey: String,
        searchQuery: String,
        currentUserId: String,
        directoryByUid: Map<String, DirectoryEntry>,
        lastReadByChat: Map<String, Long>,
        pinnedChatIds: Set<String>
    ): List<Chat> {
        if (filterKey == FILTER_CALLS) return emptyList()
        val query = searchQuery.trim()
        if (query.isNotEmpty() && CallifyIdentityResolver.looksLikeEmailQuery(query)) {
            return emptyList()
        }
        val cleanHandle = query.removePrefix("@").trim()

        return chats
            .filter { chat ->
                val isArchived = currentUserId in chat.archivedBy
                val isUnread = UnreadTracker.isChatUnread(
                    chat = chat,
                    currentUserId = currentUserId,
                    lastReadMs = lastReadByChat[chat.id] ?: 0L
                )
                val matchesTab = when (filterKey) {
                    FILTER_UNREAD -> isUnread && !isArchived
                    FILTER_CHATS -> isPersonalChat(chat) && !isArchived
                    FILTER_GROUPS -> isGroupChat(chat) && !isArchived
                    FILTER_ARCHIVED -> isArchived
                    else -> !isArchived
                }
                if (!matchesTab) return@filter false
                if (query.isEmpty()) return@filter true

                val resolvedName = CallifyIdentityResolver.resolveChatDisplayName(chat, currentUserId, directoryByUid)
                val peerUid = CallifyIdentityResolver.peerUidForDirectChat(chat, currentUserId)
                val peerEntry = peerUid?.let { directoryByUid[it] }?.let {
                    CallifyIdentityResolver.sanitizePublicDirectoryEntry(it)
                }
                val safeTitle = CallifyIdentityResolver.sanitizePublicText(chat.title)
                val safePreview = CallifyIdentityResolver.stripEmailAddresses(chat.lastMessageText)

                resolvedName.contains(query, ignoreCase = true) ||
                    safeTitle.contains(query, ignoreCase = true) ||
                    safePreview.contains(query, ignoreCase = true) ||
                    (peerEntry != null && peerEntry.username.isNotBlank() && peerEntry.username.contains(cleanHandle, ignoreCase = true)) ||
                    (peerEntry != null && peerEntry.userId.equals(cleanHandle, ignoreCase = true))
            }
            .sortedByDescending { it.id in pinnedChatIds }
    }

    fun filterDirectoryUsers(
        directory: List<DirectoryEntry>,
        currentUserId: String,
        searchQuery: String,
        filterKey: String
    ): List<DirectoryEntry> {
        val query = searchQuery.trim()
        if (query.isEmpty() || CallifyIdentityResolver.looksLikeEmailQuery(query)) return emptyList()
        if (filterKey != FILTER_ALL && filterKey != FILTER_CHATS) return emptyList()

        return directory
            .asSequence()
            .filter { it.userId.isNotBlank() && it.userId != currentUserId }
            .map { CallifyIdentityResolver.sanitizePublicDirectoryEntry(it) }
            .filter { matchesDirectoryEntryPrivate(it, query) }
            .distinctBy { it.userId }
            .toList()
    }

    fun filterCallRecords(
        calls: List<CallRecord>,
        currentUserId: String,
        directoryByUid: Map<String, DirectoryEntry>,
        searchQuery: String
    ): List<CallRecord> {
        val query = searchQuery.trim()
        if (query.isNotEmpty() && CallifyIdentityResolver.looksLikeEmailQuery(query)) return emptyList()
        val cleanHandle = query.removePrefix("@").trim()

        return calls.filter { call ->
            if (currentUserId in call.deletedBy) return@filter false
            if (query.isEmpty()) return@filter true

            val peerUid = CallifyIdentityResolver.resolveCallPeerUid(call, currentUserId)
            val peerEntry = peerUid?.let { directoryByUid[it] }?.let {
                CallifyIdentityResolver.sanitizePublicDirectoryEntry(it)
            }
            val displayName = CallifyIdentityResolver.resolveCallDisplayName(call, currentUserId, directoryByUid)
            displayName.contains(query, ignoreCase = true) ||
                call.callType.contains(query, ignoreCase = true) ||
                call.status.contains(query, ignoreCase = true) ||
                (peerEntry != null && peerEntry.username.isNotBlank() && peerEntry.username.contains(cleanHandle, ignoreCase = true))
        }
    }
}
