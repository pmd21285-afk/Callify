package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.data.Message
import com.example.data.P2pChunkProtocol
import com.example.util.LocalMediaStore
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import kotlin.math.max
import kotlin.random.Random

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class P2pMediaTransferTest {

    @Test
    fun `binary chunk framing encodes and reassembles multi-chunk payload identically`() {
        val original = Random(42).nextBytes(P2pChunkProtocol.CHUNK_SIZE_BYTES * 3 + 517)
        val totalChunks = P2pChunkProtocol.totalChunksForSize(original.size.toLong())
        assertEquals(4, totalChunks)

        val frames = mutableListOf<ByteBuffer>()
        var offset = 0
        var index = 0
        while (offset < original.size) {
            val len = minOf(P2pChunkProtocol.CHUNK_SIZE_BYTES, original.size - offset)
            val slice = original.copyOfRange(offset, offset + len)
            frames.add(P2pChunkProtocol.encodeChunkFrame(index, slice, len))
            offset += len
            index += 1
        }

        val reassembled = ByteArrayOutputStream()
        frames.forEachIndexed { expectedIdx, frame ->
            val decoded = P2pChunkProtocol.decodeChunkFrame(frame)
            assertNotNull(decoded)
            assertEquals(expectedIdx, decoded!!.chunkIndex)
            reassembled.write(decoded.payload)
        }

        assertArrayEquals(original, reassembled.toByteArray())
    }

    @Test
    fun `decodeChunkFrame rejects empty or negative-index frames`() {
        val tooShort = ByteBuffer.allocate(4).putInt(0).apply { flip() }
        assertNull(P2pChunkProtocol.decodeChunkFrame(tooShort))

        val negativeIndex = ByteBuffer.allocate(8).putInt(-1).putInt(99).apply { flip() }
        assertNull(P2pChunkProtocol.decodeChunkFrame(negativeIndex))
    }

    @Test
    fun `control messages round-trip cleanly across all states`() {
        val meta = P2pChunkProtocol.ControlMessage.Meta(
            transferId = "tr_123",
            messageId = "msg_456",
            chatId = "chat_789",
            mediaType = "video",
            fileName = "clip.mp4",
            mimeType = "video/mp4",
            sizeBytes = 1_234_567L,
            sha256 = "abcdef123456",
            totalChunks = 76
        )
        assertEquals(meta, P2pChunkProtocol.decodeControl(P2pChunkProtocol.encodeControl(meta)))

        val ready = P2pChunkProtocol.ControlMessage.Ready("tr_123")
        assertEquals(ready, P2pChunkProtocol.decodeControl(P2pChunkProtocol.encodeControl(ready)))

        val verified = P2pChunkProtocol.ControlMessage.VerifiedOk("tr_123", 1_234_567L)
        assertEquals(verified, P2pChunkProtocol.decodeControl(P2pChunkProtocol.encodeControl(verified)))

        val done = P2pChunkProtocol.ControlMessage.Done("tr_123")
        assertEquals(done, P2pChunkProtocol.decodeControl(P2pChunkProtocol.encodeControl(done)))

        val cancel = P2pChunkProtocol.ControlMessage.Cancel("tr_123", "User aborted")
        assertEquals(cancel, P2pChunkProtocol.decodeControl(P2pChunkProtocol.encodeControl(cancel)))

        val error = P2pChunkProtocol.ControlMessage.Error("tr_123", "Checksum mismatch")
        assertEquals(error, P2pChunkProtocol.decodeControl(P2pChunkProtocol.encodeControl(error)))

        assertNull(P2pChunkProtocol.decodeControl("{bad json"))
        assertNull(P2pChunkProtocol.decodeControl("""{"type":"ready"}"""))
    }

    @Test
    fun `compressImageToFile scales down large photos to max 1280px JPEG`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val srcFile = File(context.cacheDir, "large_test_photo.png")
        val destFile = File(context.cacheDir, "compressed_test_photo.jpg")
        try {
            val bmp = Bitmap.createBitmap(2400, 1600, Bitmap.Config.ARGB_8888)
            bmp.eraseColor(Color.rgb(30, 120, 210))
            FileOutputStream(srcFile).use { out ->
                bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            bmp.recycle()

            val compressed = LocalMediaStore.compressImageToFile(
                context = context,
                uri = Uri.fromFile(srcFile),
                destFile = destFile,
                maxEdgePx = 1280,
                quality = 80
            )
            assertNotNull(compressed)
            assertTrue(destFile.exists() && destFile.length() > 0L)

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(destFile.absolutePath, bounds)
            assertTrue("Expected positive dimensions", bounds.outWidth > 0 && bounds.outHeight > 0)
            assertTrue(
                "Expected max edge <= 1280, got ${bounds.outWidth}x${bounds.outHeight}",
                max(bounds.outWidth, bounds.outHeight) <= 1280
            )
            assertNotNull(BitmapFactory.decodeFile(destFile.absolutePath))

            val prepared = LocalMediaStore.prepareOutgoingMedia(
                context = context,
                sourceUri = Uri.fromFile(srcFile),
                chatId = "chat_img",
                messageId = "msg_img",
                mediaType = "image",
                originalNameHint = "camera_shot.png",
                mimeHint = "image/png"
            ).getOrThrow()
            assertTrue(prepared.fileName.endsWith(".jpg"))
            assertEquals("image/jpeg", prepared.mimeType)
            assertTrue(prepared.relativeStoragePath.startsWith("p2p/chat_img/msg_img_"))
            prepared.file.delete()
        } finally {
            srcFile.delete()
            destFile.delete()
        }
    }

    @Test
    fun `MIME and size validation enforces zero-cost limits and SHA-256 catches tampering`() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        assertTrue(LocalMediaStore.isAllowedP2pMime("audio/mp4", "voice"))
        assertTrue(LocalMediaStore.isAllowedP2pMime("image/jpeg", "image"))
        assertTrue(LocalMediaStore.isAllowedP2pMime("video/mp4", "video"))
        assertTrue(LocalMediaStore.isAllowedP2pMime("application/pdf", "document"))
        assertFalse(LocalMediaStore.isAllowedP2pMime("application/x-msdownload", "image"))

        assertTrue(LocalMediaStore.isValidP2pSize(50L * 1024L * 1024L, "video"))
        assertFalse(LocalMediaStore.isValidP2pSize(50L * 1024L * 1024L + 1L, "video"))
        assertFalse(LocalMediaStore.isValidP2pSize(15L * 1024L * 1024L + 1L, "image"))
        assertFalse(LocalMediaStore.isValidP2pSize(0L, "voice"))

        val staged = LocalMediaStore.stagingFileFor(context, "tr_sha_check")
        try {
            staged.writeBytes("Callify P2P payload".encodeToByteArray())
            val originalHash = LocalMediaStore.computeSha256(staged)

            val promoted = LocalMediaStore.promoteStagedFile(
                context = context,
                stagedFile = staged,
                chatId = "chat_demo",
                messageId = "msg_sha",
                fileName = "voice.m4a"
            )
            assertFalse(staged.exists())
            assertTrue(promoted.exists())
            assertEquals(originalHash, LocalMediaStore.computeSha256(promoted))

            val msg = Message(
                id = "msg_sha",
                chatId = "chat_demo",
                messageType = "voice",
                transferMode = "p2p_webrtc",
                transferStatus = "delivered",
                storagePath = LocalMediaStore.buildRelativeStoragePath("chat_demo", "msg_sha", "voice.m4a")
            )
            assertEquals(promoted.absolutePath, LocalMediaStore.resolveLocalFile(context, msg)?.absolutePath)

            // Flip a byte and verify SHA-256 mismatch
            promoted.writeBytes("Callify P2P tampere".encodeToByteArray())
            assertNotEquals(originalHash, LocalMediaStore.computeSha256(promoted))
            promoted.delete()
        } finally {
            staged.delete()
        }
    }
}
