package com.example.util

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.Ringtone
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log

class CallifyRingtonePlayer(private val context: Context) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val handler = Handler(Looper.getMainLooper())
    private var mediaPlayer: MediaPlayer? = null
    private var fallbackRingtone: Ringtone? = null
    private var ringbackToneGenerator: ToneGenerator? = null
    private var stopRunnable: Runnable? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    private var isRingingNow: Boolean = false

    private companion object {
        const val TAG = "CallifyRinger"
    }

    private fun vibrator(): Vibrator? = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    } catch (_: Exception) {
        null
    }

    fun resolveRingtoneUri(preset: String): Uri? = when (preset) {
        "Silent", "Vibrate Only" -> null
        "Soft Chime" -> RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
        "Classic Ring" -> RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        else -> RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
    }

    private fun requestRingtoneFocus() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
                    .setAudioAttributes(attrs)
                    .setWillPauseWhenDucked(false)
                    .build()
                audioFocusRequest = req
                audioManager.requestAudioFocus(req)
            } else {
                @Suppress("DEPRECATION")
                audioManager.requestAudioFocus(
                    null,
                    AudioManager.STREAM_RING,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "AudioFocus request failed: ${e.message}")
        }
    }

    private fun abandonRingtoneFocus() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                audioFocusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
                audioFocusRequest = null
            } else {
                @Suppress("DEPRECATION")
                audioManager.abandonAudioFocus(null)
            }
        } catch (_: Exception) {}
    }

    fun startCallRinging(preset: String, vibrate: Boolean = true) {
        stopRinging()
        if (preset == "Silent") return
        isRingingNow = true

        // Ensure a prior WebRTC call didn't leave audio stuck in earpiece communication mode
        try {
            if (audioManager.mode == AudioManager.MODE_IN_COMMUNICATION) {
                audioManager.mode = AudioManager.MODE_NORMAL
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                audioManager.clearCommunicationDevice()
            } else {
                @Suppress("DEPRECATION")
                audioManager.isSpeakerphoneOn = false
            }
        } catch (_: Exception) {}

        if (vibrate) {
            try {
                val vib = vibrator()
                if (vib?.hasVibrator() == true) {
                    val pattern = longArrayOf(0, 600, 400, 600, 1000)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        val vibAttrs = AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                        @Suppress("DEPRECATION")
                        vib.vibrate(VibrationEffect.createWaveform(pattern, 0), vibAttrs)
                    } else {
                        @Suppress("DEPRECATION")
                        vib.vibrate(pattern, 0)
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Vibration failed: ${e.message}")
            }
        }

        val uri = resolveRingtoneUri(preset) ?: return
        requestRingtoneFocus()
        playUri(uri, loop = true, usage = AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
    }

    fun previewTone(preset: String, durationMs: Long = 2600L) {
        stopRinging()
        if (preset == "Silent") return
        if (preset == "Vibrate Only") {
            vibrateOnce(300L)
            return
        }
        val uri = resolveRingtoneUri(preset) ?: return
        requestRingtoneFocus()
        playUri(uri, loop = false, usage = AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
        val stop = Runnable { stopRinging() }
        stopRunnable = stop
        handler.postDelayed(stop, durationMs)
    }

    fun playMessageTone(preset: String, vibrate: Boolean = true) {
        if (preset == "Silent") return
        if (vibrate) vibrateOnce(140L)
        if (preset == "Vibrate Only") return
        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION) ?: return
        try {
            val ringtone = RingtoneManager.getRingtone(appContext, uri)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                ringtone?.isLooping = false
            }
            ringtone?.audioAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            ringtone?.play()
        } catch (_: Exception) {
        }
    }

    private fun playUri(uri: Uri, loop: Boolean, usage: Int) {
        val attrs = AudioAttributes.Builder()
            .setUsage(usage)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        try {
            val mp = MediaPlayer().apply {
                setAudioAttributes(attrs)
                setDataSource(appContext, uri)
                isLooping = loop
                setOnErrorListener { _, what, extra ->
                    Log.w(TAG, "MediaPlayer error ($what, $extra) — trying Ringtone fallback")
                    playRingtoneFallback(uri, loop, attrs)
                    true
                }
                setOnCompletionListener {
                    if (!loop) {
                        stopRinging()
                    }
                }
                prepare()
                start()
            }
            mediaPlayer = mp
        } catch (e: Exception) {
            Log.w(TAG, "MediaPlayer failed for $uri: ${e.message} — using Ringtone fallback")
            playRingtoneFallback(uri, loop, attrs)
        }
    }

    private fun playRingtoneFallback(uri: Uri, loop: Boolean, attrs: AudioAttributes) {
        val candidates = listOfNotNull(
            uri,
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
        ).distinct()
        for (candidate in candidates) {
            try {
                val r = RingtoneManager.getRingtone(appContext, candidate) ?: continue
                r.audioAttributes = attrs
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    r.isLooping = loop
                }
                r.play()
                fallbackRingtone = r
                return
            } catch (e: Exception) {
                Log.w(TAG, "Ringtone fallback failed for $candidate: ${e.message}")
            }
        }
    }

    private fun vibrateOnce(ms: Long) {
        try {
            val vib = vibrator() ?: return
            if (!vib.hasVibrator()) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vib.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(ms)
            }
        } catch (_: Exception) {
        }
    }

    private var ringbackActive: Boolean = false
    private var ringbackSpeakerMode: Boolean? = null

    fun startRingbackTone(speaker: Boolean = false) {
        if (ringbackActive && ringbackToneGenerator != null && ringbackSpeakerMode == speaker) {
            return
        }
        stopRingbackTone()
        val stream = if (speaker) AudioManager.STREAM_MUSIC else AudioManager.STREAM_VOICE_CALL
        try {
            val tg = ToneGenerator(stream, 75)
            ringbackToneGenerator = tg
            ringbackActive = true
            ringbackSpeakerMode = speaker
            tg.startTone(ToneGenerator.TONE_SUP_RINGTONE)
        } catch (e: Exception) {
            Log.w(TAG, "ToneGenerator failed on stream $stream: ${e.message} — trying fallback stream")
            try {
                val fallbackStream = if (speaker) AudioManager.STREAM_VOICE_CALL else AudioManager.STREAM_MUSIC
                val tg = ToneGenerator(fallbackStream, 75)
                ringbackToneGenerator = tg
                ringbackActive = true
                ringbackSpeakerMode = speaker
                tg.startTone(ToneGenerator.TONE_SUP_RINGTONE)
            } catch (e2: Exception) {
                Log.w(TAG, "ToneGenerator fallback failed: ${e2.message}")
            }
        }
    }

    fun stopRingbackTone() {
        ringbackActive = false
        ringbackSpeakerMode = null
        try {
            ringbackToneGenerator?.stopTone()
            ringbackToneGenerator?.release()
        } catch (_: Exception) {
        } finally {
            ringbackToneGenerator = null
        }
    }

    fun stopRinging() {
        stopRingbackTone()
        isRingingNow = false
        stopRunnable?.let { handler.removeCallbacks(it) }
        stopRunnable = null
        try {
            mediaPlayer?.let { mp ->
                if (mp.isPlaying) mp.stop()
                mp.release()
            }
        } catch (_: Exception) {
        } finally {
            mediaPlayer = null
        }
        try {
            fallbackRingtone?.let { r ->
                if (r.isPlaying) r.stop()
            }
        } catch (_: Exception) {
        } finally {
            fallbackRingtone = null
        }
        try {
            vibrator()?.cancel()
        } catch (_: Exception) {
        }
        abandonRingtoneFocus()
    }
}
