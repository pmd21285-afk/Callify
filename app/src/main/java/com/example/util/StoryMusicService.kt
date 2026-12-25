package com.example.util

import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class StoryMusicTrack(
    val id: String,
    val title: String,
    val artist: String,
    val streamUrl: String,
    val licenseLabel: String,
    val durationMs: Long = 30_000L,
    val sourceLabel: String = "Internet Archive (CC)"
)

/**
 * Zero-budget, zero-API-key free online music search powered by the Internet Archive
 * Creative Commons Audio collection (`licenseurl:(*creativecommons*)`).
 * Ensures every searchable track includes copyright/license attribution and HTTPS streaming.
 */
object StoryMusicService {

    private const val ARCHIVE_SEARCH_BASE = "https://archive.org/advancedsearch.php"
    private const val ARCHIVE_METADATA_BASE = "https://archive.org/metadata"
    private const val ARCHIVE_DOWNLOAD_BASE = "https://archive.org/download"

    fun isSafeMusicUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        return url.startsWith("https://") && url.length <= 1200
    }

    fun formatLicenseLabel(licenseUrl: String?): String {
        val raw = licenseUrl.orEmpty().lowercase()
        return when {
            "publicdomain/zero" in raw || "cc0" in raw -> "CC0 Public Domain"
            "by-nc-sa" in raw -> "CC BY-NC-SA"
            "by-nc" in raw -> "CC BY-NC"
            "by-sa" in raw -> "CC BY-SA"
            "licenses/by/" in raw -> "CC BY"
            "publicdomain" in raw -> "Public Domain"
            raw.contains("creativecommons") -> "Creative Commons"
            else -> "CC Licensed"
        }
    }

    fun formatMs(ms: Long): String {
        val totalSec = (ms.coerceAtLeast(0L) / 1000L)
        return String.format("%d:%02d", totalSec / 60L, totalSec % 60L)
    }

    /**
     * Parses an Internet Archive metadata JSON payload to locate the first safe MP3/OGG/M4A file.
     * Exposed as internal/public for unit testing without live network calls.
     */
    fun extractPlayableAudioFile(identifier: String, metadataJson: String): Pair<String, Long>? {
        return runCatching {
            val root = JSONObject(metadataJson)
            val files = root.optJSONArray("files") ?: return null
            var bestName: String? = null
            var bestDurationMs = 30_000L

            for (i in 0 until files.length()) {
                val obj = files.optJSONObject(i) ?: continue
                val name = obj.optString("name", "")
                val lower = name.lowercase()
                val isAudio = lower.endsWith(".mp3") || lower.endsWith(".m4a") || lower.endsWith(".ogg")
                if (!isAudio || name.startsWith("_")) continue
                val format = obj.optString("format", "").lowercase()
                val preferred = lower.endsWith(".mp3") || "mp3" in format
                val lengthRaw = obj.optString("length", "")
                val parsedDurMs = parseDurationToMs(lengthRaw)
                if (bestName == null || preferred) {
                    bestName = name
                    if (parsedDurMs > 0L) bestDurationMs = parsedDurMs
                    if (preferred && lower.endsWith(".mp3")) break
                }
            }
            val file = bestName ?: return null
            val encodedPath = file.split("/").joinToString("/") {
                URLEncoder.encode(it, "UTF-8").replace("+", "%20")
            }
            val url = "$ARCHIVE_DOWNLOAD_BASE/$identifier/$encodedPath"
            if (!isSafeMusicUrl(url)) null else url to bestDurationMs
        }.getOrNull()
    }

    private fun parseDurationToMs(raw: String): Long {
        if (raw.isBlank()) return 0L
        return if (":" in raw) {
            val parts = raw.split(":").mapNotNull { it.toDoubleOrNull() }
            when (parts.size) {
                2 -> ((parts[0] * 60 + parts[1]) * 1000).toLong()
                3 -> ((parts[0] * 3600 + parts[1] * 60 + parts[2]) * 1000).toLong()
                else -> 0L
            }
        } else {
            ((raw.toDoubleOrNull() ?: 0.0) * 1000).toLong()
        }
    }

    suspend fun searchFreeCreativeCommonsMusic(query: String, limit: Int = 8): Result<List<StoryMusicTrack>> =
        withContext(Dispatchers.IO) {
            val clean = query.trim().ifBlank { "instrumental chill acoustic" }.take(80)
            try {
                val lucene = "mediatype:(audio) AND licenseurl:(*creativecommons*) AND ($clean)"
                val encodedQ = URLEncoder.encode(lucene, "UTF-8")
                val searchUrl =
                    "$ARCHIVE_SEARCH_BASE?q=$encodedQ&fl[]=identifier&fl[]=title&fl[]=creator&fl[]=licenseurl&rows=${limit.coerceIn(1, 15)}&output=json"
                val searchBody = httpGet(searchUrl)
                    ?: return@withContext Result.failure(IllegalStateException("Could not reach free music catalog. Check internet connection."))

                val docs = JSONObject(searchBody)
                    .optJSONObject("response")
                    ?.optJSONArray("docs")
                    ?: return@withContext Result.success(emptyList())

                val results = mutableListOf<StoryMusicTrack>()
                for (i in 0 until docs.length()) {
                    if (results.size >= limit) break
                    val doc = docs.optJSONObject(i) ?: continue
                    val id = doc.optString("identifier", "").trim()
                    if (id.isBlank()) continue
                    val title = doc.optString("title", id).trim().take(80)
                    val creatorRaw = doc.opt("creator")
                    val artist = when (creatorRaw) {
                        is org.json.JSONArray -> creatorRaw.optString(0, "Independent Artist")
                        is String -> creatorRaw
                        else -> "Independent Artist"
                    }.trim().ifBlank { "Independent Artist" }.take(60)
                    val license = formatLicenseLabel(doc.optString("licenseurl", ""))

                    val metaBody = httpGet("$ARCHIVE_METADATA_BASE/$id", timeoutMs = 4500) ?: continue
                    val playable = extractPlayableAudioFile(id, metaBody) ?: continue
                    results.add(
                        StoryMusicTrack(
                            id = id,
                            title = title,
                            artist = artist,
                            streamUrl = playable.first,
                            licenseLabel = license,
                            durationMs = playable.second.coerceAtLeast(15_000L)
                        )
                    )
                }
                Result.success(results)
            } catch (e: Exception) {
                Result.failure(IllegalStateException("Music search failed: ${e.localizedMessage ?: "Network error"}", e))
            }
        }

    private fun httpGet(urlStr: String, timeoutMs: Int = 6500): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                setRequestProperty("User-Agent", "CallifyAndroid/1.0")
            }
            if (conn.responseCode in 200..299) {
                conn.inputStream.bufferedReader().use { it.readText() }
            } else {
                null
            }
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }
}

