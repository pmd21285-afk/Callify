package com.example

import android.content.Context
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import com.example.data.AdaptiveCallQualityAdvisor
import com.example.data.CallNetworkQuality
import com.example.data.CallifyConstants
import com.example.data.LiveCameraFilter
import com.example.data.StatusUpdate
import com.example.util.CallifyMediaHelper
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CallifyUpgradeUnitTest {

    @Test
    fun qrCode_payloadBuildAndValidate_acceptsValidAndRejectsInvalid() {
        val withToken = QrCodeUtil.buildPayload("@My_User.01", "AbCd1234EfGh")
        assertEquals("callify://u/my_user.01?t=AbCd1234EfGh", withToken)

        val parsed = QrCodeUtil.parseAndValidatePayload(withToken)
        assertNotNull(parsed)
        assertEquals("my_user.01", parsed!!.handle)
        assertEquals("AbCd1234EfGh", parsed.token)

        val withoutToken = QrCodeUtil.parseAndValidatePayload("callify://u/callify_hero")
        assertNotNull(withoutToken)
        assertEquals("callify_hero", withoutToken!!.handle)
        assertEquals("", withoutToken.token)

        assertNull(QrCodeUtil.parseAndValidatePayload(""))
        assertNull(QrCodeUtil.parseAndValidatePayload("https://evil.example/u/alice"))
        assertNull(QrCodeUtil.parseAndValidatePayload("callify://u/a")) // too short
        assertNull(QrCodeUtil.parseAndValidatePayload("callify://u/alice?t=123")) // token too short
        assertNull(QrCodeUtil.parseAndValidatePayload("callify://u/alice?t=bad token!"))
    }

    @Test
    fun qrCode_bitmapRoundTrip_generatesScannableCode() {
        val payload = QrCodeUtil.buildPayload("sopikul_test", "XyZ98765AbCd")
        val bitmap = QrCodeUtil.generateScannableQrBitmap(payload, sizePx = 360)
        assertEquals(360, bitmap.width)
        assertEquals(360, bitmap.height)

        val decoded = QrCodeUtil.decodeFromBitmap(bitmap)
        assertEquals(payload, decoded)
    }

    @Test
    fun qrCode_regenerateToken_changesTokenAndPersists() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val first = QrCodeUtil.getOrCreateToken(context, "uid_test_qr")
        assertTrue(QrCodeUtil.isValidToken(first))

        val same = QrCodeUtil.getOrCreateToken(context, "uid_test_qr")
        assertEquals(first, same)

        val rotated = QrCodeUtil.regenerateToken(context, "uid_test_qr")
        assertTrue(QrCodeUtil.isValidToken(rotated))
        assertNotEquals(first, rotated)
        assertEquals(rotated, QrCodeUtil.getOrCreateToken(context, "uid_test_qr"))
    }

    @Test
    fun mediaHelper_validatesRefsAndCropsSquare() {
        assertTrue(CallifyMediaHelper.isDataImageUrl("data:image/jpeg;base64,/9j/4AAQ"))
        assertTrue(CallifyMediaHelper.isDataImageUrl("data:image/png;base64,iVBORw"))
        assertTrue(CallifyMediaHelper.isDataImageUrl("data:image/webp;base64,UklGR"))
        assertFalse(CallifyMediaHelper.isDataImageUrl("Shared photo: 1000012345"))
        assertFalse(CallifyMediaHelper.isDataImageUrl("content://media/external/images/media/1"))

        assertTrue(CallifyMediaHelper.isRenderableImageRef("https://example.com/a.jpg"))
        assertTrue(CallifyMediaHelper.isRenderableImageRef("file:///data/user/0/avatar.jpg"))
        assertTrue(CallifyMediaHelper.isRenderableImageRef("data:image/jpeg;base64,abc"))
        assertFalse(CallifyMediaHelper.isRenderableImageRef("Shared photo: 123"))

        val wide = Bitmap.createBitmap(400, 200, Bitmap.Config.ARGB_8888)
        val cropped = CallifyMediaHelper.centerCropSquare(wide, targetSizePx = 128, zoom = 1.5f)
        assertEquals(128, cropped.width)
        assertEquals(128, cropped.height)

        val scaled = CallifyMediaHelper.scaleDownToMax(wide, maxDimPx = 100)
        assertEquals(100, scaled.width)
        assertEquals(50, scaled.height)
    }

    @Test
    fun adaptiveCallQualityAdvisor_evaluatesThresholdsCorrectly() {
        val good = AdaptiveCallQualityAdvisor.evaluate(rttMs = 65, packetLossPct = 0)
        assertEquals(CallNetworkQuality.GOOD, good.quality)
        assertEquals(24, good.targetMaxFps)
        assertTrue(good.targetMaxBitrateBps >= 900_000)

        val fair = AdaptiveCallQualityAdvisor.evaluate(rttMs = 280, packetLossPct = 2)
        assertEquals(CallNetworkQuality.FAIR, fair.quality)
        assertEquals(18, fair.targetMaxFps)

        val poorRtt = AdaptiveCallQualityAdvisor.evaluate(rttMs = 520, packetLossPct = 1)
        assertEquals(CallNetworkQuality.POOR, poorRtt.quality)
        assertEquals(12, poorRtt.targetMaxFps)

        val poorLoss = AdaptiveCallQualityAdvisor.evaluate(rttMs = 90, packetLossPct = 14)
        assertEquals(CallNetworkQuality.POOR, poorLoss.quality)
        assertEquals(220_000, poorLoss.targetMaxBitrateBps)
    }

    @Test
    fun statusUpdate_officialCategoriesAndEmojiCategories_areReady() {
        val legacy = StatusUpdate(
            id = "s1",
            ownerId = "u1",
            ownerName = "Alice",
            statusType = "text",
            content = "Hello"
        )
        assertEquals("", legacy.caption)
        assertEquals("", legacy.mediaDataUrl)
        assertFalse(legacy.isOfficial)
        assertEquals("", legacy.officialCategory)

        assertEquals(6, CallifyConstants.OFFICIAL_UPDATE_CATEGORIES.size)
        assertTrue(CallifyConstants.EMOJI_CATEGORIES.size >= 4)
        assertTrue(LiveCameraFilter.entries.size >= 5)
    }
}
