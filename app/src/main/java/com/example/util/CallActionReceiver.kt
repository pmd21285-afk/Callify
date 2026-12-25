package com.example.util

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.R
import com.example.data.ActiveCallSessionManager
import com.example.data.CallifyRepository
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Handles background notification Decline and ongoing End Call actions immediately
 * without requiring MainActivity to be brought to the foreground.
 */
class CallActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != ACTION_DECLINE_CALL_BROADCAST && action != ACTION_END_CALL_BROADCAST) return
        val callId = intent.getStringExtra(CallifyNotifications.EXTRA_CALL_ID)?.trim().orEmpty()
        if (callId.isBlank()) return

        val appContext = context.applicationContext
        val isDecline = action == ACTION_DECLINE_CALL_BROADCAST

        // Capture final duration BEFORE releasing session
        val sessionState = ActiveCallSessionManager.state.value
        val finalDuration = if (sessionState.activeCallId == callId) sessionState.durationSeconds else 0L
        val endStatus = when {
            isDecline -> "rejected"
            sessionState.activeCallId == callId && sessionState.isCaller && !sessionState.rtcState.iceConnected -> "missed"
            else -> "ended"
        }

        CallifyRingerCoordinator.stop(callId)
        CallifyNotifications.cancelNotification(appContext, callId.hashCode())
        CallifyAppState.clearCallNotified(callId)
        ActiveCallSessionManager.releaseIfMatching(appContext, callId)
        CallForegroundService.stop(appContext)

        val user = try {
            Firebase.auth.currentUser
        } catch (_: Exception) {
            null
        } ?: return

        val dbId = try {
            appContext.getString(R.string.firestore_database_id).trim()
        } catch (_: Exception) {
            ""
        }
        if (dbId.isBlank()) return

        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val db = FirebaseFirestore.getInstance(dbId)
                CallifyRepository(db).endOrRejectCall(callId, endStatus, finalDuration)
                Log.d(TAG, "Action=$action status=$endStatus dur=$finalDuration call=$callId uid=${user.uid}")
            } catch (e: Exception) {
                Log.w(TAG, "Failed to update call=$callId ($endStatus): ${e.message}")
            } finally {
                try {
                    pendingResult.finish()
                } catch (_: Exception) {}
            }
        }
    }

    companion object {
        private const val TAG = "CallifyCallAction"
        const val ACTION_DECLINE_CALL_BROADCAST = "com.example.action.DECLINE_INCOMING_CALL"
        const val ACTION_END_CALL_BROADCAST = "com.example.action.END_ACTIVE_CALL"
    }
}
