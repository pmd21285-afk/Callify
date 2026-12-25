package com.example

import com.example.data.Message
import com.example.data.WebRtcCallController
import com.example.ui.screens.MessageStatusTickState
import com.example.ui.screens.resolveMessageTickState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MessageStatusAndCallTest {

    private val me = "user_alice"
    private val peer = "user_bob"

    @Test
    fun pendingWriteShowsSendingClock() {
        val msg = Message(
            id = "m1",
            senderId = me,
            deliveredBy = listOf(peer),
            readBy = listOf(me, peer),
            isPendingWrite = true
        )
        assertEquals(
            MessageStatusTickState.SENDING,
            resolveMessageTickState(msg, me, readReceiptsEnabled = true)
        )
    }

    @Test
    fun serverCommittedWithoutDeliveryShowsSingleSentTick() {
        val msg = Message(
            id = "m2",
            senderId = me,
            deliveredBy = emptyList(),
            readBy = listOf(me),
            isPendingWrite = false
        )
        assertEquals(
            MessageStatusTickState.SENT,
            resolveMessageTickState(msg, me, readReceiptsEnabled = true)
        )
    }

    @Test
    fun deliveredByPeerShowsDoubleGreyTick() {
        val msg = Message(
            id = "m3",
            senderId = me,
            deliveredBy = listOf(peer),
            readBy = listOf(me),
            isPendingWrite = false
        )
        assertEquals(
            MessageStatusTickState.DELIVERED,
            resolveMessageTickState(msg, me, readReceiptsEnabled = true)
        )
    }

    @Test
    fun readByPeerShowsBlueTickOnlyWhenReadReceiptsEnabled() {
        val msg = Message(
            id = "m4",
            senderId = me,
            deliveredBy = listOf(peer),
            readBy = listOf(me, peer),
            isPendingWrite = false
        )
        assertEquals(
            MessageStatusTickState.READ,
            resolveMessageTickState(msg, me, readReceiptsEnabled = true)
        )
        assertEquals(
            MessageStatusTickState.DELIVERED,
            resolveMessageTickState(msg, me, readReceiptsEnabled = false)
        )
    }

    @Test
    fun freeStunServersListIncludesMultipleRedundantPublicEndpoints() {
        assertTrue(WebRtcCallController.FREE_STUN_SERVERS.size >= 5)
    }

    @Test
    fun unreadTrackerCountsOnlyNonArchivedNewerIncomingChats() {
        val older = com.google.firebase.Timestamp(1000L, 0)
        val newer = com.google.firebase.Timestamp(2000L, 0)
        val chats = listOf(
            com.example.data.Chat(
                id = "c_unread",
                lastMessageSenderId = peer,
                lastMessageAt = newer
            ),
            com.example.data.Chat(
                id = "c_read",
                lastMessageSenderId = peer,
                lastMessageAt = older
            ),
            com.example.data.Chat(
                id = "c_mine",
                lastMessageSenderId = me,
                lastMessageAt = newer
            ),
            com.example.data.Chat(
                id = "c_archived",
                lastMessageSenderId = peer,
                lastMessageAt = newer,
                archivedBy = listOf(me)
            )
        )
        val lastRead = mapOf("c_read" to 1_500_000L)
        assertTrue(com.example.util.UnreadTracker.isChatUnread(chats[0], me, 0L))
        org.junit.Assert.assertFalse(com.example.util.UnreadTracker.isChatUnread(chats[1], me, 1_500_000L))
        org.junit.Assert.assertFalse(com.example.util.UnreadTracker.isChatUnread(chats[2], me, 0L))
        org.junit.Assert.assertFalse(com.example.util.UnreadTracker.isChatUnread(chats[3], me, 0L))
        assertEquals(1, com.example.util.UnreadTracker.countUnreadChats(chats, me, lastRead))
    }
}
