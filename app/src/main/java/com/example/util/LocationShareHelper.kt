package com.example.util

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONObject
import java.io.File
import java.util.Locale
import kotlin.coroutines.resume

data class LocationPayload(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float = 0f,
    val isLive: Boolean = false,
    val liveUntilMillis: Long = 0L,
    val label: String = ""
) {
    fun isCurrentlyLive(nowMillis: Long = System.currentTimeMillis()): Boolean =
        isLive && liveUntilMillis > nowMillis

    fun remainingMinutes(nowMillis: Long = System.currentTimeMillis()): Long {
        if (!isLive || liveUntilMillis <= nowMillis) return 0L
        return ((liveUntilMillis - nowMillis) + 59_999L) / 60_000L
    }

    fun toJsonString(): String = JSONObject().apply {
        put("lat", latitude)
        put("lng", longitude)
        put("acc", accuracyMeters.toDouble())
        put("live", isLive)
        put("until", liveUntilMillis)
        if (label.isNotBlank()) put("label", label.take(80))
    }.toString()

    companion object {
        fun parse(raw: String): LocationPayload? = runCatching {
            val obj = JSONObject(raw)
            val lat = obj.getDouble("lat")
            val lng = obj.getDouble("lng")
            if (lat !in -90.0..90.0 || lng !in -180.0..180.0) return null
            LocationPayload(
                latitude = lat,
                longitude = lng,
                accuracyMeters = obj.optDouble("acc", 0.0).toFloat(),
                isLive = obj.optBoolean("live", false),
                liveUntilMillis = obj.optLong("until", 0L),
                label = obj.optString("label", "")
            )
        }.getOrNull()
    }
}

/**
 * Zero-cost Location & Document opener helpers (no paid Maps SDK or cloud bills required).
 */
object LocationAndFileHelper {

    @SuppressLint("MissingPermission")
    suspend fun getCurrentLocation(context: Context): Location? {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        val providers = listOf(
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.PASSIVE_PROVIDER
        )

        // Try best recent cached location first for instant UX
        val cached = providers.mapNotNull { provider ->
            runCatching {
                if (lm.isProviderEnabled(provider)) lm.getLastKnownLocation(provider) else null
            }.getOrNull()
        }.minByOrNull { it.accuracy }

        if (cached != null && (System.currentTimeMillis() - cached.time) < 120_000L) {
            return cached
        }

        // Request fresh single fix on Android 11+
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            val activeProvider = providers.firstOrNull { p ->
                runCatching { lm.isProviderEnabled(p) }.getOrDefault(false)
            }
            if (activeProvider != null) {
                val fresh = suspendCancellableCoroutine<Location?> { cont ->
                    val signal = CancellationSignal()
                    cont.invokeOnCancellation { signal.cancel() }
                    runCatching {
                        lm.getCurrentLocation(
                            activeProvider,
                            signal,
                            ContextCompat.getMainExecutor(context)
                        ) { loc ->
                            if (cont.isActive) cont.resume(loc)
                        }
                    }.onFailure {
                        if (cont.isActive) cont.resume(null)
                    }
                }
                if (fresh != null) return fresh
            }
        }
        return cached
    }

    fun openInMaps(context: Context, payload: LocationPayload): Boolean {
        val lat = String.format(Locale.US, "%.6f", payload.latitude)
        val lng = String.format(Locale.US, "%.6f", payload.longitude)
        val title = Uri.encode(payload.label.ifBlank { if (payload.isLive) "Live Location" else "Shared Location" })
        val geoIntent = Intent(Intent.ACTION_VIEW, Uri.parse("geo:$lat,$lng?q=$lat,$lng($title)")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (runCatching { context.startActivity(geoIntent) }.isSuccess) return true
        // Zero-cost OpenStreetMap web fallback
        val osmIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://www.openstreetmap.org/?mlat=$lat&mlon=$lng#map=16/$lat/$lng")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching { context.startActivity(osmIntent) }.isSuccess
    }

    fun openDocumentWithSystemViewer(context: Context, file: File, mimeType: String): Boolean {
        return runCatching {
            val authority = "${context.packageName}.fileprovider"
            val uri = FileProvider.getUriForFile(context, authority, file)
            val resolvedMime = mimeType.ifBlank { guessMime(file.name) }
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, resolvedMime)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val chooser = Intent.createChooser(intent, "Open with").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
    }

    fun guessMime(fileName: String): String = when (fileName.substringAfterLast('.', "").lowercase(Locale.US)) {
        "pdf" -> "application/pdf"
        "doc" -> "application/msword"
        "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        "xls" -> "application/vnd.ms-excel"
        "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        "ppt" -> "application/vnd.ms-powerpoint"
        "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
        "txt" -> "text/plain"
        "zip" -> "application/zip"
        "apk" -> "application/vnd.android.package-archive"
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        "webp" -> "image/webp"
        else -> "application/octet-stream"
    }
}
