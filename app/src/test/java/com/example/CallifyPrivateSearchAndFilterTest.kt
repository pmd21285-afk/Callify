package com.example

import com.example.data.CallRecord
import com.example.data.CallifyIdentityResolver
import com.example.data.Chat
import com.example.data.ChatSearchFilter
import com.example.data.DirectoryEntry
import com.example.data.StatusUpdate
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CallifyPrivateSearchAndFilterTest {

    private val me = "uid_me_001"
    private val piyasUid = "uid_piyas_002"
    private val rahimUid = "uid_rahim_003"
    private val leakyUid = "uid_leaky_004"
    private val nowTs = Timestamp(1_735_100_000L, 0)
    private val earlierTs = Timestamp(1_735_000_000L, 0)

    private val piyasEntry = DirectoryEntry(
        userId = piyasUid,
        displayName = "Piyas Ahmed",
        username = "piyas_official",
        bio = "Callify builder",
        phonePublicConsent = true,
        phone = "+8801711223344",
        phoneDigits = "8801711223344"
    )

    private val rahimEntry = DirectoryEntry(
        userId = rahimUid,
        displayName = "Rahim Khan",
        username = "rahim_k",
        bio = "Dhaka",
        phonePublicConsent = true,
        phone = "01811998877",
        phoneDigits = "01811998877"
    )

    private val leakyEntry = DirectoryEntry(
        userId = leakyUid,
        displayName = "Secret User secret@gmail.com",
        username = "secretuser@gmail.com",
        bio = "Contact me at secret@gmail.com anytime",
        phone = "secret@gmail.com",
        phoneDigits = "12345"
    )

    private val directory = listOf(
        DirectoryEntry(userId = me, displayName = "Me", username = "me_user"),
        piyasEntry,
        rahimEntry,
        leakyEntry
    )

    private val directoryByUid = directory.associateBy { it.userId }

    private val dmUnread = Chat(
        id = "chat_dm_unread",
        chatType = "direct",
        title = "Piyas Ahmed",
        memberUids = listOf(me, piyasUid),
        lastMessageText = "Assalamu alaikum",
        lastMessageSenderId = piyasUid,
        lastMessageAt = nowTs,
        updatedAt = nowTs
    )

    private val dmRead = Chat(
        id = "chat_dm_read",
        chatType = "direct",
        title = "Rahim Khan",
        memberUids = listOf(me, rahimUid),
        lastMessageText = "See you tomorrow",
        lastMessageSenderId = rahimUid,
        lastMessageAt = earlierTs,
        updatedAt = earlierTs
    )

    private val groupChat = Chat(
        id = "chat_group_1",
        chatType = "group",
        title = "Callify Team",
        memberUids = listOf(me, piyasUid, rahimUid),
        lastMessageText = "Build ready",
        lastMessageSenderId = piyasUid,
        lastMessageAt = nowTs,
        updatedAt = nowTs
    )

    private val archivedChat = Chat(
        id = "chat_archived_1",
        chatType = "direct",
        title = "Old Thread",
        memberUids = listOf(me, rahimUid),
        lastMessageText = "Hidden note",
        lastMessageSenderId = rahimUid,
        lastMessageAt = nowTs,
        updatedAt = nowTs,
        archivedBy = listOf(me)
    )

    private val leakyChat = Chat(
        id = "chat_leaky_1",
        chatType = "direct",
        title = "Legacy legacy@gmail.com",
        memberUids = listOf(me, leakyUid),
        lastMessageText = "Mail me at friend@gmail.com",
        lastMessageSenderId = me,
        lastMessageAt = earlierTs,
        updatedAt = earlierTs
    )

    private val allChats = listOf(dmUnread, dmRead, groupChat, archivedChat, leakyChat)

    private val callOutgoing = CallRecord(
        id = "call_1",
        callerId = me,
        callerName = "Me",
        calleeIds = listOf(piyasUid),
        participantUids = listOf(me, piyasUid),
        callType = "video",
        status = "ended",
        durationSeconds = 42,
        createdAt = nowTs,
        updatedAt = nowTs
    )

    private val callDeleted = CallRecord(
        id = "call_deleted",
        callerId = rahimUid,
        callerName = "Rahim Khan",
        calleeIds = listOf(me),
        participantUids = listOf(rahimUid, me),
        callType = "voice",
        status = "missed",
        deletedBy = listOf(me),
        createdAt = earlierTs,
        updatedAt = earlierTs
    )

    private val callLeaky = CallRecord(
        id = "call_leaky",
        callerId = leakyUid,
        callerName = "unknown.person@gmail.com",
        calleeIds = listOf(me),
        participantUids = listOf(leakyUid, me),
        callType = "voice",
        status = "missed",
        createdAt = earlierTs,
        updatedAt = earlierTs
    )

    @Test
    fun emailDetectionAndStripping_blocksGmailExposure() {
        assertTrue(CallifyIdentityResolver.containsEmail("piyas@gmail.com"))
        assertTrue(CallifyIdentityResolver.containsEmail("reach me at test.user+1@yahoo.com."))
        assertFalse(CallifyIdentityResolver.containsEmail("@piyas_official"))
        assertFalse(CallifyIdentityResolver.containsEmail("Piyas Ahmed"))

        assertTrue(CallifyIdentityResolver.looksLikeEmailQuery("piyas@gmail.com"))
        assertTrue(CallifyIdentityResolver.looksLikeEmailQuery("@gmail.com"))
        assertTrue(CallifyIdentityResolver.looksLikeEmailQuery("@yahoo"))
        assertTrue(CallifyIdentityResolver.looksLikeEmailQuery("alice@example.org"))
        assertFalse(CallifyIdentityResolver.looksLikeEmailQuery("@piyas_official"))
        assertFalse(CallifyIdentityResolver.looksLikeEmailQuery("piyas123"))

        assertEquals(
            "Secret User",
            CallifyIdentityResolver.stripEmailAddresses("Secret User secret@gmail.com")
        )
        assertEquals(
            "Callify User",
            CallifyIdentityResolver.sanitizePublicText("onlymail@gmail.com", "Callify User")
        )
    }

    @Test
    fun generatePrivacySafeUsername_neverUsesGmailPrefix() {
        val fromGmailDisplay = CallifyIdentityResolver.generatePrivacySafeUsername(
            displayName = "my.private.gmail@gmail.com",
            uid = "AbCdEf123456"
        )
        assertFalse(fromGmailDisplay.contains("gmail"))
        assertFalse(fromGmailDisplay.contains("private"))
        assertFalse(fromGmailDisplay.contains("@"))
        assertEquals("user_abcdef", fromGmailDisplay)

        val fromRealName = CallifyIdentityResolver.generatePrivacySafeUsername(
            displayName = "Md Piyas Ahmed",
            uid = "AbCdEf123456"
        )
        assertEquals("md_piyas_ahmed", fromRealName)
        assertTrue(CallifyIdentityResolver.isValidUsername(fromRealName))
    }

    @Test
    fun sanitizePublicDirectoryEntry_removesEmailFromAllPublicFields() {
        val sanitized = CallifyIdentityResolver.sanitizePublicDirectoryEntry(leakyEntry)
        assertEquals("Secret User", sanitized.displayName)
        assertEquals("user_uid_leak", sanitized.username)
        assertFalse(sanitized.username.contains("@"))
        assertFalse(sanitized.username.contains("gmail"))
        assertFalse(sanitized.bio.contains("@"))
        assertFalse(sanitized.bio.contains("gmail"))
        assertEquals("", sanitized.phone)
        assertEquals("", sanitized.phoneDigits)
    }

    @Test
    fun matchesDirectoryEntryPrivate_matchesIdUsernamePhoneAndBlocksEmail() {
        assertTrue(ChatSearchFilter.matchesDirectoryEntryPrivate(piyasEntry, "@piyas_official"))
        assertTrue(ChatSearchFilter.matchesDirectoryEntryPrivate(piyasEntry, "piyas_official"))
        assertTrue(ChatSearchFilter.matchesDirectoryEntryPrivate(piyasEntry, "Piyas"))
        assertTrue(ChatSearchFilter.matchesDirectoryEntryPrivate(piyasEntry, piyasUid))
        assertTrue(ChatSearchFilter.matchesDirectoryEntryPrivate(piyasEntry, "01711223344"))
        assertTrue(ChatSearchFilter.matchesDirectoryEntryPrivate(rahimEntry, "+8801811998877"))

        assertFalse(ChatSearchFilter.matchesDirectoryEntryPrivate(leakyEntry, "secret@gmail.com"))
        assertFalse(ChatSearchFilter.matchesDirectoryEntryPrivate(leakyEntry, "@gmail.com"))
        assertFalse(ChatSearchFilter.matchesDirectoryEntryPrivate(piyasEntry, "piyas@gmail.com"))
    }

    @Test
    fun filterChats_enforcesAllFiltersAndPinOrderAndBlocksEmail() {
        val lastRead = mapOf(dmRead.id to nowTs.toDate().time)
        val pinned = setOf(dmRead.id)

        // All excludes archived and keeps pinned chat first
        val all = ChatSearchFilter.filterChats(
            chats = allChats,
            filterKey = ChatSearchFilter.FILTER_ALL,
            searchQuery = "",
            currentUserId = me,
            directoryByUid = directoryByUid,
            lastReadByChat = lastRead,
            pinnedChatIds = pinned
        )
        assertEquals(listOf(dmRead.id, dmUnread.id, groupChat.id, leakyChat.id), all.map { it.id })

        // Unread returns non-archived unread chats only
        val unread = ChatSearchFilter.filterChats(
            chats = allChats,
            filterKey = ChatSearchFilter.FILTER_UNREAD,
            searchQuery = "",
            currentUserId = me,
            directoryByUid = directoryByUid,
            lastReadByChat = lastRead,
            pinnedChatIds = emptySet()
        )
        assertEquals(setOf(dmUnread.id, groupChat.id), unread.map { it.id }.toSet())

        // Chats returns direct non-archived chats only
        val personal = ChatSearchFilter.filterChats(
            chats = allChats,
            filterKey = ChatSearchFilter.FILTER_CHATS,
            searchQuery = "",
            currentUserId = me,
            directoryByUid = directoryByUid,
            lastReadByChat = lastRead,
            pinnedChatIds = emptySet()
        )
        assertEquals(setOf(dmUnread.id, dmRead.id, leakyChat.id), personal.map { it.id }.toSet())

        // Groups returns group chats only
        val groups = ChatSearchFilter.filterChats(
            chats = allChats,
            filterKey = ChatSearchFilter.FILTER_GROUPS,
            searchQuery = "",
            currentUserId = me,
            directoryByUid = directoryByUid,
            lastReadByChat = lastRead,
            pinnedChatIds = emptySet()
        )
        assertEquals(listOf(groupChat.id), groups.map { it.id })

        // Archived returns archived chats only
        val archived = ChatSearchFilter.filterChats(
            chats = allChats,
            filterKey = ChatSearchFilter.FILTER_ARCHIVED,
            searchQuery = "",
            currentUserId = me,
            directoryByUid = directoryByUid,
            lastReadByChat = lastRead,
            pinnedChatIds = emptySet()
        )
        assertEquals(listOf(archivedChat.id), archived.map { it.id })

        // Calls filter returns empty chat list (UI displays inline Calls list)
        val callsTab = ChatSearchFilter.filterChats(
            chats = allChats,
            filterKey = ChatSearchFilter.FILTER_CALLS,
            searchQuery = "",
            currentUserId = me,
            directoryByUid = directoryByUid,
            lastReadByChat = lastRead,
            pinnedChatIds = emptySet()
        )
        assertTrue(callsTab.isEmpty())

        // Searching by @username finds peer direct chat
        val byUsername = ChatSearchFilter.filterChats(
            chats = allChats,
            filterKey = ChatSearchFilter.FILTER_CHATS,
            searchQuery = "@piyas_official",
            currentUserId = me,
            directoryByUid = directoryByUid,
            lastReadByChat = lastRead,
            pinnedChatIds = emptySet()
        )
        assertEquals(listOf(dmUnread.id), byUsername.map { it.id })

        // Email queries return no chats and never match legacy email text
        val byEmail = ChatSearchFilter.filterChats(
            chats = allChats,
            filterKey = ChatSearchFilter.FILTER_ALL,
            searchQuery = "friend@gmail.com",
            currentUserId = me,
            directoryByUid = directoryByUid,
            lastReadByChat = lastRead,
            pinnedChatIds = emptySet()
        )
        assertTrue(byEmail.isEmpty())
    }

    @Test
    fun filterDirectoryUsers_excludesSelfAndEmailQueriesAndRespectsFilterScope() {
        val found = ChatSearchFilter.filterDirectoryUsers(
            directory = directory,
            currentUserId = me,
            searchQuery = "@piyas",
            filterKey = ChatSearchFilter.FILTER_ALL
        )
        assertEquals(listOf(piyasUid), found.map { it.userId })

        val foundInChats = ChatSearchFilter.filterDirectoryUsers(
            directory = directory,
            currentUserId = me,
            searchQuery = "rahim_k",
            filterKey = ChatSearchFilter.FILTER_CHATS
        )
        assertEquals(listOf(rahimUid), foundInChats.map { it.userId })

        val selfExcluded = ChatSearchFilter.filterDirectoryUsers(
            directory = directory,
            currentUserId = me,
            searchQuery = "@me_user",
            filterKey = ChatSearchFilter.FILTER_ALL
        )
        assertTrue(selfExcluded.isEmpty())

        val emailBlocked = ChatSearchFilter.filterDirectoryUsers(
            directory = directory,
            currentUserId = me,
            searchQuery = "secret@gmail.com",
            filterKey = ChatSearchFilter.FILTER_ALL
        )
        assertTrue(emailBlocked.isEmpty())

        val hiddenInGroups = ChatSearchFilter.filterDirectoryUsers(
            directory = directory,
            currentUserId = me,
            searchQuery = "@piyas",
            filterKey = ChatSearchFilter.FILTER_GROUPS
        )
        assertTrue(hiddenInGroups.isEmpty())
    }

    @Test
    fun filterCallRecords_supportsUsernameSearchExcludesDeletedAndBlocksEmail() {
        val calls = listOf(callOutgoing, callDeleted, callLeaky)

        val allVisible = ChatSearchFilter.filterCallRecords(
            calls = calls,
            currentUserId = me,
            directoryByUid = directoryByUid,
            searchQuery = ""
        )
        assertEquals(setOf(callOutgoing.id, callLeaky.id), allVisible.map { it.id }.toSet())

        val byUsername = ChatSearchFilter.filterCallRecords(
            calls = calls,
            currentUserId = me,
            directoryByUid = directoryByUid,
            searchQuery = "@piyas_official"
        )
        assertEquals(listOf(callOutgoing.id), byUsername.map { it.id })

        val byType = ChatSearchFilter.filterCallRecords(
            calls = calls,
            currentUserId = me,
            directoryByUid = directoryByUid,
            searchQuery = "video"
        )
        assertEquals(listOf(callOutgoing.id), byType.map { it.id })

        val byEmail = ChatSearchFilter.filterCallRecords(
            calls = calls,
            currentUserId = me,
            directoryByUid = directoryByUid,
            searchQuery = "unknown.person@gmail.com"
        )
        assertTrue(byEmail.isEmpty())
    }

    @Test
    fun identityResolvers_stripLegacyEmailsFromChatsCallsAndStories() {
        val resolvedChatName = CallifyIdentityResolver.resolveChatDisplayName(
            chat = leakyChat,
            currentUserId = me,
            directoryByUid = emptyMap()
        )
        assertFalse(resolvedChatName.contains("gmail"))
        assertEquals("Legacy", resolvedChatName)

        val resolvedCallName = CallifyIdentityResolver.resolveCallDisplayName(
            call = callLeaky,
            currentUserId = me,
            directoryByUid = emptyMap()
        )
        assertFalse(resolvedCallName.contains("gmail"))
        assertEquals("Incoming Call", resolvedCallName)

        val story = StatusUpdate(
            id = "story_1",
            ownerId = leakyUid,
            ownerName = "story.owner@gmail.com"
        )
        val resolvedStoryOwner = CallifyIdentityResolver.resolveStoryOwnerName(story, emptyMap())
        assertFalse(resolvedStoryOwner.contains("gmail"))
        assertEquals("Callify User", resolvedStoryOwner)
    }
}
