package com.example.util

import android.content.Context
import java.util.UUID

object DeviceIdStore {
    private const val PREFS_NAME = "callify_device_prefs"
    private const val KEY_DEVICE_ID = "device_id"

    @Synchronized
    fun getOrCreateDeviceId(context: Context): String {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val existing = prefs.getString(KEY_DEVICE_ID, null)?.trim()
        if (!existing.isNullOrBlank() && existing.matches(Regex("^[a-zA-Z0-9_\\-]{8,64}$"))) {
            return existing
        }
        val generated = "dev_${UUID.randomUUID().toString().replace("-", "")}".take(48)
        prefs.edit().putString(KEY_DEVICE_ID, generated).apply()
        return generated
    }
}

object CallifyAppState {
    @Volatile
    var isForeground: Boolean = false

    @Volatile
    var activeCallId: String? = null

    @Volatile
    var activeChatId: String? = null

    private val lock = Any()
    private val notifiedCallIds = LinkedHashSet<String>()
    private val notifiedMessageIds = LinkedHashSet<String>()

    fun markCallNotifiedIfNew(callId: String): Boolean {
        if (callId.isBlank()) return true
        synchronized(lock) {
            if (callId in notifiedCallIds) return false
            if (notifiedCallIds.size >= 100) {
                notifiedCallIds.iterator().let { if (it.hasNext()) { it.next(); it.remove() } }
            }
            notifiedCallIds.add(callId)
            return true
        }
    }

    fun clearCallNotified(callId: String) {
        if (callId.isBlank()) return
        synchronized(lock) {
            notifiedCallIds.remove(callId)
        }
    }

    fun markMessageNotifiedIfNew(messageKey: String): Boolean {
        if (messageKey.isBlank()) return true
        synchronized(lock) {
            if (messageKey in notifiedMessageIds) return false
            if (notifiedMessageIds.size >= 200) {
                notifiedMessageIds.iterator().let { if (it.hasNext()) { it.next(); it.remove() } }
            }
            notifiedMessageIds.add(messageKey)
            return true
        }
    }

    fun resetSession() {
        isForeground = false
        activeCallId = null
        activeChatId = null
        synchronized(lock) {
            notifiedCallIds.clear()
            notifiedMessageIds.clear()
        }
    }
}

data class CallAlertSettings(
    val backgroundListenerEnabled: Boolean = true,
    val callNotificationsEnabled: Boolean = true,
    val muteAllNotifications: Boolean = false,
    val callVibrationEnabled: Boolean = true,
    val callRingtone: String = "Callify Pulse"
)

/**
 * Lightweight SharedPreferences store so the background Foreground Service can read user
 * notification preferences at zero Firestore read quota cost.
 */
object CallNotificationPrefs {
    private const val PREFS_NAME = "callify_device_prefs"
    private const val KEY_BG_LISTENER_ENABLED = "bg_call_listener_enabled"
    private const val KEY_CALL_NOTIFS_ENABLED = "pref_call_notifs_enabled"
    private const val KEY_MUTE_ALL = "pref_mute_all"
    private const val KEY_CALL_VIBRATION = "pref_call_vibration"
    private const val KEY_CALL_RINGTONE = "pref_call_ringtone"

    fun isBackgroundListenerEnabled(context: Context): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_BG_LISTENER_ENABLED, true)
    }

    fun setBackgroundListenerEnabled(context: Context, enabled: Boolean) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putBoolean(KEY_BG_LISTENER_ENABLED, enabled).apply()
    }

    fun readAlertSettings(context: Context): CallAlertSettings {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return CallAlertSettings(
            backgroundListenerEnabled = prefs.getBoolean(KEY_BG_LISTENER_ENABLED, true),
            callNotificationsEnabled = prefs.getBoolean(KEY_CALL_NOTIFS_ENABLED, true),
            muteAllNotifications = prefs.getBoolean(KEY_MUTE_ALL, false),
            callVibrationEnabled = prefs.getBoolean(KEY_CALL_VIBRATION, true),
            callRingtone = prefs.getString(KEY_CALL_RINGTONE, "Callify Pulse")
                ?.takeIf { it.isNotBlank() } ?: "Callify Pulse"
        )
    }

    fun syncFromProfile(
        context: Context,
        callNotificationsEnabled: Boolean,
        muteAllNotifications: Boolean,
        callVibrationEnabled: Boolean,
        callRingtone: String
    ) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putBoolean(KEY_CALL_NOTIFS_ENABLED, callNotificationsEnabled)
            .putBoolean(KEY_MUTE_ALL, muteAllNotifications)
            .putBoolean(KEY_CALL_VIBRATION, callVibrationEnabled)
            .putString(KEY_CALL_RINGTONE, callRingtone.ifBlank { "Callify Pulse" })
            .apply()
    }
}

/**
 * Single process-wide ringtone coordinator shared by MainActivity,
 * IncomingCallListenerService, and CallActionReceiver to prevent duplicate rings.
 */
object CallifyRingerCoordinator {
    private val lock = Any()
    private var player: CallifyRingtonePlayer? = null
    @Volatile
    private var currentRingingCallId: String? = null

    fun startRingingIfNew(
        context: Context,
        callId: String,
        preset: String,
        vibrate: Boolean
    ) {
        if (callId.isBlank()) return
        synchronized(lock) {
            if (currentRingingCallId == callId) return
            val target = player ?: CallifyRingtonePlayer(context.applicationContext).also { player = it }
            currentRingingCallId = callId
            target.startCallRinging(preset, vibrate = vibrate)
        }
    }

    fun currentCallId(): String? = currentRingingCallId

    fun stop(callId: String? = null) {
        synchronized(lock) {
            if (callId != null && currentRingingCallId != null && currentRingingCallId != callId) {
                return
            }
            currentRingingCallId = null
            player?.stopRinging()
        }
    }
}

