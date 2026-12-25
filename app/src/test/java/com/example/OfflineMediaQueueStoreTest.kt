package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.util.OfflineMediaQueueStore
import com.example.util.PendingOfflineMedia
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OfflineMediaQueueStoreTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        OfflineMediaQueueStore.clear(context)
    }

    @After
    fun tearDown() {
        OfflineMediaQueueStore.clear(context)
    }

    private fun sampleItem(
        messageId: String = "msg_1",
        chatId: String = "chat_1",
        localFilePath: String = "/tmp/nonexistent_media.jpg",
        mediaType: String = "image",
        recipientUids: List<String> = listOf("peer_bob"),
        retryCount: Int = 0,
        lastAttemptAtMs: Long = 0L,
        createdAtMs: Long = 1_000L
    ) = PendingOfflineMedia(
        messageId = messageId,
        chatId = chatId,
        transferId = "tr_$messageId",
        localFilePath = localFilePath,
        relativeStoragePath = "p2p/$chatId/${messageId}_file.jpg",
        mediaType = mediaType,
        fileName = "file.jpg",
        mimeType = "image/jpeg",
        sizeBytes = 2048L,
        sha256Hex = "deadbeef",
        durationSec = 0L,
        recipientUids = recipientUids,
        retryCount = retryCount,
        lastAttemptAtMs = lastAttemptAtMs,
        createdAtMs = createdAtMs
    )

    @Test
    fun `serializeList and parseJsonList round-trip all media fields accurately`() {
        val items = listOf(
            sampleItem(
                messageId = "m_img",
                mediaType = "image",
                recipientUids = listOf("bob", "carol"),
                retryCount = 2,
                lastAttemptAtMs = 50_000L,
                createdAtMs = 10_000L
            ),
            sampleItem(
                messageId = "m_voice",
                mediaType = "voice",
                recipientUids = listOf("bob"),
                retryCount = 0,
                lastAttemptAtMs = 0L,
                createdAtMs = 20_000L
            ).copy(durationSec = 14L, mimeType = "audio/mp4", fileName = "note.m4a")
        )

        val json = OfflineMediaQueueStore.serializeList(items)
        val parsed = OfflineMediaQueueStore.parseJsonList(json)
        assertEquals(items, parsed)
    }

    @Test
    fun `parseJsonList gracefully handles corrupt or incomplete entries`() {
        assertTrue(OfflineMediaQueueStore.parseJsonList("{not json").isEmpty())
        val mixed = """[{"messageId":"","chatId":"c1"},{"messageId":"m2","chatId":""},{"messageId":"m3","chatId":"c3","recipientUids":["u1",""]}]"""
        val parsed = OfflineMediaQueueStore.parseJsonList(mixed)
        assertEquals(1, parsed.size)
        assertEquals("m3", parsed.first().messageId)
        assertEquals(listOf("u1"), parsed.first().recipientUids)
    }

    @Test
    fun `backoffDelayMs follows expected exponential schedule`() {
        assertEquals(0L, OfflineMediaQueueStore.backoffDelayMs(-1))
        assertEquals(0L, OfflineMediaQueueStore.backoffDelayMs(0))
        assertEquals(10_000L, OfflineMediaQueueStore.backoffDelayMs(1))
        assertEquals(25_000L, OfflineMediaQueueStore.backoffDelayMs(2))
        assertEquals(60_000L, OfflineMediaQueueStore.backoffDelayMs(3))
        assertEquals(120_000L, OfflineMediaQueueStore.backoffDelayMs(4))
        assertEquals(300_000L, OfflineMediaQueueStore.backoffDelayMs(5))
        assertEquals(300_000L, OfflineMediaQueueStore.backoffDelayMs(12))
    }

    @Test
    fun `isEligibleForAutoRetry covers offline, online, backoff, max retries, and empty recipients`() {
        val now = 1_000_000L

        // Receiver offline -> false
        assertFalse(
            OfflineMediaQueueStore.isEligibleForAutoRetry(
                item = sampleItem(recipientUids = listOf("peer_bob")),
                onlineUserIds = setOf("peer_other"),
                nowMs = now,
                checkFileExists = false
            )
        )

        // Receiver online & first attempt -> true
        assertTrue(
            OfflineMediaQueueStore.isEligibleForAutoRetry(
                item = sampleItem(recipientUids = listOf("peer_bob"), retryCount = 0, lastAttemptAtMs = 0L),
                onlineUserIds = setOf("peer_bob"),
                nowMs = now,
                checkFileExists = false
            )
        )

        // Backoff not elapsed (retryCount=2 requires 25s, only 10s elapsed) -> false
        assertFalse(
            OfflineMediaQueueStore.isEligibleForAutoRetry(
                item = sampleItem(
                    recipientUids = listOf("peer_bob"),
                    retryCount = 2,
                    lastAttemptAtMs = now - 10_000L
                ),
                onlineUserIds = setOf("peer_bob"),
                nowMs = now,
                checkFileExists = false
            )
        )

        // Backoff elapsed (retryCount=2 requires 25s, 25s elapsed) -> true
        assertTrue(
            OfflineMediaQueueStore.isEligibleForAutoRetry(
                item = sampleItem(
                    recipientUids = listOf("peer_bob"),
                    retryCount = 2,
                    lastAttemptAtMs = now - 25_000L
                ),
                onlineUserIds = setOf("peer_bob"),
                nowMs = now,
                checkFileExists = false
            )
        )

        // Reached MAX_AUTO_RETRIES -> false
        assertFalse(
            OfflineMediaQueueStore.isEligibleForAutoRetry(
                item = sampleItem(
                    recipientUids = listOf("peer_bob"),
                    retryCount = OfflineMediaQueueStore.MAX_AUTO_RETRIES,
                    lastAttemptAtMs = now - 999_999L
                ),
                onlineUserIds = setOf("peer_bob"),
                nowMs = now,
                checkFileExists = false
            )
        )

        // Empty recipients -> false
        assertFalse(
            OfflineMediaQueueStore.isEligibleForAutoRetry(
                item = sampleItem(recipientUids = emptyList()),
                onlineUserIds = setOf("peer_bob"),
                nowMs = now,
                checkFileExists = false
            )
        )
    }

    @Test
    fun `isEligibleForAutoRetry checks real local file existence when enabled`() {
        val tempFile = File.createTempFile("callify_queue_test_", ".mp4")
        try {
            tempFile.writeBytes(byteArrayOf(1, 2, 3, 4))
            assertTrue(
                OfflineMediaQueueStore.isEligibleForAutoRetry(
                    item = sampleItem(localFilePath = tempFile.absolutePath, mediaType = "video"),
                    onlineUserIds = setOf("peer_bob"),
                    checkFileExists = true
                )
            )
            // Empty file should not be retried
            tempFile.writeBytes(byteArrayOf())
            assertFalse(
                OfflineMediaQueueStore.isEligibleForAutoRetry(
                    item = sampleItem(localFilePath = tempFile.absolutePath, mediaType = "video"),
                    onlineUserIds = setOf("peer_bob"),
                    checkFileExists = true
                )
            )
        } finally {
            tempFile.delete()
        }
        // Deleted file should not be retried
        assertFalse(
            OfflineMediaQueueStore.isEligibleForAutoRetry(
                item = sampleItem(localFilePath = tempFile.absolutePath, mediaType = "video"),
                onlineUserIds = setOf("peer_bob"),
                checkFileExists = true
            )
        )
    }

    @Test
    fun `enqueue deduplicates by messageId and preserves retryCount and createdAtMs`() {
        OfflineMediaQueueStore.enqueue(
            context,
            sampleItem(messageId = "dup_1", retryCount = 3, createdAtMs = 5_000L)
        )
        OfflineMediaQueueStore.enqueue(
            context,
            sampleItem(messageId = "dup_1", retryCount = 1, createdAtMs = 99_000L, mediaType = "video")
        )

        val all = OfflineMediaQueueStore.getAll(context)
        assertEquals(1, all.size)
        assertEquals("dup_1", all.first().messageId)
        assertEquals(3, all.first().retryCount)
        assertEquals(5_000L, all.first().createdAtMs)
        assertEquals("video", all.first().mediaType)
    }

    @Test
    fun `markAttempt increments retryCount and remove clears delivered message`() {
        OfflineMediaQueueStore.enqueue(context, sampleItem(messageId = "m1", createdAtMs = 1_000L))
        OfflineMediaQueueStore.enqueue(context, sampleItem(messageId = "m2", createdAtMs = 2_000L))

        OfflineMediaQueueStore.markAttempt(context, "m1", nowMs = 12_345L)
        val afterAttempt = OfflineMediaQueueStore.getAll(context)
        assertEquals(2, afterAttempt.size)
        assertEquals(1, afterAttempt[0].retryCount)
        assertEquals(12_345L, afterAttempt[0].lastAttemptAtMs)
        assertEquals(0, afterAttempt[1].retryCount)

        OfflineMediaQueueStore.remove(context, "m1")
        val afterRemove = OfflineMediaQueueStore.getAll(context)
        assertEquals(listOf("m2"), afterRemove.map { it.messageId })
    }

    @Test
    fun `enqueue caps queue at 50 most recent pending items`() {
        for (i in 1..60) {
            OfflineMediaQueueStore.enqueue(
                context,
                sampleItem(messageId = "m_$i", createdAtMs = i.toLong() * 100L)
            )
        }
        val all = OfflineMediaQueueStore.getAll(context)
        assertEquals(50, all.size)
        assertEquals("m_11", all.first().messageId)
        assertEquals("m_60", all.last().messageId)
    }
}
