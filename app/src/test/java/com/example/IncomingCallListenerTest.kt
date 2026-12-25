package com.example

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.example.data.CallRecord
import com.example.util.CallActionReceiver
import com.example.util.CallAlertSettings
import com.example.util.CallNotificationPrefs
import com.example.util.CallifyAppState
import com.example.util.CallifyNotifications
import com.example.util.CallifyRingerCoordinator
import com.example.util.IncomingCallDecision
import com.example.util.IncomingCallEvaluator
import com.example.util.IncomingCallListenerService
import com.google.firebase.Timestamp
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.Date

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class IncomingCallListenerTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        CallifyAppState.resetSession()
        CallifyRingerCoordinator.stop()
    }

    @After
    fun tearDown() {
        CallifyAppState.resetSession()
        CallifyRingerCoordinator.stop()
    }

    private fun sampleCall(
        id: String = "call_101",
        callerId: String = "uid_alice",
        calleeUid: String = "uid_bob",
        status: String = "ringing",
        callType: String = "video",
        deletedBy: List<String> = emptyList(),
        createdAtMillis: Long = 1_700_000_000_000L
    ): CallRecord = CallRecord(
        id = id,
        callerId = callerId,
        callerName = "Alice",
        calleeIds = listOf(calleeUid),
        participantUids = listOf(callerId, calleeUid),
        callType = callType,
        status = status,
        deletedBy = deletedBy,
        createdAt = Timestamp(Date(createdAtMillis))
    )

    @Test
    fun `incoming ringing call for authenticated receiver triggers ShowAlert once and deduplicates`() {
        val now = 1_700_000_010_000L
        val call = sampleCall(createdAtMillis = now - 5_000L)

        val first = IncomingCallEvaluator.evaluate(
            call = call,
            currentUserId = "uid_bob",
            activeCallId = null,
            isAppForeground = false,
            settings = CallAlertSettings(),
            isInitialSnapshot = false,
            nowMillis = now
        )
        assertTrue(first is IncomingCallDecision.ShowAlert)
        val alert = first as IncomingCallDecision.ShowAlert
        assertEquals("call_101", alert.callId)
        assertEquals("Alice", alert.callerName)
        assertEquals("video", alert.callType)

        // Duplicate delivery for same callId must NOT double-ring
        val second = IncomingCallEvaluator.evaluate(
            call = call,
            currentUserId = "uid_bob",
            activeCallId = null,
            isAppForeground = false,
            settings = CallAlertSettings(),
            isInitialSnapshot = false,
            nowMillis = now + 1_000L
        )
        assertEquals(IncomingCallDecision.Ignore, second)
    }

    @Test
    fun `caller own outgoing call never triggers incoming ring`() {
        val now = 1_700_000_010_000L
        val call = sampleCall(callerId = "uid_bob", calleeUid = "uid_alice", createdAtMillis = now)

        val decision = IncomingCallEvaluator.evaluate(
            call = call,
            currentUserId = "uid_bob",
            activeCallId = null,
            isAppForeground = false,
            settings = CallAlertSettings(),
            isInitialSnapshot = false,
            nowMillis = now
        )
        assertEquals(IncomingCallDecision.Ignore, decision)
    }

    @Test
    fun `foreground app suppresses background alert to avoid duplicate ring`() {
        val now = 1_700_000_010_000L
        val call = sampleCall(createdAtMillis = now)

        val decision = IncomingCallEvaluator.evaluate(
            call = call,
            currentUserId = "uid_bob",
            activeCallId = null,
            isAppForeground = true,
            settings = CallAlertSettings(),
            isInitialSnapshot = false,
            nowMillis = now
        )
        assertEquals(IncomingCallDecision.Ignore, decision)
    }

    @Test
    fun `stale initial ringing call older than 90s is ignored on service start`() {
        val now = 1_700_000_200_000L
        val staleCall = sampleCall(createdAtMillis = now - 120_000L)

        val decision = IncomingCallEvaluator.evaluate(
            call = staleCall,
            currentUserId = "uid_bob",
            activeCallId = null,
            isAppForeground = false,
            settings = CallAlertSettings(),
            isInitialSnapshot = true,
            nowMillis = now
        )
        assertEquals(IncomingCallDecision.Ignore, decision)
    }

    @Test
    fun `ended rejected missed active or non-participant calls return ClearAlert`() {
        val now = 1_700_000_010_000L
        listOf("active", "ended", "rejected", "missed").forEach { terminalStatus ->
            val decision = IncomingCallEvaluator.evaluate(
                call = sampleCall(status = terminalStatus, createdAtMillis = now),
                currentUserId = "uid_bob",
                activeCallId = null,
                isAppForeground = false,
                settings = CallAlertSettings(),
                isInitialSnapshot = false,
                nowMillis = now
            )
            assertTrue(decision is IncomingCallDecision.ClearAlert)
        }

        val outsiderDecision = IncomingCallEvaluator.evaluate(
            call = sampleCall(calleeUid = "uid_charlie", createdAtMillis = now),
            currentUserId = "uid_bob",
            activeCallId = null,
            isAppForeground = false,
            settings = CallAlertSettings(),
            isInitialSnapshot = false,
            nowMillis = now
        )
        assertTrue(outsiderDecision is IncomingCallDecision.ClearAlert)
    }

    @Test
    fun `muted preferences suppress incoming alert`() {
        val now = 1_700_000_010_000L
        val call = sampleCall(createdAtMillis = now)

        assertEquals(
            IncomingCallDecision.Ignore,
            IncomingCallEvaluator.evaluate(
                call = call,
                currentUserId = "uid_bob",
                activeCallId = null,
                isAppForeground = false,
                settings = CallAlertSettings(muteAllNotifications = true),
                isInitialSnapshot = false,
                nowMillis = now
            )
        )

        assertEquals(
            IncomingCallDecision.Ignore,
            IncomingCallEvaluator.evaluate(
                call = call,
                currentUserId = "uid_bob",
                activeCallId = null,
                isAppForeground = false,
                settings = CallAlertSettings(callNotificationsEnabled = false),
                isInitialSnapshot = false,
                nowMillis = now
            )
        )
    }

    @Test
    fun `notification preferences persist locally with zero Firestore reads`() {
        CallNotificationPrefs.setBackgroundListenerEnabled(context, false)
        assertFalse(CallNotificationPrefs.isBackgroundListenerEnabled(context))

        CallNotificationPrefs.setBackgroundListenerEnabled(context, true)
        CallNotificationPrefs.syncFromProfile(
            context = context,
            callNotificationsEnabled = true,
            muteAllNotifications = false,
            callVibrationEnabled = false,
            callRingtone = "Soft Chime"
        )

        val settings = CallNotificationPrefs.readAlertSettings(context)
        assertTrue(settings.backgroundListenerEnabled)
        assertTrue(settings.callNotificationsEnabled)
        assertFalse(settings.muteAllNotifications)
        assertFalse(settings.callVibrationEnabled)
        assertEquals("Soft Chime", settings.callRingtone)
    }

    @Test
    fun `incoming call notification requires POST_NOTIFICATIONS on Android 13+ and builds Decline and Accept actions`() {
        val listenerNotif = CallifyNotifications.buildCallListenerNotification(context)
        assertNotNull(listenerNotif)

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val shadowNm = shadowOf(nm)

        // Without POST_NOTIFICATIONS granted on SDK 36, notification must NOT be posted
        CallifyNotifications.showIncomingCallNotification(
            context = context,
            callerName = "Alice",
            callType = "voice",
            callId = "call_notif_1",
            notificationId = "call_notif_1".hashCode(),
            silent = false
        )
        assertEquals(null, shadowNm.getNotification("call_notif_1".hashCode()))

        // Once POST_NOTIFICATIONS is granted, notification posts with Decline & Accept actions
        shadowOf(context as Application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        CallifyNotifications.showIncomingCallNotification(
            context = context,
            callerName = "Alice",
            callType = "voice",
            callId = "call_notif_1",
            notificationId = "call_notif_1".hashCode(),
            silent = false
        )

        val posted = shadowNm.getNotification("call_notif_1".hashCode())
        assertNotNull(posted)
        assertEquals(2, posted.actions.size)
        assertEquals("Decline", posted.actions[0].title.toString())
        assertEquals("Accept", posted.actions[1].title.toString())

        // Decline broadcast clears notified state & cancels notification cleanly
        CallifyAppState.markCallNotifiedIfNew("call_notif_1")
        val receiver = CallActionReceiver()
        receiver.onReceive(
            context,
            Intent(CallActionReceiver.ACTION_DECLINE_CALL_BROADCAST).apply {
                putExtra(CallifyNotifications.EXTRA_CALL_ID, "call_notif_1")
            }
        )
        // Re-marking succeeds because CallActionReceiver cleared the tracked callId
        assertTrue(CallifyAppState.markCallNotifiedIfNew("call_notif_1"))
    }

    @Test
    fun `IncomingCallListenerService stops safely when unauthenticated`() {
        val controller = Robolectric.buildService(IncomingCallListenerService::class.java)
        val service = controller.create().startCommand(0, 0).get()
        assertTrue(shadowOf(service).isStoppedBySelf)
    }
}
