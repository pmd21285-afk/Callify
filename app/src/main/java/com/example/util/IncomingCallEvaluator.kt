package com.example.util

import com.example.data.CallRecord

sealed class IncomingCallDecision {
    data class ShowAlert(
        val callId: String,
        val callerName: String,
        val callType: String
    ) : IncomingCallDecision()

    data class ClearAlert(val callId: String) : IncomingCallDecision()

    data object Ignore : IncomingCallDecision()
}

/**
 * Pure decision logic for the zero-cost Foreground Incoming Call Listener.
 * Prevents duplicate rings, stale historical call triggers, unauthorized caller alerts,
 * and cleans up notifications/ringtones as soon as a call ends or is answered.
 */
object IncomingCallEvaluator {
    const val INITIAL_RING_MAX_AGE_MS = 90_000L
    const val ACTIVE_RING_TIMEOUT_MS = 65_000L

    fun evaluate(
        call: CallRecord,
        currentUserId: String,
        activeCallId: String?,
        isAppForeground: Boolean,
        settings: CallAlertSettings,
        isInitialSnapshot: Boolean,
        nowMillis: Long,
        markCallNotifiedIfNew: (String) -> Boolean = { CallifyAppState.markCallNotifiedIfNew(it) }
    ): IncomingCallDecision {
        val callId = call.id.trim()
        if (callId.isBlank() || currentUserId.isBlank()) return IncomingCallDecision.Ignore

        // Security guard: ignore calls where current user is not an active participant
        if (currentUserId !in call.participantUids || currentUserId in call.deletedBy) {
            return IncomingCallDecision.ClearAlert(callId)
        }

        // Never ring for our own outgoing call
        if (call.callerId == currentUserId) {
            return IncomingCallDecision.Ignore
        }

        // Call answered, ended, missed, rejected, or already active in UI -> clean up alert
        if (call.status != "ringing" || callId == activeCallId) {
            return IncomingCallDecision.ClearAlert(callId)
        }

        // Respect notification preferences
        if (settings.muteAllNotifications || !settings.callNotificationsEnabled) {
            return IncomingCallDecision.Ignore
        }

        // When MainActivity is visible in foreground, MainActivity handles UI + CallifyRingerCoordinator
        if (isAppForeground) {
            return IncomingCallDecision.Ignore
        }

        // On initial listener attach, skip stale ringing records older than 90s
        if (isInitialSnapshot) {
            val createdMs = call.createdAt?.toDate()?.time
            if (createdMs == null || (nowMillis - createdMs) > INITIAL_RING_MAX_AGE_MS) {
                return IncomingCallDecision.Ignore
            }
        }

        // Deduplicate across FCM / Foreground / Background listener
        if (!markCallNotifiedIfNew(callId)) {
            return IncomingCallDecision.Ignore
        }

        return IncomingCallDecision.ShowAlert(
            callId = callId,
            callerName = call.callerName.ifBlank { "Callify User" },
            callType = call.callType.ifBlank { "voice" }
        )
    }
}
