package com.example

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.data.ChatMediaRepository
import com.example.data.Message
import com.example.util.LocalMediaStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ChatMediaRepositoryTest {

    @Test
    fun `maxSizeForType enforces image 15MB, video 50MB, and voice or document 25MB limits`() {
        assertEquals(15L * 1024L * 1024L, LocalMediaStore.maxSizeForType("image"))
        assertEquals(50L * 1024L * 1024L, LocalMediaStore.maxSizeForType("video"))
        assertEquals(25L * 1024L * 1024L, LocalMediaStore.maxSizeForType("voice"))
        assertEquals(25L * 1024L * 1024L, LocalMediaStore.maxSizeForType("document"))
    }

    @Test
    fun `inspectUri resolves fallback names and MIME types for voice image and video`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val (voiceName, voiceMime, _) = ChatMediaRepository.inspectUri(
            context,
            Uri.parse("content://example.callify/recording"),
            "voice"
        )
        assertTrue(voiceName.endsWith(".m4a"))
        assertTrue("Expected audio/* MIME type, got $voiceMime", voiceMime.startsWith("audio/"))

        val (vidName, vidMime, _) = ChatMediaRepository.inspectUri(
            context,
            Uri.parse("content://example.callify/clip"),
            "video"
        )
        assertTrue(vidName.endsWith(".mp4"))
        assertTrue("Expected video/* MIME type, got $vidMime", vidMime.startsWith("video/"))
    }

    @Test
    fun `downloadMediaToDevice rejects non-HTTPS URLs safely`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val res = ChatMediaRepository.downloadMediaToDevice(
            context = context,
            downloadUrl = "http://insecure.example.com/file.mp4",
            fileName = "clip.mp4",
            mimeType = "video/mp4"
        )
        assertTrue(res.isFailure)
    }

    @Test
    fun `saveMediaToDevice fails cleanly when P2P file has not arrived yet`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val missingMsg = Message(
            id = "missing_msg_1",
            chatId = "chat_1",
            messageType = "video",
            transferMode = "p2p_webrtc",
            transferStatus = "offering",
            storagePath = "p2p/chat_1/missing_msg_1_clip.mp4",
            mediaLabel = "clip.mp4"
        )
        val res = ChatMediaRepository.saveMediaToDevice(context, missingMsg)
        assertTrue(res.isFailure)
    }
}
