package com.example.util

import android.os.Build
import android.util.Log
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

class CallifyMessagingService : FirebaseMessagingService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    companion object {
        private const val TAG = "CallifyFCM"
    }

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        val cleanToken = token.trim().take(300)
        if (cleanToken.length < 10) return

        val user = Firebase.auth.currentUser ?: return
        val context = applicationContext
        val deviceId = DeviceIdStore.getOrCreateDeviceId(context)

        scope.launch {
            try {
                val dbId = context.getString(R.string.firestore_database_id)
                if (dbId.isBlank()) return@launch
                val db = FirebaseFirestore.getInstance(dbId)
                val model = "${Build.MANUFACTURER} ${Build.MODEL}".trim().take(80)
                val payload = mapOf(
                    "deviceId" to deviceId,
                    "fcmToken" to cleanToken,
                    "platform" to "android",
                    "deviceModel" to model,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                db.collection("users").document(user.uid)
                    .collection("devices").document(deviceId)
                    .set(payload)
                    .await()
            } catch (e: Exception) {
                Log.w(TAG, "Failed to sync refreshed FCM token: ${e.message}")
            }
        }
    }

    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        super.onMessageReceived(remoteMessage)
        val data = remoteMessage.data
        if (data.isEmpty()) return

        // Security & logout safety: only deliver pushes for an authenticated Callify session
        val currentUser = Firebase.auth.currentUser ?: return
        val targetUidsRaw = data["targetUids"].orEmpty()
        if (targetUidsRaw.isNotBlank()) {
            val targets = targetUidsRaw.split(",").map { it.trim() }.filter { it.isNotEmpty() }
            if (targets.isNotEmpty() && currentUser.uid !in targets) {
                return
            }
        }

        val type = data["type"] ?: data["action"] ?: ""
        val context = applicationContext
        CallifyNotifications.ensureChannels(context)

        when (type) {
            "call", "incoming_call" -> {
                val callId = data["callId"] ?: data["id"] ?: return
                if (CallifyAppState.activeCallId == callId) return
                if (!CallifyAppState.markCallNotifiedIfNew(callId)) return

                // When app is foregrounded, MainActivity's Firestore listener manages the active UI & CallifyRingtonePlayer
                if (CallifyAppState.isForeground) return

                val callerName = data["callerName"] ?: data["title"] ?: "Callify User"
                val callType = data["callType"] ?: "voice"
                val notifId = callId.hashCode()

                CallifyNotifications.showIncomingCallNotification(
                    context = context,
                    callerName = callerName,
                    callType = callType,
                    callId = callId,
                    notificationId = notifId,
                    silent = false
                )
            }
            "call_ended" -> {
                val callId = data["callId"] ?: return
                CallifyNotifications.cancelNotification(context, callId.hashCode())
                CallifyAppState.clearCallNotified(callId)
            }
            "message", "chat_message" -> {
                val chatId = data["chatId"] ?: "chat_${System.currentTimeMillis()}"
                val messageId = data["messageId"] ?: data["eventId"] ?: ""
                if (messageId.isNotBlank() && !CallifyAppState.markMessageNotifiedIfNew(messageId)) {
                    return
                }
                if (CallifyAppState.isForeground && CallifyAppState.activeChatId == chatId) {
                    return
                }

                val chatTitle = data["chatTitle"]?.takeIf { it.isNotBlank() }
                    ?: data["senderName"]
                    ?: data["title"]
                    ?: "New Message"
                val senderName = data["senderName"].orEmpty()
                val rawText = data["text"] ?: data["body"] ?: "Sent a message"
                val body = if (data["chatType"] == "group" && senderName.isNotBlank()) {
                    "$senderName: $rawText"
                } else {
                    rawText
                }

                CallifyNotifications.showMessageNotification(
                    context = context,
                    title = chatTitle,
                    body = body,
                    notificationId = chatId.hashCode(),
                    silent = CallifyAppState.isForeground,
                    chatId = chatId
                )
            }
            "app_update", "update_available" -> {
                val versionCode = data["versionCode"]?.toIntOrNull() ?: 0
                val versionName = data["versionName"].orEmpty()
                val sizeLabel = data["sizeLabel"].orEmpty()
                val title = data["title"]?.takeIf { it.isNotBlank() }
                    ?: CallifyNotifications.UPDATE_NOTIFICATION_TITLE
                val body = data["body"]?.takeIf { it.isNotBlank() }
                    ?: CallifyNotifications.UPDATE_NOTIFICATION_BODY
                val installedCode = com.example.BuildConfig.VERSION_CODE
                if (versionCode > 0) {
                    CallifyNotifications.showUpdateAvailableNotification(
                        context = context,
                        versionCode = versionCode,
                        versionName = versionName,
                        sizeLabel = sizeLabel,
                        title = title,
                        body = body,
                        installedVersionCode = installedCode
                    )
                }
            }
            else -> {
                val title = remoteMessage.notification?.title ?: data["title"] ?: "Callify"
                val body = remoteMessage.notification?.body ?: data["body"] ?: "New notification"
                CallifyNotifications.showMessageNotification(
                    context = context,
                    title = title,
                    body = body,
                    notificationId = title.hashCode(),
                    silent = CallifyAppState.isForeground
                )
            }
        }
    }
}
