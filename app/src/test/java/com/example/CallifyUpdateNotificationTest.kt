package com.example

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import com.example.util.CallifyNotifications
import com.example.util.CallifyUpdateCheckWorker
import com.example.util.CallifyUpdateCrypto
import com.example.util.CallifyUpdateManager
import com.example.util.UpdateNotificationPrefs
import com.example.util.UpdateState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CallifyUpdateNotificationTest {

    private lateinit var app: Application
    private lateinit var context: Context
    private lateinit var nm: NotificationManager

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        context = app
        UpdateNotificationPrefs.clearForTests(context)
        WorkManagerTestInitHelper.initializeTestWorkManager(context)
        nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancelAll()
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    }

    @Test
    fun shouldNotifyForVersion_preventsDuplicatesAndHonorsToggle() {
        assertTrue(
            UpdateNotificationPrefs.shouldNotifyForVersion(
                notificationsEnabled = true,
                remoteVersionCode = 5,
                installedVersionCode = 4,
                lastNotifiedVersionCode = 0
            )
        )
        // Disabled toggle blocks
        assertFalse(
            UpdateNotificationPrefs.shouldNotifyForVersion(
                notificationsEnabled = false,
                remoteVersionCode = 5,
                installedVersionCode = 4,
                lastNotifiedVersionCode = 0
            )
        )
        // Same or older than installed blocks
        assertFalse(
            UpdateNotificationPrefs.shouldNotifyForVersion(
                notificationsEnabled = true,
                remoteVersionCode = 4,
                installedVersionCode = 4,
                lastNotifiedVersionCode = 0
            )
        )
        // Already notified version blocks duplicate alert
        assertFalse(
            UpdateNotificationPrefs.shouldNotifyForVersion(
                notificationsEnabled = true,
                remoteVersionCode = 5,
                installedVersionCode = 4,
                lastNotifiedVersionCode = 5
            )
        )
        // Newer version notifies again
        assertTrue(
            UpdateNotificationPrefs.shouldNotifyForVersion(
                notificationsEnabled = true,
                remoteVersionCode = 6,
                installedVersionCode = 4,
                lastNotifiedVersionCode = 5
            )
        )
    }

    @Test
    fun showUpdateAvailableNotification_postsExpectedContentDeepLinkAndDeduplicates() {
        val postedFirst = CallifyNotifications.showUpdateAvailableNotification(
            context = context,
            versionCode = 5,
            versionName = "1.5.3",
            sizeLabel = "12.4 MB",
            installedVersionCode = 4
        )
        assertTrue(postedFirst)

        val notifications = shadowOf(nm).allNotifications
        assertEquals(1, notifications.size)
        val n = notifications.first()
        assertEquals(
            CallifyNotifications.UPDATE_NOTIFICATION_TITLE,
            n.extras.getString(Notification.EXTRA_TITLE)
        )
        val bigText = n.extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty()
        assertTrue(bigText.contains("A new version of Callify is available!"))
        assertTrue(bigText.contains("Update now to enjoy the latest features and improvements."))
        assertTrue(bigText.contains("v1.5.3"))
        assertTrue(bigText.contains("12.4 MB"))

        val pendingIntent = n.contentIntent
        assertNotNull(pendingIntent)
        val savedIntent = shadowOf(pendingIntent).savedIntent
        assertEquals(MainActivity::class.java.name, savedIntent.component?.className)
        assertTrue(savedIntent.getBooleanExtra(CallifyNotifications.EXTRA_OPEN_SMART_UPDATE, false))

        // Duplicate call for same versionCode=5 must NOT re-post
        val postedDuplicate = CallifyNotifications.showUpdateAvailableNotification(
            context = context,
            versionCode = 5,
            versionName = "1.5.3",
            sizeLabel = "12.4 MB",
            installedVersionCode = 4
        )
        assertFalse(postedDuplicate)

        // Newer versionCode=6 posts cleanly
        val postedNewer = CallifyNotifications.showUpdateAvailableNotification(
            context = context,
            versionCode = 6,
            versionName = "1.5.4",
            sizeLabel = "9.1 MB",
            installedVersionCode = 4
        )
        assertTrue(postedNewer)
        assertEquals(6, UpdateNotificationPrefs.getLastNotifiedVersionCode(context))
    }

    @Test
    fun showUpdateAvailableNotification_respectsToggleAndPermission() {
        UpdateNotificationPrefs.setUpdateNotificationsEnabled(context, false)
        assertFalse(
            CallifyNotifications.showUpdateAvailableNotification(
                context = context,
                versionCode = 5,
                versionName = "1.5.3",
                installedVersionCode = 4
            )
        )
        assertEquals(0, shadowOf(nm).allNotifications.size)

        // Re-enable toggle, revoke POST_NOTIFICATIONS -> must not post and must not mark notified
        UpdateNotificationPrefs.setUpdateNotificationsEnabled(context, true)
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        assertFalse(
            CallifyNotifications.showUpdateAvailableNotification(
                context = context,
                versionCode = 5,
                versionName = "1.5.3",
                installedVersionCode = 4
            )
        )
        assertEquals(0, UpdateNotificationPrefs.getLastNotifiedVersionCode(context))
    }

    @Test
    fun workManager_schedulesAndCancelsPeriodicUpdateCheck() {
        val wm = WorkManager.getInstance(context)

        CallifyUpdateCheckWorker.schedule(context)
        val enqueued = wm.getWorkInfosForUniqueWork(CallifyUpdateCheckWorker.UNIQUE_WORK_NAME).get()
        assertEquals(1, enqueued.size)
        assertEquals(WorkInfo.State.ENQUEUED, enqueued.first().state)

        // Disabling notifications cancels scheduled background check
        UpdateNotificationPrefs.setUpdateNotificationsEnabled(context, false)
        CallifyUpdateCheckWorker.schedule(context)
        val cancelled = wm.getWorkInfosForUniqueWork(CallifyUpdateCheckWorker.UNIQUE_WORK_NAME).get()
        assertTrue(cancelled.isEmpty() || cancelled.all { it.state == WorkInfo.State.CANCELLED })
    }

    @Test
    fun updateManager_supportsUpgradeFromV152ToV153() = runBlocking {
        val fakeTargetApk = File(context.cacheDir, "v153_target.bin").apply {
            writeBytes(ByteArray(4096) { (it * 7 % 256).toByte() })
        }
        val targetSha = CallifyUpdateCrypto.calculateSha256(fakeTargetApk)
        val manager = CallifyUpdateManager(
            context = context,
            manifestProvider = { null },
            currentVersionCodeOverride = 4,
            currentVersionNameOverride = "1.5.2",
            dispatcher = Dispatchers.Unconfined
        )
        assertEquals(4, manager.currentVersionCode)
        assertEquals("1.5.2", manager.currentVersionName)

        val parsed = manager.parseManifestMap(
            mapOf(
                "versionCode" to 5,
                "versionName" to "1.5.3",
                "title" to "Callify 1.5.3",
                "releaseDate" to "2026-12-26",
                "releaseNotes" to listOf("Update notification center", "Security fixes"),
                "fullApkUrl" to "https://releases.callify-app.org/v1.5.3/Callify_v1.5.3.apk",
                "fullApkSha256" to targetSha,
                "fullApkSizeBytes" to fakeTargetApk.length()
            )
        )
        assertNotNull(parsed)

        val checkMgr = CallifyUpdateManager(
            context = context,
            manifestProvider = { parsed },
            storageFreeSpaceProvider = { 500L * 1024L * 1024L },
            currentVersionCodeOverride = 4,
            currentVersionNameOverride = "1.5.2",
            dispatcher = Dispatchers.Unconfined
        )
        checkMgr.checkForUpdatesSuspend()
        val state = checkMgr.updateState.value
        assertTrue(state is UpdateState.Available)
        assertEquals(5, (state as UpdateState.Available).manifest.versionCode)

        // Placeholder manifest must be rejected
        assertEquals(
            null,
            manager.parseManifestMap(
                mapOf(
                    "versionCode" to 5,
                    "versionName" to "1.5.3",
                    "fullApkUrl" to "https://example.com/fake.apk",
                    "fullApkSha256" to targetSha,
                    "fullApkSizeBytes" to 1000L
                )
            )
        )
    }
}