/**
 * Lightweight lifecycle-safe Android MediaPlayer controller supporting
 * online HTTPS preview streaming, clip segment looping [startMs..endMs], and volume control.
 */
class StoryMusicPlayer {
    private var mediaPlayer: MediaPlayer? = null
    private var currentUrl: String = ""
    private var loopHandler = Handler(Looper.getMainLooper())
    private var loopRunnable: Runnable? = null
    private var activeStartMs = 0L
    private var activeEndMs = 0L
    private var activeVolume = 0.8f
    private var prepared = false
    private var wantPlaying = false

    fun playSegment(
        url: String,
        startMs: Long = 0L,
        endMs: Long = 0L,
        volume: Float = 0.8f,
        onError: ((String) -> Unit)? = null
    ) {
        if (!StoryMusicService.isSafeMusicUrl(url)) {
            onError?.invoke("Unsupported or insecure music URL.")
            return
        }
        activeStartMs = startMs.coerceAtLeast(0L)
        activeEndMs = endMs.coerceAtLeast(0L)
        activeVolume = volume.coerceIn(0f, 1f)
        wantPlaying = true

        if (currentUrl == url && mediaPlayer != null && prepared) {
            runCatching {
                mediaPlayer?.setVolume(activeVolume, activeVolume)
                mediaPlayer?.seekTo(activeStartMs.toInt())
                mediaPlayer?.start()
                scheduleSegmentLoop()
            }
            return
        }

        stop()
        currentUrl = url
        wantPlaying = true
        prepared = false

        runCatching {
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .build()
                )
                setDataSource(url)
                setOnPreparedListener { player ->
                    prepared = true
                    player.setVolume(activeVolume, activeVolume)
                    val safeStart = activeStartMs.coerceIn(0L, maxOf(0L, player.duration.toLong() - 1000L))
                    if (safeStart > 0L) player.seekTo(safeStart.toInt())
                    if (wantPlaying) {
                        player.start()
                        scheduleSegmentLoop()
                    }
                }
                setOnCompletionListener { player ->
                    if (wantPlaying) {
                        runCatching {
                            player.seekTo(activeStartMs.toInt())
                            player.start()
                        }
                    }
                }
                setOnErrorListener { _, _, _ ->
                    prepared = false
                    onError?.invoke("Could not stream this track right now.")
                    true
                }
                prepareAsync()
            }
            mediaPlayer = mp
        }.onFailure {
            onError?.invoke("Unable to initialize audio player.")
        }
    }

    fun setVolume(volume: Float) {
        activeVolume = volume.coerceIn(0f, 1f)
        runCatching {
            mediaPlayer?.setVolume(activeVolume, activeVolume)
        }
    }

    fun setPaused(paused: Boolean) {
        wantPlaying = !paused
        runCatching {
            val mp = mediaPlayer ?: return
            if (!prepared) return
            if (paused) {
                if (mp.isPlaying) mp.pause()
                stopLoopWatcher()
            } else {
                if (!mp.isPlaying) mp.start()
                scheduleSegmentLoop()
            }
        }
    }

    private fun scheduleSegmentLoop() {
        stopLoopWatcher()
        if (activeEndMs <= activeStartMs + 500L) return
        val r = object : Runnable {
            override fun run() {
                val mp = mediaPlayer ?: return
                if (!prepared || !wantPlaying) return
                runCatching {
                    if (mp.isPlaying && mp.currentPosition >= activeEndMs) {
                        mp.seekTo(activeStartMs.toInt())
                    }
                }
                loopHandler.postDelayed(this, 250L)
            }
        }
        loopRunnable = r
        loopHandler.postDelayed(r, 250L)
    }

    private fun stopLoopWatcher() {
        loopRunnable?.let { loopHandler.removeCallbacks(it) }
        loopRunnable = null
    }

    fun stop() {
        wantPlaying = false
        prepared = false
        currentUrl = ""
        stopLoopWatcher()
        runCatching {
            mediaPlayer?.stop()
        }
        runCatching {
            mediaPlayer?.release()
        }
        mediaPlayer = null
    }
}
