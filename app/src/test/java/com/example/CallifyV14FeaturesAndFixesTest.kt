package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.util.Base64
import androidx.test.core.app.ApplicationProvider
import com.example.data.CallRecord
import com.example.data.CallifyIdentityResolver
import com.example.data.Chat
import com.example.data.DirectoryEntry
import com.example.data.StatusUpdate
import com.example.util.CallifyMediaHelper
import com.example.util.OfficialUpdatesStore
import com.example.util.StoryMusicService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CallifyV14FeaturesAndFixesTest {

    private val userA = DirectoryEntry(
        userId = "uid_alpha",
        displayName = "Piyas Ahmed",
        username = "piyas_official",
        photoUrl = "https://example.com/piyas.jpg"
    )
    private val userB = DirectoryEntry(
        userId = "uid_beta",
        displayName = "Sopikul Islam",
        username = "sopikul_99",
        photoUrl = "data:image/jpeg;base64," + "A".repeat(700)
    )
    private val directory = mapOf(userA.userId to userA, userB.userId to userB)

    @Test
    fun identityResolver_directChatNeverShowsOwnNameToRecipient() {
        // Shared DM document whose stale title was written as User B's name
        val dm = Chat(
            id = "dm_uid_alpha_uid_beta",
            chatType = "direct",
            title = "Sopikul Islam",
            avatarUrl = "data:image/jpeg;base64," + "X".repeat(550), // truncated legacy ref
            memberUids = listOf("uid_alpha", "uid_beta")
        )

        // User A sees User B
        assertEquals("Sopikul Islam", CallifyIdentityResolver.resolveChatDisplayName(dm, "uid_alpha", directory))
        assertEquals(userB.photoUrl, CallifyIdentityResolver.resolveChatAvatarUrl(dm, "uid_alpha", directory))

        // User B MUST see User A (NOT their own name "Sopikul Islam"!)
        assertEquals("Piyas Ahmed", CallifyIdentityResolver.resolveChatDisplayName(dm, "uid_beta", directory))
        assertEquals(userA.photoUrl, CallifyIdentityResolver.resolveChatAvatarUrl(dm, "uid_beta", directory))
    }

    @Test
    fun identityResolver_ignoresTruncatedLegacyAvatarDataUrl() {
        val truncated = "data:image/jpeg;base64," + "B".repeat(550)
        assertFalse(CallifyIdentityResolver.isLikelyValidPhotoRef(truncated))
        assertTrue(CallifyIdentityResolver.isLikelyValidPhotoRef("data:image/jpeg;base64," + "B".repeat(650)))
        assertTrue(CallifyIdentityResolver.isLikelyValidPhotoRef("https://example.com/a.jpg"))
        assertFalse(CallifyIdentityResolver.isLikelyValidPhotoRef(""))

        val dmWithoutEntry = Chat(
            id = "dm_x",
            chatType = "direct",
            title = "Ghost",
            avatarUrl = truncated,
            memberUids = listOf("uid_alpha", "uid_unknown")
        )
        assertEquals("", CallifyIdentityResolver.resolveChatAvatarUrl(dmWithoutEntry, "uid_alpha", directory))
    }

    @Test
    fun identityResolver_callsAndStoriesResolveByUid() {
        val call = CallRecord(
            id = "c1",
            callerId = "uid_alpha",
            callerName = "Old Stale Name",
            calleeIds = listOf("uid_beta"),
            participantUids = listOf("uid_alpha", "uid_beta")
        )
        assertEquals("Sopikul Islam", CallifyIdentityResolver.resolveCallDisplayName(call, "uid_alpha", directory))
        assertEquals("Piyas Ahmed", CallifyIdentityResolver.resolveCallDisplayName(call, "uid_beta", directory))
        assertEquals(userA.photoUrl, CallifyIdentityResolver.resolveCallAvatarUrl(call, "uid_beta", directory))

        val userStory = StatusUpdate(id = "s1", ownerId = "uid_beta", ownerName = "Wrong Cached Name")
        assertEquals("Sopikul Islam", CallifyIdentityResolver.resolveStoryOwnerName(userStory, directory))
        assertEquals(userB.photoUrl, CallifyIdentityResolver.resolveStoryOwnerAvatar(userStory, directory))

        val official = StatusUpdate(id = "s2", ownerId = "uid_alpha", ownerName = "Piyas", isOfficial = true)
        assertEquals("Callify Official", CallifyIdentityResolver.resolveStoryOwnerName(official, directory))
        assertEquals("", CallifyIdentityResolver.resolveStoryOwnerAvatar(official, directory))
    }

    @Test
    fun identityResolver_normalizesAndValidatesUsernames() {
        assertEquals("piyas_ahmed", CallifyIdentityResolver.normalizeUsername(" @Piyas Ahmed!! "))
        assertTrue(CallifyIdentityResolver.isValidUsername("piyas_99"))
        assertFalse(CallifyIdentityResolver.isValidUsername("ab"))
        assertFalse(CallifyIdentityResolver.isValidUsername("bad name"))
    }

    @Test
    fun storyMusicService_validatesUrlsFormatsLicensesAndExtractsArchiveAudio() {
        assertTrue(StoryMusicService.isSafeMusicUrl("https://archive.org/download/item/song.mp3"))
        assertFalse(StoryMusicService.isSafeMusicUrl("http://archive.org/download/item/song.mp3"))
        assertFalse(StoryMusicService.isSafeMusicUrl("javascript:alert(1)"))

        assertEquals("CC0 Public Domain", StoryMusicService.formatLicenseLabel("http://creativecommons.org/publicdomain/zero/1.0/"))
        assertEquals("CC BY-NC-SA", StoryMusicService.formatLicenseLabel("https://creativecommons.org/licenses/by-nc-sa/4.0/"))
        assertEquals("CC BY", StoryMusicService.formatLicenseLabel("https://creativecommons.org/licenses/by/4.0/"))
        assertEquals("0:45", StoryMusicService.formatMs(45_000L))
        assertEquals("2:05", StoryMusicService.formatMs(125_000L))

        val sampleMeta = """
            {
              "files": [
                {"name": "track preview.ogg", "format": "Ogg Vorbis", "length": "90.0"},
                {"name": "Chill Acoustic Loop.mp3", "format": "VBR MP3", "length": "2:15"}
              ]
            }
        """.trimIndent()
        val parsed = StoryMusicService.extractPlayableAudioFile("my_cc_item", sampleMeta)
        assertNotNull(parsed)
        assertEquals("https://archive.org/download/my_cc_item/Chill%20Acoustic%20Loop.mp3", parsed!!.first)
        assertEquals(135_000L, parsed.second)
    }

    @Test
    fun officialUpdatesStore_isIsolatedPerUserAndDeduplicates() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        OfficialUpdatesStore.markSeen(context, "uid_one", "upd_1")
        OfficialUpdatesStore.markSeen(context, "uid_one", "upd_1")
        OfficialUpdatesStore.markAllSeen(context, "uid_two", listOf("upd_2", "upd_3", "upd_2"))

        assertEquals(setOf("upd_1"), OfficialUpdatesStore.getSeenIds(context, "uid_one"))
        assertEquals(setOf("upd_2", "upd_3"), OfficialUpdatesStore.getSeenIds(context, "uid_two"))
        assertTrue(OfficialUpdatesStore.getSeenIds(context, "uid_three").isEmpty())
    }

    @Test
    fun mediaHelper_scopesAvatarCacheByUidAndCachesDecodedBitmap() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val bmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.parseColor("#00A884"))
        }
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, 85, out)
        val dataUrl = "data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)

        CallifyMediaHelper.cacheSelfAvatarDataUrl(context, dataUrl, "uid_a")
        val fileA = CallifyMediaHelper.loadCachedSelfAvatarFile(context, "uid_a")
        val fileB = CallifyMediaHelper.loadCachedSelfAvatarFile(context, "uid_b")
        assertNotNull(fileA)
        assertNull(fileB)

        val decoded1 = CallifyMediaHelper.decodeDataUrlBitmap(dataUrl)
        val decoded2 = CallifyMediaHelper.decodeDataUrlBitmap(dataUrl)
        assertNotNull(decoded1)
        assertNotNull(decoded2)
        assertEquals(decoded1!!.width, decoded2!!.width)
    }

    @Test
    fun firestoreRules_includeMusicValidationUsernameUniquenessAndAdminOnlyOfficialUpdates() {
        val candidates = listOf(File("../firestore.rules"), File("firestore.rules"))
        val rulesFile = candidates.firstOrNull { it.exists() }
        assertNotNull("firestore.rules should be accessible for security audit test", rulesFile)
        val rules = rulesFile!!.readText()
        assertTrue(rules.contains("match /usernames/{username}"))
        assertTrue(rules.contains("musicUrl"))
        assertTrue(rules.contains("musicVolumePct"))
        assertTrue(rules.contains("incoming().isOfficial == false || isAdmin()"))
    }

    @Test
    fun linkPreviewHelper_extractsUrlsAndParsesOpenGraphMetadata() {
        val text = "Let's chat on WhatsApp! https://wa.me/8801568945770?s=t."
        val extracted = com.example.ui.components.LinkPreviewHelper.extractFirstUrl(text)
        assertEquals("https://wa.me/8801568945770?s=t", extracted)
        assertEquals("wa.me", com.example.ui.components.LinkPreviewHelper.extractDomain(extracted!!))

        val html = """
            <html><head>
              <meta property="og:title" content="Share on WhatsApp" />
              <meta property="og:description" content="Connect fast &amp; securely." />
              <meta property="og:image" content="https://static.whatsapp.net/rsrc.php/v4/yP/r/rYZqPCBaG70.png" />
            </head></html>
        """.trimIndent()
        val parsed = com.example.ui.components.LinkPreviewHelper.parseOpenGraph(extracted, html)
        assertEquals("Share on WhatsApp", parsed.title)
        assertEquals("Connect fast & securely.", parsed.description)
        assertEquals("https://static.whatsapp.net/rsrc.php/v4/yP/r/rYZqPCBaG70.png", parsed.imageUrl)
        assertEquals("Start chatting", parsed.actionLabel)

        val unsafeImgHtml = """<meta property="og:image" content="http://insecure.example/a.png" />"""
        val unsafeParsed = com.example.ui.components.LinkPreviewHelper.parseOpenGraph("https://example.com", unsafeImgHtml)
        assertEquals("", unsafeParsed.imageUrl)
    }
}
