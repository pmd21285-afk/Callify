package com.example.util

import android.Manifest
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.CallRecord
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentChange
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.MetadataChanges

/**
 * Zero-cost Foreground Service that listens directly to Firestore `calls` for the signed-in user
 * when Firebase Cloud Functions are not deployed (Spark Plan).
 *
 * - Uses `remoteMessaging` foregroundServiceType on Android 14+ (no mic/camera prerequisite,
 *   no 6-hour dataSync timeout).
 * - Immediately stops on logout or when disabled in Settings.
 * - Deduplicates alerts via [CallifyAppState] & [CallifyRingerCoordinator] so foreground and
 *   background alerts never double-ring.
 */
class IncomingCallListenerService : Service() {

    private var authListener: FirebaseAuth.AuthStateListener? = null
    private var callsRegistration: ListenerRegistration? = null
    private var listeningUid: String? = null
    private var initialSnapshotProcessed: Boolean = false

    private val mainHandler = Handler(Looper.getMainLooper())
    private val activeRingingNotifs = mutableSetOf<String>()
    private val ringTimeouts = mutableMapOf<String, Runnable>()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            cleanupAllAndStop()
            return START_NOT_STICKY
        }

        val currentUser = try {
            Firebase.auth.currentUser
        } catch (_: Exception) {
            null
        }
        if (currentUser == null || !CallNotificationPrefs.isBackgroundListenerEnabled(this)) {
            cleanupAllAndStop()
            return START_NOT_STICKY
        }

        if (!promoteToForeground()) {
            cleanupAllAndStop()
            return START_NOT_STICKY
        }

        ensureAuthListener()
        attachCallsListenerIfNeeded(currentUser.uid)
        return START_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        Log.w(TAG, "Foreground service timeout triggered; stopping gracefully.")
        cleanupAllAndStop()
        super.onTimeout(startId, fgsType)
    }

    override fun onDestroy() {
        cleanupListenersAndAlerts()
        super.onDestroy()
    }

    private fun promoteToForeground(): Boolean {
        return try {
            CallifyNotifications.ensureChannels(this)
            val notification = CallifyNotifications.buildCallListenerNotification(this)
            val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_REMOTE_MESSAGING
            } else {
                0
            }
            ServiceCompat.startForeground(this, LISTENER_NOTIF_ID, notification, fgsType)
            true
        } catch (e: Exception) {
            Log.w(TAG, "Unable to promote IncomingCallListenerService to foreground: ${e.message}")
            false
        }
    }

    private fun ensureAuthListener() {
        if (authListener != null) return
        val listener = FirebaseAuth.AuthStateListener { auth ->
            val uid = auth.currentUser?.uid
            if (uid == null) {
                Log.i(TAG, "User signed out — stopping IncomingCallListenerService.")
                cleanupAllAndStop()
            } else if (uid != listeningUid) {
                attachCallsListenerIfNeeded(uid)
            }
        }
        authListener = listener
        try {
            Firebase.auth.addAuthStateListener(listener)
        } catch (_: Exception) {}
    }

    private fun attachCallsListenerIfNeeded(uid: String) {
        if (listeningUid == uid && callsRegistration != null) return
        detachCallsListener()

        val dbId = try {
            getString(R.string.firestore_database_id).trim()
        } catch (_: Exception) {
            ""
        }
        if (dbId.isBlank()) {
            cleanupAllAndStop()
            return
        }

        listeningUid = uid
        initialSnapshotProcessed = false

        val db = FirebaseFirestore.getInstance(dbId)
        callsRegistration = db.collection("calls")
            .whereArrayContains("participantUids", uid)
            .addSnapshotListener(MetadataChanges.EXCLUDE) { snapshot, error ->
                if (error != null) {
                    Log.w(TAG, "Calls listener error: ${error.message}")
                    return@addSnapshotListener
                }
                if (snapshot == null) return@addSnapshotListener

                val isInitial = !initialSnapshotProcessed
                initialSnapshotProcessed = true
                val settings = CallNotificationPrefs.readAlertSettings(this)
                val nowMs = System.currentTimeMillis()

                for (change in snapshot.documentChanges) {
                    val doc = change.document
                    val call = try {
                        doc.toObject(CallRecord::class.java).let {
                            if (it.id.isBlank()) it.copy(id = doc.id) else it
                        }
                    } catch (e: Exception) {
                        Log.w(TAG, "Skipping malformed call doc ${doc.id}: ${e.message}")
                        continue
                    }

                    if (change.type == DocumentChange.Type.REMOVED) {
                        clearCallAlert(call.id)
                        continue
                    }

                    when (
                        val decision = IncomingCallEvaluator.evaluate(
                            call = call,
                            currentUserId = uid,
                            activeCallId = CallifyAppState.activeCallId,
                            isAppForeground = CallifyAppState.isForeground,
                            settings = settings,
                            isInitialSnapshot = isInitial,
                            nowMillis = nowMs
                        )
                    ) {
                        is IncomingCallDecision.ShowAlert -> {
                            showIncomingAlert(decision, settings)
                        }
                        is IncomingCallDecision.ClearAlert -> {
                            clearCallAlert(decision.callId)
                        }
                        IncomingCallDecision.Ignore -> Unit
                    }
                }
            }
    }

    private fun showIncomingAlert(
        decision: IncomingCallDecision.ShowAlert,
        settings: CallAlertSettings
    ) {
        val callId = decision.callId
        activeRingingNotifs.add(callId)
        val isSilentNotif = settings.callRingtone == "Silent" || settings.callRingtone == "Vibrate Only"

        CallifyNotifications.showIncomingCallNotification(
            context = this,
            callerName = decision.callerName,
            callType = decision.callType,
            callId = callId,
            notificationId = callId.hashCode(),
            silent = isSilentNotif
        )

        scheduleRingTimeout(callId)
    }

    private fun scheduleRingTimeout(callId: String) {
        ringTimeouts.remove(callId)?.let { mainHandler.removeCallbacks(it) }
        val task = Runnable {
            clearCallAlert(callId)
        }
        ringTimeouts[callId] = task
        mainHandler.postDelayed(task, IncomingCallEvaluator.ACTIVE_RING_TIMEOUT_MS)
    }

    private fun clearCallAlert(callId: String) {
        if (callId.isBlank()) return
        ringTimeouts.remove(callId)?.let { mainHandler.removeCallbacks(it) }
        activeRingingNotifs.remove(callId)
        CallifyRingerCoordinator.stop(callId)
        // Always cancel any incoming call notification for this callId (whether posted by Service, FCM, or MainActivity)
        if (CallifyAppState.activeCallId != callId) {
            CallifyNotifications.cancelNotification(this, callId.hashCode())
        }
        CallifyAppState.clearCallNotified(callId)
    }

    private fun detachCallsListener() {
        callsRegistration?.remove()
        callsRegistration = null
        listeningUid = null
        initialSnapshotProcessed = false
    }

    private fun cleanupListenersAndAlerts() {
        detachCallsListener()
        authListener?.let { listener ->
            try {
                Firebase.auth.removeAuthStateListener(listener)
            } catch (_: Exception) {}
        }
        authListener = null

        ringTimeouts.values.forEach { mainHandler.removeCallbacks(it) }
        ringTimeouts.clear()

        val tracked = activeRingingNotifs.toList()
        activeRingingNotifs.clear()
        tracked.forEach { callId ->
            CallifyNotifications.cancelNotification(this, callId.hashCode())
            CallifyAppState.clearCallNotified(callId)
        }
        CallifyRingerCoordinator.stop()
    }

    private fun cleanupAllAndStop() {
        cleanupListenersAndAlerts()
        try {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        } catch (_: Exception) {}
        stopSelf()
    }

    companion object {
        private const val TAG = "CallifyIncomingSvc"
        private const val ACTION_START = "com.example.action.START_INCOMING_LISTENER"
        private const val ACTION_STOP = "com.example.action.STOP_INCOMING_LISTENER"
        const val LISTENER_NOTIF_ID = 41002

        fun hasNotificationPermission(context: Context): Boolean {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        }

        fun startIfPermitted(context: Context) {
            val appCtx = context.applicationContext
            val user = try {
                Firebase.auth.currentUser
            } catch (_: Exception) {
                null
            } ?: return

            if (!CallNotificationPrefs.isBackgroundListenerEnabled(appCtx)) return
            if (!hasNotificationPermission(appCtx)) return
            if (user.uid.isBlank()) return

            val intent = Intent(appCtx, IncomingCallListenerService::class.java).apply {
                action = ACTION_START
            }
            try {
                ContextCompat.startForegroundService(appCtx, intent)
            } catch (e: Exception) {
                Log.w(TAG, "Cannot start IncomingCallListenerService: ${e.message}")
            }
        }

        fun stop(context: Context) {
            val appCtx = context.applicationContext
            try {
                appCtx.stopService(Intent(appCtx, IncomingCallListenerService::class.java))
            } catch (_: Exception) {}
        }
    }
}
