package com.example.util

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

object CallifyNotifications {
    private const val CHANNEL_MESSAGES = "callify_messages_v2"
    private const val CHANNEL_CALLS = "callify_calls_v3"
    private const val CHANNEL_ACTIVE_CALL = "callify_active_call_v1"
    private const val CHANNEL_CALL_LISTENER = "callify_call_listener_v1"
    private const val CHANNEL_UPDATES = "callify_updates_v1"

    const val EXTRA_CALL_ID = "extra_callify_call_id"
    const val EXTRA_CALL_ACTION = "extra_callify_call_action"
    const val EXTRA_CHAT_ID = "extra_callify_chat_id"
    const val EXTRA_OPEN_SMART_UPDATE = "extra_callify_open_smart_update"
    const val ACTION_OPEN_CALL = "open"
    const val ACTION_ACCEPT_CALL = "accept"
    const val ACTION_DECLINE_CALL = "decline"

    const val UPDATE_NOTIFICATION_ID = 42001
    const val UPDATE_NOTIFICATION_TITLE = "CALLIFY UPDATE AVAILABLE"
    const val UPDATE_NOTIFICATION_BODY =
        "A new version of Callify is available!\nUpdate now to enjoy the latest features and improvements."

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            val msgSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val msgAudioAttrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val msgChannel = NotificationChannel(
                CHANNEL_MESSAGES,
                "Callify Messages",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Alerts and sounds for new direct and group messages"
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 140, 80, 140)
                setSound(msgSound, msgAudioAttrs)
            }

            val callSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val callAudioAttrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val callChannel = NotificationChannel(
                CHANNEL_CALLS,
                "Callify Incoming Calls",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Full-screen incoming voice and video call alerts with ringtone"
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 600, 400, 600, 1000)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setBypassDnd(true)
                if (callSound != null) {
                    setSound(callSound, callAudioAttrs)
                }
            }

            val activeCallChannel = NotificationChannel(
                CHANNEL_ACTIVE_CALL,
                "Callify Ongoing Call",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows an ongoing status while a Callify voice or video call is active"
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setShowBadge(false)
            }

            val callListenerChannel = NotificationChannel(
                CHANNEL_CALL_LISTENER,
                "Callify Call Listener",
                NotificationManager.IMPORTANCE_MIN
            ).apply {
                description = "Keeps incoming call detection active in background with minimal battery usage"
                setSound(null, null)
                enableVibration(false)
                setShowBadge(false)
                lockscreenVisibility = Notification.VISIBILITY_SECRET
            }

            val updatesChannel = NotificationChannel(
                CHANNEL_UPDATES,
                "Callify App Updates",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Alerts when a new verified version of Callify is ready to install"
                enableVibration(true)
                setShowBadge(true)
            }

            nm.createNotificationChannel(msgChannel)
            nm.createNotificationChannel(callChannel)
            nm.createNotificationChannel(activeCallChannel)
            nm.createNotificationChannel(callListenerChannel)
            nm.createNotificationChannel(updatesChannel)
        }
    }

    private fun canNotify(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun launchIntent(context: Context, requestCode: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun callActionIntent(
        context: Context,
        requestCode: Int,
        callId: String,
        action: String
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
            putExtra(EXTRA_CALL_ID, callId)
            putExtra(EXTRA_CALL_ACTION, action)
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun callDeclineBroadcastIntent(
        context: Context,
        requestCode: Int,
        callId: String
    ): PendingIntent {
        val intent = Intent(context, CallActionReceiver::class.java).apply {
            action = CallActionReceiver.ACTION_DECLINE_CALL_BROADCAST
            putExtra(EXTRA_CALL_ID, callId)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun callEndBroadcastIntent(
        context: Context,
        requestCode: Int,
        callId: String
    ): PendingIntent {
        val intent = Intent(context, CallActionReceiver::class.java).apply {
            action = CallActionReceiver.ACTION_END_CALL_BROADCAST
            putExtra(EXTRA_CALL_ID, callId)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun chatLaunchIntent(context: Context, requestCode: Int, chatId: String): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
            if (chatId.isNotBlank()) {
                putExtra(EXTRA_CHAT_ID, chatId)
            }
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun showMessageNotification(
        context: Context,
        title: String,
        body: String,
        notificationId: Int,
        silent: Boolean = false,
        chatId: String = ""
    ) {
        if (!canNotify(context)) return
        ensureChannels(context)
        val contentIntent = if (chatId.isNotBlank()) {
            chatLaunchIntent(context, notificationId, chatId)
        } else {
            launchIntent(context, notificationId)
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_MESSAGES)
            .setSmallIcon(R.drawable.ic_stat_callify)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setContentIntent(contentIntent)
            .setSilent(silent)
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
        } catch (_: SecurityException) {
        }
    }

    fun showIncomingCallNotification(
        context: Context,
        callerName: String,
        callType: String,
        callId: String = "",
        notificationId: Int,
        silent: Boolean = false
    ) {
        if (!canNotify(context)) return
        ensureChannels(context)
        val label = if (callType.contains("video")) "Incoming video call" else "Incoming voice call"
        val openIntent = if (callId.isNotBlank()) {
            callActionIntent(context, notificationId, callId, ACTION_OPEN_CALL)
        } else {
            launchIntent(context, notificationId)
        }

        val builder = NotificationCompat.Builder(context, CHANNEL_CALLS)
            .setSmallIcon(R.drawable.ic_stat_callify)
            .setContentTitle(label)
            .setContentText(callerName)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openIntent)
            .setOngoing(callId.isNotBlank())
            .setAutoCancel(callId.isBlank())
            .setSilent(silent)
            .setOnlyAlertOnce(true)

        if (callId.isNotBlank()) {
            val acceptIntent = callActionIntent(context, notificationId + 1, callId, ACTION_ACCEPT_CALL)
            val declineIntent = callDeclineBroadcastIntent(context, notificationId + 2, callId)
            builder
                .setFullScreenIntent(openIntent, true)
                .addAction(0, "Decline", declineIntent)
                .addAction(0, "Accept", acceptIntent)
        }

        val notification = builder.build().apply {
            if (!silent && callId.isNotBlank()) {
                flags = flags or Notification.FLAG_INSISTENT
            }
        }
        try {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
        } catch (_: SecurityException) {
        }
    }

    fun buildActiveCallNotification(
        context: Context,
        callerName: String,
        isVideo: Boolean,
        callId: String,
        statusLabel: String = "",
        connectedAtMs: Long = 0L
    ): Notification {
        ensureChannels(context)
        val label = statusLabel.ifBlank {
            if (isVideo) "Ongoing video call" else "Ongoing voice call"
        }
        val contentIntent = callActionIntent(context, callId.hashCode(), callId, ACTION_OPEN_CALL)
        val endIntent = callEndBroadcastIntent(context, callId.hashCode() + 7, callId)
        return NotificationCompat.Builder(context, CHANNEL_ACTIVE_CALL)
            .setSmallIcon(R.drawable.ic_stat_callify)
            .setContentTitle(callerName.ifBlank { "Callify Call" })
            .setContentText(label)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(contentIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(connectedAtMs > 0L)
            .apply {
                if (connectedAtMs > 0L) {
                    setWhen(connectedAtMs)
                    setUsesChronometer(true)
                }
            }
            .addAction(0, "End", endIntent)
            .build()
    }

    fun buildCallListenerNotification(context: Context): Notification {
        ensureChannels(context)
        val openIntent = launchIntent(context, 41002)
        return NotificationCompat.Builder(context, CHANNEL_CALL_LISTENER)
            .setSmallIcon(R.drawable.ic_stat_callify)
            .setContentTitle("Callify Ready")
            .setContentText("Listening for incoming voice & video calls")
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setVisibility(NotificationCompat.VISIBILITY_SECRET)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setSilent(true)
            .setShowWhen(false)
            .build()
    }

    fun buildUpdateLaunchIntent(
        context: Context,
        requestCode: Int = UPDATE_NOTIFICATION_ID
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
            putExtra(EXTRA_OPEN_SMART_UPDATE, true)
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /**
     * Posts a duplicate-free Smart Update notification opening Smart Update Center on tap.
     * Returns true only when a notification was actually posted.
     */
    fun showUpdateAvailableNotification(
        context: Context,
        versionCode: Int,
        versionName: String,
        sizeLabel: String = "",
        title: String = UPDATE_NOTIFICATION_TITLE,
        body: String = UPDATE_NOTIFICATION_BODY,
        installedVersionCode: Int = com.example.BuildConfig.VERSION_CODE,
        force: Boolean = false
    ): Boolean {
        if (!force && !UpdateNotificationPrefs.shouldNotifyForVersion(context, versionCode, installedVersionCode)) {
            return false
        }
        if (!canNotify(context)) return false
        ensureChannels(context)

        val metaSuffix = buildString {
            if (versionName.isNotBlank()) append("v").append(versionName.removePrefix("v"))
            if (sizeLabel.isNotBlank()) {
                if (isNotEmpty()) append(" • ")
                append(sizeLabel)
            }
        }
        val expandedBody = if (metaSuffix.isNotBlank()) "$body\n($metaSuffix)" else body
        val contentIntent = buildUpdateLaunchIntent(context, UPDATE_NOTIFICATION_ID)

        val notification = NotificationCompat.Builder(context, CHANNEL_UPDATES)
            .setSmallIcon(R.drawable.ic_stat_callify)
            .setContentTitle(title.ifBlank { UPDATE_NOTIFICATION_TITLE })
            .setContentText(body.replace("\n", " "))
            .setStyle(NotificationCompat.BigTextStyle().bigText(expandedBody))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            .setContentIntent(contentIntent)
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .build()

        return try {
            NotificationManagerCompat.from(context).notify(UPDATE_NOTIFICATION_ID, notification)
            if (versionCode > 0) {
                UpdateNotificationPrefs.markVersionNotified(context, versionCode)
            }
            true
        } catch (_: SecurityException) {
            false
        }
    }

    fun showUpdateAvailableNotification(
        context: Context,
        manifest: UpdateManifest,
        installedVersionCode: Int,
        force: Boolean = false
    ): Boolean {
        val manager = CallifyUpdateManager(context)
        val delta = manifest.deltaUpdates.firstOrNull {
            CallifyUpdateManager.isUsableDelta(it, installedVersionCode, manifest)
        }
        val sizeBytes = delta?.patchSizeBytes ?: manifest.fullApkSizeBytes
        val sizeLabel = if (sizeBytes > 0L) manager.formatBytes(sizeBytes) else ""
        return showUpdateAvailableNotification(
            context = context,
            versionCode = manifest.versionCode,
            versionName = manifest.versionName,
            sizeLabel = sizeLabel,
            installedVersionCode = installedVersionCode,
            force = force
        )
    }

    fun cancelNotification(context: Context, notificationId: Int) {
        try {
            NotificationManagerCompat.from(context).cancel(notificationId)
        } catch (_: SecurityException) {
        }
    }
}
