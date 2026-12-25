package com.example.util

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.google.firebase.FirebaseApp
import java.util.concurrent.TimeUnit

/**
 * Zero-Budget WorkManager task that periodically checks Firestore `app_updates/latest`
 * (1 read per cycle when connected) and posts a duplicate-free update notification.
 *
 * NOTE: On Android 10+, WorkManager runs while the app is in background or closed from Recents,
 * subject to Doze / OEM battery optimization. It CANNOT run if the user manually Force-Stops
 * the app until the user opens Callify again.
 */
class CallifyUpdateCheckWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val context = applicationContext
        if (!UpdateNotificationPrefs.isUpdateNotificationsEnabled(context)) {
            return Result.success()
        }

        return try {
            if (FirebaseApp.getApps(context).isEmpty()) {
                runCatching { FirebaseApp.initializeApp(context) }
            }
            val manager = CallifyUpdateManager(context)
            manager.checkForUpdatesSuspend()
            UpdateNotificationPrefs.setLastCheckedAtMs(context, System.currentTimeMillis())

            val state = manager.updateState.value
            if (state is UpdateState.Available) {
                CallifyNotifications.showUpdateAvailableNotification(
                    context = context,
                    manifest = state.manifest,
                    installedVersionCode = manager.currentVersionCode
                )
            }
            Result.success()
        } catch (e: Exception) {
            Log.w(TAG, "Background update check failed: ${e.message}")
            Result.retry()
        }
    }

    companion object {
        private const val TAG = "CallifyUpdateWorker"
        const val UNIQUE_WORK_NAME = "callify_smart_update_check"
        const val DEFAULT_INTERVAL_HOURS = 12L

        fun schedule(context: Context, intervalHours: Long = DEFAULT_INTERVAL_HOURS) {
            if (!UpdateNotificationPrefs.isUpdateNotificationsEnabled(context)) {
                cancel(context)
                return
            }
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = PeriodicWorkRequestBuilder<CallifyUpdateCheckWorker>(
                intervalHours.coerceAtLeast(1L), TimeUnit.HOURS
            )
                .setConstraints(constraints)
                .build()
            runCatching {
                WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                    UNIQUE_WORK_NAME,
                    ExistingPeriodicWorkPolicy.KEEP,
                    request
                )
            }.onFailure {
                Log.w(TAG, "Could not schedule periodic update check: ${it.message}")
            }
        }

        fun cancel(context: Context) {
            runCatching {
                WorkManager.getInstance(context.applicationContext).cancelUniqueWork(UNIQUE_WORK_NAME)
            }.onFailure {
                Log.w(TAG, "Could not cancel periodic update check: ${it.message}")
            }
        }
    }
}
