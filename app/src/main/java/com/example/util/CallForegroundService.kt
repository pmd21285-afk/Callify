package com.example.util

import android.Manifest
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat

/**
 * Keeps active 1-to-1 and group voice/video calls alive when the user minimizes Callify,
 * presses Home, switches apps, or locks the screen, complying with Android 14+ foreground service types.
 */
class CallForegroundService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopForegroundCompat()
            stopSelf()
            return START_NOT_STICKY
        }

        val callerName = intent?.getStringExtra(EXTRA_CALLER_NAME).orEmpty().ifBlank { "Callify Call" }
        val isVideo = intent?.getBooleanExtra(EXTRA_IS_VIDEO, false) == true
        val isScreenShare = intent?.getBooleanExtra(EXTRA_IS_SCREEN_SHARE, false) == true
        val callId = intent?.getStringExtra(EXTRA_CALL_ID).orEmpty()
        val statusLabel = intent?.getStringExtra(EXTRA_STATUS_LABEL).orEmpty()
        val connectedAtMs = intent?.getLongExtra(EXTRA_CONNECTED_AT_MS, 0L) ?: 0L

        val hasMic = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        val hasCamera = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED

        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            var type = 0
            if (hasMic) type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            if (isVideo && hasCamera) type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
            if (isScreenShare && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            }
            type
        } else {
            0
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && fgsType == 0) {
            Log.w(TAG, "Skipping foreground service start: no mic/camera runtime permission granted.")
            stopSelf()
            return START_NOT_STICKY
        }

        CallifyNotifications.ensureChannels(this)
        val notification = CallifyNotifications.buildActiveCallNotification(
            context = this,
            callerName = callerName,
            isVideo = isVideo,
            callId = callId,
            statusLabel = statusLabel,
            connectedAtMs = connectedAtMs
        )

        try {
            ServiceCompat.startForeground(this, ACTIVE_CALL_NOTIF_ID, notification, fgsType)
        } catch (e: Exception) {
            Log.w(TAG, "Could not start CallForegroundService with type=$fgsType: ${e.message}")
            // Fallback without mediaProjection/camera if system rejected optional type
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && hasMic && fgsType != ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE) {
                try {
                    ServiceCompat.startForeground(
                        this,
                        ACTIVE_CALL_NOTIF_ID,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                    )
                } catch (e2: Exception) {
                    Log.w(TAG, "Fallback mic FGS failed: ${e2.message}")
                    stopSelf()
                }
            } else {
                stopSelf()
            }
        }

        return START_NOT_STICKY
    }

    override fun onDestroy() {
        stopForegroundCompat()
        super.onDestroy()
    }

    private fun stopForegroundCompat() {
        try {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        } catch (_: Exception) {}
    }

    companion object {
        private const val TAG = "CallifyCallFGS"
        private const val ACTION_START = "com.example.action.START_CALL_FGS"
        private const val ACTION_STOP = "com.example.action.STOP_CALL_FGS"
        private const val EXTRA_CALLER_NAME = "extra_caller_name"
        private const val EXTRA_IS_VIDEO = "extra_is_video"
        private const val EXTRA_IS_SCREEN_SHARE = "extra_is_screen_share"
        private const val EXTRA_CALL_ID = "extra_call_id"
        private const val EXTRA_STATUS_LABEL = "extra_status_label"
        private const val EXTRA_CONNECTED_AT_MS = "extra_connected_at_ms"
        const val ACTIVE_CALL_NOTIF_ID = 41001

        fun start(
            context: Context,
            callId: String,
            callerName: String,
            isVideo: Boolean,
            statusLabel: String = "",
            connectedAtMs: Long = 0L,
            isScreenShare: Boolean = false
        ) {
            val intent = Intent(context, CallForegroundService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_CALL_ID, callId)
                putExtra(EXTRA_CALLER_NAME, callerName)
                putExtra(EXTRA_IS_VIDEO, isVideo)
                putExtra(EXTRA_STATUS_LABEL, statusLabel)
                putExtra(EXTRA_CONNECTED_AT_MS, connectedAtMs)
                putExtra(EXTRA_IS_SCREEN_SHARE, isScreenShare)
            }
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (e: Exception) {
                Log.w(TAG, "Failed to request CallForegroundService start: ${e.message}")
            }
        }

        fun stop(context: Context) {
            try {
                context.stopService(Intent(context, CallForegroundService::class.java))
            } catch (_: Exception) {}
        }
    }
}
