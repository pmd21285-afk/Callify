package com.example

import com.example.data.FriendRequestPolicy
import com.example.util.QrCodeUtil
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
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SmartQrConnectTest {

    @Test
    fun `parses valid https smart link and custom scheme with and without token`() {
        val httpsWithToken = QrCodeUtil.parseAndValidatePayload("https://callify.app/u/Piyas_01?t=AbCd123456")
        assertNotNull(httpsWithToken)
        assertEquals("piyas_01", httpsWithToken!!.handle)
        assertEquals("AbCd123456", httpsWithToken.token)
        assertEquals("https", httpsWithToken.sourceScheme)

        val httpsTrailingSlash = QrCodeUtil.parseAndValidatePayload("https://callify.app/u/piyas/")
        assertNotNull(httpsTrailingSlash)
        assertEquals("piyas", httpsTrailingSlash!!.handle)
        assertEquals("", httpsTrailingSlash.token)
        assertEquals("https", httpsTrailingSlash.sourceScheme)

        val customScheme = QrCodeUtil.parseAndValidatePayload("callify://u/piyas_BD?t=XyZ987654")
        assertNotNull(customScheme)
        assertEquals("piyas_bd", customScheme!!.handle)
        assertEquals("XyZ987654", customScheme.token)
        assertEquals("callify", customScheme.sourceScheme)
    }

    @Test
    fun `rejects invalid schemes, wrong hosts, malformed handles, and bad tokens`() {
        val invalidInputs = listOf(
            null,
            "",
            "   ",
            "http://callify.app/u/piyas",
            "https://evil.example/u/piyas",
            "https://callify.app/profile/piyas",
            "https://callify.app/u/a",
            "https://callify.app/u/<script>",
            "https://callify.app/u/piyas?t=bad",
            "https://callify.app/u/piyas?t=has spaces",
            "callify://chat/piyas",
            "javascript:alert(1)",
            "https://callify.app/u/" + "a".repeat(260)
        )
        for (input in invalidInputs) {
            assertNull("Expected null for invalid QR payload: $input", QrCodeUtil.parseAndValidatePayload(input))
        }
    }

    @Test
    fun `public profile url omits token and smart qr payload includes https token`() {
        val publicUrl = QrCodeUtil.buildPublicProfileUrl("@Piyas_99")
        assertEquals("https://callify.app/u/piyas_99", publicUrl)
        assertFalse(publicUrl.contains("?t="))

        val smartQr = QrCodeUtil.buildSmartQrPayload("@Piyas_99", "SecureTok12345")
        assertEquals("https://callify.app/u/piyas_99?t=SecureTok12345", smartQr)

        val legacyQr = QrCodeUtil.buildPayload("@Piyas_99", "SecureTok12345")
        assertEquals("callify://u/piyas_99?t=SecureTok12345", legacyQr)
    }

    @Test
    fun `hashToken and verifyTokenAgainstHash enforce SHA-256 verification`() {
        val h1 = QrCodeUtil.hashToken("AbCd123456")
        val h2 = QrCodeUtil.hashToken("AbCd123456")
        val h3 = QrCodeUtil.hashToken("WrongTok999")

        assertEquals(64, h1.length)
        assertEquals(h1, h2)
        assertNotEquals(h1, h3)
        assertTrue(QrCodeUtil.verifyTokenAgainstHash("AbCd123456", h1))
        assertFalse(QrCodeUtil.verifyTokenAgainstHash("WrongTok999", h1))
        assertTrue(QrCodeUtil.verifyTokenAgainstHash("", "")) // legacy profile without token hash
    }

    @Test
    fun `ZXing encodes and decodes HTTPS smart QR bitmap round trip`() {
        val payload = QrCodeUtil.buildSmartQrPayload("piyas", "AbCdEf123456")
        val bitmap = QrCodeUtil.generateScannableQrBitmap(payload, sizePx = 512)
        val decoded = QrCodeUtil.decodeFromBitmap(bitmap)
        assertEquals(payload, decoded)
        val parsed = QrCodeUtil.parseAndValidatePayload(decoded)
        assertNotNull(parsed)
        assertEquals("piyas", parsed!!.handle)
        assertEquals("AbCdEf123456", parsed.token)
        assertEquals("https", parsed.sourceScheme)
    }

    @Test
    fun `FriendRequestPolicy enforces symmetry, self, block, duplicate, and token expiry`() {
        assertEquals(
            FriendRequestPolicy.deterministicId("uid_b", "uid_a"),
            FriendRequestPolicy.deterministicId("uid_a", "uid_b")
        )
        assertEquals("uid_a__uid_b", FriendRequestPolicy.deterministicId("uid_b", "uid_a"))

        val validToken = "ValidTok12345"
        val validHash = QrCodeUtil.hashToken(validToken)

        assertNull(
            FriendRequestPolicy.validateSend("uid_a", "uid_b", validHash, validToken, null, false, false)
        )
        assertNull(
            FriendRequestPolicy.validateSend("uid_a", "uid_b", validHash, "", "rejected", false, false)
        )
        assertNotNull(
            FriendRequestPolicy.validateSend("uid_a", "uid_a", validHash, validToken, null, false, false)
        )
        assertNotNull(
            FriendRequestPolicy.validateSend("uid_a", "uid_b", validHash, validToken, "pending", false, false)
        )
        assertNotNull(
            FriendRequestPolicy.validateSend("uid_a", "uid_b", validHash, validToken, "accepted", false, false)
        )
        assertNotNull(
            FriendRequestPolicy.validateSend("uid_a", "uid_b", validHash, validToken, null, true, false)
        )
        assertNotNull(
            FriendRequestPolicy.validateSend("uid_a", "uid_b", validHash, validToken, null, false, true)
        )
        assertNotNull(
            FriendRequestPolicy.validateSend("uid_a", "uid_b", validHash, "ExpiredTok999", null, false, false)
        )
    }

    @Test
    fun `static landing page and assetlinks files exist and are safe`() {
        val rootDir = if (File("public/u/index.html").exists()) File(".") else File("..")
        val landing = File(rootDir, "public/u/index.html")
        val assetLinks = File(rootDir, "public/.well-known/assetlinks.json")

        assertTrue("Expected public/u/index.html to exist", landing.exists())
        val html = landing.readText()
        assertTrue(html.contains("textContent"))
        assertFalse("Landing page must not use innerHTML", html.contains("innerHTML"))
        assertTrue(html.contains("Open in Callify"))
        assertTrue(html.contains("Download Callify APK"))

        assertTrue("Expected public/.well-known/assetlinks.json to exist", assetLinks.exists())
        val json = assetLinks.readText()
        assertTrue(json.contains("com.aistudio.callify.vkmxra"))
        assertTrue(json.contains("delegate_permission/common.handle_all_urls"))
        assertTrue(json.contains("8B:31:E5:DB:74:B6:84:CB:97:F9:D2:C6:FB:1C:0E:C6:F4:47:75:3C:D3:A0:AA:75:85:2E:7F:38:00:7A:E9:DA"))
    }
}
