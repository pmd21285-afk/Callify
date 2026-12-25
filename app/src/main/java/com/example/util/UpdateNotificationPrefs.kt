package com.example.util

import android.content.Context

/**
 * Local preference store for Callify Smart Update notifications.
 * Prevents duplicate alerts for the same versionCode, persists the user's
 * ON/OFF toggle, and tracks the last background update check timestamp.
 */
object UpdateNotificationPrefs {
    private const val PREFS_NAME = "callify_update_prefs"
    private const val KEY_NOTIFICATIONS_ENABLED = "update_notifications_enabled"
    private const val KEY_LAST_NOTIFIED_VERSION_CODE = "last_notified_version_code"
    private const val KEY_LAST_CHECKED_AT_MS = "last_checked_at_ms"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isUpdateNotificationsEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_NOTIFICATIONS_ENABLED, true)

    fun setUpdateNotificationsEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_NOTIFICATIONS_ENABLED, enabled).apply()
    }

    fun getLastNotifiedVersionCode(context: Context): Int =
        prefs(context).getInt(KEY_LAST_NOTIFIED_VERSION_CODE, 0)

    fun markVersionNotified(context: Context, versionCode: Int) {
        if (versionCode <= 0) return
        val current = getLastNotifiedVersionCode(context)
        if (versionCode > current) {
            prefs(context).edit().putInt(KEY_LAST_NOTIFIED_VERSION_CODE, versionCode).apply()
        }
    }

    /**
     * Pure helper deciding whether an update notification should be displayed.
     * Guarantees no duplicate alerts for the same version and honors the user toggle.
     */
    fun shouldNotifyForVersion(
        notificationsEnabled: Boolean,
        remoteVersionCode: Int,
        installedVersionCode: Int,
        lastNotifiedVersionCode: Int
    ): Boolean {
        if (!notificationsEnabled) return false
        if (remoteVersionCode <= installedVersionCode) return false
        return remoteVersionCode > lastNotifiedVersionCode
    }

    fun shouldNotifyForVersion(
        context: Context,
        remoteVersionCode: Int,
        installedVersionCode: Int
    ): Boolean {
        return shouldNotifyForVersion(
            notificationsEnabled = isUpdateNotificationsEnabled(context),
            remoteVersionCode = remoteVersionCode,
            installedVersionCode = installedVersionCode,
            lastNotifiedVersionCode = getLastNotifiedVersionCode(context)
        )
    }

    fun getLastCheckedAtMs(context: Context): Long =
        prefs(context).getLong(KEY_LAST_CHECKED_AT_MS, 0L)

    fun setLastCheckedAtMs(context: Context, timestampMs: Long) {
        prefs(context).edit().putLong(KEY_LAST_CHECKED_AT_MS, timestampMs).apply()
    }

    fun clearForTests(context: Context) {
        prefs(context).edit().clear().commit()
    }
}
