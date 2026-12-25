package com.example.util

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.util.Log
import java.io.File

class CallifyAudioRecorder(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var currentFile: File? = null
    private var segmentStartMs: Long = 0L
    private var accumulatedMs: Long = 0L
    var isPaused: Boolean = false
        private set

    private companion object {
        const val TAG = "CallifyRecorder"
    }

    fun startRecording(): File? {
        cancelRecording()
        val output = File(context.cacheDir, "callify_voice_${System.currentTimeMillis()}.m4a")
        return try {
            val rec = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            rec.setAudioSource(MediaRecorder.AudioSource.MIC)
            rec.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            rec.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            rec.setAudioEncodingBitRate(64000)
            rec.setAudioSamplingRate(22050)
            rec.setOutputFile(output.absolutePath)
            rec.prepare()
            rec.start()
            recorder = rec
            currentFile = output
            accumulatedMs = 0L
            segmentStartMs = System.currentTimeMillis()
            isPaused = false
            output
        } catch (e: Exception) {
            Log.w(TAG, "Failed to start voice recording: ${e.message}")
            releaseRecorder()
            try { output.delete() } catch (_: Exception) {}
            null
        }
    }

    fun canPauseResume(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N

    fun pauseRecording(): Boolean {
        val rec = recorder ?: return false
        if (isPaused || Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return false
        return try {
            rec.pause()
            accumulatedMs += (System.currentTimeMillis() - segmentStartMs).coerceAtLeast(0L)
            isPaused = true
            true
        } catch (e: Exception) {
            Log.w(TAG, "Pause recording failed: ${e.message}")
            false
        }
    }

    fun resumeRecording(): Boolean {
        val rec = recorder ?: return false
        if (!isPaused || Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return false
        return try {
            rec.resume()
            segmentStartMs = System.currentTimeMillis()
            isPaused = false
            true
        } catch (e: Exception) {
            Log.w(TAG, "Resume recording failed: ${e.message}")
            false
        }
    }

    fun elapsedMs(): Long {
        if (recorder == null) return 0L
        return if (isPaused) {
            accumulatedMs
        } else {
            accumulatedMs + (System.currentTimeMillis() - segmentStartMs).coerceAtLeast(0L)
        }
    }

    /** Returns normalized mic amplitude in [0.08f, 1.0f] for live waveform bars. */
    fun amplitudeNormalized(): Float {
        if (recorder == null || isPaused) return 0.12f
        return try {
            val raw = recorder?.maxAmplitude ?: 0
            (raw.toFloat() / 22000f).coerceIn(0.10f, 1.0f)
        } catch (_: Exception) {
            0.12f
        }
    }

    /**
     * Stops recording and returns pair of (file, durationSeconds) if successful.
     */
    fun stopRecording(): Pair<File, Long>? {
        val file = currentFile
        val totalMs = elapsedMs().coerceAtLeast(0L)
        val elapsedSec = (totalMs / 1000L).coerceAtLeast(1L)
        return try {
            recorder?.stop()
            releaseRecorder()
            if (file != null && file.exists() && file.length() > 0L && totalMs >= 350L) {
                file to elapsedSec
            } else {
                try { file?.delete() } catch (_: Exception) {}
                null
            }
        } catch (e: Exception) {
            Log.w(TAG, "Stop recording failed: ${e.message}")
            releaseRecorder()
            try { file?.delete() } catch (_: Exception) {}
            null
        }
    }

    fun cancelRecording() {
        val file = currentFile
        try {
            recorder?.stop()
        } catch (_: Exception) {
        }
        releaseRecorder()
        try { file?.delete() } catch (_: Exception) {}
    }

    private fun releaseRecorder() {
        try {
            recorder?.release()
        } catch (_: Exception) {
        }
        recorder = null
        currentFile = null
        accumulatedMs = 0L
        segmentStartMs = 0L
        isPaused = false
    }
}

class CallifyAudioPlayer {
    private var player: MediaPlayer? = null
    private var prepared: Boolean = false
    private var paused: Boolean = false

    val isBuffering: Boolean
        get() = player != null && !prepared

    val isPlaying: Boolean
        get() = try {
            prepared && !paused && (player?.isPlaying == true)
        } catch (_: Exception) {
            false
        }

    val isPaused: Boolean
        get() = prepared && paused

    val currentPositionMs: Int
        get() = try {
            if (prepared) (player?.currentPosition ?: 0).coerceAtLeast(0) else 0
        } catch (_: Exception) {
            0
        }

    val durationMs: Int
        get() = try {
            if (prepared) (player?.duration ?: 0).coerceAtLeast(0) else 0
        } catch (_: Exception) {
            0
        }

    fun playFile(
        path: String,
        onError: (String) -> Unit = {},
        onComplete: () -> Unit = {}
    ) {
        stop()
        val f = File(path)
        if (!f.exists()) {
            onError("Audio file not found on device.")
            onComplete()
            return
        }
        try {
            player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                setDataSource(f.absolutePath)
                setOnCompletionListener {
                    stop()
                    onComplete()
                }
                setOnErrorListener { _, _, _ ->
                    stop()
                    onError("Could not play this audio file.")
                    onComplete()
                    true
                }
                prepare()
                prepared = true
                paused = false
                start()
            }
        } catch (_: Exception) {
            stop()
            onError("Could not play this audio file.")
            onComplete()
        }
    }

    fun playUrl(
        url: String,
        onError: (String) -> Unit = {},
        onComplete: () -> Unit = {}
    ) {
        stop()
        if (!url.startsWith("https://")) {
            onError("Invalid voice message URL.")
            onComplete()
            return
        }
        try {
            player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                setDataSource(url)
                setOnPreparedListener { mp ->
                    prepared = true
                    paused = false
                    try {
                        mp.start()
                    } catch (_: Exception) {
                        stop()
                        onError("Playback could not start.")
                        onComplete()
                    }
                }
                setOnCompletionListener {
                    stop()
                    onComplete()
                }
                setOnErrorListener { _, _, _ ->
                    stop()
                    onError("Could not stream voice message. Check your connection.")
                    onComplete()
                    true
                }
                prepareAsync()
            }
        } catch (_: Exception) {
            stop()
            onError("Could not stream voice message.")
            onComplete()
        }
    }

    fun pause() {
        try {
            if (prepared && player?.isPlaying == true) {
                player?.pause()
                paused = true
            }
        } catch (_: Exception) {
        }
    }

    fun resume() {
        try {
            if (prepared && paused) {
                player?.start()
                paused = false
            }
        } catch (_: Exception) {
        }
    }

    fun seekTo(positionMs: Int) {
        try {
            if (prepared) {
                val dur = durationMs
                val clamped = if (dur > 0) positionMs.coerceIn(0, dur) else positionMs.coerceAtLeast(0)
                player?.seekTo(clamped)
            }
        } catch (_: Exception) {
        }
    }

    fun stop() {
        prepared = false
        paused = false
        try {
            player?.stop()
        } catch (_: Exception) {
        }
        try {
            player?.release()
        } catch (_: Exception) {
        }
        player = null
    }
}
