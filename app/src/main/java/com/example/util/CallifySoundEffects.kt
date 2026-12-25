package com.example.util

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import android.os.SystemClock
import android.util.Log
import com.example.data.ActiveCallSessionManager
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Free native low-latency audio system for Callify's global touch sound effect.
 * Produces a soft, modern, premium click sound using SoundPool and AudioAttributes.USAGE_ASSISTANCE_SONIFICATION.
 * Does not interrupt active call audio, includes rapid-touch rate limiting, and obeys user settings (default ON).
 */
object CallifySoundEffects {
    private const val TAG = "CallifyTouchSound"
    private const val DEBOUNCE_MS = 35L
    private const val CLICK_WAV_NAME = "callify_touch_click.wav"

    @Volatile
    private var soundPool: SoundPool? = null
    @Volatile
    private var clickSoundId: Int = 0
    @Volatile
    private var isLoaded: Boolean = false
    @Volatile
    private var lastPlayTimeMs: Long = 0L

    @Synchronized
    fun init(context: Context) {
        if (soundPool != null) return
        val appContext = context.applicationContext
        try {
            val audioAttrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()

            val pool = SoundPool.Builder()
                .setMaxStreams(4)
                .setAudioAttributes(audioAttrs)
                .build()

            pool.setOnLoadCompleteListener { _, sampleId, status ->
                if (status == 0 && sampleId == clickSoundId) {
                    isLoaded = true
                }
            }

            val wavFile = getOrCreateClickWav(appContext)
            clickSoundId = pool.load(wavFile.absolutePath, 1)
            soundPool = pool
        } catch (e: Exception) {
            Log.w(TAG, "SoundPool init failed: ${e.message}")
        }
    }

    fun playClick(context: Context) {
        val appContext = context.applicationContext
        if (!TouchSoundStore.isTouchSoundEnabled(appContext)) return

        // Do not interrupt active phone/video call audio
        val activeCallId = ActiveCallSessionManager.state.value.activeCallId
        if (!activeCallId.isNullOrBlank()) return

        val now = SystemClock.uptimeMillis()
        if (now - lastPlayTimeMs < DEBOUNCE_MS) return
        lastPlayTimeMs = now

        init(appContext)

        val pool = soundPool
        if (pool != null && isLoaded && clickSoundId > 0) {
            // Volume: 0.32f for soft, modern, pleasant feedback (never loud or harsh)
            pool.play(clickSoundId, 0.32f, 0.32f, 1, 0, 1.0f)
        } else {
            // Instant fallback using native system sound effect
            try {
                val am = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                am?.playSoundEffect(AudioManager.FX_KEY_CLICK, 0.30f)
            } catch (_: Exception) {}
        }
    }

    private fun getOrCreateClickWav(context: Context): File {
        val file = File(context.cacheDir, CLICK_WAV_NAME)
        if (file.exists() && file.length() > 100L) return file

        val sampleRate = 44100
        val durationSec = 0.020 // 20ms gentle pop
        val numSamples = (sampleRate * durationSec).toInt()
        val pcmData = ShortArray(numSamples)

        for (i in 0 until numSamples) {
            val t = i.toDouble() / sampleRate
            // Smooth attack (1.2ms) and steep exponential decay
            val attack = (t / 0.0012).coerceAtMost(1.0)
            val decay = Math.exp(-t * 260.0)
            val envelope = attack * decay
            // Dual frequency pop from 1700 Hz fading to 1050 Hz
            val freq = 1700.0 - (650.0 * (i.toDouble() / numSamples))
            val wave = Math.sin(2.0 * Math.PI * freq * t)
            pcmData[i] = (wave * envelope * Short.MAX_VALUE * 0.28).toInt().toShort()
        }

        try {
            FileOutputStream(file).use { fos ->
                writeWavHeader(fos, numSamples * 2, sampleRate)
                val byteBuffer = ByteBuffer.allocate(numSamples * 2).order(ByteOrder.LITTLE_ENDIAN)
                for (s in pcmData) byteBuffer.putShort(s)
                fos.write(byteBuffer.array())
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to write WAV file: ${e.message}")
        }
        return file
    }

    private fun writeWavHeader(out: FileOutputStream, pcmByteSize: Int, sampleRate: Int) {
        val totalDataLen = pcmByteSize + 36
        val byteRate = sampleRate * 2 // 16-bit mono = 2 bytes/sample

        val header = ByteArray(44)
        // "RIFF"
        header[0] = 'R'.code.toByte()
        header[1] = 'I'.code.toByte()
        header[2] = 'F'.code.toByte()
        header[3] = 'F'.code.toByte()
        // Chunk size
        header[4] = (totalDataLen and 0xff).toByte()
        header[5] = ((totalDataLen shr 8) and 0xff).toByte()
        header[6] = ((totalDataLen shr 16) and 0xff).toByte()
        header[7] = ((totalDataLen shr 24) and 0xff).toByte()
        // "WAVE"
        header[8] = 'W'.code.toByte()
        header[9] = 'A'.code.toByte()
        header[10] = 'V'.code.toByte()
        header[11] = 'E'.code.toByte()
        // "fmt "
        header[12] = 'f'.code.toByte()
        header[13] = 'm'.code.toByte()
        header[14] = 't'.code.toByte()
        header[15] = ' '.code.toByte()
        // Subchunk1 size (16 for PCM)
        header[16] = 16
        header[17] = 0
        header[18] = 0
        header[19] = 0
        // Audio format (1 = PCM)
        header[20] = 1
        header[21] = 0
        // Channels (1 = mono)
        header[22] = 1
        header[23] = 0
        // Sample rate
        header[24] = (sampleRate and 0xff).toByte()
        header[25] = ((sampleRate shr 8) and 0xff).toByte()
        header[26] = ((sampleRate shr 16) and 0xff).toByte()
        header[27] = ((sampleRate shr 24) and 0xff).toByte()
        // Byte rate
        header[28] = (byteRate and 0xff).toByte()
        header[29] = ((byteRate shr 8) and 0xff).toByte()
        header[30] = ((byteRate shr 16) and 0xff).toByte()
        header[31] = ((byteRate shr 24) and 0xff).toByte()
        // Block align (2 = 1 channel * 2 bytes)
        header[32] = 2
        header[33] = 0
        // Bits per sample
        header[34] = 16
        header[35] = 0
        // "data"
        header[36] = 'd'.code.toByte()
        header[37] = 'a'.code.toByte()
        header[38] = 't'.code.toByte()
        header[39] = 'a'.code.toByte()
        // Subchunk2 size
        header[40] = (pcmByteSize and 0xff).toByte()
        header[41] = ((pcmByteSize shr 8) and 0xff).toByte()
        header[42] = ((pcmByteSize shr 16) and 0xff).toByte()
        header[43] = ((pcmByteSize shr 24) and 0xff).toByte()

        out.write(header)
    }
}
